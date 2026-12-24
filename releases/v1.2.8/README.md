# 千映影视 1.2.8 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.2.8-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.2.8-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.2.8-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.2.8-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1208`、`versionName=1.2.8`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.7。

## 1.2.8 改了什么

### 1. TV「发现新版本」卡片：按钮可选中、有高亮

- 根因：`VersionUpdateDialog` 的「忽略 / 下载新版本」两个按钮只是 `TextView` + `OnClickListener`，没有 `setFocusable`，也没有焦点态背景 —— TV 遥控器根本选不中，也看不到停在哪一个。
- 修：两个按钮加 `setFocusable(true)` / `setFocusableInTouchMode(true)` / `setClickable(true)`；背景换成新增的 `selector_dialog_button`（`shape_dialog_button_normal` 半透底 ↔ `shape_dialog_button_focused` 亮底 + 2dp 白描边）；弹窗 `setOnShowListener` 里默认 `requestFocus()` 到「下载新版本」，遥控器一进来就有高亮。
- 模拟器实测：TV 设置 → 版本（DEMO 弹窗）→ 焦点 `|Download` → 按 ← 到 `|Ignore` → 按 → 回 `|Download`。

### 2. TV 播放页按上下键弹出的控制卡片：磨砂透明 + 选中高亮

- `view_control_vod.xml` 的背景 `shape_controller`：由 `?attr/colorSurface` 纯色改为磨砂半透 `#B2333340` + 1dp 白亮边（保留 28dp 圆角）。
- 控制条各功能按钮（`@style/Control`）的 `selector_chip` 焦点态：`shape_chip_focused` 加 `#66FFFFFF` 亮底 + 2dp 白描边、圆角 4→8dp（和普通/激活态统一）；文字颜色 `color/text.xml` 焦点时也变黄，一眼能看出选中项。

### 3. 仓库自动化整改（按三处瑕疵方案）

- 新增 `scripts/sync_version.py`：唯一真源 `source/app/build.gradle` 的 `versionName/versionCode` → 自动同步 `docs/HANDOFF.md`（`<!-- VERSION:BEGIN/END -->` 标记块）与 `README.md` 的「当前版本」「releases/vX/」行；`--check` 供 CI 门禁。
- 新增 `scripts/rename_release_apks.py`：把 AGP 产出的 4 个 APK 统一 rename 成 `QianyingTV-<ver>-<mobile|tv>-<abi>.apk`，并基于同一批文件生成 `SHA256SUMS.txt`（幂等、防覆盖）。
- `.github/workflows/build-check.yml`：触发路径扩到 docs/scripts，加 `sync_version.py --check` 门禁与 `sdkmanager platforms;android-37 build-tools;37.0.0`。
- `.github/workflows/release.yml` 换成完整版：sync 版本文档 → build → strip 重签 → rename+SHA256SUMS → 回写 main → 发 Release。
- `releases/v1.2.7` 的 `SHA256SUMS.txt` 与 `README.md` 文件名改成与 Release 附件一致的英文名，并把 `SHA256SUMS.txt` 补传到 v1.2.7 Release 附件。
- git 历史瘦身：`git filter-repo` 清掉历史中的 libmpv.aar / nodejs / thunder / quickjs / runtime / newpipe / website / bfg.jar，`.git` 153 MB → 53 MB，已强推 main 与 tags（全部 commit SHA 变化）。
- 版本号 1.2.8（versionCode 1208）。

## 已验证

- 模拟器（Android 16 x86_64，leanback debug）：版本卡片默认焦点 `Download`、左右键切换 `Ignore` ↔ `Download` 正常。
- `python3 scripts/sync_version.py --check` 通过（1.2.8 / 1208）；`rename_release_apks.py` 生成的四包 `sha256sum -c` 全 OK。
- 四包 `apksigner verify` 通过，指纹不变。
