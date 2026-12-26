# 千映影视 2.1.3 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.1.3-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.1.3-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.1.3-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.1.3-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2103`、`versionName=2.1.3`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.1.3 改了什么：猫源配置「一次下载、本地缓存、手动更新」

### 以前
每次启动 `VodConfig.load → NodeRuntime.loadConfig → NodeClient.load → NodeBundle.prepare` 都会先联网拉 `index.js.md5` / `index.config.js.md5` / `index.manifest.json`（各最多 4 次重试）再和本地 `active` 比 md5；猫源 CDN 抽风时启动要等十几秒、甚至报「配置取得失败」。

### 现在
- `NodeBundle.prepare(context, source, force)`：
  - `force=false`（启动/普通 load）：本地 `active` 有效且不是 `.pending` → **直接返回，不发任何网络请求**；
  - `force=true`（用户点「更新配置」）：才去拉 md5 比对，有变化才下载 `index.js` / `index.config.js`，校验 md5/签名后 `commit(active, staging)`（旧的挪到 `previous/` 留作回滚）。
- **更新失败保留旧缓存**：`force=true` 时联不上 / 下载失败 / md5 不符 → 日志 + 置 `lastUpdateError`，返回旧 bundle 继续用，不会把能用的配置变成加载失败。
- 手动更新入口：点播配置弹窗（`ConfigDialog`，TV 的 `DialogButton` 行 + 手机 `MaterialButton`）在配置是猫源（`index.js.md5`）且非编辑态时显示「更新配置」：`VodConfig.updateNode(config, cb)` 强制更新，提示「配置已更新 / 配置已是最新 / 更新失败，继续使用本地缓存：<原因>」。
- API 增补：`NodeRuntimeApi.Client.loadConfig(source, force)`（default 退回旧方法）、`lastLoadUpdated()`、`lastUpdateError()`；`NodeRuntime.loadConfig(source, force)` / `lastUpdated()` / `lastUpdateError()`；`NodeClient.lastLoadUpdated()/lastUpdateError()`；strings `config_update_node / _done / _updated / _kept`（三语）。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 真机端到端（点更新提示、离线启动）未验证。
