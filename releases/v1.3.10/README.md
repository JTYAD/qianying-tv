# 千映影视 1.3.10 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.3.10-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.3.10-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.3.10-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.3.10-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1310`、`versionName=1.3.10`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.10 改了什么

### 手机版仍无弹幕、TV 有（两端都没填接口、资源自带弹幕、走自动采集）

- 关键事实：TV 端首次 `STATE_READY` 时 `mHistory` 常还没到 → `episode` 是空串 → 实际调用是 `DanmakuApi.search(name, "")`（只按片名，能搜到）。手机端 `mHistory` 先到 → `episode` 是「更新至12集」这类备注 → 带集数去搜，接口一筛就空。
- 1.3.9 把顺序写成了「先带集数、再退回片名」，方向反了。本次把顺序**反过来**：`DanmakuApi.search()` 先 `searchOnce(name, "")`（只按片名），空了再 `searchOnce(name, ep)`（带清洗后的集数）。手机、TV 共用同一条路径，行为与 TV 之前实际生效的调用一致。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 模拟器无外网，未做联网端到端播放验证。
