# 更新日志

## 2.5.2（2026-01-02）

**设置页图标统一换新（《千映设置页按钮图标包》）：设置行左侧加 22dp 线性图标、三列源卡/圆钮换新、填源框加链环图标、壁纸「默认」圆钮换专用勾选图标**

- 按图标包内 `apply_setting_icons.py` 落地（Java 零改动、所有 ID / nextFocus 矩阵未动），并补两处脚本没覆盖的细节：
  - 新增 14 个 `main/res/drawable/ic_setting_*.xml`（player / py_source / app_icon / size / incognito / doh / cache / version / about / backup / restore / theme_color / source / wall_default），统一 24 网格、描边 1.8、tint `#B9F2DC` 的线性风格；
  - 覆盖 `ic_setting_home / ic_setting_history / ic_setting_refresh` 与两端 `ic_setting_card_{vod,live,wall}` 为新风格（三个卡标题图标 + 6 个圆钮）；
  - 手机 / TV 设置行（player、pySource、appIcon、size、themeColor、incognito、doh、cache、version、about，以及 TV 的 backup/restore 行）在行首插入 22dp `AppCompatImageView`（`marginEnd=14dp`、`clickable/focusable=false`、`importantForAccessibility=no`）；
  - 手机 backup/restore（id 在 TextView 上，保持 ViewBinding 类型不变）：`app:drawableStartCompat` + `drawablePadding=8dp` + `gravity=center`；TV backup/restore 行 `gravity=center` 让文字居中；
  - `wallDefault` 圆钮 `src` 由 `ic_setting_home` 改为 `ic_setting_wall_default`（勾选图标）；
  - 填源按钮的源地址文字（两端 `vodUrl/liveUrl/wallUrl`）加 `app:drawableStartCompat="@drawable/ic_setting_source"`（TV 布局补 `xmlns:app`）+ `drawablePadding=4dp`，让新增的 `ic_setting_source.xml` 真正用上、不留死资源。
- 修脚本在 Windows 上把两份布局写成 CRLF 的问题（还原为 LF，避免整文件 diff）。
- 实测（AVD API 30，leanback/mobile debug 截图）：TV 设置页三卡标题/圆钮、播放与界面/网络与数据各行的 22dp 图标显示正常；手机版各行图标、backup/restore 前置图标与文字居中正常；`check_regression.py` 88 项 PASS，两端编译通过。

## 2.5.1（2026-01-02）

**TV 搜索「先到先出」+ 空站点页签隐藏（执行书 TASK-01~09）：BrowseSearch 改完成顺序收集、首批 2s/总 8s 预算、单站 8s、SearchSites 顺序前 15 站、同词 60s 缓存；BrowseLibrary 用增量 notifySearchResultChanged 分批刷新；搜索完没结果/失败/超时的站点从站点栏消失（TV 站点列按隐藏集合过滤显示、手机站点条按完成信号重建），站点顺序与 PY 优先不变**

- **TASK-01 `BrowseSearch.java` 重写**（保留 `score()` 三档 / `selectResults()` 50 条上限 / `key()` 不变）：
  - `Futures.addCallback(..., MoreExecutors.directExecutor())` 按**完成顺序**收结果，每站完成即 `publish()` 一次并回调 `onUpdate(size)`；首批等「2 个站返回或 2s 到点」放行，之后后台继续收到 TOTAL_SECONDS=8s 再取消未完成并兜底发布；`FIRST_BATCH_SECONDS=2`、`TOTAL_SECONDS=8`、`SITE_TIMEOUT_SECONDS=8`、`MAX_SEARCH_SITES=15`、`CACHE_TTL_MS=60s`；
  - `submitSearches` 改用 `SearchSites.searchable().limit(15)`（PY 站优先），`Task.submitLarge(callable, 8000)` 单站限时；`publish` 前校验 `current == generation` 防 `clear()` 后旧搜索污染；`getResults` 从 `CacheEntry.items` 取快照；同关键词 60s 内命中缓存直接返回（`resolveForPlayback` 二次触发不再全站重扫）。
- **TASK-02 `BrowseTree.java` / `BrowseLibrary.java`**：`BrowseTree.search(query, Consumer<Integer> onUpdate)` 新重载；`BrowseLibrary.search()` 用 `onUpdate`（`App.post` 回主线程）调 `session.notifySearchResultChanged(browser, query, count, params)` 做首批+每批增量刷新，`Futures.addCallback` 里不再重复通知；`computeIfAbsent` 同 query 复用任务。
- **TASK-07 `ViewModelSearchRunner` / `SiteViewModel`**：新增 4 参 `start(sites, factory, onResult, onFinish)`（`future.addListener` 在该站成功/失败/超时/取消后回调 `onFinish(site)`；失败不补发空 Result，避免影响 `VodFallbackPolicy` 的换源列表）；`SiteViewModel` 新增 `finishedSites` LiveData（`searchContent(List, …)` 开头清空、每站完成 `App.post` 合并进集合并 `setValue`，`onCleared` 清空）。
- **TASK-08 TV 空站点隐藏**：`CollectSiteAdapter` 加 `hiddenKeys`、`setHidden()`（集合无变化直接 return）、`isHidden`（`all` 永不隐藏）、`toVisible/toReal`、`getRealCount/getVisibleCount/getSelectedIndex`；`getItemCount()` 返回可见数、`onBind` 用 `toReal`、`setSelected` 按可见位置 notify、`add()` 按可见位置插入；`CollectActivity` 加 `mHasResultKeys`（`fillPage(index>0)` 记有结果的站）、`applyHidden()`（150ms 合并，`App.post(mHiddenRefresh, 150)`）、`onDestroy` 清回调；页面/站点映射改 `toReal/toVisible`，`PageAdapter.getCount()` 用 `getRealCount()`（真实页数不变，ViewPager 位置/焦点映射同步）；选中页被隐藏时回落「全部」。
- **TASK-09 手机站点条**：`CollectFragment` 加 `mHasResultKeys`、`mSiteBarRefresh`（150ms 合并，`onDestroyView` 清回调）、`refreshSiteBar()`（按「已结束 - 有结果」重建站点条，复用旧 `Collect` 对象，按 `mSites` 原序，传空 Runnable 不触发搜索）；顺手补了「结果同时累计进『全部』页 Collect 列表」（否则站点条重建后 `mSearchAdapter` 回填会空白）。
- **TASK-05 回归**：`scripts/check_regression.py` 新增 `group_tv_search()` 13 项（SearchSites 顺序、去掉串行 collect、常量、addCallback、notifySearchResultChanged、score 未改、onFinish、getFinishedSites、setHidden/toReal、refreshSiteBar 等）→ **88 项 PASS**。
- **实测（AVD API 30，假 TVBox 源：有果站 24 条 + 空果站 0 条 + 4 个本地 PY 站）**：TV 搜索 2s 内已有「有果片 01…」结果、6s 后站点列只剩「All + 有果站」（空果站 / PY 站被隐藏），下/右/左/上焦点切换正常无崩溃；手机端站点条同样只剩「All + 有果站」，点「有果站」/「全部」均能看到结果，logcat 无 FATAL。
- 红线：未改 `score()`/召回范围、未动手机 `SiteViewModel` 召回逻辑（只加完成信号）、未改 `app.imy`/Node 运行时/UI 布局。

## 2.5.0（2026-01-02）

**Node.js 插件兼容补齐（执行书 TASK-05 + TASK-06）：支持标准 CommonJS 单源（`node:/spider/custom/1?file=/sdcard/xxx.js`）；Node 宿主桥补 getCache/setCache/delCache；猫源 bundle 订阅/验签/`/msg` 鉴权一律未动**

- **TASK-05 `bootstrap.js`**：
  - 新增 `globalThis.catVodRegisterSpider(route, spider)`（导出对象或 class 均可，自动 new/解 `default`）；`customSpiders` 路由表 + 最长前缀匹配；
  - `catServerFactory` 的 http server 先拦截 `/__catvod_load_plugin`（仅 POST 且 `X-CatVod-Token` 与进程 token 相等，否则 403）与已注册自定义路由，其余原样交回猫源 bundle handler；`/__catvod_health` 行为不变；
  - 路由动作：`init/home/homeVod/category/detail/search/play/live/action/support/proxy`（字段与 `NodeSpider` 调用一一对应：`extend|ext`、`filter`、`id/page/filter/filters`、`id` → `detailContent([id])`、`wd/quick/page`、`flag/id/flags`、`url`、`action`；`support` 空 clip 走 `manualVideoCheck` 其它走 `isVideoFormat`；方法缺失回 404；异常回 500 + 错误首行；`proxy` 走 GET query，返回 `[status, mime, content, headers?, base64?]`，第 5 项 1 时 base64 解码成 Buffer、按 buffer.length 写 Content-Length）；
  - 加载插件：`vm.compileFunction` + `module` 包壳（`Module.createRequire` 提供 require），源码写入 `<dataRoot>/plugins/<filename>` 作 `__filename`；重复注册同 route 覆盖旧 handler（Map.set，不新建 server）。
- **TASK-05 `NodeClient.java`**：
  - 新增 `ensureLocalSpider(String api)`：解析 `node:/route?file=/abs/x.js` 或 `node:file:///abs/x.js`（后者 route 自动取 `/spider/local/<sha前12>`）；校验：禁止 `..`、必须 `.js`、文件存在、1B–2MB；读源码调 `loadLocalSpider`；
  - 新增 `loadLocalSpider(route, source, filename)`：按 `route|sha256(source)` 去重，POST `/__catvod_load_plugin`（带 `X-CatVod-Token`）到当前 Node 服务（走 `request()` 的自动恢复/熔断逻辑）；`clearRuntime()`/`invalidateRuntime()` 时清空已加载表（Node 重启后会自动重装）；
  - `NodeLoader.newSpider()`：建 spider 前先 `ensureLocalSpider(api)`（失败给「Node local plugin load failed: …」）。
- **TASK-06 `NodeRuntime.onMessage`**：新增 `getCache`（返回 `{"success":true,"code":0,"value":"…"}`）/ `setCache`（key 空回失败）/ `delCache`，复用 `Prefers` 的 `cache_<rule>_<key>` 键（与 `server/process/Cache.java`、Python `base/spider.py` 同一套）；`getProxyUrl`、`danmuPush/clearDanmu` 仍按执行书保持未做/原失败返回不变；`toast` 过滤、`getCookie/setCookie/getUserAgent/openWeb` 未动。
- 回归：`scripts/check_regression.py` 再加 4 条（bootstrap `catVodRegisterSpider` / `/__catvod_load_plugin` 带 token 校验 / NodeClient `loadLocalSpider`+`ensureLocalSpider` / NodeRuntime `getCache|setCache|delCache`）→ **75 项 PASS**。
- 自测（本机 Node v26 跑真 bootstrap.js + 假 bridge + 假猫源 bundle）：**26 条 ALL PASS** —— serverStarted 上报、无 token 403、加载插件、init/home/homeVod/category/detail/search/play/live/action/support(空/非空 clip)/proxy(status+mime+正文+header)、health 可用、未知路由回 bundle、base64 第 5 项解码、缺方法 404、异常 500+首行且插件仍可用、同 route 覆盖注册。`node --check bootstrap.js` 语法通过；两端 `assembleDebug` 成功，确认 APK 内 `assets/nodejs/bootstrap.js` 为新版（含 `catVodRegisterSpider`）。
- 未做：TASK-04（本轮仍无 Chaquopy wheel）；TASK-06 的 `getProxyUrl`/`danmuPush` 按执行书条件跳过。

## 2.4.9（2026-01-02）

**Python / Node 插件兼容增强（执行书 TASK-01/02/03/07 已落地；TASK-04 无 wheel 跳过、TASK-05/06 留待后续）：`base.spider` 对齐 TVBox/Fantaplayer 生态（localProxy 桥接 / getProxyUrl(dict) / postJson / fetch·post 默认超时 15s + 位置参数保守交换）；`app.py` 入口按方法签名裁剪（`def init(self):` 等老写法不再 TypeError）；补 `base/htmlParser` / `base/localProxy` / `base/common`；重打两 ABI 的 app.imy；回归脚本加第 5 组 `group_python_node`（71 项全 PASS）**

- **TASK-01 `base/spider.py`**（改完已重打 app.imy）：
  - `proxy(params)` 默认转发 `localProxy(params)`，并补默认 `localProxy(self, param)` → 只实现 `localProxy` 的 TVBox 老插件能走通 `/proxy?do=py&siteKey=…`；新插件覆盖 `proxy` 仍优先；
  - `getProxyUrl(params=None, local=True)` 兼容 4 种调用：`()` / `(False)` / `(dict)` / `(dict, False)`（dict 走 `proxyUrl(params, local)`，保留 do/siteKey 参数校验）；
  - 新增 `postJson(url, data=None, headers=None, cookies=None, timeout=15, …)`（`Content-Type: application/json`，返回 requests.Response、encoding utf-8）；
  - `fetch` / `post` 默认 `timeout` 5 → **15**；`fetch` 加 `_fix_positional_args`：`headers is None` 且第 3 个位置参数是含 User-Agent/Referer/Authorization/Content-Type… 的 dict 时当 headers 用（Fantaplayer/TVBox 的 `self.fetch(url, None, headers)` 写法），按旧签名 `(url, params, cookies, headers)` 的调用不受影响。
- **TASK-02 `app.py`**：
  - 新增 `call_compat(fn, *args)`（`inspect.signature` 按位置参数个数裁剪实参；有 `*args` 原样调用）——`init/homeContent/categoryContent/detailContent/searchContent/playerContent/liveContent/action` 全部改为 `call_compat(...)`，`def init(self):`、`def searchContent(self, key, quick):` 等老写法不再 `TypeError`；
  - `encode_json` 接受 JSON 字符串（先 `json.loads` 再按 dict/list 校验）；`boolean_result` 接受 `None` / `bool` / `int` / `str`（`{"a":1}` 等仍报 TypeError）；`categoryContent` 的 `extend` / `playerContent` 的 `vipFlags` 支持 `None/"" → {} / []`；
  - `proxy()` 兼容老插件 `[status, mime, body, headers, 1]`：第 5 项为 1/`"1"` 且 body 是 str 时先 base64 解码（去掉可选 `base64,` 前缀）再转 jbyte 数组。
- **TASK-03 新增 `base/htmlParser.py`（`HtmlParser` + `html()/xpText()/text()`，lxml 延迟导入保证 import 不报错）、`base/localProxy.py`（`Proxy` 类 + `localProxy()` 转发到 Spider）、`base/common.py`（`fetch/post/postJson/html/regStr/removeHtmlTags/cleanText/str2json/json2str` 模块级函数）** —— 老插件 `from base.htmlParser import …` 等不再 `ModuleNotFoundError`。
- **TASK-07**：`python scripts/pack_python_app.py` 重打两 ABI `app.imy`（16264 字节，sha1 `9156a5bec2c1db05121ba54b43e95951a7032926`，`build.json` 同步）；`scripts/check_regression.py` 新增 `group_python_node()` 7 项（localProxy 桥接、getProxyUrl(dict)、postJson、fetch timeout=15、call_compat、NodeBundle 仍要 index.js.md5、BaseLoader.proxy 保留 siteKey 路由）→ **71 项 PASS**；`py_compile` 全部通过；`assembleMobileDebug assembleLeanbackDebug` BUILD SUCCESSFUL。
- **TASK-04（第三方包 jsonpath/rsa/six/brotli）**：**跳过** —— 离线环境无法取 Chaquopy 17.2.0 对应 ABI wheel，且需同步改 `native.lock.json`/`VerifyPythonWheelsTask` 校验，按执行书「无可用 wheel 时整项跳过并如实写明」处理，未改 requirements。
- **TASK-05（Node 单源 CommonJS）/ TASK-06（Node 桥 getCache 等）**：**本版未执行**（P2，改动大、涉及 Node core 与 `/msg` 鉴权边界，留待下一版单独做）。
- 桩类自测（纯 Python，stub `com.github.catvod` 与 lxml）：`base` 三模块 import、xpText、localProxy 404 转发、getProxyUrl 4 种形态、fetch/post timeout=15、`_fix_positional_args` 三情形、call_compat 8 个入口、encode_json 字符串、boolean_result 放宽、categoryContent/playerContent 空参、action(None)→"{}" 共 **41 条 ALL PASS**（临时测试目录已删）。

## 2.4.8（2026-01-02）

**搜索结果页崩溃一次性加固（TV + 手机）：所有结果/站点/适配器入口判空 + 单站点结果异常 try/catch 隔离；2.4.7 的 TV 首页站名去左右键切换、搜索 NPE 修复一并随本版首发**

- 背景：搜索结果页先后出过 ViewPager 条目计数 IllegalStateException（2.3.2/2.4.0）、`ArrayObjectAdapter.size()` NPE（2.4.6/2.4.7）——本质都是「结果回调时机早于/晚于页面视图」的时序问题。这次把所有入口统一做成 null-safe：
- **TV `CollectActivity`**：
  - `mPagerNotify`：`mAdapter == null` 直接返回；每条结果 `try/catch`（单个站点结果有问题不再带崩整个搜索页）；`result == null` / `getList()` 空跳过；
  - 新增 `keyOf(List<Vod>)`：`Vod.getSite()` 可空，从结果第 1 条取站点 key 全程判空（原来 `items.get(0).getSite().getKey()` 直连会 NPE）；
  - `fillPage()`：`mAdapter`/`index`/`collect` 判空；`indexOfSite()`：`key == null` 返回 -1，用 `TextUtils.equals` 比较站点 key（原 `getKey().equals(key)` 在 key 为 null 时会 NPE）；
  - `fragmentAt()`：`mBinding`/`mBinding.pager` 判空；`search()` / `onChildSelected` 回调 / `mRunnable`（100ms 后切页）全部加 `mBinding == null || mAdapter == null` 守卫与 try/catch。
- **TV `CollectFragment`**：`addVideo(items)` 开头 `mAdapter == null || items == null || items.isEmpty()` 返回（2.4.7 已加 mAdapter 判空，这次补 items 判空 —— `checkLastSize(null)` 之前会 NPE）；`getResult()` 观察者 `result == null` 直接返回。
- **手机 `CollectFragment`**：`setCollect()` 整段 `try/catch` 包住 + `mCollectAdapter/mSearchAdapter` 判空；`keyOf()` 判空替代 `getList().get(0).getSite().getKey()`；`indexOfSite` 用 `TextUtils.equals`；`setSearch()` 判 `activated == null`；`onLoadMore()` 判 `mCollectAdapter/mViewModel/activated`；`search()` 判 `mCollectAdapter/mViewModel`。
- 2.4.7 本版一并首发（之前只推了 main 没打 tag）：TV 首页站名（CustomTitleView）去掉左右键切站点，标题上按 OK/点击弹站点列表选、上键刷新保留；`CollectFragment.isReady()` 改判 `mAdapter != null && getView() != null && getActivity() != null`。
- **压测（AVD API 30 leanback debug + mobile debug，假 TVBox 源）**：TV 连续 3 轮「搜索 → 站点列上下切 3 次 → 右进结果 → 左回站点列 → 返回」；再 1 轮站点列上下扫 8 格来回 + OK/右进结果；手机进搜索页看结果 —— 全程无 FATAL / 无 NPE / 无 IllegalStateException，结果页正常（站点条 All → 本地 PY → 点播站，结果显示）。

## 2.4.7（2026-01-02）

**TV 首页站名（CustomTitleView）不再用左右键切站点（太容易误触），改为按 OK 弹站点列表选；修 2.4.6 引入的 TV 搜索空指针（`ArrayObjectAdapter.size()` on null）**

