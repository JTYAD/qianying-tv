# 千映影视 2.1.1 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.1.1-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.1.1-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.1.1-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.1.1-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2101`、`versionName=2.1.1`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.1.1 改了什么

### 1. 播放报错先同集重载一次，再考虑换源

- `VodPlaybackController.playbackError(msg)`：Sabr 校验失败仍走 `retryVerification`；**其它错误新增 `retryPlayback(quality)`**：同一 key+集只重试一次（复用 `VerificationRetryPolicy` 的「每集只试一次」语义），保存当前进度 → `reloadPlayback()`（重新请求播放地址/解析），失败才继续 `host.resetPlaybackForError` + `fallbackPolicy.playbackError()`（下一条线路 → 自动搜站点换源）。
- 重试配额重置点：`reset()`、`replay()`、`selectEpisode()`、`selectFlag()`、`switchSource()`。
- 对应现象：宝盒（`https://宝盒接口.top`）等 TVBox 源的首条线路是 `/play/xxx` 播放页、要走 parse；解析偶发超时/失败或 m3u8 临时断流时，以前立刻被判失败并快速切到下一个站点，现在先重来一次。

### 2. 超时放宽（`Constant`）

| 常量 | 旧 | 新 |
|---|---|---|
| `TIMEOUT_PLAY`（启动超时） | 15s | 30s |
| `TIMEOUT_PARSE_DEF`（解析总超时） | 15s | 30s |
| `TIMEOUT_PARSE_WEB`（WebView 解析） | 15s | 30s |
| `TIMEOUT_VOD`（详情/分类） | 30s | 45s |
| `TIMEOUT_SEARCH`（搜索） | 30s | 45s |

### 3. 爬虫 jar 下载重试（`JarLoader.fetchJar`）

- `Download.create(jar, Path.jar(jar)).get()` 失败重试 3 次（间隔 0.4s / 0.8s）；宝盒的 spider jar 在 `raw.giteeusercontent.com`，偶发超时以前直接 `SpiderLoadException`（爬虫加载失败）。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 本地核对宝盒配置（`_bh.json`）：70 站点（45 个 `csp_*` 走 `BH1116.jar`，25 个 CMS），CMS 首条线路为播放页、第二条为直链 m3u8（实测 m3u8/key/ts 均 200）。
- 真机端到端未验证。
