# 千映影视 1.2.7 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.2.7-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.2.7-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.2.7-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.2.7-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1207`、`versionName=1.2.7`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.6。

## 1.2.7 改了什么

### 1. 弹幕设置弹窗放大

- 横屏/电视：宽 `min(420dp, 屏宽 42%)`（原 300dp/30%），高 `86%`（原 78%）。
- 竖屏：高 `72%`（原 62%），宽度仍铺满。

### 2. TV 端弹幕设置能用遥控器调了

- 根因一：`HeartSeekBar` 只处理触摸事件，没有 `onKeyDown`，遥控器按左右键没反应。
- 根因二：TV「播放设置」页的焦点链坏了 —— `output.nextFocusDown` 指向 `subtitleServices`，`subtitleServices.nextFocusUp` 指回 `output`，`danmaku` 行被整个跳过（原来只能绕到窗口边缘才到得了）。
- 修：`HeartSeekBar.onKeyDown` 支持 `DPAD_LEFT/RIGHT`（每次 ±5% 量程，至少 1 个 step，长按连续走）与 `DPAD_CENTER/ENTER`（+1 step）；焦点态画白色描边圈 + 整条横线提亮 + 爱心放大 1.12×，一眼能看出当前选中了哪一条。
- 修：`activity_setting_player.xml` 焦点链改为 `output → danmaku → subtitleServices`（`danmaku.nextFocusUp=output`，`subtitleServices.nextFocusUp=danmaku`）。
- 模拟器实测：`output` 按 ↓ 到 `danmaku`（之前被跳过），按 OK 打开面板 → 焦点在 Reset → ↓ 到 `enableSwitch`、`colorModeText`、色点、`textSizeSeek` → 按 → 4 次字号 18→26，按 ← 回到 25；再 ↓ 到 `lineSpacingSeek`。

### 3. TV 桌面图标切换终于生效

- 根因：`AppIconSwitcher` 用的是 `App.get().getPackageManager()`，而 TVBus 注入后 `App.getPackageManager()` 返回 `Hook`（`PackageManager` 子类），其中 `setComponentEnabledSetting` 是空实现 —— 切图标调用全部打空，系统 alias 永不切换。
- 修：改用真实系统 `PackageManager`（`App.get().getBaseContext().getPackageManager()`），并新增 `enabledAlias()` 供校验。
- 模拟器实测：TV 设置 → App icon → 选 Sky：`dumpsys package` 的 `enabledComponents` 从 `IconHolo` 变成 `IconSky`，Prefers `icon_style=2`，设置页显示 `Sky`。

### 4. 在线检测 / 下载优化（版本更新）

- 检测：GitHub API 请求带 `Accept` / `User-Agent`，单独 10s 连接 + 15s 读取超时；失败重试 3 次（latest 失败回落 `/releases`）。
- 下载：`Download.factory(独立 OkHttpClient)` + `threads(4)` 四线程分片（之前走默认单线程 + 30s 超时，易断）；连接 15s / 读写 60s。
- 镜像测速：直连 + 4 个 GitHub 加速镜像（ghfast.top / gh-proxy.com / ghproxy.net / mirror.ghproxy.com）并发 `Range 0-0` 探活，按响应耗时排序，最快的排前面。
- 自动换线：一条线路失败或下完长度不对就换下一条，最多 3 条；下完用 Release 附件的 sha256 digest 校验，不一致删掉重下；`cache/version/` 里已有的完整文件直接复用。
- 版本号 1.2.7（versionCode 1207）。

## 已验证

- 模拟器（Android 16 x86_64，leanback debug）：TV 播放设置焦点链修复、弹幕面板可遥控选中、HeartSeekBar 左右键调值（字号 18→26→25）、TV 图标切换（Holo→Sky，enabledComponents 与 Prefers 都变了）。
- 四包 `apksigner verify` 通过，指纹不变。
