# 千映影视 1.3.4 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.3.4-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.3.4-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.3.4-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.3.4-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1304`、`versionName=1.3.4`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.3。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.4 改了什么

### 修复：弹幕加载中点返回/切剧集 → 偶发崩溃（NullPointerException）

- **崩溃原文**：`java.lang.NullPointerException: Attempt to read from field 'PlayerManager PlaybackService.player' on a null object reference in method 'void xwew.run()'`，`at xwew.run(...:68) at android.os.Handler.handleCallback`。
- **反混淆**（用 1.3.3 release mapping）：`xwew` = `VideoActivity$$ExternalSyntheticLambda47`，即 `VideoActivity.lambda$onDanmakuPicked$43`（onDanmakuPicked 里 `runOnUiThread(() -> { … mDanmakuView.seek(player().getPosition()); })`）；`PlaybackService.player` 字段就是 `PlaybackService.player`（`x8ua`）。
- **根因**：弹幕在后台线程搜片名 → 下载解析；这期间如果用户退出播放页/切到别的剧集或站点，`PlaybackActivity` 的 `mService` 已被置为 null（`onServiceDisconnected`），后台线程的 UI 回调回来执行 `player().getPosition()` → `PlaybackActivity.player()` 里 `mService.player()` 直接 NPE，崩在 Handler 里整机崩溃重启。`autoLoadDanmaku`、`onDanmakuPicked` 两处都是同样写法，`syncDanmakuPosition()` 也是 `player() == null` 判空判错了对象（`player()` 本身就会先 NPE）。
- **修法**（手机 + TV 两端 `VideoActivity`）：
  - 新增 `danmakuPosition()`：Activity `isFinishing()/isDestroyed()` 或 `service() == null` 时返回 0，否则 `service.player().getPosition()`（try/catch 兜底）。
  - 新增 `canApplyDanmaku()`：`mDanmakuView != null && !isFinishing() && !isDestroyed() && service() != null`，弹幕回调（setItems/seek/Notify）进 UI 线程后先过这个守卫。
  - `syncDanmakuPosition()` 的空值判断从 `player() == null` 改为 `service() == null`。
  - 「弹幕未找到」的 `Notify.show` 回调也加 `isFinishing()/isDestroyed()` 守卫。
  - `DanmakuSearchDialog` 的搜索回调从 `requireActivity().runOnUiThread()` 改为 `App.post(...)`（对话框关掉后 `requireActivity()` 会抛 IllegalStateException），并加 `binding == null || adapter == null` 守卫。

## 已验证

- 两端 `compileMobileDebugJavaWithJavac` / `compileLeanbackDebugJavaWithJavac` 编译通过。
- 四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
- 说明：该 NPE 是竞态（弹幕回调在切页之后才回来）触发，模拟器不易稳定复现；本次按崩溃栈逐帧对照源码修复，逻辑上「service 为 null / Activity 已结束」两种竞态路径都已堵住。
