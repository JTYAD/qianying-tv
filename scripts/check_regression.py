#!/usr/bin/env python3
"""轻量静态回归检测：只做结构与红线参数断言，不依赖 Android SDK / 不联网。

用法：
  python3 scripts/check_regression.py            # 全部通过输出汇总并退出 0；任一失败打印失败项并退出 1

检查三组：
  A. TV 设置页 activity_setting.xml 的 23 项 nextFocus 焦点矩阵 + 横向出框总则 + 可聚焦/可点击属性 + 新增 drawable 存在性
  B. 手机版设置页 fragment_setting.xml 的 37 个 ID、分组标题与 6 个热区按钮、drawable 存在性、底栏资源未被污染、Java 监听绑定未改
  C. 弹幕分层超时 / 缓存 / 档位等红线参数（DanmakuApi.java / DanmakuSetting.java）

只绑「结构关系」和「红线参数」，不绑外观像素值；改间距/尺寸不应导致误报。
"""
import re
import sys
from pathlib import Path

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

ROOT = Path(__file__).resolve().parent.parent

TV_LAYOUT = ROOT / "source/app/src/leanback/res/layout/activity_setting.xml"
TV_DRAWABLE = ROOT / "source/app/src/leanback/res/drawable"
MOBILE_LAYOUT = ROOT / "source/app/src/mobile/res/layout/fragment_setting.xml"
MOBILE_DRAWABLE = ROOT / "source/app/src/mobile/res/drawable"
MOBILE_HOME = ROOT / "source/app/src/mobile/res/layout/activity_home.xml"
MOBILE_NAV_MENU = ROOT / "source/app/src/mobile/res/menu/menu_nav.xml"
MOBILE_SETTING_FRAGMENT = ROOT / "source/app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingFragment.java"
TV_SETTING_ACTIVITY = ROOT / "source/app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingActivity.java"
DANMAKU_API = ROOT / "source/app/src/main/java/com/fongmi/android/tv/danmaku/DanmakuApi.java"
DANMAKU_SETTING = ROOT / "source/app/src/main/java/com/fongmi/android/tv/setting/DanmakuSetting.java"

# ---------------------------------------------------------------- 断言数据

# TV 设置页 23 个可聚焦项：(left, right, up, down)，None 表示该方向属性必须缺省/为空
TV_FOCUS = {
    "cardVod":    (None,       "cardLive",   None,       "vod"),
    "vod":        ("cardWall", "cardLive",   "cardVod",  "vodHome"),
    "vodHome":    ("cardWall", "vodHistory", "vod",      "player"),
    "vodHistory": ("vodHome",  "cardLive",   "vod",      "player"),
    "cardLive":   ("cardVod",  "cardWall",   None,       "live"),
    "live":       ("cardVod",  "cardWall",   "cardLive", "liveHome"),
    "liveHome":   ("cardVod",  "liveHistory", "live",    "player"),
    "liveHistory": ("liveHome", "cardWall",  "live",     "player"),
    "cardWall":   ("cardLive", None,         None,       "wall"),
    "wall":       ("cardLive", None,         "cardWall", "wallDefault"),
    "wallDefault": ("cardLive", "wallRefresh", "wall",   "player"),
    "wallRefresh": ("wallDefault", None,     "wall",     "player"),
    "player":     (None, None, "vodHome",   "pySource"),
    "pySource":   (None, None, "player",    "appIcon"),
    "appIcon":    (None, None, "pySource",  "size"),
    "size":       (None, None, "appIcon",   "incognito"),
    "incognito":  (None, None, "size",      "doh"),
    "doh":        (None, None, "incognito", "backup"),
    "backup":     (None, "restore", "doh",  "cache"),
    "restore":    ("backup", None, "doh",   "cache"),
    "cache":      (None, None, "backup",    "version"),
    "version":    (None, None, "cache",     "about"),
    "about":      (None, None, "version",   None),
}

TV_CARDS = ("cardVod", "cardLive", "cardWall")
TV_SOURCE_BUTTONS = ("vod", "live", "wall")
TV_ROUND_BUTTONS = ("vodHome", "vodHistory", "liveHome", "liveHistory", "wallDefault", "wallRefresh")