- **TV 首页站点切换**（`leanback/.../ui/custom/CustomTitleView.java`）：去掉 `KEYCODE_DPAD_LEFT / RIGHT` 切上一/下一站点的逻辑（原来在 title 上焦点时左右键每按一次就 `listener.setSite(next/prev)`，很容易误触换了首页源）。现在 title 上：左右键还给系统正常移焦点、**按 OK/点击标题弹出站点选择列表（SiteDialog）挑站点**；上键刷新首页（3 秒冷却）保留；删掉不再用的 `getSite()`/`getSites()`。
- **TV 搜索 NPE**（`ArrayObjectAdapter.size()` on null）：2.4.6 的 `fillPage()` 在 `CollectFragment.isReady()` 为真时调 `addVideo()`，但 `isReady()` 只判了 `mBinding != null && getActivity() != null` —— BaseFragment 的 `initView()`（`setRecyclerView()` 里才 `new ArrayObjectAdapter`）是 lazyLoad 之后才跑的，`onCreateView` 之后 `mBinding` 已非空但 `mAdapter` 还是 null → `addVideo()` 里 `mAdapter.size()` NPE。修法：`isReady()` 改成 `mAdapter != null && getView() != null && getActivity() != null`，`addVideo()` 开头再 `if (mAdapter == null) return;` 兜底（结果已在 Collect 列表里，initView 时 `addVideo(mCollect)` 会自动带出来）。
- 实测（AVD API 30 leanback debug + 假源）：TV 搜索「测试」正常出结果、无 FATAL；首页 title 聚焦后按 右右左 站点仍是 aaa_new（不再切换）；title 上按 OK 弹出站点选择弹窗（aaa_new / bbb / ccc / my_spider / 测试站一）。

## 2.4.6（2026-01-02）

**搜索结果页排序固定：站点列/站点条一开始就按「PY 在前、点播源在后」全部建好，结果填进对应站点页（不再「结果到了才追加」= 到达顺序）；顺带修多站点搜索结果被 LiveData postValue 合并丢掉（几个站点同时返回只留最后一个）**

- 现象：2.4.5 只改了 `SearchSites.searchable()` 的站点顺序，但两端搜索结果页的站点列/站点条其实是「哪个站点的结果先回来就追加哪个」——**顺序 = 到达顺序**（并发搜索谁先回谁在前），所以 PY 源还是会混在点播源中间/后面。另外几个站点几乎同时返回时 `search.postValue()` 会把中间结果合并掉，部分站点结果整页空白。
- 修法：
  - **TV `CollectActivity`**：`search()` 里先 `mAdapter.add(Collect.all())` 再把 `mSites`（SearchSites 顺序：PY 前、点播源后）每个站点 `new Collect(site, new ArrayList<>())` 全部加进站点列 → 一次 `notifyDataSetChanged`；结果到达后 `fillPage(index, items)`：先把结果写进该页的 Collect 列表，页面 fragment 已就绪（`CollectFragment.isReady()`）才 `addVideo`（没建好就等 initView 按列表渲染，避免像刚才那样「fragment 还没 attach、addVideo 被 getActivity()==null 丢掉」）；`fragmentAt(index)` 用 FragmentPagerAdapter 的 `android:switcher:<pagerId>:<index>` tag 找；删掉 `getFragment()`/每批结果里的 `pager.notifyDataSetChanged()`（页数固定，不再需要）。
  - **手机 `CollectFragment`**：`search()` 一开始就 `mCollectAdapter.setItems([Collect.all(), 每个站点空 Collect…])`（SearchSites 顺序）；`setCollect()` 按站点 key 找到对应位置 `addTo(index, list)` 填结果（当前正停在该站点页时刷新列表）；新增 `CollectAdapter.addTo(position, items)` 与 `indexOfSite()`。
  - **`SiteViewModel.searchContent(List<Site>…)`**：结果回调从 `search::postValue` 改成 `App.post(() -> search.setValue(result))` —— 逐个发，多个站点并发回来的结果不再互相覆盖丢失。
- 实测（AVD API 30 leanback debug，假 TVBox 源 + 本机 py 源）：TV 搜索页站点列显示为 All → aaa_new/bbb/ccc/my_spider（本地 PY 源）→ 测试站一…四（点播源）；4 个点播站的结果全部到达（fillPage ×4 + 全部页），切到测试站页有结果、切到无结果的 PY 页为空不崩。

## 2.4.5（2026-01-01）

**修「从历史/最近观看继续播放后旧封面变没」（详情/换源带的 vod_pic 会把历史里已显示过的好封面盖掉）；搜索结果页站点顺序改成 PY 在前、点播源在后**

- 封面问题（用户反馈：旧的、原本有封面的记录，从历史/最近观看点继续播放后就没了封面；站点列表里仍有封面）：
  - 根因：`VodPlaybackController.applyDetail()` 的 `item.checkPic(host.getVodPic())` 只在详情没图时补，**详情带了 vod_pic（对部分 PY/猫源是坏地址/相对路径）就直接用详情那张**，随后 `VodHistoryPolicy.findOrCreate()` 用 `item.getPic()` 写回历史 → 把历史里原本正常的好封面盖成坏图（2.3.1 只挡了「详情给空串」的情况，挡不住「详情给了坏图」）；`putPic(Intent, pic)` 传空时还会 `removeExtra("pic")`，换线路/换源时线路条目没带图就把列表/历史带进来的封面直接清掉；`updateHistory()` 也会拿播放过程中 `vod` 的 pic 覆盖历史封面。
  - 修法：① `applyDetail()` 改成 **列表 / 历史带进来的封面（host.getVodPic()）优先**，非空时直接 `item.setPic(hostPic)`（详情图只在 host 为空时才用）→ 从列表重播一次即可把被盖坏的历史封面写回来；② `updateHistory()` 只补空（`hasPic && TextUtils.isEmpty(history.getVodPic())`）不再覆盖已有封面；③ 两端 `VideoActivity.putPic()` 传空时直接 return，不再清掉已存在的 `"pic"` extra。
- 搜索结果页站点顺序（用户补充）：`SearchSites.searchable()` 由「PY 站点排最后」改为 **PY 站点排最前，点播源等其余站点排后面**（各自保持配置原顺序）；手机 CollectFragment、TV CollectActivity 同用此方法，两端一致。TV 竖排搜索的左列站点顺序随之为 「All → PY 源… → 点播源…」。
- 编译：`compileMobileDebugJavaWithJavac / compileLeanbackDebugJavaWithJavac` 通过；`scripts/check_regression.py` 64 项 PASS。

## 2.4.4（2026-01-01）

**弹幕识别精准度（《弹幕识别精准度 AI 执行文书》TASK-01~03）：新增纯文本匹配器 DanmakuMatcher，候选搜索/下载按「标题匹配 + 季号/集号」打分重排，下载择优从「谁快用谁」改成「高分优先 + grace 3s 收尾」；纯 CPU，不增加网络请求与等待**

- **TASK-01 新增 `danmaku/DanmakuMatcher.java`**（纯静态、无 Android 依赖）：
  - `normalize()`：NULL→""；`Trans.t2s`（**调两参重载 `Trans.t2s(false, s)` 强制繁→简** —— 单参 `Trans.t2s(String)` 在非 TW 系统上按 `pass()` 直通，断言「漫長的季節 vs 漫长的季节」过不了；此处为落地取舍，已实测）；全角→半角；小写后只留中文/字母/数字；
  - `parseSeason()` 区分 `null`（未声明）与 `0`（S00）：先 `S\d{1,2}(E\d{1,3})?` 再 `第N季|期|部` + `cnToInt`（0–99 中文数字/大写）；`stripNoise()` 噪声词清洗（只用于打分，不删候选）；`parseQuery()` → `TitleQuery(rawNorm/baseNorm/yearQuery/hasYear/querySeason/qList)`；`match()` 按 严格 100 → 季度校验 -100 → 包含 80 → 有序子序列 50~80 → 去年份兜底 40 → 未命中 0 的短路顺序；`episodeScore()`（预告类 -50、季号不符 -100、集号命中 +60）+ `digitsOf()`；
  - 与执行书第 4 条的落地差异（为让验收断言全部成立）：① 集标题未写季号按第 1 季看待（`episodeScore("第5集","第5集",2) < 0`）；② 命中噪声词时不再给 +60（否则 `episodeScore("第5集 预告","第5集",1)` 是 +10，断言要求 <0）。
  - 临时 JVM 自测（`javac` 编 `Trans.java + DanmakuMatcher.java + 临时 self-test`）：6 条验收断言 + 12 条 sanity **21 条 ALL PASS**（临时测试文件已删除，不进仓库）。
- **TASK-02 候选打分重排**：`Danmaku` 加 `transient int matchScore` + getter/setter（不进 Gson / toString）；`DanmakuApi.rankCandidates(items, name, episode)` 计算 `clamp(match(标题) + episodeScore(集号), -100, 160)` 并 `List.sort(Comparator.comparingInt(Danmaku::getMatchScore).reversed())`（TimSort 稳定、只排序不删条目）；接入点：`search()` 在缓存写入前排序（缓存即已排序）；`searchDandan()` 与 `searchDanmuApiEpisodes()` 的季号取自 `animeTitle`（退回 `parseSeason(name)`）、用 `episodeScore(epTitle, episode, season)`、`score >= 60` 分 matched/others 后各自稳定降序、40 条上限不变；`episodeDigits()/episodeHit()` 方法体保留。
- **TASK-03 下载择优**：`pickAndLoadWithDetail()` 收到非空不再立刻 return，记入 `winners` 并设 `graceEnd = now + SEARCH_GRACE_MS(3000)`（不超过 deadline），后续 `remain` 用 `min(deadline, graceEnd)`；循环结束按 `matchScore` 取最高（同分取先到）；`winners` 空时仍走原 `failures` 汇总；`detect` 分支、`ACTIVE_CALLS/DETECT_CALLS`、`cancel(true)` 收尾原样。
- 红线：15 项超时/缓存参数逐字未动（`scripts/check_regression.py` 64 项全 PASS）；未加依赖；未改设置页/焦点矩阵/开屏/弹幕面板；`DanmakuSearchDialog` 仍展示全部候选（只重排不删条）。

## 2.4.3（2026-01-01）

**自动化回归检测（scripts/check_regression.py 64 条断言）+ CI 接入回归与 lintDebug；死代码清理（删 17 个 0 引用 drawable，`materialdesigncolors` 实测被引用故保留）；手机版弹幕搜索弹窗改回磨砂玻璃底 + 文字颜色跟随主题**

- **TASK-01 回归检测脚本 `scripts/check_regression.py`**（仅 Python 标准库，退出码 1 表示失败）：
  - 组 A：TV `activity_setting.xml` 23 个焦点 ID 唯一性 / focusable+focusableInTouchMode / `card*` clickable=false / `vod|live|wall` 填源按钮 + `selector_tv_setting_source` / 6 个圆钮 + `selector_tv_setting_op` / 23 项 `nextFocus*` 矩阵逐方向比对 / nextFocus 目标都在 23 项内 / 横向出框只落大卡或本卡圆钮 / 6 个 TV 专用 drawable 存在；
  - 组 B：手机 `fragment_setting.xml` 37 个 ID 唯一性 / `groupTitle*` 纯装饰 / 6 个按钮 `shape_setting_op_touch` / 8 个手机 drawable 存在 / `activity_home.xml` 有 `@+id/navigation`、`menu_nav.xml` 三项图标未改 / `SettingFragment`、`SettingActivity` 关键监听绑定子串未改、且不含 `cardVod` 引用；
  - 组 C：`DanmakuApi` 9 个常量（超时 15/60s、grace 3s、总预算 45s、检测 60s、三档缓存、8MB 上限）+ `SEARCH_CACHE(128)` / `LOAD_CACHE(64)`；`DanmakuSetting` 的 `TIMEOUT_DEFAULT(25000)` / `TIMEOUTS{15000,25000,40000,60000}` / 上下界。
  - 断言只绑结构关系与红线参数，不写像素尺寸；64 项全 PASS 退出 0；故意改错一处 `nextFocusRight` → 报 `[FAIL] cardVod 焦点矩阵` 退出 1（已还原）。
- **TASK-02/03 CI（`.github/workflows/build-check.yml`）**：`Check version sync` 之后加 `Check regression assertions`（`working-directory: .`，装 SDK 之前跑，几秒出结果）；`Assemble debug variants` 之后、上传产物之前加 `Android lint (debug)`（`./gradlew lintDebug`）。本地实跑 `./gradlew lintDebug` BUILD SUCCESSFUL（无 error 级告警），未生成 lint baseline。
- **TASK-04 死代码清理**：
  - 删除 17 个全仓 0 引用 drawable（`ic_module_*` 11 个、弹幕死资源 4 个含 mobile+leanback 两份 `ic_danmaku_setting.xml`、`shape_item_selected.xml`、`ripple_translation_service_tab.xml`）——逐名 grep 复核过引用数都是 0；
  - **`materialdesigncolors` 依赖未删**（与执行书清单不符，如实报告）：按清单删两行后 `assembleMobileDebug` 报 `resource color/grey_700 not found` —— `mobile/res/values/styles.xml:33` 的 `android:windowBackground` 用的是该库的 `@color/grey_700`（不是 `md_*` 命名，所以之前按 `md_*` 搜没搜到）。已把 `build.gradle` 与 `libs.versions.toml` 这两行还原。
  - 删除后 debug/release 双 flavor `assemble` 均 BUILD SUCCESSFUL、`lintDebug` 通过、`check_regression.py` 仍 64 项全 PASS。
- **手机版「搜索弹幕」弹窗**：2.4.2 换的 `shape_danmaku_frost`（#B3262632 70% 深色）太灰暗 → 撤回，改回 `GlassAlertBuilder` 的磨砂玻璃底（`GlassUi`：半透底 + 白 28% 描边 + 24dp 圆角 + Android 12+ 背景模糊；手机白天浅底 / 夜间深底）；文字颜色 `@color/white` → `?attr/colorOnSurface`（`dialog_danmaku_search.xml` 标题/搜索按钮/进度条、`adapter_danmaku_item.xml` 列表项），白天深字、夜间白字，都看得清；TV 深色主题下颜色不变。

## 2.4.2（2026-01-01）

**播放弹幕菜单去掉「时间偏移微调」行（点进去还是弹幕设置，重复）；手机版「搜索弹幕」弹窗改深色磨砂底（白天模式浅底白字看不清）**

- 弹幕菜单（`dialog_danmaku_menu.xml` / `DanmakuMenuDialog`）：删掉 2.3.6 加的「时间偏移微调 · 0 秒」行 —— 它点开只是弹幕设置面板（并定位偏移滑杆），与下面的「弹幕设置」重复。菜单剩 4 项：关闭弹幕 / 重新加载弹幕 / 搜索弹幕 / 弹幕设置；偏移滑杆仍在弹幕设置面板里，功能不受影响（`DanmakuSettingDialog.createForOffset()` 保留但无入口）。
- 手机版「搜索弹幕」弹窗（`DanmakuSearchDialog`）：里面的文字全是白色，但 `GlassUi` 在手机白天模式会取浅色玻璃底（`GLASS_FILL_DAY` #D9EEF0F4）→ 白字看不清。与其它弹幕弹窗（DanmakuSettingDialog / DanmakuMenuDialog）一致，给根容器套上深色磨砂 `shape_danmaku_frost`（#B3262632 + 白 28% 描边）。TV 版 2.4.0 起 `isNight()` 恒深色，本来就没问题。

## 2.4.1（2026-01-01）

**TV 搜索结果页按键焦点逻辑修整：结果网格最左列按左键回站点列（改走网格边界键钩子，以前 OnKeyListener 根本收不到被吞掉的左键）；进站点列后上下键「没反应」（切页时 moveToTop 抢焦点）；isLeftmost 判定改比对同一行兄弟**

- 根因（2.1.0 竖排搜索结果页起的三个逻辑错误）：
  1. **左键进不了站点列**：Leanback 的网格会把「走不通」的方向键自己吞掉（dispatchKeyEvent 返回 true），挂在 `recycler.setOnKeyListener` 上的处理在最左列根本收不到事件；且 `isLeftmost` 拿 `recycler.getChildAt(i)`（行容器）和卡片比 `getTop()/getLeft()` —— 两个坐标系，基本恒 true / 乱判。
  2. **切完站点后上下键没反应**：`CollectFragment.setRecyclerView()` 里 `setHeader(getActivity(), R.id.result, R.id.recycler)` —— `getActivity().findViewById(R.id.recycler)` 找到的是「某个 fragment 的 recycler」（Activity 没有这个 id），于是 `setUserVisibleHint(false) → moveToTop()` 里 `for (views) if id==recycler requestFocus()` 会把焦点从站点列抢到那个结果网格上，之后上下键移动的是网格而不是站点列表。
- 修法：
  - `CustomVerticalGridView` 新增 `setOnEdgeKeyListener(OnEdgeKeyListener)`，在 `dispatchKeyEvent`（ACTION_DOWN 时，拿到子控件之前）回调；`CollectFragment` 用它处理 `DPAD_LEFT`：`findFocus()` 不是网格自身且 `isLeftmost` 为真 → `activity.focusSites()`。
  - `isLeftmost` 改为与 `focused.getParent()`（行里的 HorizontalGridView）的兄弟比 `getLeft()`；
  - `setHeader(getActivity(), R.id.result)` —— 去掉误导的 `R.id.recycler`（header 只该是 Activity 的标题 TextView）；
  - `focusSites()` 加了兜底：站点列还没选中项时按当前页先 `setSelectedPosition` 再 `requestFocus`。
- 实测（AVD API 30 leanback debug，本地假 TVBox 采集源 `10.0.2.2:8765`，1 站 24 条结果）：站列 →（右）结果网格第一张 →（右）第二张 →（左）第一张 →（左）回到站点列「All/测试站一」；站点列按 ↓/↑ 选择切换正常、翻页后焦点仍在站点列（不再被抢走）。

## 2.4.0（2026-01-01）

**TV 弹窗底色修白（GlassUi 深浅判定没跟 TV 的固定深色主题走）；TV 搜索结果页崩溃修（2.3.2 的合并通知把 add 和 notify 拆开了）；顺带查了「其它版本有没有同样问题」**

- **TV 弹窗背景太白、白字看不清**（1.3.5 引入玻璃弹窗起就有，v7a / v8a 同代码同问题）：
  - 根因：`GlassUi.isNight()` 按系统 `uiMode` 判深浅；TV 版 `Theme.Base` 继承 `Theme.Material3.Dark.NoActionBar`（文字永远白），但电视系统是「非夜间」→ 选中浅色玻璃底 `GLASS_FILL_DAY(#D9EEF0F4)`，白字压白底。
  - 修法：`GlassUi.isNight()` 里 `Util.isLeanback()` 直接返回 true（TV 恒用深色玻璃 `#B3262632` + 白 28% 描边）；手机版保持跟系统 DayNight。
  - 覆盖的弹窗：点播/直播/壁纸配置（`ConfigDialog`）、首页站点切换（`SiteDialog`）、`LiveDialog`、`DohDialog`、`RestoreDialog`、`HistoryDialog`、历史页清空确认（`HistoryActivity` → `GlassAlertBuilder`）、`BufferDialog`、`PreloadDialog`、`UaDialog`、`ContentDialog`、`AppIconDialog`、`DanmakuValuePicker`、`DanmakuSearchDialog`、`VersionUpdateDialog` 等所有走 `GlassAlertBuilder` 的；底部/侧边弹层（`BaseBottomSheetDialog` / `BaseSideSheetDialog` → `GlassUi.glassTopDrawable / applySheet`）同理由浅变深。
  - PY 资源管理弹窗（`PySourceDialog`）：原来用 `shape_py_dialog_bg` 只有 60% 不透明、亮壁纸透上来发白；TV 上改用它同款 `GlassUi.glassDrawable(24)` 深色玻璃（手机版保持原样）。
