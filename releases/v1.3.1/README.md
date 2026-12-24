# 千映影视 1.3.1 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.3.1-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.3.1-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.3.1-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.3.1-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1301`、`versionName=1.3.1`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.0。SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.1 改了什么

### 1. 修复：TV 端从本地文件选择 PY 后点不到「确定」

- 根因：`FileActivity`（多选导入 PY）里 `VerticalGridView` 会把单方向键消费掉，焦点在列表里下上翻，**永远走不到顶部 header 里的「确定」按钮**；而列表为空时「确定」也没法用遥控器点到。
- 修：`FileActivity.dispatchKeyEvent` 拦截 DPAD：
  - 焦点在列表第一项（用 `getFocusedChild()` + `getChildAdapterPosition` 判断）按 ↑ → 焦点直接给 `confirm` 按钮；
  - 焦点在 `confirm` 上按 ↓ → 焦点回 `recycler`；`confirm.setNextFocusDownId(R.id.recycler)` 兜底。
  - 原来判断用的 `getSelectedPosition()==0` 不可靠（选中位置可能不是聚焦位置），换成聚焦子项索引判断。
- 模拟器实测：进 `FileActivity`（Select PY files）默认焦点在 `confirm|OK`；按 ↓ 到列表第 1 项 / 再 ↓ 到第 2 项 / 按 ↑ 回到第 1 项 / 再 ↑ 回到 `confirm|OK`，上下双向畅通。

### 2. 新增：有新版时设置页版本行显示红点

- `VersionUpdater` 新增 `checkSilently()`（30 分钟内不重复检测，不弹窗不打扰），检测到新版把版本号写 `Prefers("version_latest")`，忽略过的版本不算；新增 `hasUpdate()` 与事件 `VersionDotEvent`。
- 两端设置页版本行末尾各加一个 10dp/12dp 红点（`shape_red_dot`：红底 + 白描边）+ `versionDot`；`SettingFragment`（手机）/`SettingActivity`（TV）进页面时调 `updateVersionDot()` + `checkSilently()`，收到 `VersionDotEvent` 立即刷新；点版本号正常检测更新后红点也会跟着变化（有新版亮、无新版/忽略后灭）。

### 3. 优化：下载中文案去掉百分比

- 「正在下载 %d%%」→「正在下载」（en：Downloading…，tw：正在下載）；`VersionUpdateDialog.setProgress(int)` 不再传百分比参数（状态行与按钮都只显示文案），避免 `%d%%` 未格式化直接露出来。
- 版本号 1.3.1（versionCode 1301）。

## 已验证

- 模拟器（Android 16 x86_64，leanback debug）：`FileActivity` 焦点 OK↔列表 双向畅通；编译通过。
- 四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
