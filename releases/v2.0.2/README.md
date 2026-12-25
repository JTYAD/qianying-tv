# 千映影视 2.0.2 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.0.2-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.0.2-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.0.2-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.0.2-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2002`、`versionName=2.0.2`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.0.2 改了什么（针对潇洒猫源）

源：`https://xiaosage.361123.xyz/index.js.md5`。本机用 Windows 版 Node 起真 `bootstrap.js` + 假 bridge 复现，定位到三处：

### 1. `/init` 返回 404（切站点「爬虫加载失败」的根因）

- 实测：`POST http://127.0.0.1:<port>/spider/douban_hot/3/init` → `404 {"error":"站点或接口不存在: douban_hot/init"}`。
- 链路：`SpiderLoader.createSpider()` → `NodeSpider.init()` → `NodeClient.initialize()` 把 404 抛成 `NodeHttpException` → 包成 `SpiderLoadException` → 界面「爬虫加载失败」。
- 修：`NodeClient.initialize()` 与 `replayInitializations()` 把 `/init` 的 404 / 405 / 501 当作「无需初始化」（不记入 initializations）。

### 2. `index.manifest.json` 偶发 503

- 实测 CDN 回 `503 Backend.max_conn`；`fetchOptional()` 以前只把 404/410 当「没有」，503 冒成「配置取得失败」。
- 修：可选文件的 500/502/503/504 同样按「没有」处理（有 trusted-key 的源后面仍会被「不能降级为无签名」拦住）。

### 3. 下载路径改造

- `index.js` 4.95 MB、响应 `Transfer-Encoding: chunked`（无 Content-Length），支持 gzip 后 1.86 MB。
- 原 `Download` 强制 `Accept-Encoding: identity` 且拒绝非 identity 编码，chunked 无长度也走得别扭。
- 修：`NodeBundle.downloadFile()` 改 OkHttp 流式（不带 Accept-Encoding → OkHttp 自动 gzip 解压；读超时 120s；跟随重定向；写 `.tmp` 再改名；失败清理）。

### 4. 其它

- `START_TIMEOUT_SECONDS` 45s → 90s（5MB 混淆 JS + 69 个站点，手机启动比桌面慢）。
- 潇洒路由实测：`/config` 200（65 个站点）、`/home`、`/category`、`/detail`、`/search`、`/play` 200；`/homeVod`、`/homeVideo`、`/support`、`/action`、`/proxy` 404（这些走 `postOptional`/`postOrNull` 本来就容错）。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 本地（Windows Node 20）跑通：`bootstrap.js` 启动潇洒包 → `serverStarted` 上报 → `/__catvod_health` 200 → `GET /config` 200 → `/spider/douban_hot/3/category` 200（列出条目）；`/init` 404 复现。
- 模拟器 oktv 是 x86_64，无法跑 arm64 libnode，真机端到端未验证。