- **TV 搜索结果页崩溃**：`java.lang.IllegalStateException: PagerAdapter changed the adapter's contents without calling PagerAdapter#notifyDataSetChanged! Expected adapter item count: 10, found: 11`
  - 根因：2.3.2 给 `CollectActivity` 加的「16ms 去抖合并通知」只延后了 `notifyDataSetChanged()`，`mAdapter.add(...)` 却立刻执行 → 这 16ms 里 ViewPager 做 layout 校验条目数对不上就抛。
  - 修法：站点结果改为排队（`mPendingResults`），在合并 Runnable 里一次性 `addVideo + mAdapter.add` 再 `notifyDataSetChanged()`；`search()` 的「全部」页改回同步 add + notify；`onNewIntent` 清空队列并 `App.removeCallbacks(mPagerNotify)`。省掉重复全量通知的优化仍保留。
- **「检查其他版本有没有同样问题」**：
  - 弹窗发白：自 1.3.5 弹窗玻璃化起所有 TV 包（含 2.3.x 各版、v7a 与 v8a 完全同代码）都有；手机版白天主题是「浅底+深字」不受影响。
  - 搜索崩溃：自 2.3.2（加去抖那天）起的 TV 包都有；手机版搜索走另一套列表（无 ViewPager 分页）不受影响。
- AVD API 30 实测（leanback debug）：点播配置弹窗、PY 资源管理弹窗、历史清空确认框截图均为深色玻璃底、白字清晰；CollectActivity 带关键词启动不崩。

## 2.3.9（2026-01-01）

**安装包签名改为 V1 + V2（取消 V3 / V4）**

- 发版重签脚本 `source/scripts/strip_other_abi.py`：`apksigner sign` 显式加 `--v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false`；签完用 `apksigner verify --verbose --min-sdk-version 21` 复核「v1=true、v2=true、v3=false」，不符就报错、不落盘。
  - 说明：APK 的 minSdk 是 24，`apksigner verify` 默认按 24 校验不会去验 v1（会报 `v1: false`），所以校验时要带 `--min-sdk-version 21` 才能看到 v1 那套 JAR 签名。
- `source/app/build.gradle` 的 `signingConfigs.release` 同步加 `enableV1Signing = true / enableV2Signing = true / enableV3Signing = false / enableV4Signing = false`，让本地构建与发版包签名方案一致（以前 AGP 本地只签 v2）。
- 密钥、证书不变（SHA-256 `2eb43904…d086b93e`），新旧包同签名可互相覆盖升级；在线更新不受影响。
- 本地实跑 `strip_other_abi.py`（临时目录，签名备份 keystore）：`leanback-arm64_v8a.apk` 验出 `v1 true / v2 true / v3 false / v4 false`，`META-INF/OKSYS.SF`、`OKSYS.RSA` 存在。

## 2.3.8（2026-12-31）

**弹幕设置面板与播放弹幕菜单整体缩小一圈：竖屏面板不再铺满整宽（≈84% 宽 / 62% 高）；弹幕菜单收窄到 220dp、字号 14sp / 内边距 12dp**

- 弹幕设置面板（`DanmakuSettingDialog.applyWindow`）：
  - 手机竖屏：由「整宽铺满 + 高 72%」改为「宽 `min(88% 屏宽, 330dp)` + 高 62%」，左右留边、不再像整页弹层；
  - 横屏 / TV：由 420dp（42% 屏宽）/ 高 86% 收到 380dp（38%）/ 高 80%。内容与焦点链不变（面板内滚动）。
- 播放弹幕菜单（`DanmakuMenuDialog` / `dialog_danmaku_menu.xml`）：
  - 窗口宽度由 `wrap_content` 改为固定 220dp —— 2.3.6 加的「时间偏移微调」行带 `weight=1` 会把 wrap_content 的窗口撑到接近整屏宽（截图里那种大菜单）；
  - 行内边距 16dp→12dp、字号 16sp→14sp、根容器 padding 8dp→6dp（底 16dp→8dp）。
- AVD API 30 实测：手机竖屏面板 330dp 宽居中（约 84% 屏宽）、高 62%；TV 面板底部右侧 315dp 宽 / 80% 高，9 色点仍一行等分、焦点高亮正常。

## 2.3.7（2026-12-31）

**修 2.3.6 固定颜色色点整排不可见；帧率/加载超时弹窗改用「添加弹幕接口」的玻璃弹窗样式并收窄到 240dp；色点选中后 TV 焦点留在所选色点**

- 固定颜色色点消失（2.3.6 引入）：`bindColors()` 里给色点槽位用的是 `android.widget.LinearLayout.LayoutParams`，而 `colorGroup` 是 `LinearLayoutCompat` —— 不是同一个 LayoutParams 类，转过去后 weight 丢失、槽位宽度变 0，9 个色点高度还在（28dp）但整排看不见。改用 `LinearLayoutCompat.LayoutParams(0, wrap, 1f)` 后色点正常铺满一行（28dp 圆点、等分槽位、间距随面板宽度自动拉开）。
- 色点点击：`bindColors()` 整排重建后把 TV 焦点放回刚选中的那颗（以前重建后焦点掉回标题行 Reset）。
- `DanmakuValuePicker` 重写：从 2.3.6 的自绘浅色大卡片换成 `GlassAlertBuilder().setSingleChoiceItems(...)`（与「添加弹幕接口」弹窗同一套玻璃样式背景），无标题、点选即写入并关闭；`onStart()` 把窗口宽度收到 240dp（原 Material 单选列表默认约 413dp，太大了），高度自适应；TV 打开后聚焦当前档位，上下键切换、OK 确认。
- TV 核对：滑块焦点高亮（白描边 + 爱心放大）、左右键逐键 ±1 秒（偏移滑杆）/逐档调整保持不变；面板焦点链与 2.3.6 一致；时间偏移左右键连按会累加（实测 0→-4 秒按 4 次）。
- AVD API 30 手机/电视 debug 实测：色点一排均匀显示（手机整宽 9 颗、电视面板内 9 颗）、点选写入 `danmaku_color_mode=2` + `danmaku_color` 且 TV 焦点留在色点；帧率弹窗 30/60/90/120 列表宽 240dp（比之前小），TV ↓ 选 90 FPS + OK 生效；超时弹窗同款；TV 偏移滑杆聚焦白圈可见，左键 -1 秒/次。

## 2.3.6（2026-12-31）

**零配置自动弹幕（弹幕改造执行书 3）：Tier 2/3 内置采集器 + B站公版兜底；弹幕设置面板加「时间偏移」滑杆（±180 秒 / 按片名记忆 / 拖动即时生效）与「-5 秒 / 偏移归零 / +5 秒」；帧率与加载超时合并成一排胶囊按钮 + 浅色数值选择弹窗；色点 28dp 等分槽位；播放菜单加「时间偏移微调」；源 toast 关键词过滤（「软件接口免费，请勿上当受骗」静默）**

- 新增 `danmaku/BiliPublicSource.java`：B 站公版免鉴权 —— 取 buvid3 匿名 cookie → `search/type` 视频搜索（按片名相似度 + 集号命中打分）→ `player/pagelist` 按集号选分 P 的 `cid` → `dm/list.so`（raw-deflate）→ `DanmakuParser` 解析；片名/分 P/`cid` 均有缓存。宿主实测该接口链路可用（搜索 code=0、pagelist、list.so 解压出 XML）。
- 新增 `danmaku/BuiltinDanmakuSource.java`：内置采集器（Tier 2），10 分钟缓存（空结果短缓存 45 秒防重试风暴），零密钥零部署。
- 新增 `danmaku/DanmakuOffset.java`：时间偏移（按片名存 Prefers，最多 100 部，±180 秒）；`apply(items, seconds)` 平移弹幕时间（正值延后、负值提前，负时间丢弃）。
- `danmaku/DanmakuApi.java`：并发池 6→12；接口 >4 个时每个只跑 1 个关键词；单轮最多 12 个接口；新增统一入口 `load(name, episode, force, budget)`（Tier 1 用户接口 + 弹弹Play → Tier 2/3 内置采集器，20 秒硬截止 `HARD_BUDGET_MS`）。
- 两端 `VideoActivity`：`autoLoadDanmaku` 改为「源自带弹幕 → `DanmakuApi.load`」；成功加载时记下 `mDanmakuRawItems / mDanmakuTitle`，按片名套用 `DanmakuOffset` 后 `setItems + seek`；新增 `onDanmakuOffsetChanged(seconds)` 即时平移；`onDanmakuPicked` 也记原始弹幕并套偏移。
- 弹幕设置面板（`view_danmaku_setting_panel.xml` / `DanmakuSettingDialog`）：
  - 显示区域下方新增「时间偏移」标题 + 值 + 爱心滑杆（±180 秒、步进 1 秒、TV 左右键短按 1 秒 / 长按 2×、5× 加速）+ `-5 秒 / 偏移归零 / +5 秒` 三个胶囊按钮；改动写 `DanmakuOffset` 并通过 `Listener.onDanmakuOffsetChanged`（新默认方法）通知播放页即时生效；
  - 原「帧率」「加载超时」两行合并成一排 `fpsBtn` / `timeoutBtn`（`帧率 90 ▼` / `加载超时 25 秒 ▼`），点击弹新增的浅色数值选择弹窗 `DanmakuValuePicker`（#F0F0F2 / 24dp 圆角 / 19sp 大数字 / 选中 `#ADC2E9` 蓝块 + `#1A5FD6` 蓝字 / 项间缩进细线；TV 打开即聚焦当前档位，上下键切换、OK 确认）；
  - 9 个色点改 28dp、等分槽位（weight=1）均匀铺满，焦点放大 1.15 倍 + 白粗边；TV 焦点链：颜色模式 ↓ 进当前色点，色点 ←→ 逐点、↓ 进字号滑杆、↑ 回模式；
  - 焦点链补全：`areaSeek ↓ offsetSeek ↓ offsetReset → fpsBtn/timeoutBtn ↓ followRow`，三个微调按钮左右互跳；背景 `shape_danmaku_frost` / `GlassUi.enhance` 未动。
- 播放菜单（`dialog_danmaku_menu.xml` / `DanmakuMenuDialog`）：搜索弹幕下方新增「时间偏移微调」行（行尾显示当前偏移值），点击 `DanmakuSettingDialog.createForOffset()` 直达面板并定位偏移滑杆。
- 新增 `utils/SourceToastFilter.java`：源 toast 通道（`Runtime.toast` / `NodeRuntime.onToast`）关键词过滤（请勿上当受骗 / 上当受骗 / 谨防受骗 / 谨防诈骗 / 接口免费 / 软件接口免费），「软件接口免费，请勿上当受骗」这类源提醒直接静默；App 自身的 `Notify.show` 不受影响。
- 三语言 strings 追加 `danmaku_offset_menu / danmaku_offset_minus / danmaku_offset_reset / danmaku_offset_plus`。
- 已在 AVD API 30 手机/电视 debug 实测：手机面板出现「时间偏移」值/滑杆/三按钮，帧率弹窗 30/60/90/120 FPS 点选写入（90→60），超时弹窗 15/25/40/60 秒点选写入（25→40→60）；TV 焦点从「启用弹幕」↓ 颜色模式 → 色点（隐式）→ 字号 → 行距 … → 区域 → 时间偏移滑杆 → 偏移归零 → 帧率 → 跟随倍速 → 自动采集；TV 在帧率/超时弹窗里上下键选档、OK 确认生效。

## 2.3.5（2026-12-31）

**修「推送到 TV」PY 源推送 0 条：release 包 R8 把两端内部类字段名改成不同短名，Gson 反射字段对不上 → py/弹幕接口改手写 JsonObject 字段**

- 根因：`ConfigPushDialog.PyFile`（手机）与 `PushSync.PyFile`（TV）是两个不同的内部类，都不在 `proguard-rules.pro` 的 `bean.**` keep 范围里；release 包 R8 按各自所在的方法/字段布局把 `name`/`code` 改成不同的短名（mapping 里可证：`DanmakuSetting$ApiItem` 的 `name/url` 在两端都恰好是 `x790/xlw3` 所以弹幕能用，而两个 PyFile 改的名不一样），手机 `Gson.toJson(pyFiles())` 发出的 key 与 TV `Gson.fromJson` 认的 key 不一致 → TV 解析出 null 字段 → `py.size()==0`（确认框显示 PY 0 个，一条都写不进去）。debug 包不混淆所以模拟器测不出。
- 修法：py / 弹幕接口不再靠 Gson 反射字段名 —— 手机端 `ConfigPushDialog` 用 `JsonObject.addProperty("name"/"code"/"url")` 手写数组；TV 端 `PushSync` 用 `JsonParser` 按字面 key 读（`str(o,"name")`、`str(o,"code")`、`str(o,"url")`），R8 改不了字符串字面量。
- 顺带：TV `writePy` 改为「私有目录 `files/py` 先写（播放只认它），可见目录 `TV/py` 单独 try/catch」——之前可见目录写失败（无存储权限）会连带跳过私有目录写入。
- 实测（AVD API 30 leanback debug + adb forward 9978）：POST 3 个 py（含 1 个与 TV 已有同名 `my_spider.py`）→ 确认框显示 PY sources 3 → 点 OK → `files/py` 与 `TV/py` 均出现 `aaa_new.py` / 覆盖后的 `my_spider.py` / `bbb.py`，PY 资源管理入口计数 2→4；弹幕接口手写 JSON 推送 1 条也正常追加。

## 2.3.4（2026-12-30）

**手机端「推送到 TV」：一键把 点播源（含地址列表）/ 直播源（含直播列表）/ PY 源（普通组）/ 弹幕接口 / 壁纸接口列表 推给同网段的电视；TV 弹确认框后才写入各自列表（同地址/同名直接覆盖，不带缓存让 TV 重新拉），不切换当前配置**

- 手机端（`mobile/res/menu/menu_setting.xml`、`SettingFragment`、新增 `ui/dialog/ConfigPushDialog.java`）：
  - 设置页工具栏「Connect」旁新增「推送到 TV」按钮（`ic_sync_upload`），原「连接手机网页端」（DeviceConnectDialog / 扫码开 TV 网页）保留不变；
  - 点按钮先弹多选对话框：点播源（含点播地址列表）、直播源（含直播地址列表）、PY 源（不含隐私分组）、弹幕接口、壁纸接口列表（默认全选，可任意勾选）；
  - 确定后进入设备列表（复用 `DeviceDialog` / `ScanTask` 扫描同网段 TV），点设备即 `POST /action?do=sync&mode=1&type=config`：`device` + `configs`（点播 Config：当前 + 列表）/ `lives`（直播 Config）/ `walls`（壁纸 Config）/ `py`（普通组 .py 文件名 + 内容）/ `danmaku`（弹幕接口名 + 地址）；Config 只带 url/name/logo/home/parse，**不带 json 缓存**。
- TV 端（`Action.receiveSync` 新增 `config` 分支 → 新增 `server/process/PushSync.java`；`DanmakuSetting.notifyApiChanged` 改 public）：
  - 收到后弹确认框（`GlassAlertBuilder`）：来源手机名 + 点播/直播/PY/弹幕/壁纸各多少条；点「确定」才写入，点「取消」不写；
  - 写入各自列表：点播→`Config` type 0、直播→type 1、壁纸→type 2（按 url upsert，**同地址直接覆盖** name/logo/home/parse，`json` 清空让 TV 重新拉）；PY→`files/py` + 可见 `TV/py`（同名覆盖，随后 `PySourceManager.apply()`）；弹幕→同地址替换名称、没有的追加，`saveApiList` + `notifyApiChanged`；
  - 只写列表：不调 `Config.update()` / `VodConfig.load`，不切换当前配置；历史/收藏不动。
- 实测（AVD API 30，leanback debug + adb forward 其 Nano 端口）：POST 推送包（点播 2 / 直播 1 / PY 1 / 弹幕 1 / 壁纸 1）→ TV 弹 "Push sync request" 确认框（各项数量正确）→ 点 OK 后 `Config`（type 0/1/2）、`files/py/my_spider.py`、`danmaku_api_list` 全部写入且已有壁纸配置保留；再推同名/同地址 → 名称、logo、py 内容、弹幕名称均被覆盖且无重复。手机端实测设置页出现「Push to TV」按钮，点开 5 项多选对话框（默认全选），点确定进入设备扫描列表，无崩溃。

## 2.3.3（2026-12-30）

**修 2.3.2 壁纸换不了：Glide 按 `wallpaper_cache` 固定路径命中旧图缓存 → 加 lastModified 签名**

- 根因：2.3.2 把 `CustomWallView.loadImage()` 的主线程 `Drawable.createFromPath` 改成 `Glide.with(this).load(Path.wallCache())` 异步解码；而壁纸快照永远写到同一个文件 `files/wallpaper_cache`，Glide 用「模型（File 路径）」当缓存 key → 换壁纸后重写的还是同路径，直接命中内存里的旧图 → 画面永远停在第一次加载的壁纸（换壁纸不生效，看着像「壁纸地址全部拉取失败 / 壁纸无法更换」）。
- 修法：`loadImage()` 的 Glide 请求加 `signature(new ObjectKey(file.lastModified() + ":" + file.length()))`，壁纸文件一变 key 就变，重新解码新图。
- 实测（AVD API 30 手机 debug）：`file:///sdcard/wallA.jpg`（纯红）→ 背景 (220,30,30)；改地址为 `wallB.jpg`（纯蓝）刷新 → 背景 (20,41,220)，确认切换生效；2.3.2 同流程截图仍是旧图（复现）。图片 / HTTP / mp4 视频壁纸三条路径均验证加载成功（wall_type 0/2、wallpaper_0、wallpaper_cache、wall_color 三处随壁纸更新）。

## 2.3.2（2026-12-30）

**TV 设置页三卡圆钮压边修复（卡高 140→150dp）；TV 流畅度优化：开屏动画背景不再滤波、壁纸解码/取色移出主线程、搜索结果页通知合并**

- 圆钮压边：2.3.1 三卡内容高 `7+21+7+36+14+48+10 = 143dp` 超过卡高 140dp，圆钮被 `paddingBottom` 边界裁掉约 3dp（上下压边）。卡高改 150dp（内部间距不动），AVD 实测圆钮 107px=48dp 完整，卡内上下留白 9px。
- 开屏退出动画（`SplashExitView`）：背景位图 `bgPaint` 去掉 `FILTER_BITMAP_FLAG|DITHER_FLAG`，改最近邻采样（1/4 分辨率渐变位图），TV 上全屏拉伸不再逐像素双线性+抖动。
- 壁纸（`CustomWallView`）：
  - `theme()` 的 Palette 取色（解位图 + 量化）挪到后台 `Task.execute`，回主线程 `applyWallColor` 前用 `themeSeq` 判过期；启动/换壁纸不再卡主线程；
  - `loadImage()` 的 cache 图由 `Drawable.createFromPath`（主线程整图解码）改为 `Glide.with(this).load(file).into(image)` 异步；每个 Activity 起来注入 `CustomWallView` 时不再解码整张壁纸。
- 搜索结果（`CollectActivity`）：各站点结果陆续回来时，`pager.getAdapter().notifyDataSetChanged()` 从「每次结果都全量通知」改为 `App.post(..., 16)` 合并成 ~每帧一次，`FragmentPagerAdapter` 逐页 attach 的开销随之减少。
- 已在 AVD API 30 x86_64 leanback debug 实测：三卡 `cardVod [54,54][760,390]`（150dp）、`vodHome [242,252][349,359]`（48dp 完整）；TV 首页 + 设置页启动无 FATAL。