# 横向出框总则：这些「卡内按钮」的 left/right 非空时，只能指向大卡或本卡两个圆形按钮之一
TV_HORIZONTAL_IDS = ("vod", "vodHome", "vodHistory", "live", "liveHome", "liveHistory", "wall", "wallDefault", "wallRefresh")
TV_IN_CARD_PAIRS = {
    "vod": {"vodHome", "vodHistory"},
    "live": {"liveHome", "liveHistory"},
    "wall": {"wallDefault", "wallRefresh"},
}
TV_CARD_SET = set(TV_CARDS)

TV_DRAWABLES = (
    "selector_tv_setting_card.xml",
    "selector_tv_setting_source.xml",
    "selector_tv_setting_op.xml",
    "shape_tv_setting_divider.xml",
    "shape_tv_setting_bar.xml",
    "shape_tv_setting_split.xml",
)

MOBILE_IDS = (
    "vod", "vodUrl", "vodHome", "vodHistory",
    "live", "liveUrl", "liveHome", "liveHistory",
    "wall", "wallUrl", "wallDefault", "wallRefresh",
    "player", "pySource", "pySourceText", "size", "sizeText",
    "appIcon", "appIconText", "themeColor", "themeColorText",
    "incognito", "incognitoText", "doh", "dohText",
    "backup", "restore", "cache", "cacheText",
    "version", "versionText", "versionDot", "about", "aboutText",
    "groupTitlePlayer", "groupTitleNetwork", "settingToolbar",
)

MOBILE_DRAWABLES = (
    "shape_setting_card.xml",
    "shape_setting_divider.xml",
    "shape_setting_op_touch.xml",
    "shape_setting_bar.xml",
    "shape_setting_split.xml",
    "ic_setting_card_vod.xml",
    "ic_setting_card_live.xml",
    "ic_setting_card_wall.xml",
)

MOBILE_SETTING_BINDINGS = (
    "mBinding.vod.setOnClickListener(this::onVod)",
    "mBinding.vod.setOnLongClickListener(this::onVodEdit)",
    "mBinding.wallRefresh.setOnLongClickListener(this::onWallHistory)",
    "mBinding.backup.setOnClickListener(this::onBackup)",
    "mBinding.restore.setOnClickListener(this::onRestore)",
)
TV_SETTING_BINDINGS = (
    "mBinding.vod.requestFocus();",
    "mBinding.vod.setOnClickListener(this::onVod)",
    "mBinding.vod.setOnLongClickListener(this::onVodEdit)",
    "mBinding.wallRefresh.setOnLongClickListener(this::onWallHistory)",
)

# 弹幕红线参数：(文件, 常量名, 期望表达式原文, 说明)
DANMAKU_CONSTANTS = (
    (DANMAKU_API, "TIMEOUT_MIN_MS", "15000", "最小超时 15s"),
    (DANMAKU_API, "TIMEOUT_MAX_MS", "60000", "最大超时 60s"),
    (DANMAKU_API, "SEARCH_GRACE_MS", "3000", "首结果 grace 3s"),
    (DANMAKU_API, "TOTAL_BUDGET_MS", "45000", "自动总预算 45s"),
    (DANMAKU_API, "DETECT_TIMEOUT_MS", "60000", "检测固定 60s"),
    (DANMAKU_API, "SEARCH_CACHE_TTL_OK", "30 * 60 * 1000L", "搜索缓存 30min"),
    (DANMAKU_API, "CACHE_TTL_EMPTY", "45 * 1000L", "空结果缓存 45s"),
    (DANMAKU_API, "LOAD_CACHE_TTL_OK", "2 * 60 * 60 * 1000L", "加载缓存 2h"),
    (DANMAKU_API, "MAX_BODY_BYTES", "8 * 1024 * 1024", "响应体上限 8MB"),
    (DANMAKU_SETTING, "TIMEOUT_DEFAULT", "25000", "默认超时 25s"),
    (DANMAKU_SETTING, "TIMEOUT_MIN", "15000", "档位下界 15s"),
    (DANMAKU_SETTING, "TIMEOUT_MAX", "60000", "档位上界 60s"),
    (DANMAKU_SETTING, "TIMEOUTS", "{15000, 25000, 40000, 60000}", "可调档位"),
)

