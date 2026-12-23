# OK影视 5.9.4 + 内置 libmpv 播放引擎

以 `FongMi/TV` 的 `release` 分支（5.9.4，1407 个文件）为底，保留 OK影视 2.5.8 的功能与命名，并把 FongMi/TV 中需要独立运行时 APK 的 MPV 换成**随包内置的 libmpv 播放引擎**。

## 1. 目录

| 目录 | 说明 |
|---|---|
| `OK影视/` | OK影视 2.5.8 原始代码（okcaptain/TV `release` 分支） |
| `OK影视-5.9.4/` | **移植后的工程（本次产物）** |
| `OK影视-5.9.5/` | FongMi/TV 5.9.5 原始代码（对照参考，MPV 走 `lib-mpvplayer-release.aar` 私有运行时，源码不可得） |

## 2. MPV 引擎新增文件

`app/src/main/java/com/fongmi/android/tv/player/mpv/`

- `MpvPlayer.java` — 继承 media3 `SimpleBasePlayer`，把 `dev.jdtech.mpv.MPVLib`（libmpv.so）包装成标准 `Player`：
  - 播放：`handleSetMediaItems`（loadfile + start，等 surface 绑好才 load）、`handleSetPlayWhenReady`、`handleSetPlaybackParameters`、`handleSetVolume`、`handleSeek`（time-pos）、`handleSetVideoOutput/handleClearVideoOutput`（Surface / SurfaceHolder / SurfaceView / TextureView）。
  - 列表：`handleAddMediaItems / handleRemoveMediaItems / handleMoveMediaItems`（`clearMediaItems` 依赖它）。
  - Tracks：`refreshTracks()` 从 mpv 的 `track-list` 读轨（type/id/title/lang/codec/demux-w-h/channels/samplerate/selected）→ 构造 media3 `Tracks`（每个轨一个 `TrackGroup`，`Format.id` = mpv 的 track id）；`track-list/count` 变化时刷新，轨数没变不重读（避免 mpv 对缺失 title/lang 打 E 级日志）。
  - 轨选择：`handleSetTrackSelectionParameters` → 按 override 的 `Format.id` 调 mpv 的 `vid` / `aid` / `sid`（禁用写 `no`）；选完 300ms 后强制刷新一次 Tracks 让 UI 同步。
  - 首帧：`MPV_EVENT_PLAYBACK_RESTART` 时置 `newlyRenderedFirstFrame`，让 PlayerView 收起黑色 shutter。
- `MpvPlayerEngine.java` — 实现 `PlayerEngine`：`isAvailable()`、`getPlayer()`、`setMediaItem()`（`player.applySpec(spec)` 把请求头/字幕交给 mpv 后交给 media3）、`stop()/release()/getErrorMessage()/handleError()`。
- `MpvConfigFile.java` — `mpv.conf` 读写（`Path.mpv("mpv.conf")`，即 `/sdcard/TV/mpv/mpv.conf`）+ `applyOutputOptions(MpvPlayer)`：把用户 mpv.conf 逐项 setOption，再用输出设置里的 gpu-next / Vulkan / 音频直通开关覆盖。

## 3. 已有文件改动