## 2.3.1（2026-12-30）

**TV 设置页三卡按《TV 设置页改版 2》微调（填源按钮收窄、圆钮 48dp/间距 52dp）；停用隧道模式（部分电视开隧道 = 有声无画黑屏）；修 PY 源历史/最近观看封面丢失；修视频壁纸切换报「配置取得失败」**

- TV 设置页三卡（`leanback/res/layout/activity_setting.xml` + 4 个 shape）：
  - 填源按钮：高 36dp、左右各留 53dp（约收窄到卡宽 62%）、圆角 8dp；
  - 圆形按钮：48×48dp（圆角 24dp）、间距 52dp、距填源按钮 14dp、图标 padding 12dp；三卡的 `nextFocus*` 矩阵未动。
- **隧道模式停用**（`OutputSetting` / `SettingOutputActivity`）：媒体3 的音频 tunneling 在部分电视上会「只有声音、画面全黑」；`isTunnel()` 恒 false、`putTunnel()` 只写 false，输出设置页不再显示「隧道播放」行（以前存过的 `output_tunnel=true` 也按关闭处理，升级后不用手动关）。
- **PY 源封面**（`VodHistoryPolicy.findOrCreate`）：`history.setVodPic(item.getPic())` 改为「详情给了封面才写」——部分 PY 源 detail 返回无 `vod_pic`，以前会把历史里已有的封面用空串覆盖，导致历史页 / 首页最近观看卡片没封面（列表页却有）。
- **视频壁纸切换报错**（`WallConfig.setSnapshot`）：抽首帧失败（`MediaMetadataRetriever` / `GlideException`）时只放弃首帧快照并清掉旧快照，不再让整次切换报「配置取得失败」。
- 已在 AVD API 30 x86_64 leanback debug 实测：三卡尺寸（填源按钮 81px/36dp、圆钮 107px/48dp、间距 116px/52dp）按 uiautomator bounds 核对；焦点链（↑→→↓↓→←←↓ = cardVod→cardLive→cardWall→wall→wallDefault→wallRefresh→wallDefault→cardLive→live）一致；输出设置页只剩「音频直通 / 优先 AAC」两行。

## 2.3.0（2026-12-30）

**设置页 UI 改版（手机版 + TV 版，方案 C 优化版）：顶部三列源概览卡 + 「播放与界面」「网络与数据」分组卡片 + 「关于」独立卡；TV 遥控三级焦点矩阵重排；修 `BaseConfig.load(Callback)` 空配置 NPE**

- 手机版（`mobile/res/layout/fragment_setting.xml` + 新增 `shape_setting_*` / `ic_setting_card_*`，Java 零改动）：
  - 顶部三列源卡 118dp（点播 / 直播 / 壁纸，等宽、间距 11dp、圆角 10dp）：13dp 类别图标 + 12sp 类别名、15sp 粗体居中源名（单行省略）、两个 38×38dp 操作按钮（`shape_setting_op_touch` 四周内缩 4dp 画 30dp 胶囊，间距 14dp，点击热区 38dp）；
  - 分组标题（3×14dp `?attr/colorPrimary` 竖条 + 16sp 粗体）；两组 `shape_setting_card` 圆角容器（内边距 12dp，行 minHeight 44dp / padding 8dp / 0.5dp 细分隔线）；`about` 独立卡（marginTop 24dp）；行序与全部 ID 不变；
  - `backup` / `restore` 去掉重复内边距，与其它行左右对齐。
- TV 版（`leanback/res/layout/activity_setting.xml` + 新增 `shape_tv_setting_*` / `selector_tv_setting_*` / `ic_setting_card_*`，Java 零改动）：
  - 三张 140dp 源卡 `cardVod` / `cardLive` / `cardWall`（可聚焦、整卡白框、`clickable=false`）；`vod` / `live` / `wall` 下移为卡内 32dp「填源按钮」（独立焦点白框、保留点击/长按）；44dp 圆形操作按钮（间距 28dp）；
  - 分组标题 4×18dp `#B9F2DC` 竖条 + 18sp；两组 `shape_tv_setting_group` 容器（内边距 24dp）；行改用新增 `selector_tv_setting_row` 显示焦点白框（原来的 `selector_item` 已移除，不加就没有焦点反馈）；`incognito` / `doh` 拆为上下两行；`about` 独立卡（marginTop 22dp）；`restore` 右对齐；
  - 23 项显式 `nextFocus*` 矩阵：`←→` 在 `cardVod ↔ cardLive ↔ cardWall` 切换（边界停住）；大卡 `↓` → 填源按钮 → 第一个圆形按钮；填源按钮 / 圆钮横向越界一律落相邻大卡；圆钮 `↓` → `player`，之后 `pySource → appIcon → size → incognito → doh → backup ↔ restore → cache → version → about`，`↑` 逐级原路回退。
- 修 `BaseConfig.load(Callback)` 的 NPE：`config` 字段为 null（全新安装 / 未配置过该类型源）时改用 `getConfig()`（回落 `defaultConfig()`）——未配置壁纸源时点 / 长按「刷新壁纸」不再崩在 `BaseConfig.java:122`（`config.getUrl()` on null）。
- 已在 AVD API 30 x86_64 上用 mobile / leanback debug 包实测：手机 38dp 按钮、11/14dp 间距、44dp 行高、24dp 关于间距按 uiautomator bounds 核对；TV 焦点逐键对矩阵走查全部通过（OK 大卡无动作、填源按钮 OK 打开订阅配置、长按 OK 打开编辑地址）；点「刷新壁纸」不再崩溃，logcat 无 FATAL。

## 2.2.9（2026-12-29）

**开屏两行文案：主标题「千映影视」+ 标语「一屏千映  万象光影」（延后 120ms），水平右移改 0.12r；文字绘制去每帧分配**

- 按《千映影视-开屏动画-AI执行文书 (3)》2.1 节，只改 `widget/SplashExitView.java`：
  - 标语字面量 `"一屏千映  万象光影"`（中间两个半角空格），颜色 `#8790AE`，字号 `subSize = r×0.23`；主标题仍 `#6B7699`、`r×0.32`；两行共用 `titleX = cx + 0.12r`（原 0.18r）、`sans-serif-medium`、居中。
  - 手机竖屏：`subTop = h - bottomInset - 1.25×subSize`，`mainTop = subTop - 1.9×subSize`（`bottomInset = max(0.075h, navBottom + 12dp)` 不变）；TV 横屏：`mainTop = cy + 1.37r`，`subTop = mainTop + 1.25×mainSize + 6dp`。
  - 主标题 450–950ms（上浮 10dp、字距 0.32em→0.18em）；标语延后 120ms：570–1070ms（上浮 8dp、字距 0.30em→0.18em）；alpha 分别 `te×(0.88+0.12×breath)×fade` 与 `tse×(0.88+0.12×breath)×fade×0.90`；2350–2600ms 随整体淡出。
- 性能：两行拆成两个 Paint（颜色/字号/字体只在 `init`+`onSizeChanged` 设一次），`ascent` 在 `onSizeChanged` 算好——不再每帧 `getFontMetrics()` 分配对象；`alpha<=0` 时整段跳过 `drawText`（450ms 前 / 570ms 前零开销）；其余动画仍是 2.2.6 的预渲染 Bitmap 路径（背景 1/4 分辨率、柔光 128px、Q 标 Bitmap，`RectF` 复用、`onDraw` 零 new）。
- 已在 AVD API 30 x86_64 上用 mobile debug 与 leanback debug 录屏抽帧核对：手机竖屏底部两行依次淡入上浮、位于导航条上方安全区；TV 横屏两行在 Q 圆环下方（`mainTop=cy+1.37r`、`subTop` 顺延）；logcat 无 FATAL。

## 2.2.8（2026-12-29）

**开屏动画加软件名「千映影视」：450–950ms 上浮淡入 + 字距 0.32em→0.18em 收拢，之后随 Q 呼吸起伏；手机在底部安全区、TV 在圆环下方**

- 只改 `widget/SplashExitView.java`（在 2.2.6 预渲染 Bitmap 的架构上叠字，不掉帧）：
  - 文案字面量 `"千映影视"`（不用 `R.string.app_name`），颜色 `#6B7699`，`Typeface.create("sans-serif-medium", NORMAL)`，`Paint.Align.CENTER`；字号 `fontSize = r * 0.32`；水平位置 `titleX = cx + 0.18r`。
  - 手机竖屏：`titleTop = h - bottomInset - 1.25*fontSize`，`bottomInset = max(0.075h, navBottom + 12dp)`（`navBottom` 取 `getInsetsIgnoringVisibility(navigationBars).bottom`，API<30 走 `getSystemWindowInsetBottom()`，在 `onSizeChanged` / `onApplyWindowInsets` 里算）。
  - TV（leanback/TV 特性）：`titleTop = cy + 1.37r`，不套竖屏底部安全区公式。
  - 动画：`tp=clamp((t-450)/500)`、`te=ease(tp)`；alpha `te*(0.88+0.12*breath)*fade`；上浮 `(1-te)*10dp`（`baselineY = titleTop + (1-te)*10dp - fm.ascent`）；`setLetterSpacing(0.32 - 0.14*te)`；950ms 后 `te=1` 随呼吸 0.88–1.00 起伏，2350–2600ms 随整体淡出；`t<450ms` 文字 alpha=0 不可见。
  - 字体排布 `textPaint.setTextSize` 在 `onSizeChanged` 里设一次；每帧只改 letterSpacing/alpha 并 `drawText`。
- 其余动画参数、Q 呼吸、柔光、圆环、淡出、衔接、跳过逻辑不变；`Theme.Splash`/Manifest/依赖/version 红线未碰（版本号按指令升到 2.2.8/2208 用于发版）。
- 已在 AVD API 30 x86_64 上分别用 mobile debug 与 leanback debug 包录屏抽帧：手机竖屏「千映影视」出现在底部安全区内、位置略右于中心；TV 横屏出现在 Q 圆环正下方；logcat 无 FATAL。

## 2.2.7（2026-12-29）

**TV 端：历史页「全部清空」后首页「最近观看」卡片不消失**

- 根因：`History.clear(cid)` 是把删库丢给串行后台线程（`Task.executeSerial`），而 `HistoryActivity.clearAll()` 紧接着就同步重查列表并 `RefreshEvent.history()`；`HomeActivity` 的 `onRefreshEvent`（主线程同步收到）此时去查库，删除任务多半还没跑，于是拿到的还是清空前的旧历史，首页的「最近观看」行原样保留。
- 修法：`leanback/.../HistoryActivity.clearAll()` 改成直接 `History.delete(VodConfig.getCid())` 同步删完，再重查列表 / 发 `RefreshEvent.history()`；`leanback/.../HistoryActivity`/`HomeActivity` 返回首页时也补一层保险——`HomeActivity.onResume()` 里调用 `getHistory()`，从历史页或播放页回来都会按库里的最新数据刷一遍「最近观看」行。
- 验证（AVD oktv API 30 x86_64，leanback debug 包）：往 History 表塞两条测试记录（cid=0）→ 首页出现两张「最近观看」卡片 → 进 HistoryActivity 点 Clear → OK → 页内显示空、数据库 `select count(*) from History` = 0 → 返回首页，两张卡片已消失。

## 2.2.6（2026-12-29）

**开屏动画更顺：逐帧 shader 改成预渲染 Bitmap；顺手修正柔光方向（中心实边缘淡）**

- 掉帧来源：`SplashExitView.onDraw` 每帧都在做 `drawRect` 全屏径向渐变（shader 逐像素求值）＋用 `canvas.scale` 画柔光大圆 ＋ `Drawable.setBounds/setAlpha/draw` 缩放 Q 标，且 `new RectF`、`getDisplayMetrics()` 也在每帧走。
- 改法（`widget/SplashExitView.java`）：
  1. 背景渐变在 `onSizeChanged` 里一次性画进 1/4 分辨率 Bitmap（`BG_SCALE=4`），每帧只 `drawBitmap(bgBitmap, null, bgDst, bgPaint)` 拉伸（FILTER_BITMAP_FLAG + DITHER_FLAG，柔和不糊）；
  2. 柔光预渲染成 128×128 Bitmap，每帧按 `glowR` 的 dstRect 画，alpha 照旧 `(0.18+0.22*breath)*enterEase*fade`；
  3. Q 标预渲染成 `2.18r × 1.06` 的 Bitmap，每帧 `drawBitmap` + `logoPaint.setAlpha` + dstRect 做 1.00–1.05 呼吸缩放；
  4. 圆环线宽（2.4dp / TV 3.0dp）、`cx/cy/r/logoBase` 在 `onSizeChanged` 算好；`RectF` 复用；`onDraw` 里不再 new 对象、不再取 DisplayMetrics；
  5. 柔光径向渐变色数组原来写成 `{0x00C7D0F4, 0xA6C7D0F4}`（中心透明、边缘实，呈边缘亮环），按文书规格改回中心 α0.65 → 边缘 α0。
- 动画参数不变：Q 呼吸 1000ms 周期（scale ±0.05、alpha 0.90–1.00，起点 0.90/1.00）、柔光半径 `r*(1.55+0.35*breath)`、5 圈圆环（80ms 起 560ms 一圈，单圈 2000ms、`1.15r→2.50r`、峰值 0.42 线性衰减）、2350–2600ms 淡出、总 2600ms。
- 已在 AVD API 30 x86_64（mobile debug）录屏抽帧核对：Q + 柔光 + 圆环 + 淡出正常，无崩溃。

## 2.2.5（2026-12-29）

**开屏动画修正：Android 12+ 系统开屏那张 Q 不再被放大裁成「空心 Q」/空心方图；Q 完整显示后直接接呼吸，不再闪一下重新淡入**

- 根因：Android 12+ 把 `windowSplashScreenAnimatedIcon` 里的非自适应图当「自适应前景」处理——**放大 1.5 倍再按图标遮罩裁剪**。原来的启动图 Q 占满画布，放大 1.5 倍后整张 Q 只剩中间的空洞落在遮罩内，于是手机上是「彩色方块里一个空心的 Q」、电视上是「只有一个 Q 的描边圈」。
- 修法：`drawable-nodpi/ic_splash_logo.png` 重做成自适应前景规格——Q 居中只占画布 44%（Q 尾尖半径 0.48 个图标盒，圆形遮罩裁不到），放大 1.5 倍后正好回到正常大小；动画用的完整 Q 另存 `drawable-nodpi/ic_splash_q.png`（原 302×308 透明 Q 原样保留），`SplashExitView` 改读它。
- 衔接：系统开屏已经显示完整 Q，`SplashExitView` 的 Q 标去掉 0–400ms 的「从 0 淡入」，改为从 alpha 0.90 / scale 1.00 的呼吸起点直接接上（t=0 即 0.90 透明度、随后 1000ms 周期呼吸 ±0.05），淡出与全部圆环/柔光参数不变，不再出现 Q 消失再淡入。
- 已在 API 30 x86_64 模拟器（mobile debug 包）录屏核对：静态开屏是完整 Q（淡紫灰底）→ 动画接续同一位置的 Q → 圆环扩散 → 淡出进主页。

## 2.2.4（2026-12-29）

**开屏动画：淡紫灰径向渐变 + 透明 Q 标淡入/呼吸 + 缓慢疏朗圆环扩散（2600ms，纯 Canvas 绘制）**

- 新增 `widget/SplashExitView.java`：按定稿参数绘制——径向渐变 `#DDE3F4 → #EEECF4`（`R = hypot(w/2, h/2)`）、同频柔光 `#C7D0F4`（半径 `r*(1.55+0.35*breath)`）、`#A8B8E0` 圆环 5 圈（80ms 起每 560ms 一圈，单圈 2000ms，`1.15r → 2.50r`，峰值 alpha 0.42 线性衰减）、Q 标 0–400ms 淡入（scale `0.92 → 1.00`）后 1000ms 周期呼吸（scale `±0.05`，alpha `0.90–1.00`），`2350–2600ms` 整体淡出；`1-(1-t)^2.64` 缓动；Shader 只在 `onSizeChanged` 建一次；TV（leanback/TV 特性）圆环线宽 3.0dp、手机 2.4dp。
- 新增 `widget/SplashExit.java`：`attach(SplashScreen, Activity)` 挂 `setOnExitAnimationListener`——隐藏系统图标视图、叠上 `SplashExitView`、动画结束自动 `provider.remove()`；点击画面或遥控器/键盘任意键立即跳过（`AtomicBoolean` 幂等，先 `release()` 再 `remove()`，Activity 已销毁时不再移除覆盖层）。
- `mobile` / `leanback` 两端 `HomeActivity.onCreate` 各接入一行 `SplashExit.attach(splash, this)`（`SplashScreen` 1.2.0 无 `getInstance`，用 `installSplashScreen(this)` 的返回值）。不新建 Activity、不改 Manifest 与 `activity-alias`、不改 `Theme.Splash`、不动 `pendingAction`/`initView`。
- 启动图 `drawable-nodpi/ic_splash_logo.png` 换成透明底 Q 标（302×308）；`splash_background` 由 `#0A0A0C` 改为 `#DDE3F4`，冷启动那一瞬不再是黑色圆角方块。
- 已在 API 30 x86_64 模拟器（mobile debug 包）抓帧核对：渐变底 → 柔光/圆环/Q 标 → 约 2.6s 后进入主页；点击与方向键均可跳过，无崩溃。

## 2.2.3（2026-12-29）

**TV 设置页遥控焦点链修正：「播放设置」按 ↓ 不再跳过 PY 资源管理 / 桌面图标 / 图片尺寸**

- 根因：`activity_setting.xml` 里 `player`（播放设置）的 `nextFocusDown` 还写着 `@id/size`——早先 PY 资源管理与桌面图标两行还没插到播放设置下面时的旧指向，插入新行后没跟着改。按 ↓ 会从播放设置直接落到图片尺寸，把中间两行整段跳过；`size` 的 `nextFocusDown=@id/doh` 同理，跳过左半格的无痕模式并横跳到右半格的 DoH。
- 修法：按实际行序把上下焦点链补全（硬编码的 `nextFocusUp/Down` 全部跟着新顺序对齐）：
  点播 → 直播 → 壁纸 → 播放设置 → PY资源管理 → 桌面图标 → 图片尺寸 → 无痕模式 → 备份 → 缓存 → 版本 → 关于；右半列 无痕模式 ↔ DoH、备份 ↔ 恢复 横跳后 ↓ 按各自列继续（无痕模式 ↓ 备份，DoH ↓ 恢复），↑ 同路返回。
- 附带：`size ↓` 由 `doh` 改为 `incognito`；`cache` 加 `nextFocusDown=@id/version`，`version` 加 `nextFocusDown=@id/about`、`nextFocusUp=@id/cache`（以前底部几行靠系统默认搜索）。
- 已在 API 30 x86_64 模拟器（leanback debug 包）用 `uiautomator dump` 逐步验证：连续 12 次 ↓ 的焦点序列为 vod → live → wall → player → pySource → appIcon → size → incognito → backup → cache → version → about，连续 ↑ 原路返回；无痕模式 → 右 DoH → 下 恢复 → 上 DoH。

## 2.2.2（2026-12-29）

**在线更新：下载线路改按实测吞吐选路 + 慢线自动换线 + 检查更新兜底（API 限流/打不开时走网页）+ 补上掉进默认客户端的 30s 超时**

