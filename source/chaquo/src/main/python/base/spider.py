import json
import re
import time
from urllib.parse import urlencode

from com.github.catvod import Proxy
from com.github.catvod.crawler import Spider as JavaSpider


class Spider:
    _instance = None

    def __init__(self):
        self.extend = ""

    def __new__(cls, *args, **kwargs):
        if cls.__dict__.get("_instance") is None:
            cls._instance = super().__new__(cls)
        return cls._instance

    def init(self, extend=""):
        pass

    def homeContent(self, filter):
        return {"class": []}

    def homeVideoContent(self):
        return {"list": []}

    def categoryContent(self, tid, pg, filter, extend):
        return {"list": []}

    def detailContent(self, ids):
        return {"list": []}

    def searchContent(self, key, quick, pg="1"):
        return {"list": []}

    def playerContent(self, flag, id, vipFlags):
        return {}

    def liveContent(self, url):
        return ""

    def proxy(self, params):
        # 2.4.9：TVBox / OK影视 老插件只实现 localProxy(param)，宿主 /proxy 进来后桥接过去（新插件覆盖 proxy 仍优先）
        return self.localProxy(params)

    def localProxy(self, param):
        return [404, "text/plain", ""]

    def isVideoFormat(self, url):
        return False

    def manualVideoCheck(self):
        return False

    def action(self, action):
        return {}

    def danmaku(self, id, emit):
        raise NotImplementedError("Spider does not support live danmaku")

    def destroy(self):
        pass

    def getName(self):
        return type(self).__name__

    def getActivity(self):
        from com.github.catvod import Runtime

        return Runtime.activity()

    def getDependence(self):
        return []

    def loadSpider(self, name):
        spider = self.runtime.spider(name)
        if hasattr(self, "net"):
            spider.net = self.net
            spider.local = self.local
            spider.js = self.js
        if hasattr(self, "dialog"):
            spider.dialog = self.dialog
        return spider

    def loadModule(self, name):
        return self.runtime.load_reference(name)

    def proxyUrl(self, params=None, local=True):
        params = {} if params is None else params
        if not isinstance(params, dict) or any(not isinstance(key, str) or not isinstance(value, str) for key, value in params.items()):
            raise TypeError("Proxy parameters require a dict with string keys and values")
        if not isinstance(local, bool):
            raise TypeError("Proxy local flag requires a boolean")
        if "do" in params or "siteKey" in params:
            raise ValueError("Reserved proxy parameter")
        url = str(Proxy.getUrl(local))
        query = urlencode({"do": "py", "siteKey": self.siteKey, **params})
        return url + "?" + query

    def getProxyUrl(self, params=None, local=True):
        # 2.4.9：兼容多种调用形态：() / (False) / ({'url': ...}) / ({'url': ...}, False) / (local=False)
        if isinstance(params, dict):
            return self.proxyUrl(params, local)
        if isinstance(params, bool):
            return f"{Proxy.getUrl(params)}?do=py&siteKey={self.siteKey}"
        return f"{Proxy.getUrl(local)}?do=py&siteKey={self.siteKey}"

    def danmakuUrl(self, id):
        return str(JavaSpider.danmakuUrl(self.siteKey, id))

    def log(self, msg):
        if isinstance(msg, (dict, list)):
            print(json.dumps(msg, ensure_ascii=False))
        else:
            print(f"{msg}")

    # ---- TVBox / OK影视 2.5.x 兼容辅助方法 ----

    _HEADER_HINTS = ("user-agent", "referer", "authorization", "content-type", "accept", "origin", "x-requested-with")

    @classmethod
    def _fix_positional_args(cls, params, cookies, headers):
        # 千映旧签名 (url, params, cookies, headers)；Fantaplayer/TVBox 常见 (url, params, headers, cookies)
        # 仅在 cookies 明显是 headers 字典且 headers 为空时交换，避免破坏按旧签名调用的内部代码
        if headers is None and isinstance(cookies, dict) and any(str(k).lower() in cls._HEADER_HINTS for k in cookies):
            return params, None, cookies
        return params, cookies, headers

    def fetch(self, url, params=None, cookies=None, headers=None, timeout=15, verify=False, stream=False, allow_redirects=True):
        import requests

        params, cookies, headers = self._fix_positional_args(params, cookies, headers)
        rsp = requests.get(url, params=params, cookies=cookies, headers=headers, timeout=timeout, verify=verify, stream=stream, allow_redirects=allow_redirects)
        rsp.encoding = "utf-8"
        return rsp

    def post(self, url, params=None, data=None, json=None, cookies=None, headers=None, timeout=15, verify=False, stream=False, allow_redirects=True):
        import requests

        rsp = requests.post(url, params=params, data=data, json=json, cookies=cookies, headers=headers, timeout=timeout, verify=verify, stream=stream, allow_redirects=allow_redirects)
        rsp.encoding = "utf-8"
        return rsp

    def postJson(self, url, data=None, headers=None, cookies=None, timeout=15, verify=False, stream=False, allow_redirects=True, **kwargs):
        # 2.4.9：TVBox / OK影视 老插件常用 self.postJson(url, {...}, headers)
        import requests

        merged = {"Content-Type": "application/json", **(headers or {})}
        payload = data if data is not None else kwargs.pop("json", None)
        rsp = requests.post(url, json=payload, headers=merged, cookies=cookies, timeout=timeout, verify=verify, stream=stream, allow_redirects=allow_redirects)
        rsp.encoding = "utf-8"
        return rsp

    def html(self, content):
        from lxml import etree

        return etree.HTML(content)

    def regStr(self, reg, src, group=1):
        m = re.search(reg, src)
        return "" if not m else m.group(group)

    def removeHtmlTags(self, src):
        return re.sub("<.*?>", "", src)

    def cleanText(self, src):
        return re.sub("[\U0001f600-\U0001f64f\U0001f300-\U0001f5ff\U0001f680-\U0001f6ff\U0001f1e0-\U0001f1ff]", "", src)

    @staticmethod
    def str2json(text):
        return json.loads(text)

    @staticmethod
    def json2str(value):
        return json.dumps(value, ensure_ascii=False)

    def getCache(self, key):
        value = self.fetch(f"http://127.0.0.1:{Proxy.getPort()}/cache?do=get&key={key}", timeout=5).text
        if not value:
            return None
        if value.startswith("{") and value.endswith("}") or value.startswith("[") and value.endswith("]"):
            value = json.loads(value)
            if isinstance(value, dict):
                if "expiresAt" not in value or value["expiresAt"] >= int(time.time()):
                    return value
                self.delCache(key)
                return None
        return value

    def setCache(self, key, value):
        if isinstance(value, (int, float)):
            value = str(value)
        if isinstance(value, (dict, list)):
            value = json.dumps(value, ensure_ascii=False)
        rsp = self.post(f"http://127.0.0.1:{Proxy.getPort()}/cache?do=set&key={key}", data={"value": value}, timeout=5)
        return "succeed" if rsp.status_code == 200 else "failed"

    def delCache(self, key):
        rsp = self.fetch(f"http://127.0.0.1:{Proxy.getPort()}/cache?do=del&key={key}", timeout=5)
        return "succeed" if rsp.status_code == 200 else "failed"

    @staticmethod
    def link(name, target):
        if not isinstance(target, dict):
            raise TypeError("link requires a target dict")
        target = json.dumps(target, ensure_ascii=False, separators=(",", ":"), allow_nan=False)
        return f"[a=cr:{target}/]{name!s}[/a]"

    @staticmethod
    def page(items, pg, limit, total=None):
        pg = max(1, int(pg))
        if isinstance(limit, bool) or not isinstance(limit, int) or limit < 1:
            raise ValueError("page requires a positive limit")
        if total is None:
            total = len(items)
            items = items[(pg - 1) * limit : pg * limit]
        if isinstance(total, bool) or not isinstance(total, int) or total < 0:
            raise ValueError("page requires a nonnegative total")
        return {"list": items, "page": pg, "pagecount": max(1, (total + limit - 1) // limit), "limit": limit, "total": total}
