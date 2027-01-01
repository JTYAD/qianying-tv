# 千映影视 2.4.0 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.0-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.0-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.0-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.0-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2400`、`versionName=2.4.0`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.0 修了什么

### 1. TV 弹窗背景太白、字看不清
- 根因：`GlassUi.isNight()` 按系统 `uiMode` 判深浅。TV 版 `Theme.Base` 是 `Theme.Material3.Dark.NoActionBar`（文字白色），而电视系统 uiMode 是「非夜间」→ 玻璃底取到浅色 `GLASS_FILL_DAY #D9EEF0F4`，白字压白底。
- 修：`GlassUi.isNight()` 里 `if (Util.isLeanback()) return true;` —— TV 恒用深色玻璃（`#B3262632` + 白 28% 描边）。所有 `GlassAlertBuilder` 弹窗（点播/直播/壁纸、站点切换、历史清空确认、PY、更新提示…）与 `glassTopDrawable / applySheet` 底部侧边弹层一起修好；手机版照旧跟系统 DayNight。
- PY 资源管理弹窗：`PySourceDialog` 在 TV 上改用 `GlassUi.glassDrawable(24)`（原 `shape_py_dialog_bg` 只有 60% 不透明，亮壁纸透上来显白）。
- 影响范围：自 1.3.5 玻璃化起的所有 TV 版（v7a / v8a 同代码）。

### 2. TV 搜索结果页崩溃
- 报错：`java.lang.IllegalStateException: PagerAdapter changed the adapter's contents without calling PagerAdapter#notifyDataSetChanged! Expected adapter item count: 10, found: 11`
- 根因：2.3.2 在 `CollectActivity` 加的去抖只延后了 `notifyDataSetChanged()`，`mAdapter.add()` 立刻执行 → 这 16ms 窗口里 ViewPager layout 校验条目数失败。
- 修：`mPendingResults` 队列；`mPagerNotify` 里一次性 `addVideo + mAdapter.add` 再 `notifyDataSetChanged()`；`search()` 的「全部」页改回同步 notify；`onNewIntent` 清队列并 `App.removeCallbacks(mPagerNotify)`。
- 影响范围：2.3.2 起的所有 TV 版；手机版搜索不走这条代码。

### 验证（AVD API 30 leanback debug）
- 点播配置弹窗、PY 资源管理弹窗、历史清空确认框截图：都是深色玻璃底，白字清晰。
- `CollectActivity` 带 keyword 启动：正常显示站点列，无 FATAL。