- 根因：`VersionUpdater.pickUrls()` 以前按 1 字节 Range 探活的「耗时」给线路排名，TTFB 快的镜像吞吐可能只有十几 KB/s（实测 ghproxy.net 12KB/s、gh-proxy.com 162KB/s、direct 530KB/s、ghproxy.io 617KB/s、ghfast 278KB/s），一旦选中慢镜像就慢到底且不换线；`MAX_ATTEMPTS=3` 还把 5 条候选砍剩 3 条。
- 选路改为**实测下载速度**：每条候选（直连 + 4 个镜像）并发下 256KB（最多 3.5 秒，按收到首字节起算，扣掉握手/重定向）算吞吐，快的排前、测不到速度的排最后兜底。
- **换线看门狗**：一条线路跑满 12 秒平均还不到 80KB/s、且还有没试过的候选 → 取消这条换下一条（每 5 秒检查一次，进度回调不来的完全卡死也能发现）；已试过所有候选则不再换，慢也下完。
- 候选全部试完才报「下载失败」（不再只试 3 条）；每次开线路带 token，旧线路迟到的回调直接作废，不会乱跳下一个。
- 自定义客户端（连接 15s / 读取 60s）改走 `Download.start(factory, callback)` 才真正生效（以前 `factory(client) + start(callback)` 用的是默认 `OkHttp.client()`，超时还是 30s）。
- 镜像表：去掉早就打不开的 `mirror.ghproxy.com`，新增实测最快的 `ghproxy.io`（ghfast.top / gh-proxy.com / ghproxy.net 保留）。
- **检查更新兜底**：GitHub API 匿名 60 次/小时，共享出口 IP 常被 403 限流 —— 现在遇到 403/404/422 立刻换路（不再空转重试）；API 打不开时走网页：`releases/latest` 的 302 → tag，再读 `releases/expanded_assets/<tag>` 拿附件名/大小/sha256（这两个页面 ghfast.top、ghproxy.net 也能代理）；最后才试 API 列表。
- 三条路都没拿到数据时提示「检查更新失败：…」，不再误报「已是最新版本」；新增文案 `version_check_failed`（三语言）。

## 2.2.1（2026-12-28）

**网页端「本地」上传修复：对话框不再压 history（手机浏览器上点「确定」会整页后退/重载、选好的文件丢失、页面掉回根目录）+ 网页静态资源不缓存**

- 2.2.0 的手机录屏确认：点「确定」后页面整页加载回本地-根目录，选中的文件随重载丢失，表现就是「上传没反应」。根因是对话框的 `closeDialog()` 调 `history.back()` 关窗——在部分手机浏览器上它会变成真实的整页后退/重新加载。
- `openDialog()` / `replaceDialog()` 不再把 `dialog` 写进 `history.pushState/replaceState`；`closeDialog()` 只 `hideDialog()`、不再 `history.back()`；移除 `dialogClosing` 机制。返回键仍由 `popstate` 的 `hideDialog + restoreNavigation` 处理。
- `setNavigation()` 的 pushState/replaceState 包 `try/catch`（浏览器限流/禁用 history API 时不抛错，不影响上传流程）。
- 整页重载后 URL 没带 `path` 时，用 `sessionStorage` 里上次查看的文件夹回退（刷新不再掉回根目录）。
- `Nano.getAssets()` 的静态资源响应加 `Cache-Control: no-store`：App 升级后手机浏览器立刻用上新的 HTML/JS，不再被旧缓存卡住「改了没生效」。

## 2.2.0（2026-12-28）

**弹幕模块按执行文书全面优化（19 项：换集重载 / 缓存取消 / 分层超时 / 渲染 / 检测 / 清理）+ 网页端上传修复**

- **TV 端换集自动重载弹幕**（TASK-01，`leanback/VideoActivity`）：去重键由 `long vodId` 改为字符串 `vodId|集名`（同剧第 1/2/3 集各搜一次）；集数优先 `VodPlaybackInfo.get().episodeName()`、退回 `mHistory.getVodRemarks()`（不再拿「更新至12集」整句当集数）；失败分支对齐手机端（有候选下载失败 → 清 key 下次重试，无候选才记失败 key）；手动「重新加载」重置 key。
- **缓存 / 取消 / 客户端复用**（TASK-02，`DanmakuApi`）：`OkHttpClient` 按超时档位静态复用；搜索结果缓存（key `name|episode|apis`，成功 30 分钟 / 空结果 45 秒，容量 128）+ 弹幕内容缓存（`url`，成功 2 小时 / 失败 45 秒，容量 64）；`ACTIVE_CALLS` 在途 Call 登记，`cancelAll()` 在两端播放页 `onDestroy` / 切集 / 换线路时调用；手动重新加载 `force=true` 绕过缓存。
- **分层超时**（TASK-03）：单请求默认 25 秒（可配置 15/25/40/60 秒，弹幕设置面板新增「加载超时」行），首包到达后只再等 3 秒（`SEARCH_GRACE_MS`），搜索+下载共享 45 秒总预算（`newLoadBudget()`），「检测」统一 60 秒。
- **弹弹Play 兜底按集数筛选**（TASK-04）：`searchDandan()` 用 `episodeDigits()` 把命中集号（第N集/第N话/数字 N）的排前、其余排后，单部番剧上限 40 条；episode 为空保持原顺序。
- **渲染正确性**（TASK-05～11，`DanmakuView`）：暂停冻结（`setPaused`，恢复后整体顺延暂停时长）+ 顶/底固定弹幕静态分配轨道（各 4 条，满则丢弃）；设置缓存 `refreshSettings()`（字号/颜色/速度/透明度立即生效）+ 字号 = 全局 × clamp(item.size/25, 0.7, 1.8)；`PositionProvider` 每帧取进度（不依赖进度回调频率，不再成批涌出）；渐变 Shader `LruCache` 缓存（宽度 16px 档位 + 两色，绘制时 `canvas.translate`）；高密弹幕每帧预算 `min(24, 64-pending)`、过期（>3 秒）丢弃不补发、不叠字。
- **解析与请求规范**（TASK-07/19，`DanmakuParser`）：JSON 时间按字段判单位（`progress`/`timeMs`/`offset_time` 毫秒，`time`/`t` 秒，未知字段才按量级兜底）；响应体上限 8 MB；`Referer` 只在 bilibili host 附加；XML `p` 属性兼容单/双引号，`unescape` 补 `&#x27;/&apos;/&#34;` 等实体，解析结果按 `(time,text)` 去重。
- **「检测」并发化**（TASK-09，`DanmakuSettingDialog.testApis`）：各接口并行检测、按原顺序汇总（`Future[]` 按索引取），总时限 60 秒（超时标「未完成：60 秒内没返回」），关闭面板取消在途检测 Call（`cancelDetection()`，与播放请求的 `cancelAll()` 分开）。
- **手动点选候选逐条兜底**（TASK-15）：`DanmakuSearchDialog` 选中后把「选中项→末尾」的候选列表交给 `onDanmakuPicked(List)`，依次尝试、失败回退下一条（复用 `pickAndLoadWithDetail`）。
- **其他清理**（TASK-12/13/14/16/17）：弹弹Play 签名改为 `base64(sha256(AppId+Timestamp+Path+AppSecret))` + `X-Timestamp`；`isSpiderFirst()` 显式决定源弹幕/接口优先级（默认 true）；`removeApi()` 补 `notifyApiChanged()`；失败原因汇总全部（如「HTTP 401 ×3、超时 ×2」）写入 `PickResult.error`；删除未用成员。
- **网页端上传修复**（手机/电脑网页「本地」面板）：选中文件改存数组快照（部分手机浏览器会清空 `input.files`，点「确定」后静默无反应）；上传失败/模块缺失不再静默、改为 toast 提示；上一次上传失败后任务停在原地导致后续新选文件永远排队 → 自动作废旧条目并续跑；去掉 `||=` 语法提高旧浏览器兼容。
- 版本号 2.2.0（versionCode 2200）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.10（2026-12-27）

**修复：弹幕接口搜到候选却下不到（301 不跟重定向 / 只试第一个接口的候选）、刚开播就弹「未找到当前视频弹幕源」、文件名风格片名搜不到**

- **弹幕请求跟随重定向**（`DanmakuApi.netClient`）：原来弹幕搜索/下载用 `OkHttp.client(false, …)`（不跟重定向），不少弹幕站 `http://…/comment/x?format=xml` 会先回 `301 → https://…`，直接报 `HTTP 301 for http://…`。现在统一用 `netClient(timeout)`（`followRedirects(true)` + `followSslRedirects(true)`），5 处请求（3 个搜索 + 2 个下载）全换。
- **多接口候选合并而不是「第一个非空就停」**（`searchApisParallel` + `interleave`）：以前谁先返回非空就用谁的候选，若那个接口的候选下载都失败（301/超时），别的接口本来能用的候选根本没机会试 —— 表现就是检测里「接口 3 下到 2229 条弹幕」，但实际播放时自动采集拿的是另一个接口（taotu）的 4 个候选 → 全部 301 → 0 条 → 不显示。现在拿到第一个非空后再等 4 秒（`SEARCH_GRACE_MS`）把其他接口的结果也收进来，按「各接口轮流取第 1 条、第 2 条…」交错合并、按 url 去重、最多 10 条交给 `pickAndLoad` 并发试。
- **「未找到当前视频弹幕源」提示只在手动时弹**（两端 `VideoActivity`）：自动加载在视频刚打开时片名/集数还没稳定，失败就弹这句很误导；现在自动加载失败静默（元数据到位会按新 key 自动重试），只有手动点「搜索弹幕 / 重新加载弹幕」才提示（异常提示同样只在手动时弹）。
- **文件名风格片名清洗**（`nameVariants`）：像「地心游记 Journey.to.the.Center.of.the.Earth.1959.1080p.DSNP.WEB-DL.H264.DDP5.1 · 7.9G · MKV」这种本地文件名标题，额外生成变体：去掉「 · 7.9G · MKV」尾部备注、去掉英文 dot 文件名留下中文片名（→「地心游记」）、去掉 1080p/WEB-DL/H264/DDP5.1/MKV 等 tag；搜索时所有变体一起并发，搜得更准。
- 版本号 2.1.10（versionCode 2110）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.9（2026-12-27）

**弹幕搜索/下载超时统一放宽到 1 分钟（60 秒）**

- `danmaku/DanmakuApi`：`SEARCH_TIMEOUT_MS` 8s → **60s**、`LOAD_TIMEOUT_MS` 20s → **60s**。
  - 覆盖：接口搜索（`searchEndpoint`：GET 模板/表单 POST）、老版 danmu_api 回退（`searchDanmuApiEpisodes`）、弹弹Play 搜索（`searchDandan`）、弹幕内容下载（`fetchBytes`：http / seg.so）、弹弹Play 弹幕（`loadDandan`）、搜索并发总等待（`searchApisParallel` deadline）、候选下载总等待（`pickAndLoadWithDetail` deadline，超时文案自动显示「超过 60 秒没下载完」）。
  - 目的：让慢速弹幕 API（比如 dmfl.us.ci 那类聚合服务器，单次下载要 30~40 秒）能等到结果，不再 8~20 秒就判超时。
  - OkHttp 侧是 `connectTimeout/readTimeout/writeTimeout = 60s`；整批候选的总等待也放宽到 60s。
- 版本号 2.1.9（versionCode 2109）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.8（2026-12-27）

**弹幕「检测」结果更清楚；兼容老版本 danmu_api（弹弹Play 兼容接口）**

- **检测输出重写**（`DanmakuSettingDialog.testApis` + `DanmakuApi.pickAndLoadWithDetail`）：
  - 第一行显示本次检测用的片名/集数（`检测片名：xxx 第1集`）；
  - 逐条：`正常 · 接口 N → 搜到 M 个候选，下到 K 条弹幕` / `正常 · 接口 N → 搜到 M 个候选，但没下到弹幕：<原因>` / `无结果 · 接口 N（接口连通，但没搜到这个片名）` / `失败 · 接口 N：<异常>`；
  - 用和播放时同一套 `pickAndLoad`（并发试最多 10 个候选），不再只看第 1 条；失败原因（timeout / HTTP 状态码 / 返回 0 条弹幕 / 超过 20 秒没下载完）直接显示；
  - 末尾自动采集行同样显示候选数 + 实际下到条数或原因。
- **老版本 danmu_api 兼容**（`DanmakuApi.searchDanmuApiEpisodes` + `apiBase` + `episodeDigits`）：
  - 实测像 `https://dmfl.us.ci/87654321` 这类 LogVar 部署是旧版，没有 `/api/v2/fongmi/danmaku`（404），只有弹弹Play 兼容接口。现在 FongMi 端点没结果时自动回退：`GET <base>/api/v2/search/episodes?anime=<片名>` → 取 `animes[].episodes[]`（`episodeId`/`episodeTitle`）→ 生成候选 `url = <base>/api/v2/comment/<episodeId>?format=xml`，并按集号（第N集/第N话/数字 N）排序，最匹配的排最前；最多 40 个候选。
  - 弹幕下载超时 `LOAD_TIMEOUT_MS` 12s → 20s（慢速 danmu_api 聚合接口 12s 常超时）。
- 版本号 2.1.8（versionCode 2108）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.7（2026-12-26）

**接入 danmu_api（huangxd-/danmu_api，LogVar 弹幕 API 服务器）——部署地址可直接填进弹幕接口**

- 读了 `huangxd-/danmu_api`：它兼容弹弹Play 规范并额外提供 FongMi 专用接口 `GET|POST /api/v2/fongmi/danmaku?name=&episode=`（返回 `[{name,url}]`，`url` 形如 `<base>/api/v2/comment/<id>?format=xml`），也兼容 `/danmaku`、`/danmaku/api/v2/fongmi/danmaku` 以及直接填部署根地址（如 `http://192.168.1.7:9321`、带 token `http://192.168.1.7:9321/87654321`）。
- `DanmakuApi.searchGeneric()` 拆成 `candidateEndpoints()` + `searchEndpoint()`：
  - 先按用户填的地址原样请求（保持原有行为）；
  - 没结果再试它的 FongMi 兼容端点：`.../api/v2/fongmi/danmaku` 已写完 → 原样；`.../api/v2` → 加 `/fongmi/danmaku`；`.../danmaku` → 加 `/api/v2/fongmi/danmaku`；根地址 / 带 token 地址 → 加 `/api/v2/fongmi/danmaku`。带 `{name}`/`{episode}` 占位符或带 `?` 的地址不再追加。
  - 返回的 `[{name,url}]` 走原有 `parseList`（数组 + name/url 已支持），`url` 是 B 站标准 XML（`?format=xml`，8 字段 `p`），`DanmakuParser.parseBytes` 的 XML 分支本来就能解析 —— 搜索 → 下载 → 解析整条链路打通。
  - 弹幕设置面板「添加」输入框提示改为：`例如 https://example.com/dm?name={name}&episode={episode} 或 danmu_api 部署地址 http://192.168.1.7:9321/87654321`（danmu_api 默认 token 87654321 可不带）。
  - 「检测」按钮走同一个 `searchApi → searchGeneric`，所以填 danmu_api 地址也能检测通不通。
- 版本号 2.1.7（versionCode 2107）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.6（2026-12-26）

**弹幕提速：搜索/下载并发化；弹幕来源优先级按「自动采集」开关区分**

- **弹幕加载提速**（`DanmakuApi`）：
  - 搜索并发：所有「接口 × 片名变体 × 带不带集数」的搜索请求一起发（`ExecutorCompletionService`，6 线程 daemon 池），谁先返回非空用谁；以前是串行 for 循环，一个接口慢/超时就把整条链拖到 6~20 秒。
  - 候选源并发下载：`pickAndLoad` 把最多 10 条候选源同时 `load()`，谁先拿到非空弹幕用谁（以前逐条串行，前面几条死源/慢源拖很久）。
  - 请求超时缩短：搜索接口 / 弹弹Play 搜索 20s → 8s，弹幕内容下载 20s → 12s。
- **弹幕来源优先级**（两端 `VideoActivity`）：
  - 新增字段 `mSourceDanmaku`，在 `startPlayback(Result)` 里记下本次播放结果里资源自带的弹幕（`Result.getDanmaku()`，spider 的 `danmaku` 字段）；有源弹幕时清掉去重 key（`mDanmakuKey` / `mDanmakuPlaybackId`），等 READY 时重新按优先级加载。
  - **自动采集开**（`DanmakuSetting.isAuto()`）：先用 `DanmakuApi.pickAndLoad(mSourceDanmaku)` 加载资源自带弹幕；拿不到再走接口/自动搜索（`DanmakuApi.search`，含弹弹Play 兜底）。
  - **自动采集关**：不再用资源自带弹幕，直接 `DanmakuApi.search`（只用弹幕接口列表，不带弹弹Play 兜底）→ 并发搜索/并发下载提速。
- 版本号 2.1.6（versionCode 2106）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.5（2026-12-26）

**修复：TVBox/猫源同站点线路全失败后不换其他站点；每条线路重试改成最多 2 次、单次超时缩短到 20s**

- **线路切换后确认真的起播**（`VodFallbackPolicy.fallbackToNextLine`）：`selectFlag` 里找不到对应集数时会提前 return（不起播、也不再报错）→ 以前 `fallbackToNextLine` 仍返回 true，于是永久卡在这条线路，不再往下试、更不会去换站。现在 `selectFlag` 后核对 `lineStarted(flag)`（`pendingRequest` 指向新线路即算起播），没起播就继续下一条；全部线路都失败后进入换站。
- **换站搜索不再被筛空**（`VodFallbackPolicy.mismatch`）：自动回落（`autoFallback`）以前要求片名与关键词**完全相等**，TVBox 各站片名普遍带后缀/括号/符号差异 → 搜索结果全被 `removeIf` 滤掉 → 换不了站。现在统一为「片名包含关键词」（与手动搜索一致）。
- **跨站 vod id 撞号**（`VodFallbackPolicy` + `nextSource`）：CMS 站很多 vod id 是 `1/2/3…`，`host.getVodId().equals(item.getId())` / `failedIds` 只按 id 记，会把别站的合法候选误杀。现在 id 判断带上站点 key：`failedKey = siteKey + "|" + id`，当前项比较也同时比 `siteKey`。
- **残留 sources 卡住**（`fallbackToNextSource`）：`sources` 非空但 `isAutoFallback=false`（用户手动选过源）时以前什么都不做 → 现在直接重新 `search(host.getVodName(), true)`。
- **每条线路最多 2 次尝试**（`VodPlaybackController.refreshRetry` + `VideoActivity.onRefresh`）：PlayerManager 的 REFRESH 重试（`onRefresh → mVod.refresh()`）改成 `mVod.refreshRetry()`，会先把 `playbackRetry` 的「每集一次」配额用掉 —— 这样 REFRESH 重试一次后不会再叠 `retryPlayback` 的第二次（以前一条线路最多试 3 次：首次 + REFRESH + retryPlayback）。非 REFRESH 类错误仍由 `retryPlayback` 提供唯一一次重试。
- **单次尝试超时缩短**（`Constant`）：`TIMEOUT_PLAY` 30s→20s、`TIMEOUT_PARSE_DEF` / `TIMEOUT_PARSE_WEB` 30s→20s（`TIMEOUT_VOD` 45s / `TIMEOUT_SEARCH` 45s 不动）。
- 猫源（Node js.md5）、PY 源走同一套 `VodPlaybackController` / `VodFallbackPolicy`，一并生效。
- 版本号 2.1.5（versionCode 2105）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.4（2026-12-26）

**性能优化：启动 / 资源加载提速（5 处），并做风险控制**

