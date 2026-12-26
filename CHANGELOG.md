# 更新日志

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