| 文件 | 改动 |
|---|---|
| `app/libs/libmpv.aar` | 新增。`dev.jdtech.mpv:libmpv:1.1.0`（Maven Central，51.5 MB，含 arm64-v8a / armeabi-v7a / x86 / x86_64 的 libmpv.so + FFmpeg）；manifest 的 minSdk 由 26 改为 24 以匹配工程 minSdk 24 |
| `app/build.gradle` | 加 `implementation files('libs/libmpv.aar')` 与 `org.jetbrains.kotlin:kotlin-stdlib:2.2.10`；splits 的 abi 增加 `x86_64`（模拟器可跑） |
| `buildSrc/.../AbiApkPackaging.groovy` | `MPV_LIBRARIES` 清空（原来排除 `libmpv.so`、`libplayer.so`）；`ABI_FLAVORS` 增加 `x64: 'x86_64'` |
| `res/values/strings.xml`、`values-zh-rCN`、`values-zh-rTW` | `app_name` 改为 `OK影视` / `OK影視` |
| `setting/PlayerSetting.java` | `getEngine()` 由固定返回 EXO 改为读 `Prefers.getInt("player_engine", ENGINE_EXO)` 并 clamp；`getEngineCount()` 改用 `MpvPlayerEngine.isAvailable()` |
| `player/engine/PlayerEngineFactory.java` | `create()` 按 `PlayerSetting.isMpv() && isMpvAvailable()` 返回 `MpvPlayerEngine` 或 `ExoPlayerEngine`；新增 `isMpv(engine)` / `isMpvAvailable()` |
| `player/PlayerManager.java` | 新增 `ensureEngine()`（`browse()` 与 `setMediaItem()` 入口调用，按设置切换引擎并 `callback.onPlayerRebuild(player)`）；`getEngine()` 返回实际引擎 |
| `ui/activity/SettingPlayerActivity.java`（leanback）、`ui/fragment/SettingPlayerFragment.java`（mobile） | 引擎行可点：点击在 EXO/MPV 间切换；`mpvConf` 行打开 `MpvConfDialog` |
| `res/layout/activity_setting_player.xml`、`fragment_setting_player.xml` | 去掉 `@+id/engine` 的 `visibility="gone"` |
| `ui/dialog/MpvConfDialog.java`（mobile + leanback 各一份） | 新增。mobile：文本框 + Import + OK/Cancel；leanback：文本框 + 手机网页端推送（ServerEvent SETTING）+ OK/Cancel |
| `ui/fragment/SettingOutputFragment.java`、`ui/activity/SettingOutputActivity.java` | 接上 MPV 的 gpu-next / Vulkan / 音频直通三个开关（原来只显示文本、点不动），MPV 模式下显示，EXO 模式下隐藏 |

## 4. 已验证（Android 11 x86_64 模拟器，API 30）

- 编译：`assembleMobileDebug`、`assembleLeanbackDebug` 均 BUILD SUCCESSFUL。
- 播放：`am start VIEW file:///sdcard/Download/test.mp4` → mpv v0.42.0 / vo=gpu / GLES3 出画面，无 FATAL。
- 设置页：Engine 显示 MPV；mpv.conf 行可见，点击弹出编辑框，输入 `hwdec=no` 点 OK 后 `/sdcard/TV/mpv/mpv.conf` 落盘为 `hwdec=no`。
- Tracks：`refreshTracks count=3 groups=3`（1 视频 + 1 音频 + 1 字幕轨），Tracks 上报不再为空。

## 5. 未做 / 已知限制

- 字幕轨切换 UI（TrackDialog）现在能列出 MPV 的轨（Tracks 已上报），但字幕样式（SubtitleSetting）仍只作用于 Exo 的 SubtitleView，MPV 的字幕样式走 mpv 自己的 OSD，未联动。
- 弹幕（5.9.4 的 danmaku 是空壳：`syncDanmakuEnabled()/hideDanmaku()` 都是空方法，原版就没实现）。
- Timeshift 回看不支持 MPV（保持 Exo 行为）。
- Lua 脚本按钮、运动补偿（motion）未接：5.9.4 里 `MpvScripts` 只有读取/存储，没有执行入口（`MpvScriptSession` 在 5.9.5 才有）。
- 私有 `androidx.media3.mpvplayer.*` 不可获取，`mpv.conf` 的解析是我们自己写的（只支持 `key=value` 与 `--key=value` 两种写法，不支持 include/profile 语法）。
- 打包 ABI 现在含 arm64-v8a、armeabi-v7a、x86_64 三个（x86_64 是给模拟器用的，正式发版可去掉）。
- 模拟器无外网，网络地址播放未实测；本地文件播通。