1. **无 md5 的爬虫 jar 走本地缓存**（`JarLoader.loadJar`）：以前 jar 不带 `;md5;` 时每次启动都重新下载（宝盒的 `BH1116.jar` 1.22MB + 重新校验 dex + 跑 `spider.Init.init`）。现在本地 `cache/jar/<md5>.jar` 存在就直接用；只有缺失、md5 不符、或用户点「更新配置」（`BaseLoader.setForceJar(true)`）才联网下。下载仍有 3 次重试。
2. **启动/切页时的 PackageManager IPC 与磁盘清理挪到后台**（`App.initRuntime` / `onActivityResumed` 用 `Task.execute`）、`RuntimeModule.refresh()` 跳过已内嵌的 NODEJS 模块（`isEmbedded()`）。
3. **http（TVBox）配置 JSON 本地缓存**（`VodConfig.load`）：`files/config/<md5(url)>.json` 缓存上次的配置 JSON；启动/普通加载优先用缓存（秒开、离线可用），后台静默拉一次最新 JSON 只写缓存、不打断使用；`urls` 仓库型配置不缓存。「更新配置」按钮扩展到所有 http 配置（`VodConfig.updateConfig`，强制联网拉 JSON；`wasLastUpdateChanged()` / `getLastUpdateError()` 给界面提示）。
4. **`Task.executor` 线程池 5 → 8**，配置加载/搜索/详情少排队。
5. **`AppIconSwitcher.apply()`**：系统生效别名已是当前样式就直接 return，不再每次启动调 5 次 `setComponentEnabledSetting`。
- 版本号 2.1.4（versionCode 2104）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.3（2026-12-26）

**猫源配置改成「一次下载、本地缓存优先、手动更新」**

- **缓存优先（启动不再联网）**：`NodeBundle.prepare(context, source, force)` —— `force=false` 时本地已有有效 bundle（`active`，且不是上次没确认的 `.pending` 半成品）直接返回，**不发任何网络请求**（以前每次启动都要先拉 `index.js.md5`、`index.config.js.md5`、`index.manifest.json` 三个文件 + 各 4 次重试，猫源 CDN 抽风时启动要等十几秒甚至报「配置取得失败」）。
- **手动更新**：`VodConfig.updateNode(config, callback)` → `NodeClient.loadConfig(source, true)` → `NodeBundle.prepare(..., force=true)` 才去拉 md5 对比，有变化才下载 `index.js`/`index.config.js` 并原子替换（`active`→`previous` 回滚目录照旧保留）。入口：点播配置弹窗（`ConfigDialog`，TV + 手机）里配置是猫源（`index.js.md5`）时多一个「更新配置」按钮，结果提示「配置已更新 / 配置已是最新 / 更新失败，继续使用本地缓存：<原因>」。
- **更新失败不毁配置**：强制更新时联网失败（md5 拉不到、下载失败、md5 校验不过）→ 保留旧缓存继续用并记 `lastUpdateError`，界面提示原因；不再把已经能用的配置弄成加载失败。
- 新增 API：`NodeRuntimeApi.Client.loadConfig(source, force)`（默认退回旧方法）、`lastLoadUpdated()`、`lastUpdateError()`；`NodeRuntime.loadConfig(source, force)`、`lastUpdated()`、`lastUpdateError()`；三套 strings 加 `config_update_node*` 文案。
- 版本号 2.1.3（versionCode 2103）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.2（2026-12-26）

**修复：TV 搜索结果页卡顿 / 点进视频卡顿；猫源配置中心二维码显示不全扫不了**

- **TV 搜索卡顿**（`leanback/.../CollectActivity`）：`PageAdapter` 由 `FragmentStatePagerAdapter` 改为 `FragmentPagerAdapter`（`BEHAVIOR_SET_USER_VISIBLE_HINT`）。原来每来一个站点结果就 `notifyDataSetChanged()`，前者会把已存在的页面 fragment 全部销毁重建（重建时 `initView` 又 `addVideo` 整页结果），N 个站点就是 O(N²) 的卡片创建 → TV 上出结果卡死、点进视频也卡。`pager.setOffscreenPageLimit(1)`；去掉了 `destroyItem/saveState/restoreState` 空实现；`CollectSiteAdapter.setSelected` 改为只刷新旧/新两项（原来 `notifyItemRangeChanged(0, size)` 每次都全列刷新）。
- **点进视频卡顿**（`leanback/.../CollectFragment.onItemClick`）：点开视频前 `mViewModel.stopSearch()`，不让剩余站点的结果继续回来往后台页面塞卡片。
- **二维码显示不全**（`ui/dialog/WebQrCodeDialog`）：① 原 `getBuilder()` 里 `setView(binding.getRoot())` 时 `binding` 还是 null（`onCreateDialog` 里 `getBuilder()` 早于 `initView()`）→ 改成 `setView(getBinding().getRoot())`；② 二维码按屏幕尺寸自适应（`min(220dp, 屏高×0.38, 屏宽×0.22)`，下限 110dp），不再被 TV 弹窗窗口高度裁掉；③ 改用 `QRCode.getThemedBitmap`（浅底深码，深色主题下对比度足够）；弹窗宽度 380→420dp（`min(420dp, 屏宽×0.5)`）。
- 版本号 2.1.2（versionCode 2102）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.1（2026-12-26）

**修复：TVBox / PY 源加载不成功、播放报 IO Unspecified / 播放地址加载失败、失败就立刻换源**

- **同集先重载一次再换源**（`VodPlaybackController.playbackError`）：非 Sabr 类错误先 `retryPlayback()` —— 同一站点同一集只重取一次播放地址（`reloadPlayback()`，复用 `VerificationRetryPolicy` 的「每集只试一次」语义），失败才走原来的 `fallbackPolicy.playbackError()`（下一条线路 → 自动搜其他站点换源）。之前一报错就直接换站，表现就是「快速切换播放源」。重置点：`reset()` / `replay()` / `selectEpisode` / `selectFlag` / `switchSource`。
- **超时放宽**（`Constant`）：`TIMEOUT_PLAY` 15s→30s（启动超时，慢源不再被判超时）、`TIMEOUT_PARSE_DEF` / `TIMEOUT_PARSE_WEB` 15s→30s（网页解析/JSON 解析）、`TIMEOUT_VOD` 30s→45s（详情/分类）、`TIMEOUT_SEARCH` 30s→45s。
- **爬虫 jar 下载重试**（`JarLoader.fetchJar`）：`Download.create(jar, ...).get()` 失败重试 3 次（间隔 0.4/0.8s），宝盒这类 jar 放 CDN 的源偶发超时不再直接「爬虫加载失败」。
- 版本号 2.1.1（versionCode 2101）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.1.0（2026-12-26）

**TV 搜索结果页改竖排、PY 站点排最后、猫源配置中心可扫码、封面修复、安装包瘦身、弹幕弹窗焦点高亮**

1. **TV 搜索结果页竖排**（`leanback/.../CollectActivity` + `activity_collect.xml`）：原来是顶部横向站点条 + 整页 ViewPager；现在左边一列站点列表（`VerticalGridView`，新 `CollectSiteAdapter`），右边是该站点的搜索结果（`ViewPager`）。遥控器上下选站点、右键进结果；结果网格最左列按左键回到站点列。
2. **搜索结果页 PY 站点排最后**：新增 `utils/SearchSites.searchable()`（可搜索站点里 `.py` 接口 / 本地 py 源 `pylocal_`、`pyprivate_` 排最后，其余保持配置顺序），TV `CollectActivity` 与手机 `CollectFragment` 都改用。
3. **TV 端猫源「配置中心 / 我的网盘」可扫码**：`WebActivity.handleAction` 在 TV（`Util.isLeanback()`）收到网页动作时，先弹新 `WebQrCodeDialog`（`dialog_web_qrcode.xml`：二维码 + 地址 + 「在电视上打开」/「取消」）；二维码就是同一个 Node 服务的网页地址，手机扫码在网页端配网盘，保存后写回同一服务、电视端自动同步；「在电视上打开」仍走原 `WebActivity`。
4. **封面解析不出（猫源部分站点）**：猫源把图片/代理地址写成内网 IP（如 `http://192.168.3.232:49762/img?u=…`），换网络/走流量时访问不到。`NodeClient.rewriteLoopback` 除了原有 `127.0.0.1:9978` 重写，新增「同端口的内网 IP/localhost → loopback」重写。
5. **安装包瘦身**：`app/build.gradle` 加 `packaging { jniLibs { useLegacyPackaging = true } }`，原生库改为压缩存储（`extractNativeLibs=true`，装包时解压）。Release 实测：手机 arm64 包 96.9MB → **56.5MB**、armv7 84.1→53.1MB（libnode.so 46.5→15.4MB、libpython3.10.so 3.4→1.2MB，叠加 CI 的 strip_other_abi 去掉另一 ABI 的 Python 资产）。
6. **TV 弹幕弹窗焦点高亮**：`adapter_danmaku_item.xml`（弹幕搜索结果条目）背景由 `shape_danmaku_card` 改 `selector_danmaku_card`（focused 亮底 + 2dp 白描边）并加 `focusable/clickable`；`dialog_danmaku_search.xml` 的「搜索」按钮同样处理；`dialog_danmaku_menu.xml` 四个按钮由 `?attr/selectableItemBackground` 换成 `selector_danmaku_card` + `focusable`。
- 版本号 2.1.0（versionCode 2100）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.0.3（2026-12-26）

**修复：猫源/TVBox 源视频「IO Unspecified」「Container Unsupported」、别的播放器能播千映不能播、失败被立刻切走**

- 根因（用本地 Windows Node 起潇洒猫源复现）：猫源（JmServer 风格，如 `hgapple.mp4?vid=…`）的视频地址**对任意 Range 请求只回 1 MB 就 EOF**，`206` + `Content-Range: bytes 0-1048575/11437521`。ExoPlayer 的 `OkHttpDataSource` 把 EOF 当文件结束 → 流在 1MB 处断 → 报 `IO Unspecified`（截在 moov/box 中间就是 `Container Unsupported`）→ 被判失败、立刻换源。ijk / mpv 等播放器遇到这种响应会自动续 Range，所以能播。
- 修 1（新增 `player/exo/ResumableDataSource.java`）：包在 `OkHttpDataSource` 外层，从 `Content-Range` 的 total（或 200 的 Content-Length）拿整份长度；`read()` 遇到 EOF 而「已读绝对位置 < 本次请求终点」时，用 `DataSpec.position = 当前位置` 重新 open（自动带 `Range: bytes=N-`）续上；`limit` 认 `dataSpec.length`（普通 206 单段请求不越界），续传立刻又 EOF 就停（不死循环），上限 4096 次。
- 修 2（`ExoMediaSourceFactory`）：`DataSource` 链改为 `OkHttpDataSource → ResumableDataSource → DefaultDataSource → ResolvingDataSource`，让续传紧贴 http 层（只有它能读响应头）。
- 修 3（`ExoPlayerEngine.handleError`）：`ERROR_CODE_IO_UNSPECIFIED`、`ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED` 与 `IO_BAD_HTTP_STATUS` 一样先走 `REFRESH`（重取一次播放地址再试，`PlayerManager.refreshAttempted` 保证只重试一次），不再立刻判死换源。
- 版本号 2.0.3（versionCode 2003）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.0.2（2026-12-26）

**针对性修复潇洒猫源（`https://xiaosage.361123.xyz/index.js.md5`）：添加时配置失败、加完后切站点「爬虫加载失败」**

- 本地用 Windows 版 Node 起真 `bootstrap.js` + 假 bridge 复现了潇洒猫源，定位到三处：
  1. **`/init` 404**：潇洒的 server 没注册 `/init`（`POST /spider/<key>/3/init` 返回 404 `{"error":"站点或接口不存在: …/init"}`）。`NodeSpider.init()` → `NodeClient.initialize()` 把 404 当异常抛出 → `SpiderLoader.createSpider` 抛 `SpiderLoadException` → 界面显示「爬虫加载失败」。**这是切站点失败的根因**。
     修：`initialize()` 与 `replayInitializations()` 把 `/init` 的 404/405/501 视为「无需初始化」（不记入 initializations）。
  2. **`index.manifest.json` 偶发 503**（CDN 回 `503 Backend.max_conn`）：`fetchOptional()` 以前只把 404/410 当「没有」，503 直接冒成「配置取得失败」。
     修：可选文件的 5xx（500/502/503/504）同样按「没有」处理。
  3. **下载**：`index.js` 4.95MB、响应是 `Transfer-Encoding: chunked`（无 Content-Length）且支持 gzip（1.86MB）。原 `Download` 路径强制 `Accept-Encoding: identity` 且拒绝非 identity 编码，chunked 无长度也走得别扭。
     修：`NodeBundle` 下载改成 OkHttp 流式（不带 Accept-Encoding → OkHttp 自动加 gzip 并解压，省 60% 流量；读超时 120s；跟随重定向；写 `.tmp` 再改名）。
- 另：`START_TIMEOUT_SECONDS` 45s → 90s（5MB 混淆 JS + 69 个站点，手机上启动比桌面慢很多）。
- 潇洒 `/config` 返回 65 个站点，`/home`、`/category`、`/detail`、`/search`、`/play` 均 200（本地实测可列出「我不是药神」等条目）；`/homeVod`、`/homeVideo`、`/support`、`/action`、`/proxy` 是 404，但那些走 `postOptional`/`postOrNull` 本来就容错。
- 版本号 2.0.2（versionCode 2002）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.0.1（2026-12-26）

**修复：猫源 js.md5 添加慢/超时、切换站点频繁「爬虫加载失败」**

- 添加猫源（index.js.md5 配置）时一直转圈 / 「配置取得失败: timeout」：
  - `NodeBundle` 下载加重试：md5 侧车、manifest、index.js、index.config.js 每步最多 4 次（间隔 0.6/1.2/2.4s，被取消立即停）；
  - 下载改单连接顺序（`threads(1)`）—— 猫源小站/CDN 的 Range 分片支持差，默认多分片经常一半分片超时导致整个下载失败；
  - 请求加浏览器 UA + `strictStatus(true)`：404/5xx 的 HTML 错误页不再被当成 index.js 写盘（以前报 MD5 mismatch 误导）。
- 切换站点频繁「爬虫加载失败」：
  - `NodeClient` 超时放宽：`/init` 不再走 15s 快客户端（首次加载整包 JS 常超 15s），`/support` `/action` 15→45s，普通请求 45→90s，`/play` `/proxy` 60→120s；
  - 熔断（连续 3 次失败后 15s 内所有请求直接抛错）不再阻断请求；
  - **读超时不再当成「运行时坏了」去 kill + 重启 Node**（原来一个慢站点会让整个 Node 重启，连带其它正常请求全失败）；只有连接被拒/进程已退出才现场重启并重试一次；
  - `NodeSpider` 的 session 由固定值改为跟随 `NodeClient` 当前 session，session 变了（配置重载/运行时重启）先自动补一次 `/init` 再调用，不再抛「Node config load was superseded」；
  - `snapshot(expectedSession)` 不再因 session 过期抛错，对齐到当前 session。
- 版本号 2.0.1（versionCode 2001）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.0.0（2026-12-26）

**重大版本：Node.js 运行时内嵌进软件本体，直接支持 JS 爬虫 / js.md5 配置**

- 新增 `:nodejs` 模块（`source/nodejs/`），把 Node.js 运行时整个编进 APK，和 1.1.4 内嵌 Python 同样的做法：
  - 原生库 `libnode.so`（arm64 48.8MB / armv7 42.6MB）、`libnodebridge.so`（JNI 桥，`node::Start`）、`libc++_shared.so` 打进 `jniLibs`；
  - `assets/nodejs/bootstrap.js` 打进 assets；`nodejs/src/main/java/com/fongmi/nodejs/` 为上游 FongMi 的 NodeClient / NodeBundle / NodeManifest / NodeSpider / NodeBridge / NodeConfigMapper / NodeRoute / NodeService / RuntimeEntry；
  - 新增 `NodeEmbedded`：替代原来 `RuntimeModule.NODEJS` 的 require / load / readAsset —— `load()` 依次 `System.loadLibrary("c++_shared"/"node"/"nodebridge")`，`extractBootstrap()` 把 bootstrap.js 落到 `files/nodejs/runtime/bootstrap-v1.js`，`require()` 按 APK zip 判断 libnode 在不在（release 包 `extractNativeLibs=false`，库留在 APK 里不落盘）。
- 接入：`settings.gradle` 加 `:nodejs`；`app/build.gradle` 依赖 `project(':nodejs')`；app 的 `NodeRuntime.client()` / `NodeService` 直接用内嵌 `com.fongmi.nodejs.RuntimeEntry`（不再 `RuntimeModule.NODEJS.entry(...)`）；`BaseLoader` 的 node 源只确认 libnode 在包里；`RuntimeModule.moduleForClass` 不再把 `com.fongmi.nodejs.*` 分派到外部模块。
- 打包：`AbiApkPackaging` 不再排除 `libnode.so`（之前为避免误打外部模块才排的）；`scripts/strip_other_abi.py` 的 zipalign 改 `-P 16`（libnode.so 的 p_align 是 16KB，对齐 Android 15 的 16KB 页要求）。
- 体积：手机 arm64 包 96.9MB（1.4.1 的 48.1MB + libnode 48.8MB）、armv7 84.1MB（41.9MB + 42.6MB）；**只打 arm64-v8a / armeabi-v7a**（与 splits 一致）。
- 现在填 `.../index.js.md5` 的 JS 配置（FongMi Node 插件格式）可以直接加载，`node:` 开头的 JS 爬虫源也能直接用，不需要再装 `com.fongmi.runtime.nodejs` 模块 APK。
- 版本号 2.0.0（versionCode 2000）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.4.1（2026-12-25）

**修复：手机版 PY 资源管理与弹幕设置面板「卡片要点两次才生效」**

- 根因：这些卡片为遥控器设了 `android:focusableInTouchMode="true"`，触摸模式下第一下只把焦点给卡片、第二下才触发点击。
- 修（`utils/Util.java` 新增 `oneTapClicks(root, skipIds...)`：把可点击控件的 `focusableInTouchMode` 关掉，递归处理子视图）：
  - `DanmakuSettingDialog` 打开时调用，**跳过 `enableRow`（启用弹幕行）**；颜色点、接口行在代码里也按手机端关闭 touch-mode 焦点；
  - `PySourceDialog` 打开时调用，**跳过 `remove`（移除按钮）与列表本身**。
  - 只在 `Util.isMobile()` 时生效，**TV（leanback）行为完全不变**。
- 验证（模拟器 mobile debug）：单击「Test all」直接出结果、单击「Danmaku setting」直接开面板、单击「帧率」60→90、单击 Add 直接弹输入框。

**修复：弹幕接口编号重复（几条都显示「接口 2」）**

- 根因：`addApi` 把「接口 N」当名字存进 `danmaku_api_list`，删一条再加一条时 N 按当时的 `size()+1` 算 → 撞名。
- 修（`setting/DanmakuSetting.java`）：自动编号名不再落盘（`normalizeName` 把「接口 N」归一为空，旧数据也一并修正），显示时按当前位置重新编号 `接口 1 / 接口 2 / …`。
- 验证：旧数据里两条都是「接口 2」→ 面板显示「接口 1 · …」「接口 2 · …」。

**优化：弹幕协议兼容（多种格式 + B 站分段二进制）**

