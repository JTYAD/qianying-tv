# 千映影视 2.0.1 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.0.1-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.0.1-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.0.1-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.0.1-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2001`、`versionName=2.0.1`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.0.1 改了什么（都在 `source/nodejs/`）

### 1. 添加猫源 `index.js.md5` 时一直转圈 / 「配置取得失败: timeout」

- `NodeBundle`：`index.js.md5`、`index.config.js.md5`、`index.manifest.json`、`index.js`、`index.config.js` 五个下载步骤都加了重试（`retry()`，最多 4 次，间隔 0.6/1.2/2.4 秒，被用户取消立刻停）。
- 下载改用 `threads(1)` 单连接顺序下载 —— 猫源所在小站/CDN 对 Range 分片支持差，默认多分片时常一半分片超时 → 整个下载失败。
- 请求统一带浏览器 UA + `Accept: */*`；`strictStatus(true)`：4xx/5xx 的 HTML 错误页不再被写盘（以前会报 `index.js MD5 mismatch`，误导成校验失败）。

### 2. 切换站点频繁「爬虫加载失败」

- 超时放宽（`NodeClient`）：`/init` 不再走 15s 快客户端（首次加载整包 JS 常超 15s），`/support`/`/action` 15s→45s，普通请求 45s→90s，`/play`/`/proxy` 60s→120s。
- 熔断不再阻断：连续 3 次传输失败后 15s 内所有请求直接抛 `Node runtime circuit is open` 的逻辑去掉，只在到点后清零计数。
- **读超时不再被当成「运行时坏了」去 kill + 重启 Node**（原来一个慢站点会让整个 Node 重启，连带其它正常请求全失败）；只有连接被拒 / 进程已退出（`Failed to connect`、`Connection refused`、`closed` 等）才现场 `recover()` 重启并重试一次。
- `NodeSpider` 的 session 由固定值改为跟随 `NodeClient` 当前 session；session 变了（配置重载 / 运行时重启）先自动补一次 `/init` 再调用，不再抛 `Node config load was superseded`；`snapshot(expectedSession)` 也改为对齐当前 session。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 模拟器 oktv 是 x86_64（不在打包 ABI 内），无法本地跑 arm64 libnode，网络端到端未在本机验证。
