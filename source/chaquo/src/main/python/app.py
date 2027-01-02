import inspect
import json
import os
from inspect import isawaitable, iscoroutine
from urllib.parse import urlsplit
from urllib.request import url2pathname

from runtime.dialog import DialogAdapter
from runtime.loader import Runtime, SourceNotFoundError, cleanup_failure, raise_failure
from runtime.net import JsAdapter, LocalAdapter, NetAdapter


def spider(cache, api, site_key="", net=None):
    return Runtime(cache, api, site_key, lambda url: read_source(url, net, inline=url == api)).create()


def read_source(api, net=None, inline=True):
    parsed = urlsplit(api)
    if parsed.scheme in ("http", "https"):
        return read_remote(api, net)
    if parsed.scheme == "file":
        api = url2pathname(parsed.path)
        if parsed.netloc:
            api = f"//{parsed.netloc}{api}"
    if not inline or parsed.scheme == "file" or os.path.isfile(api):
        try:
            with open(api, "rb") as stream:
                return stream.read()
        except FileNotFoundError as error:
            raise SourceNotFoundError(error.errno, error.strerror, error.filename) from error
    return api.encode()


def read_remote(api, net):
    if net is None:
        raise RuntimeError("Remote Python source requires a network owner")
    response = NetAdapter(net).req(api, {"timeout": 10000, "callTimeout": 10000, "buffer": 3})
    if response.get("error"):
        raise RuntimeError(response["error"])
    if response["code"] == 404:
        raise SourceNotFoundError("HTTP 404")
    if not 200 <= response["code"] < 300:
        raise RuntimeError("HTTP " + str(response["code"]))
    return response["content"]


def call_compat(fn, *args):
    """2.4.9：按被调方法的「位置参数个数」裁剪实参 —— 兼容老插件 def init(self): / searchContent(self, key, quick) 这类少参写法。
    有 *args 时原样调用；参数更多的按原样传（真缺参仍会抛清晰的 TypeError）。"""
    try:
        sig = inspect.signature(fn)
    except (TypeError, ValueError):
        return fn(*args)
    params = list(sig.parameters.values())
    if any(p.kind == inspect.Parameter.VAR_POSITIONAL for p in params):
        return fn(*args)
    limit = sum(1 for p in params if p.kind in (inspect.Parameter.POSITIONAL_ONLY, inspect.Parameter.POSITIONAL_OR_KEYWORD))
    return fn(*args[:limit])


def encode_json(content):
    content = sync_result(content)
    # 2.4.9：兼容老插件直接返回 JSON 字符串（原来是 TypeError）
    if isinstance(content, str):
        content = json.loads(content)
    if not isinstance(content, (dict, list)):
        raise TypeError("Spider data must be a dict or list")
    return json.dumps(content, ensure_ascii=False, separators=(",", ":"), allow_nan=False)


def sync_result(value):
    if isawaitable(value):
        if iscoroutine(value):
            value.close()
        raise TypeError("Python spider methods must be synchronous")
    return value


def boolean_result(value):
    value = sync_result(value)
    # 2.4.9：兼容老插件返回 None / 1 / "true" 这类写法（原来只认严格 bool）；dict/list 等其它类型仍报错
    if value is None or isinstance(value, (bool, int, str)):
        return bool(value)
    raise TypeError("Spider video checks must return bool")


def init(ru, extend):
    ru.runtime.prepare(ru)
    sync_result(call_compat(ru.init, extend))


def bindNet(ru, net, user_agent=None, local=None, streams=None, js=None):
    ru.net = NetAdapter(net, user_agent, streams)
    ru.local = LocalAdapter(local)
    ru.js = JsAdapter(js)
    ru.dialog = DialogAdapter()
    ru.runtime.bind_helpers(ru)


def homeContent(ru, filter):
    return encode_json(call_compat(ru.homeContent, filter))


def homeVideoContent(ru):
    return encode_json(ru.homeVideoContent())


def categoryContent(ru, tid, pg, filter, extend):
    extend = _as_dict(extend)
    return encode_json(call_compat(ru.categoryContent, tid, pg, filter, extend))


def detailContent(ru, array):
    ids = json.loads(array) if isinstance(array, str) else array
    return encode_json(call_compat(ru.detailContent, ids))


def searchContent(ru, key, quick, pg="1"):
    return encode_json(call_compat(ru.searchContent, key, quick, pg))


def playerContent(ru, flag, id, vipFlags):
    flags = _as_list(vipFlags)
    return encode_json(call_compat(ru.playerContent, flag, id, flags))


def isVideoFormat(ru, url):
    return boolean_result(ru.isVideoFormat(url))


def manualVideoCheck(ru):
    return boolean_result(ru.manualVideoCheck())


def liveContent(ru, url):
    value = call_compat(ru.liveContent, url)
    return value if isinstance(value, str) else encode_json(value)


def _as_dict(value):
    if value is None or value == "":
        return {}
    if isinstance(value, str):
        return json.loads(value)
    return value


def _as_list(value):
    if value is None or value == "":
        return []
    if isinstance(value, str):
        return json.loads(value)
    return value


def proxy(ru, params):
    value = sync_result(ru.proxy(json.loads(params)))
    # 2.4.9：老插件返回 [status, mime, body, headers, 1] 时第 5 项=1 表示正文是 base64（先解码回 bytes）
    if isinstance(value, (list, tuple)) and len(value) >= 5 and value[4] in (1, "1") and isinstance(value[2], str):
        import base64

        body = value[2]
        if body.startswith("base64,"):
            body = body[len("base64,"):]
        value = list(value)
        value[2] = base64.b64decode(body)
    if isinstance(value, (list, tuple)) and len(value) > 2 and isinstance(value[2], (bytes, bytearray)):
        from java import jarray, jbyte

        value = list(value)
        value[2] = jarray(jbyte)(value[2])
    return value


def action(ru, action):
    value = call_compat(ru.action, action)
    return "{}" if value is None else encode_json(value)


def danmaku(ru, id, emitter):
    stop = sync_result(ru.danmaku(id, lambda item: emitter.emit(encode_json(item))))
    if not callable(stop):
        raise TypeError("danmaku must return a stop function")
    return lambda: sync_result(stop())


def destroy(ru):
    failure = None
    try:
        close_dialog(ru)
    except BaseException as error:
        failure = error
    try:
        sync_result(ru.destroy())
    except BaseException as error:
        failure = cleanup_failure(failure, error)
    release(ru, failure)


def release(ru, failure=None):
    try:
        close_dialog(ru)
    except BaseException as error:
        failure = cleanup_failure(failure, error)
    try:
        ru.runtime.close()
    except BaseException as error:
        failure = cleanup_failure(failure, error)
    if failure is not None:
        raise_failure(failure)


def close_dialog(ru):
    dialog = getattr(ru, "dialog", None)
    if dialog is not None:
        dialog.close()