- `danmaku/DanmakuParser.java`：
  - 新增 `parseBytes(byte[])`：自动识别 gzip 包裹；先按 B 站 seg.so protobuf 解析（`DmSegMobileReply.elems`，字段 progress(ms)/mode/fontsize/color/content，手写 wire-format，不依赖 proto 生成类），解不出再按 UTF-8 文本走 XML / JSON / TXT。
  - JSON 字段别名扩充：`time/t/progress`、`mode/type`、`color/c`、`size/fontsize/s`、`text/content/msg/body/m`；`progress` 按毫秒量级自动区分。
  - 颜色支持 `#RRGGBB`、`0xRRGGBB`、十进制。
- `danmaku/DanmakuApi.java`：下载改走 `fetchBytes()`（带 Referer），`load()` / `loadDandan()` 都交给 `parseBytes`。
- 版本号 1.4.1（versionCode 1401）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.4.0（2026-12-25）

**修复：手机版弹幕「弹幕已加载：0 条」（搜到了源但下不到/解析不出弹幕）**

- 用户反馈：手机版仍无弹幕，提示变成「弹幕已加载：0 条」——说明搜索有结果，是**下载或解析**出 0 条。
- 修（`danmaku/DanmakuApi.java`）：
  - 新增 `pickAndLoad(candidates)`：逐条候选源（最多 10 条）调 `load()`，返回第一个非空结果；两端 `autoLoadDanmaku` 改用，不再只看 `list.get(0)`（第一条源失效/空弹幕就永远 0 条）。
  - `load()` 里 http 下载改走自己的 `fetch()`：非 2xx 直接抛错（原来 `OkHttp.string` 吞异常返回空串，错误被掩成「0 条」）。
  - `parseList()` 放宽搜索响应解析：`[{name,url|link|file|src}]`、纯字符串数组、`{data|list|danmaku|comments|result:[...]}`、`{data:{list|comments:[...]}}` 都吃；相对 URL 按搜索接口地址补全（`absolute()`）；非 URL 的 id 字段不误当地址。
  - `search()` 汇总多个片名变体的候选并去重：原名 + 去掉「No.1 / 热播#1 / 1.」这类榜单前缀的名字（用户截图片名带 `No.1` 前缀），每种都用「先片名后集数」搜。
- 修（`danmaku/DanmakuParser.java`）：
  - JSON 解析补上弹弹Play 官方 `{cid,p,m}` 格式（`p`=「秒,模式,字号,颜色,…」）；
  - 包裹字段扩展 `comments/data/danmaku/danmakus/list/result/items` 及 `data.comments` 等嵌套。
- 修（两端 `VideoActivity`）：搜到候选但一条都下不到时**不清空 key 也不拉黑**（等下次 READY/detail 重试）；只有「一个源都没有」才记失败 key。
- 版本号 1.4.0（versionCode 1400）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.10（2026-12-25）

**修复：手机版仍无弹幕（TV 有）——搜索顺序与 TV 实际生效行为对齐**

- 用户补充：两端一直都没填过弹幕接口，资源本身自带弹幕，靠自动采集。回看 TV 端的实际行为：TV 首次 `STATE_READY` 时 `mHistory` 常还没到 → `episode` 是空串 → 实际是**只按片名**调 `DanmakuApi.search(name, "")`，能搜到；手机端 `mHistory` 先到，`episode` 是「更新至12集」这类备注 → 带集数去搜被接口筛空。
- 1.3.9 把顺序改成了「先带清洗后的集数、没有才退回片名」，方向反了（接口对 episode 要求严格，带集数经常直接空）。本次改为**先只按片名搜，搜不到再带集数试一次**（`DanmakuApi.search()`），与 TV 实际生效的调用完全一致，手机/电视共用。
- 版本号 1.3.10（versionCode 1310）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.9（2026-12-25）

**修复：手机版同片源依旧没弹幕（TV 版有），对比 1.2.1 初版弹幕 + 上游实现后定位**

- 对比结论：1.2.1 初版和现在的 `autoLoadDanmaku` 大框架没变（`STATE_READY → DanmakuApi.search(name, episode)`），真正的差别有三处：
  1. 集数来源：两端一直用 `mHistory.getVodRemarks()`（「更新至12集」这种整句）；上游（FongMi `VodPlaybackMedia.searchDanmaku`）用的是 **`history.getVodName()` + `episode.getName()`**。
  2. 上游搜索前先 `Trans.t2s(name/episode)` 繁转简；我们没做。
  3. 上游候选接口是「用户接口 → 配置 danmaku」，我们这里是**互斥**的：只要 `danmaku_api_list` 非空就不再读配置里的 `danmaku` 字段 —— 设备上残留一个失效接口（或占位地址）就把配置里可用的接口彻底挡住，正好解释「TV 有、手机没有」。
- 修（`mobile/.../VideoActivity.java`）：
  - 集数优先取**真正在播那一集的名字** `VodPlaybackInfo.get().episodeName()`，空了才退回 `mHistory.getVodRemarks()`；片名同理（intent name → history.vodName → VodPlaybackInfo.title）。
  - 去重 key 由 `vodId.hashCode()` 改成 `片名|集数` 字符串；搜不到/异常/服务未就绪时记录 `mDanmakuFailedKey` 并清 key，等集数或片名变化再自动重试（原来一旦 READY 那次搜空就永久不再搜）。
  - `renderDetail` / `renderHistory` / `renderPlaybackMetadata` 三个回调都补 `autoLoadDanmaku(false)`：集数、片名到位后自动再搜一次。
- 修（`danmaku/DanmakuApi.java`）：
  - `collectApis()` 改为**合并**：用户接口列表 + 旧单条接口 + 配置 `danmaku` 字段，按序去重，并跳过 `example.com` 占位地址；删掉互斥的 `resolveApi()`。
  - 搜索前 `Trans.t2s()` 繁转简（片名 + 集数），与上游一致。
- 版本号 1.3.9（versionCode 1309）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.8（2026-12-25）

**修复：在线更新卡片内容太长、按钮被顶出屏幕**

- 根因：1.3.7 把整篇 CHANGELOG 当 Release 正文，客户端把每一行都塞进「发现新版本」卡片 → 卡片高过屏幕、不能滚，「忽略 / 下载新版本」两个按钮看不到。
- 修：Release 正文只生成每段加粗的概要一句（最多 6 条、每条截断 64 字，`scripts/release_notes.py`，编号 `1. 2. 3.`）；`VersionUpdater.notes()` 同样只取加粗概要行并清洗 markdown 记号（`cleanNote`）；`VersionUpdateDialog` 改成 `1. 2. 3.` 编号列表、去掉 ScrollView，说明限 12 行、超长省略，按钮永远在屏内。线上 v1.3.7 Release 正文也已改成 4 条编号概要。
- 版本号 1.3.8（versionCode 1308）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.7（2026-12-25）

**修复：手机版同一个视频弹幕找不到，而 TV 版正常（都没填弹幕接口、自动采集）**

- 根因：两端 `autoLoadDanmaku` 取集数的方式一样（`mHistory.getVodRemarks()`），但时机不同：TV 首次 `STATE_READY` 时 `mHistory` 常常还没到，`episode` 是空串 → 只按片名搜，能搜到；手机端 `mHistory` 先到，`episode` 是「更新至12集」这类备注整句 → 接口按 `episode` 过滤就把结果全筛掉，于是弹「没有找到当前视频的弹幕源」。
- 修（`danmaku/DanmakuApi.java`）：`search()` 先用清洗过的集数搜（`cleanEpisode`：只留 ≤6 字、且不含 更新/完结/共/全集/正片/预告/花絮/HD/BD 等字样的干净集数，否则当空），搜不到再退回只按片名搜一次。两端共用这一条路径，行为一致。

**弹幕设置面板新增「检测」按钮（联网测接口是否真通）**

- `view_danmaku_setting_panel.xml` 的搜索接口区改成两行：标题一行，「检测 / 添加」两个按钮各占半行（原来三个按钮挤一行，窄面板里「添加」被挤出屏幕）。TV 可 focus、可遥控 OK。
- 点「检测」：逐条用用户填写的接口查一次（片名优先用最近一次自动加载弹幕时的真实片名/集数，没播过才退回样例），显示「正常 · 名称 → N 个结果，M 条弹幕」/「无结果」/「失败 · 名称：原因」；最后再走一遍真正的自动采集路径（搜索接口 → 弹弹Play 兜底）并显示「自动采集：搜到 N 个源，共 M 条弹幕」或「自动采集没搜到这个片名的弹幕」。
- 新增 `DanmakuApi.searchApi(api, name, episode)` 供逐条检测；`DanmakuSetting.putLastQuery/getLastName/getLastEpisode` 记录并读取最近一次查询词。

**修复：手机网页端推送「弹幕接口」写不进 TV（补回执 + 打开着的面板自动刷新）**

- `server/process/Action.java`：`do=danmaku_api` 从异步 fire-and-forget 改成同步回执：缺 url / 非 http(s) 返回 400 并带原因（网页端能提示失败）；重复地址返回 `DUPLICATE`；成功写入返回 `OK`，并照旧 Toast「已收到手机推送的弹幕接口」。
- `DanmakuSetting` 加接口列表变化监听（`addListener/removeListener`，增接口时通知）；`DanmakuSettingDialog` 注册该监听，面板开着时被网页推送也能立刻刷新出新的接口行。

**在线版本更新：更新说明改回中文正文并支持滚动**

- 根因：1.3.5/1.3.6 起 Release 正文只留 GitHub 自动生成的 `**Full Changelog**: …`（没有中文说明），卡片里就只剩那串英文字母。
- 修：新增 `scripts/release_notes.py`，Release 工作流改成 `body_path` 由脚本从 `CHANGELOG.md` 该版本段落生成正文（`generate_release_notes: false`）；`VersionUpdater.notes()` 丢掉含 `Full Changelog` 的行并去掉 `#` / `-` / `**` 等 markdown 记号；`VersionUpdateDialog` 把说明包进 `ScrollView` 并限制最大高度 45% 屏高，长说明可滚。
- 版本号 1.3.7（versionCode 1307）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.6（2026-12-25）

**修复：TV 版 PY 资源管理弹窗里「移除」按钮遥控器右键选不中**

- 现象：遥控器在条目上按右键，焦点卡在条目上出不去，只能按 OK 进移动模式，删不掉单条。
- 根因：条目根容器（`item_py_source.xml` 的 `LinearLayoutCompat`）是整行宽的可聚焦视图，「Remove」按钮在它范围之内；Android 的 `FocusFinder` 找右侧焦点时看的是几何位置，按钮在条目容器内部、中心不在条目右侧，因此右键永远找不到它。
- 修（`ui/dialog/PySourceDialog.java` 的 `FileAdapter.onBindViewHolder`）：条目根容器 `OnKeyListener` 里拦 `KEYCODE_DPAD_RIGHT` → `holder.binding.remove.requestFocus()`；「Remove」按钮拦 `KEYCODE_DPAD_LEFT` → 焦点回条目。其余按键（OK 进/出移动模式、上下换位）不变。

**修复：手机版同一个视频能出弹幕的是 TV 版，手机版弹幕 0 条**

- 根因：手机端 `autoLoadDanmaku` 用 `mHistoryKeyChanged()` 去重，而该方法在 `mHistory == null` 时直接返回 false → 自动加载永远被短路（TV 端同一处用 `name.hashCode()` 兜底，所以 TV 正常）。详情接口慢、从推送链接/历史直达播放、或 `PLAYER READY` 早于 `renderDetail` 时 `mHistory` 就是 null。
- 修（`mobile/.../VideoActivity.java`）：去掉 `mHistoryKeyChanged()`，改为与 TV 端一致 —— `long id = mHistory == null || mHistory.getVodId() == null ? name.hashCode() : mHistory.getVodId().hashCode(); if (id == mDanmakuPlaybackId) return; mDanmakuPlaybackId = id;`；片名为空才直接返回。
- 版本号 1.3.6（versionCode 1306）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.5（2026-12-25）

**手机版 PY 资源管理弹窗缩小**：宽度由铺满屏宽改为 `min(屏宽 × 86%, 400dp)`（TV 端仍铺满）。

**全部弹窗统一透明玻璃样式**（按《PY资源管理弹窗·透明玻璃版设计说明》V4）：

- 新增 `ui/GlassUi.java`：弹窗根容器统一通透变换（ColorMatrix 对比 1.14 / 饱和 1.32，子控件一起处理无晒差）；玻璃底板 #B3262632 + 2dp 白色 28% 外框高光 + 24dp 圆角；深浅模式自适应（浅色模式 #D9EEF0F4 浅底）。
- 新增 `ui/dialog/GlassAlertBuilder.java`（继承 MaterialAlertDialogBuilder）：create() 自动套玻璃底 + Android 12+ 背景模糊 + dim 0.45 + 通透变换；18 个文件里 `new MaterialAlertDialogBuilder(...)` 全部替换。
- `BaseBottomSheetDialog` / `BaseSideSheetDialog` 的 sheet 也换玻璃底 + 模糊；弹幕设置/弹幕菜单/版本卡片的 `shape_danmaku_frost`、`shape_py_dialog_bg` 参数对齐玻璃稿并加通透变换。
- 版本号 1.3.5（versionCode 1305）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.4（2026-12-24）

**修复：弹幕加载中切剧集/返回 → 偶发崩溃（NullPointerException）**

- 崩溃：`Attempt to read from field 'PlayerManager PlaybackService.player' on a null object reference in method 'void xwew.run()'`。
- 反混淆（1.3.3 mapping）：`xwew` = `VideoActivity$$ExternalSyntheticLambda47` = `VideoActivity.lambda$onDanmakuPicked$43`，崩在 `mDanmakuView.seek(player().getPosition())` → `PlaybackActivity.player()` 里 `mService.player()`。
- 根因：弹幕加载是后台线程（搜片名 → 下载解析 → runOnUiThread 回调），期间切剧集/退出播放页后 `mService` 已为 null，回调里调 `player()` 直接 NPE。
- 修（手机 + TV 两端 VideoActivity）：新增 `danmakuPosition()`（Activity 结束或 service 为 null 时返回 0）与 `canApplyDanmaku()` 守卫，`autoLoadDanmaku`/`onDanmakuPicked`/「弹幕未找到」回调都先过守卫；`syncDanmakuPosition()` 空值判断改为 `service() == null`；`DanmakuSearchDialog` 搜索回调改用 `App.post` + binding/adapter 判空。
- 版本号 1.3.4（versionCode 1304）；SDK 口径不变 compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.3（2026-12-24）

**致命崩溃修复：TV 端 PY 源导入选完文件点「确定」直接闪退**

- 崩溃：`android.os.FileUriExposedException: file:///storage/emulated/0/…py exposed beyond app through ClipData.Item.getUri()`（`Activity.finish → Intent.prepareToLeaveProcess → StrictMode.onFileUriExposed`）。
- 根因：`FileActivity` 的 `confirmSelection()` / 单选返回把 `Uri.fromFile()` 塞进了返回 Intent（`setData` + `ClipData`），Android N+ 在 finish 时判定 `file://` 跨进程暴露直接抛异常（1.3.1 修好「确定」焦点按钮后走通了这条路径才暴露）。
- 修：`FileChooser.toShareUri(File)` 用 FileProvider 生成 `content://` URI（不在 FileProvider 根目录的先拷 cache）；TV/手机两端 `FileActivity` 的返回全部改为 `toShareUri` + `FLAG_GRANT_READ_URI_PERMISSION`；消费方（`FileChooser.getUris → PySourceManager.importUri` 等）本来就吃 `content://`。
- 模拟器实测：勾选文件 → 按 ↑ 到 OK → 确认 → 正常回到 SettingActivity、PY 列表出现导入项，logcat 无 FileUriExposed / FATAL。版本号 1.3.3（versionCode 1303）。

## 1.3.2（2026-12-24）

**下载进度文案回退修正**：1.3.1 误把「正在下载 %d%%」的百分比一起去掉了。本次恢复：

- 状态行重新显示「正在下载 45%」（`version_downloading` 带 `%d%%`，en/zh/tw 三语都回滚到带百分比），`setProgress(int)` 用 `getString(R.string.version_downloading, percent)`，进度数字照常更新。
- 只有「下载新版本」按钮改成不带数字的固定文案：新增 `version_downloading_btn`（Downloading… / 正在下载 / 正在下載）。

## 1.3.1（2026-12-24）

**修复 TV 选 PY 文件后点不到「确定」**：`FileActivity.dispatchKeyEvent` 拦 DPAD_UP/DPAD_DOWN —— 焦点在列表第一项按 ↑ 直接给 `confirm`（原来 `VerticalGridView` 吃掉方向键，永远走不到顶部确定），`confirm` 上按 ↓ 回列表；判断改用 `getFocusedChild()` 的 adapter 位置（`getSelectedPosition()==0` 不可靠）。

**有新版时设置页版本行红点提示**：`VersionUpdater.checkSilently()`（30 分钟节流，不打扰）+ `Prefers("version_latest")` + `hasUpdate()` + `VersionDotEvent`；两端版本行加 `versionDot` 红点（`shape_red_dot`），进设置页/收到事件就刷新；忽略过的版本不算、无新版自动灭。

**下载中文案去掉百分比**：「正在下载 %d%%」→「正在下载」（en Downloading… / tw 正在下載），`setProgress` 不再传数字。版本号 1.3.1（versionCode 1301）。

## 1.3.0（2026-12-24）

**性能优化（识别/加载更流畅）**

- `RuntimeModule.refresh()` 加 5 秒节流：`App.onActivityResumed` 不再每次切页都对 8 个模块做 PackageManager IPC 查询，且改为 `handler.post` 延后执行。
- `Trans` 繁简转换加结果缓存（上限 4096 条），站点名/分类名不再反复遍历转换。
- `VodConfig.initSite` 站点去重由 `stream().distinct()`（每次都 `Objects.hash`）改 `LinkedHashMap.putIfAbsent` 一遍过。
- `SiteViewModel` 首页内容 15 秒短缓存（同一站点重复进首页不重发请求，手动刷新不走缓存）。

**TV 关于页正文可连续滚动**

- `activity_about_text.xml`：ScrollView 可聚焦、content 不抢焦点（去掉 textIsSelectable）；`AboutTextActivity` TV 进入默认聚焦滚动容器，上下键每次滚半屏（能滚就滚，到顶/底交回系统）。隐私政策 / 免责声明 / GPL-3.0 长文都能一路滚到底。

**手机扫码「推送」页新增弹幕接口配置推送**

- `index.html` Push 面板下部新增「弹幕接口」输入框 + 推送按钮（`danmaku_api_url` / `pushDanmakuApi()`），三语 i18n 补齐。
- 新端点 `POST /action` `do=danmaku_api&url=...`（Action.onDanmakuApi）：校验 http/https、去重后 `DanmakuSetting.addApi()` 写入电视端弹幕搜索接口列表并 Toast 提示。
- 版本号 1.3.0（versionCode 1300）。

## 1.2.10（2026-12-24）

**TV 弹幕设置面板焦点链修复**：显式写死纵向 `nextFocus` 链（reset ↓ enableRow ↓ colorModeText ↓ 色点 ↓ textSizeSeek…areaSeek ↓ fpsRow ↓ followRow ↓ autoRow ↓ apiAdd），并补反向 `nextFocusUp`；reset 加 `nextFocusDown/Left → enableRow`。之前 reset 按 ↓ 跳不过去、要按右键绕的问题解决。

**TV「关于」页遥控可选 + 整块高亮**：四个按钮（隐私政策/免责声明/开源许可/进仓库）补 `focusableInTouchMode`、背景换 `selector_danmaku_card`（焦点亮底+白描边）；进入页面默认聚焦第一个按钮 `privacyRow`。

## 1.2.9（2026-12-24）

**TV 弹幕设置卡片选中项整块背景高亮**（设置页里和播放页弹幕卡片打开的面板都生效）：