# ---------------------------------------------------------------- 工具

passed = 0
failures = []


def check(group, name, ok, detail=""):
    global passed
    if ok:
        passed += 1
        print(f"[PASS] {group}/{name}")
    else:
        failures.append(f"{group}/{name}: {detail}")
        print(f"[FAIL] {group}/{name}: {detail}")


def read(path):
    try:
        return path.read_text(encoding="utf-8")
    except Exception:
        return ""


def tags(text):
    """按标签粒度切分（禁止跨标签贪婪正则，否则会把父标签属性错配到子标签）。"""
    return re.findall(r"<[A-Za-z][\w.]*\b[^>]*>", text, re.S)


def attr(tag, name):
    m = re.search(r'android:' + re.escape(name) + r'="([^"]*)"', tag)
    return m.group(1) if m else None


def id_of(tag):
    m = re.search(r'android:id="@\+id/(\w+)"', tag)
    return m.group(1) if m else None


def focus_of(tag, direction):
    m = re.search(r'android:nextFocus' + direction + r'="(?:@\+?id/)?(\w*)"', tag)
    if not m:
        return None
    return m.group(1) or None


def squash(text):
    """去掉空白，便于比较 30 * 60 * 1000L 与 30*60*1000L 这类书写差异。"""
    return re.sub(r"\s+", "", text)


# ---------------------------------------------------------------- 组 A：TV 设置页焦点矩阵

def group_tv():
    text = read(TV_LAYOUT)
    check("TV焦点", "activity_setting.xml 存在", bool(text), str(TV_LAYOUT))
    if not text:
        return
    tag_list = tags(text)
    ids = [id_of(t) for t in tag_list if id_of(t)]
    counts = {}
    for i in ids:
        counts[i] = counts.get(i, 0) + 1
    dup = sorted(k for k, v in counts.items() if v > 1)
    check("TV焦点", "控件 ID 无重复", not dup, f"重复: {dup}")
    missing = [k for k in TV_FOCUS if k not in counts]
    check("TV焦点", "23 个焦点 ID 齐全", not missing, f"缺: {missing}")
    multi = sorted(k for k in TV_FOCUS if counts.get(k, 0) > 1)
    check("TV焦点", "23 个焦点 ID 各只出现一次", not multi, f"多次出现: {multi}")

    by_id = {}
    for t in tag_list:
        i = id_of(t)
        if i and i not in by_id:
            by_id[i] = t

    # 可聚焦 / 可点击属性
    not_focusable = [k for k in TV_FOCUS if k in by_id and attr(by_id[k], "focusable") != "true"]
    check("TV焦点", "23 项 focusable=true", not not_focusable, f"未设: {not_focusable}")
    not_touch = [k for k in TV_FOCUS if k in by_id and attr(by_id[k], "focusableInTouchMode") != "true"]
    check("TV焦点", "23 项 focusableInTouchMode=true", not not_touch, f"未设: {not_touch}")
    card_click = [k for k in TV_CARDS if k in by_id and attr(by_id[k], "clickable") != "false"]
    check("TV焦点", "大卡 clickable=false", not card_click, f"不是 false: {card_click}")
    bad_src = [k for k in TV_SOURCE_BUTTONS if k in by_id and (attr(by_id[k], "clickable") != "true" or attr(by_id[k], "background") != "@drawable/selector_tv_setting_source")]
    check("TV焦点", "填源按钮 clickable=true + selector_tv_setting_source", not bad_src, f"异常: {bad_src}")
    bad_op = [k for k in TV_ROUND_BUTTONS if k in by_id and (attr(by_id[k], "clickable") != "true" or attr(by_id[k], "background") != "@drawable/selector_tv_setting_op")]
    check("TV焦点", "6 个圆形按钮 clickable=true + selector_tv_setting_op", not bad_op, f"异常: {bad_op}")

    # 23 项 nextFocus* 矩阵（逐项逐方向）
    for item, (left, right, up, down) in TV_FOCUS.items():
        tag = by_id.get(item)
        if tag is None:
            continue
        want = {"Left": left, "Right": right, "Up": up, "Down": down}
        bad = []
        for direction, expected in want.items():
            got = focus_of(tag, direction)
            if got != expected:
                bad.append(f"nextFocus{direction}: 期望 {expected or '-'}, 实际 {got or '-'}")
        check("TV焦点", f"{item} 焦点矩阵", not bad, "; ".join(bad))

    # 目标存在性
    stray = []
    for item, tag in by_id.items():
        if item not in TV_FOCUS:
            continue
        for direction in ("Left", "Right", "Up", "Down"):
            got = focus_of(tag, direction)
            if got and got not in TV_FOCUS:
                stray.append(f"{item}.nextFocus{direction}={got}")
    check("TV焦点", "nextFocus 目标都在 23 项内", not stray, "; ".join(stray))

    # 横向出框总则
    bad_h = []
    for item in TV_HORIZONTAL_IDS:
        tag = by_id.get(item)
        if tag is None:
            continue
        card = item if item in ("vod", "live", "wall") else None
        for direction in ("Left", "Right"):
            got = focus_of(tag, direction)
            if not got:
                continue
            if card is not None:
                ok = got in TV_CARD_SET
            else:
                # 圆形按钮：可指向大卡，或本卡另一个圆形按钮（同一对里），否则就是跨卡串联
                pair = next((p for p in TV_IN_CARD_PAIRS.values() if item in p), set())
                ok = got in TV_CARD_SET or got in pair
            if not ok:
                bad_h.append(f"{item}.nextFocus{direction}={got}")
    check("TV焦点", "横向出框只落大卡/本卡圆钮（不跨卡串填源框）", not bad_h, "; ".join(bad_h))

    # TV 新增 drawable 存在性
    absent = [n for n in TV_DRAWABLES if not (TV_DRAWABLE / n).is_file()]
    check("TV焦点", "TV 设置页专用 drawable 齐全", not absent, f"缺: {absent}")


