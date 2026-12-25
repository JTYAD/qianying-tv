# 千映影视 2.0.3 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.0.3-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.0.3-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.0.3-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.0.3-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2003`、`versionName=2.0.3`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.0.3 改了什么

### 现象与根因

猫源 / TVBox 源播放时常见「IO Unspecified」「Container Unsupported」，而 ijk、mpv 等播放器能正常播；千映还会立刻切到别的播放源。

本地用 Windows Node 20 起潇洒猫源复现，实测其视频地址（`/spider/hongguo_local_smooth/3/hgapple.mp4?vid=…`）：

```
GET /…/hgapple.mp4?vid=…            → 206  Content-Range: bytes 0-1048575/11437521   Content-Length: 1048576
GET 同地址 + Range: bytes=0-        → 同上（还是 1MB）
GET 同地址 + Range: bytes=1048576-  → 206  bytes 1048576-2097151/11437521            （还是 1MB）
```

即**每次只回 1MB 就 EOF**，但 `Content-Range` 里给了完整长度 11.4MB。ExoPlayer 的 `OkHttpDataSource` 把 EOF 当文件结束 → 流在 1MB 处断掉 → `IO Unspecified`（正好截在 box 中间就报 `Container Unsupported`）→ 判失败换源。ijk / mpv 会自动续 Range，所以能播。

### 修法

1. 新增 `app/src/main/java/com/fongmi/android/tv/player/exo/ResumableDataSource.java`：
   - `open()` 时从 `Content-Range` 的 total（或 200 的 Content-Length）取整份长度，`limit = dataSpec.length != UNSET ? position + length : total`；
   - `read()` 返回 EOF 且 `absolutePosition < limit` 时，用 `DataSpec.position = 当前位置` 重新 `open`（`OkHttpDataSource` 会自动带 `Range: bytes=N-`）继续读；
   - 普通 206 单段请求（`dataSpec.length` 有限）不会越过终点；续传立刻又 EOF 就停（防死循环），上限 4096 次。
2. `ExoMediaSourceFactory.createDataSource`：`DataSource` 链改为 `OkHttpDataSource → ResumableDataSource → DefaultDataSource → ResolvingDataSource`（续传必须紧贴能读响应头的 http 层）。
3. `ExoPlayerEngine.handleError`：`ERROR_CODE_IO_UNSPECIFIED` 与 `ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED` 也和 `IO_BAD_HTTP_STATUS` 一样先走 `REFRESH`（重取一次播放地址再试；`PlayerManager.refreshAttempted` 保证只重试一次），不立刻判死换源。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 本地实测（Windows Node 20 起潇洒包）确认「每 1MB 断流」的行为与 `Content-Range` 字段；`ResumableDataSource` 的续传逻辑按该响应头设计，未在真机跑完整播放。