- 新增 `selector_danmaku_card` + `shape_danmaku_card_focused`（焦点亮底 #66FFFFFF + 2dp 白描边，圆角 16dp，与设置页其它 `selector_item` 一致）。
- `view_danmaku_setting_panel.xml` 全部交互项改整块高亮 + 可聚焦：Reset、启用弹幕行、颜色模式、帧率行、跟随倍速行、自动搜索行、添加接口、5 条 HeartSeekBar 横线；色点可聚焦（焦点 3dp 白粗圈）。
- 内部 `enableSwitch/followSwitch/autoSwitch` 改 `focusable=false` 不抢焦点，整行为选中单元；帧率/跟随倍速改为整行点击；API 列表行也整块高亮。
- `DanmakuSettingDialog` 打开时 TV 默认焦点在「启用弹幕」行，一进来就可见整块高亮。

**在线版本刷新卡片复核**：忽略/下载两按钮 1.2.8 已是 `selector_dialog_button` 焦点高亮 + 默认聚焦下载，本次确认不变。

## 1.2.8（2026-12-24）

**TV 版本更新卡片可遥控选中**：`VersionUpdateDialog` 两个按钮加 focusable + `selector_dialog_button` 焦点高亮（亮底+白描边），弹窗默认聚焦「下载新版本」。

**TV 播放页上下键控制卡片**：`shape_controller` 改磨砂半透底 + 白亮边；`shape_chip_focused` 亮底 + 2dp 白描边、文字焦点变黄，遥控器能看出当前选中项。

**仓库自动化整改**：`scripts/sync_version.py`（build.gradle 真源同步 HANDOFF/README，`--check` CI 门禁）；`scripts/rename_release_apks.py`（APK 统一英文名 + SHA256SUMS 同批生成）；build-check/release workflow 升级（SDK37、版本门禁、自动回写）；v1.2.7 校验清单/说明对齐英文名并补传附件；`git filter-repo` 瘦身 `.git` 153MB→53MB，强推 main 与 tags。

## 1.2.7（2026-12-24）

**弹幕设置弹窗放大**：横屏/电视 宽 min(420dp, 屏宽 42%)、高 86%；竖屏 高 72%。

**TV 遥控器可调弹幕滑块**：`HeartSeekBar` 加 `onKeyDown`（DPAD 左右键每次 ±5% 量程、确认键 +1 step、焦点态白圈高亮）；修 TV 播放设置焦点链（output → danmaku → subtitleServices，之前 danmaku 行被跳过）。

**TV 桌面图标生效**：`AppIconSwitcher` 改用真实系统 `PackageManager`（`getBaseContext().getPackageManager()`），不再走 TVBus 的 `Hook`（其 `setComponentEnabledSetting` 是空实现）。

**在线检测/下载优化**：API 请求带 UA/Accept + 重试 3 次；下载走独立 OkHttpClient（连接 15s/读写 60s）+ `threads(4)` 四线程分片；直连 + 4 个 GitHub 加速镜像并发探活按耗时排序；失败自动换线（最多 3 条）、sha256 digest 校验、已有完整文件复用。

## 1.2.6（2026-12-24）

**仓库合规整改（P0）**

- 根目录新增 `LICENSE.md`（GPL-3.0 全文）。
- `docs/HANDOFF.md` 重写：删掉明文签名密码/alias 与本机硬编码路径，补 `JAVA_HOME`/`ANDROID_HOME`、`strip_other_abi.py` 用法、发版流程。
- 删 `source/.github/FUNDING.yml`；重写 `source/README.md`（去上游导流）；新增 `source/local.properties.example`。
- 根 `README.md` 顶部加「上游来源与二改声明」；App 关于页加一行上游来源说明（`about_source`）。

**仓库整洁（P1）**

- `source/PORT_NOTES.md` → `docs/archive/PORT_NOTES-oktv-mpv.md`。
- 删 `runtimeCatalog` 占位与 manifest meta-data；删未 include 的 `nodejs/thunder/quickjs/runtime/newpipe/website`、`other/tools/{bfg.jar,cleaner.bat}`、`source/.github/workflows/pages.yml`。
- 重写 `.gitignore`（不误伤 `gradle-wrapper.properties`），`source/gradle.properties` 入库。

**工程质量（P2）**

- 新增 `.github/workflows/build-check.yml`（双 flavor Debug 构建门禁）、`.github/workflows/release.yml`（tag 触发）、`scripts/sync_disclaimer.py`。
- Issue 模板移到根 `.github/ISSUE_TEMPLATE/` 并改成本仓库链接；仓库 Issues 已打开。

**设置页 / 关于页**

- 设置页只留「版本」「关于」两行：外面的「免责声明」「开源许可（GPL-3.0）」两行移除。
- 关于页四个按钮：隐私政策说明 / 免责声明 / 开源许可（GPL-3.0）/ 进入仓库查看；开源许可点进只读正文页展示 `assets/license.md`。
- 版本号 1.2.6（versionCode 1206）。

## 1.2.5（2026-12-24）

**新增「关于」页**：设置页最下栏（版本行下面）加「关于」入口（手机 `fragment_setting.xml` / 电视 `activity_setting.xml` 各加一行 `about`），点进 `AboutActivity`：

- 顶部：应用名 + 当前版本号。
- 按钮一「隐私政策说明」→ `AboutTextActivity` 只读正文页：不收集、不保存任何账号密码 / 数据只存在本机 / 联网用途 / 用到的权限 / 未成年人保护 / 说明更新；文案在 `assets/about_privacy.txt`。
- 按钮二「免责声明」→ `AboutTextActivity` 展示仓库 `DISCLAIMER.md` 原文（`##` 标题转【】）；文案在 `assets/about_disclaimer.txt`。
- 按钮三「进入仓库查看」→ 系统浏览器打开 `https://github.com/JTYAD/qianying-tv`。
- 版本号 1.2.5（versionCode 1205）。

## 1.2.4（2026-12-24）

**磨砂透明底**：弹幕设置面板与播放页弹幕卡片菜单（`DanmakuSettingDialog` / `DanmakuMenuDialog`）改用 `shape_danmaku_frost`（半透灰蓝 + 白边 + 20dp 圆角），Android 12+ 加 `setBackgroundBlurRadius(24dp)`。

**滑块改回横线 + 小爱心**：重写 `HeartSeekBar` —— 一条贯穿面板的细横线（已选段粉色）+ 线上 22dp 小爱心，按住爱心左右滑（或直接点横线任意位置）调值；字号/行距/透明度/速度/显示区域 5 行恢复「标签+数值」一行 + 下方横线的排布。

**弹幕接口：自动开关 + 多条自定义搜索接口**：新增「自动搜索」开关（开 = 搜索接口优先 + 弹弹Play 兜底；关 = 只用填写的接口）；新增「弹幕搜索接口」列表，可添加多条、点改、长按删（存 Prefers `danmaku_api_list`）；旧的单条接口自动迁移；`DanmakuApi.search()` 按列表逐个试。

**修复弹幕关闭失效**：`bindEnable()` 以前只给整行设点击，`enableSwitch` 自己消费点击不落盘 → `danmaku_enabled` 一直是旧值。改为监听 `enableSwitch` 的 `OnCheckedChangeListener` 写 Prefers。

**点击版本号刷新版本**：新增 `VersionUpdater` + `VersionUpdateDialog` —— 读 GitHub `JTYAD/qianying-tv` Releases（仓库已改公开），无更新提示已是最新；有更新弹卡片（新版本号 + 更新内容 + 忽略/下载新版本），下载走 `Download` 到 `cache/version/` 后调系统安装器。手机/电视设置页版本行都接上。

## 1.2.3（2026-12-23）

**修复弹幕显示区域失效 + 弹幕重叠**

- 根因：`DanmakuView` 算出的 `topArea` 从未被用，滚动弹幕按 `start % 12` 取模乱塞行、能画到屏幕外；`drawFixed` 也忽略 `topArea`；同一轨道两条弹幕叠着画。
- 修：真正的轨道分配——可用轨道数 = `clamp(topArea / lineHeight, 1, 12)`，显示区域百分比直接决定轨道数；`tracks[]` 记录每条轨道当前那条，必须等它尾巴离开右边缘 28dp 才放下一条；放不下的进 `pending` 队列等下一帧；顶部/底部固定弹幕也限制在各自区域内。

**滑块改「小爱心」：长按左右滑动调节**

- 新增 `ui/custom/HeartSeekBar.java`（26dp 迷你爱心，长按 0.3s 进入拖动、拖动放大高亮+震动反馈、单击 +1 步）。
- 弹幕设置面板 5 个 Material Slider（字号/行距/透明度/速度/显示区域）全部换成小爱心，面板高度压到一屏内。

**去掉弹幕接口的服务类型选择（内置自动）**

- 界面删掉「弹幕接口（自动/搜索接口/弹弹Play v2/LogVar 兼容）」那一行，只留 Search API URL 与 Custom name。
- `DanmakuApi.search()` 内置顺序：搜索接口（用户填的，或配置里 danmaku）→ 拿不到结果自动回落弹弹Play v2；删 `searchLogvar`。
- `DanmakuSetting` 删 `SERVICE_*`、`getService/putService/serviceName`。
- 版本号 1.2.3（versionCode 1203）。

## 1.2.2（2026-12-23）

**修复：弹幕接口填写点击即崩溃**

- 根因：`DanmakuSettingDialog` 里 `new InputDialog().title(R.string.danmaku_api)`，`InputDialog.title(int)` 在未 attach 的 Fragment 上调 `getString()` → `IllegalStateException: Fragment not attached to a context`，点「Search API URL」/「Custom name」必崩。
- 修：`InputDialog` 的标题只存资源 id，改到 `onCreateDialog()`（已 attach）里取字符串；弹幕设置改走 `openInput(...)`；回调补 `binding != null` 守卫。

**弹幕设置界面重排**

- 竖屏贴底浮层（宽铺满、高 60%），横屏/电视改**右下角小面板**（宽 300dp、高 78%），不再铺满屏幕；旋转后自动跟随。
- 内容整条包进 `NestedScrollView`，可上下滑动，滚动条常显；标题行固定，右侧「重置」一键恢复默认并刷新控件。
- 可点行统一圆角卡片高度与内边距，接口行改左标签右值单行；滑块统一 32dp/thumb 7dp/track 4dp；9 个色点统一 19dp 全部放得下。
- 版本号 1.2.2（versionCode 1202）。

## 1.2.1（2026-12-23）

**弹幕功能补齐（上游 5.9.4 只有空壳）**

- 设置 → 播放设置 → 「弹幕设置」：启用弹幕开关、弹幕颜色（色点 + 默认/随机/固定/渐变色）、字号/行距/透明度/速度/显示区域滑块、帧率、跟随倍速、弹幕接口（自动 / 搜索接口 / 弹弹Play v2 / LogVar 兼容）+ 自定义接口地址与名称。
- 播放界面弹幕按钮：关闭/启用弹幕、重新加载弹幕、搜索弹幕（片名+集数）、弹幕设置；手机电视都接上。
- 自研弹幕渲染层 `DanmakuView`（滚动/顶部/底部，随机/固定/渐变颜色，跟随倍速），解析 B站 XML / 逐行 TXT / 弹弹Play JSON。
- 识别当前播放视频（片名 + 集数）自动搜弹幕并加载，切集自动重搜，播放位置/倍速实时同步。

## 1.2.0（2026-12-23）

**安装包精简：99 MB → 48 MB（arm64）**

- **删掉废弃的 MPV/FFmpeg 库（-24.8 MB）**：1.1.1 起引擎固定 Exo，libmpv.aar 里的 libmpv/libavcodec/libavformat 等从不加载。删除 libmpv.aar、player/mpv 代码、MpvConfDialog、assets/mpv、相关布局；设置页去掉 MPV 配置行与 GPU-next/Vulkan 两行；PlayerEngineFactory.isMpv 恒 false。
- **只保留本 ABI 的 Python 资产（-25 MB）**：新增 `scripts/strip_other_abi.py`，构建后删掉非本 ABI 的 assets/python/<abi>，再 zipalign -P 4 + apksigner 重签（证书不变，可覆盖升级）。
- **不再发 x86_64 包**：ABI splits 只留 arm64-v8a / armeabi-v7a（x86_64 仅供模拟器，需要时临时加回）。
- 版本号 1.2.0（versionCode 1200）。

## 1.1.9（2026-12-23）

**修复 1.1.8 崩溃（Fragment not attached to a context）**
- 根因：Py 资源管理点「检测解析」后，后台跑完回主线程调 `updateSummary()` → `getString()` → `Fragment.requireContext()`，此时对话框已被关掉 → `IllegalStateException` 崩溃重启。
- 修：异步回调里不再使用 Fragment 上下文，文案/颜色改走 `App` / `ResUtil`；回调加 `isAdded()` / `binding == null` 守卫；新增 `onDestroyView()` 释放 binding/adapter；设置页导入回调也换成 `ResUtil.getString`。

**检测解析简化**
- 不再启动 Python、不再联网，改成本地静态检查：文件存在/非空/可读、含 `class Spider`、含 `homeContent`。
- 列表每行显示「正常 / 有问题」，下方汇总「正常 N 个，有问题 M 个」，有问题时带具体原因。

## 1.1.8（2026-12-22）

**新增：PY 资源管理「隐私分组」**
- 长按设置页「PY 资源管理」进入 PY 隐私分组（普通点击仍是普通组）；手机/电视都支持。
- 隐私组目录 `files/py_private`（不落到 TV/py）；组内同样支持「导入 PY（多选）」「检测解析（全部源 + 报告）」「移除单条」「拖动/遥控器排序」。
- 隐私组顶部有「启用隐私分组」开关：启用 → 隐私源进入首页站点列表可点选播放；关闭 → 不入站点列表。状态存 Prefers，切换即时刷新。

## 1.1.7（2026-12-22）

**TV 版：修图标库点了没反应**
- 根因：TV 桌面读的是 `android:banner`（320×180 横图），6 个 `activity-alias` 之前只设了 `icon`，banner 还挂在 application 上（FongMi/TV 原版立方体图）。
- 修：5 套图标各生成一张 banner，5 个 alias 各挂自己的 banner，application banner 换全息黑；`AppIconDialog` 的通知同时支持 Activity（TV 设置页图标名点完即时刷新）。

**TV 版：PY 资源管理可选单个源、可移除、遥控器上下移动排序**
- 条目整行可聚焦（加焦点高亮）；遥控器 OK 选中某条进入移动模式（高亮），上下键换位，再按 OK 保存顺序；「移除」按钮仍可确认删除单条。
- 触摸模式不变：长按拖动排序；点条目不会误进移动模式。

## 1.1.6（2026-12-21）

**PY 资源管理：磨砂透明背景**
- 对话框改成透明窗口 + 半透灰底 + 亮边 + 圆角，Android 12+ 叠系统模糊；列表项半透明底并加选中高亮。文字改成纯白，对比度更清楚。

**PY 源长按拖动排序**
- 列表换成 RecyclerView + ItemTouchHelper：长按条目上下拖动自由排序，松手保存顺序到 Prefers（`py_source_order`），站点列表按新顺序生效。
- 条目左侧加拖动把手，底部加「长按条目拖动即可自由排序」提示；排序不改文件名，站点 key / 历史收藏不受影响。

## 1.1.5（2026-12-21）

**TV 版历史页按钮**
- 历史页顶部按钮文案「一键清空」改为「清空」，功能不变（第一次点进入删除模式可单个删，再点一次确认后全清）。

**本地 PY 源 → PY 资源管理**
- 设置页入口与对话框标题改名为「PY 资源管理」。

**导入 / 检测按钮样式**
- 「导入 PY」「检测解析」改成浅底色 + 细描边胶囊按钮（按下加深），与其它文字按钮区分开。

**检测解析：一次检测全部 PY 源**
- 点一次逐个检测所有已导入的 py 源，列表每行显示成功/失败标签，汇总「成功 N 个，失败 M 个」。
- 检测完弹出报告：成功显示「解析成功 · 分类 N 个，视频 M 个」，失败显示「解析失败 · 原因」。

**导入 PY 支持多选**
- 系统文件选择器加 `EXTRA_ALLOW_MULTIPLE`，一次可选多个 `.py`；内置文件选择器（TV 版兜底）也支持多选并一次性返回。

## 1.1.4（2026-12-20）

**桌面图标恢复为内置图标库（去掉自定义上传）**
- 删掉 1.1.2/1.1.3 的自定义上传图片功能（`AppIconManager`、`CustomIconShortcut`、`ic_action_upload` 及相关文案全部移除）。
- `AppIconDialog` 回到纯内置列表：全息黑 / 纯白 / 天蓝 / 青绿 / 极光 5 套，点选即切 `activity-alias`。
- 图标图片换成 `图标库/居中高清/` 的 5 张（2048×2048）；上一版的黑金（IMG_15076）去掉：`ic_launcher_obsidian*.png`、`IconObsidian` alias、`icon_style` 数组项都删除，默认 `ic_launcher.png` 换成新的全息黑。

**TV 版设置页加「桌面图标」入口**（之前只有手机版有）。

**TV 版首页历史按钮 + 历史页**
- 首页功能行新增 History（`ic_home_history`），点进新增的 `HistoryActivity`（网格列表 + 顶部「一键清空」）。
- 一键清空两段式：第一次点进入删除模式（每张卡片显示删除按钮，点卡片单个删，按钮文字变「再点一次清空」）；再点一次弹确认框，确认后清空全部。长按卡片可切换删除模式。

**TV 版首页分类行 + 滚动置顶**
- 功能行下面新增站点分类行（`CategoryPresenter`），点一下直接进 `VodActivity` 的对应分类页。
- 首页向下翻动时功能行（点播/直播）自动隐藏，分类条置顶显示。

## 1.1.3（2026-12-20）

- 修复自定义图标换图不生效：快捷方式 ID 带图片哈希、禁用旧快捷方式、动态快捷方式 + 老 ROM 广播兜底。
- （该自定义图标功能在 1.1.4 整体移除）

## 1.1.2（2026-12-20）

- 桌面图标新增「自定义 / 上传图片…」入口（走桌面快捷方式）。
- 版本号 1.1.2，APK 文件名统一带版本号。
- （该自定义图标功能在 1.1.4 整体移除）

## 1.1.1（2026-12-20）

**Python 运行时完全内嵌**
- 不再需要用户单独安装 Python 模块 APK；把 `chaquo` 模块（chaquopy 桥接 + Python 启停逻辑）编进宿主 APK，9 个 Python 原生库进 `jniLibs`，Python 资产进 `assets/python/<abi>/chaquopy/`。
- 重写 `com.fongmi.chaquo.Platform`；`RuntimeModule` 删除 `PYTHON` 枚举。
- 新增 `source/scripts/pack_python_app.py`：改 Python 源码后重打 `app.imy` 并同步 `build.json`。

**取消模块管理**：设置页「模块管理」入口与相关页面/类全部删除。

**本地 PY 源**：导入 `.py` → 存到 `files/py/` + `/sdcard/TV/py/` → 注入为 CMS 站点并排在站点列表最前 → 直接解析播放；带「检测解析」。

**桌面图标 6 套可切换**：全息黑（默认）/ 黑金 / 纯白 / 天蓝 / 青绿 / 极光。

**其它**：版本号 1.1.1（versionCode 1111）；播放引擎固定 ExoPlayer，去在线升级，播放界面去掉「切换播放器」按钮。

## 5.9.4（2026-12-19）

- 以 FongMi/TV release 5.9.4 为底，改名「千映影视」、换图标、静态启动页。
- 固定 ExoPlayer 引擎，去掉在线升级。
- 播放界面新增全屏按钮。