# ---------------------------------------------------------------- 组 B：手机版设置页

def group_mobile():
    text = read(MOBILE_LAYOUT)
    check("手机设置页", "fragment_setting.xml 存在", bool(text), str(MOBILE_LAYOUT))
    tag_list = tags(text)
    ids = [id_of(t) for t in tag_list if id_of(t)]
    counts = {}
    for i in ids:
        counts[i] = counts.get(i, 0) + 1
    dup = sorted(k for k, v in counts.items() if v > 1)
    check("手机设置页", "控件 ID 无重复", not dup, f"重复: {dup}")
    missing = [k for k in MOBILE_IDS if k not in counts]
    check("手机设置页", "37 个 ID 齐全", not missing, f"缺: {missing}")
    multi = sorted(k for k in MOBILE_IDS if counts.get(k, 0) > 1)
    check("手机设置页", "37 个 ID 各只出现一次", not multi, f"多次出现: {multi}")

    by_id = {}
    for t in tag_list:
        i = id_of(t)
        if i and i not in by_id:
            by_id[i] = t
    for key in ("groupTitlePlayer", "groupTitleNetwork"):
        tag = by_id.get(key)
        ok = tag is not None and attr(tag, "clickable") == "false" and attr(tag, "focusable") == "false"
        check("手机设置页", f"{key} 纯装饰", ok, f"clickable/focusable 不是 false: {tag}")

    bad_hot = [k for k in TV_ROUND_BUTTONS if k in by_id and attr(by_id[k], "background") != "@drawable/shape_setting_op_touch"]
    check("手机设置页", "6 个操作按钮热区 shape_setting_op_touch", not bad_hot, f"异常: {bad_hot}")

    absent = [n for n in MOBILE_DRAWABLES if not (MOBILE_DRAWABLE / n).is_file()]
    check("手机设置页", "手机设置页 drawable 齐全", not absent, f"缺: {absent}")

    # 底栏资源未被污染
    home = read(MOBILE_HOME)
    check("手机设置页", "activity_home.xml 有 @+id/navigation", "@+id/navigation" in home, str(MOBILE_HOME))
    nav = read(MOBILE_NAV_MENU)
    bad_nav = []
    for item, icon in (("vod", "ic_nav_vod"), ("live", "ic_nav_live"), ("setting", "ic_nav_setting")):
        block = re.search(r'<item[^>]*android:id="@\+id/' + item + r'"[^>]*>', nav, re.S)
        if not block or ("@drawable/" + icon) not in block.group(0):
            bad_nav.append(f"{item}->{icon}")
    check("手机设置页", "menu_nav.xml 三项与图标未被改", not bad_nav, f"异常: {bad_nav}")

    # Java 监听绑定（子串断言，不解析语法）
    frag = read(MOBILE_SETTING_FRAGMENT)
    miss = [b for b in MOBILE_SETTING_BINDINGS if b not in frag]
    check("手机设置页", "SettingFragment.initEvent 绑定未改", not miss, f"缺: {miss}")
    check("手机设置页", "SettingFragment 不含 cardVod 引用", "mBinding.cardVod" not in frag, str(MOBILE_SETTING_FRAGMENT))

    act = read(TV_SETTING_ACTIVITY)
    miss2 = [b for b in TV_SETTING_BINDINGS if b not in act]
    check("手机设置页", "SettingActivity 绑定/首焦点未改", not miss2, f"缺: {miss2}")
    check("手机设置页", "SettingActivity 不含 cardVod.requestFocus", "mBinding.cardVod.requestFocus" not in act, str(TV_SETTING_ACTIVITY))


# ---------------------------------------------------------------- 组 C：弹幕红线参数

def group_danmaku():
    cache = {}
    for path, name, expect, desc in DANMAKU_CONSTANTS:
        if path not in cache:
            cache[path] = read(path)
        src = cache[path]
        pattern = re.compile(r'\b' + re.escape(name) + r'\s*=\s*([^;]+);')
        m = pattern.search(src)
        got = m.group(1).strip() if m else None
        ok = got is not None and squash(got) == squash(expect)
        check("弹幕参数", f"{name} = {expect}（{desc}）", ok, f"实际: {got if got is not None else '未找到'}")

    api = cache.get(DANMAKU_API) or read(DANMAKU_API)
    m = re.search(r'\bSEARCH_CACHE\s*=\s*new\s+LruCache<>\(\s*(\d+)\s*\)', api)
    check("弹幕参数", "SEARCH_CACHE = new LruCache<>(128)", bool(m) and m.group(1) == "128", f"实际: {m.group(0) if m else '未找到'}")
    m = re.search(r'\bLOAD_CACHE\s*=\s*new\s+LruCache<>\(\s*(\d+)\s*\)', api)
    check("弹幕参数", "LOAD_CACHE = new LruCache<>(64)", bool(m) and m.group(1) == "64", f"实际: {m.group(0) if m else '未找到'}")


def group_python_node():
    """2.4.9：Python / Node 插件兼容层的结构红线（只断言关键字符串/签名在位，不跑运行时）。"""
    spider = read(ROOT / "source/chaquo/src/main/python/base/spider.py")
    app = read(ROOT / "source/chaquo/src/main/python/app.py")
    bundle = read(ROOT / "source/nodejs/src/main/java/com/fongmi/nodejs/NodeBundle.java")
    loader = read(ROOT / "source/app/src/main/java/com/fongmi/android/tv/api/loader/BaseLoader.java")
    check("插件运行时", "base/spider.py 提供 localProxy 桥接", "def localProxy(self, param)" in spider)
    check("插件运行时", "base/spider.py getProxyUrl 兼容 dict 参数", "def getProxyUrl(self, params=None, local=True)" in spider)
    check("插件运行时", "base/spider.py 提供 postJson 辅助方法", "def postJson(self," in spider)
    check("插件运行时", "base/spider.py fetch 默认 timeout=15", "def fetch(self, url, params=None, cookies=None, headers=None, timeout=15" in spider)
    check("插件运行时", "app.py 提供 call_compat 入口兼容", "def call_compat(" in app)
    check("插件运行时", "NodeBundle.isConfig 仍要求 index.js.md5", "index.js.md5" in bundle)
    check("插件运行时", "BaseLoader.proxy 保留 siteKey 路由", 'params.containsKey("siteKey")' in loader)
    bootstrap = read(ROOT / "source/nodejs/src/main/assets/nodejs/bootstrap.js")
    node_client = read(ROOT / "source/nodejs/src/main/java/com/fongmi/nodejs/NodeClient.java")
    node_runtime = read(ROOT / "source/app/src/main/java/com/fongmi/android/tv/api/node/NodeRuntime.java")
    check("插件运行时", "bootstrap.js 提供 catVodRegisterSpider 路由适配", "globalThis.catVodRegisterSpider = " in bootstrap)
    check("插件运行时", "bootstrap.js 提供 /__catvod_load_plugin 管理路由（带 token 校验）", "'/__catvod_load_plugin'" in bootstrap and "authorized(req)" in bootstrap)
    check("插件运行时", "NodeClient 提供 loadLocalSpider / ensureLocalSpider", "loadLocalSpider(" in node_client and "ensureLocalSpider(" in node_client)
    check("插件运行时", "NodeRuntime 桥补齐 getCache/setCache/delCache", 'case "getCache"' in node_runtime and 'case "setCache"' in node_runtime and 'case "delCache"' in node_runtime)


def group_tv_search():
    """2.5.1：TV 搜索「先到先出」+ 空站点页签隐藏（只做静态文本红线检查）。"""
    search = read(ROOT / "source/app/src/main/java/com/fongmi/android/tv/browse/BrowseSearch.java")
    library = read(ROOT / "source/app/src/main/java/com/fongmi/android/tv/service/BrowseLibrary.java")
    runner = read(ROOT / "source/app/src/main/java/com/fongmi/android/tv/model/ViewModelSearchRunner.java")
    view_model = read(ROOT / "source/app/src/main/java/com/fongmi/android/tv/model/SiteViewModel.java")
    adapter = read(ROOT / "source/app/src/leanback/java/com/fongmi/android/tv/ui/adapter/CollectSiteAdapter.java")
    activity = read(ROOT / "source/app/src/leanback/java/com/fongmi/android/tv/ui/activity/CollectActivity.java")
    mobile = read(ROOT / "source/app/src/mobile/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java")
    check("TV搜索", "BrowseSearch 用 SearchSites.searchable()（PY 站优先）", "SearchSites.searchable()" in search)
    check("TV搜索", "BrowseSearch 不再按配置原序遍历站点", "VodConfig.get().getSites().stream()" not in search)
    check("TV搜索", "BrowseSearch 有首批/总预算/缓存常量", "FIRST_BATCH_SECONDS" in search and "TOTAL_SECONDS" in search and "CACHE_TTL_MS" in search)
    check("TV搜索", "BrowseSearch 用 Futures.addCallback（完成顺序回调）", "Futures.addCallback" in search)
    check("TV搜索", "BrowseSearch 已去掉串行 collect(found, future, deadline)", "collect(found, future, deadline)" not in search)
    check("TV搜索", "BrowseLibrary 增量通知 notifySearchResultChanged(browser, query, count, params)", "notifySearchResultChanged(browser, query, count, params)" in library)
    check("TV搜索", "score() 三档打分未被改", "name.equals(keyword) ? 2 : name.contains(keyword) ? 1 : 0" in search)
    check("TV搜索", "ViewModelSearchRunner 有 Consumer<Site> onFinish 与 future.addListener", "Consumer<Site> onFinish" in runner and "future.addListener" in runner)
    check("TV搜索", "SiteViewModel 提供 getFinishedSites()", "getFinishedSites()" in view_model)
    check("TV搜索", "TV CollectSiteAdapter 有 setHidden / toReal", "setHidden(Set<String> keys)" in adapter and "toReal(int visible)" in adapter)
    check("TV搜索", "TV CollectActivity 用 setHidden(hidden) 与 toReal(position)", "setHidden(hidden)" in activity and "toReal(position)" in activity)
    check("TV搜索", "手机 CollectFragment 有 refreshSiteBar", "refreshSiteBar" in mobile)
    check("TV搜索", "TV/手机 search() 仍按 SearchSites 顺序建站点（未被到达顺序打乱）", "SearchSites.searchable()" in activity and "SearchSites.searchable()" in mobile)


def main():
    group_tv()
    group_mobile()
    group_danmaku()
    group_python_node()
    group_tv_search()
    print(f"汇总: {passed} 项通过, {len(failures)} 项失败")
    if failures:
        print("失败项:")
        for f in failures:
            print("  - " + f)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
