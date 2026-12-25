# 千映影视 1.3.5 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.3.5-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.3.5-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.3.5-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.3.5-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1305`、`versionName=1.3.5`，4 个包由 GitHub Actions「Release」工作流构建、裁剪重签并发布（`apksigner verify` 通过，签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.4）。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.5 改了什么

### 1. 手机版「PY 资源管理」弹窗缩小

- 原来 `window.setLayout(MATCH_PARENT, WRAP_CONTENT)` 铺满屏宽，现在手机版宽度改为 `min(屏宽 × 86%, 400dp)`，比原来窄一点、不挤；电视版仍铺满（`MATCH_PARENT`）。

### 2. 全部弹窗统一「透明玻璃」样式（按《PY资源管理弹窗·透明玻璃版设计说明》V4）

- 新增 `ui/GlassUi.java`：整块弹窗根容器统一做一次通透变换（`ColorMatrix`：对比 1.14、饱和 1.32，子控件连同底板/按钮/文字一起处理，避免「底板透了按钮没透」的色差）；玻璃底板 `#B3262632`（半透深灰蓝）+ 2dp 白色 28% 外框高光 + 24dp 圆角；深色/浅色模式自适应（浅色模式用 `#D9EEF0F4` 浅底 + 淡白边，配浅色主题的深色文字）。
- 新增 `ui/dialog/GlassAlertBuilder.java`（继承 `MaterialAlertDialogBuilder`）：`create()` 出来的弹窗自动套玻璃样式 —— 窗口背景换成玻璃底板、Android 12+ `setBackgroundBlurRadius(24dp)`、`FLAG_DIM_BEHIND` + dim 0.45、内容根容器做通透变换。
- 全部 18 个文件里的 `new MaterialAlertDialogBuilder(...)` 统一替换成 `new GlassAlertBuilder(...)`（`BaseAlertDialog.builder()` 也返回 GlassAlertBuilder），覆盖：设置页各单选项、PY 资源管理、关于/免责声明/许可、弹幕设置/弹幕菜单/弹幕搜索/输入框、版本更新卡片、历史/收藏/站点/UA/配置/Buffer/Preload/Restore/Site/Theme 等。
- `BaseBottomSheetDialog`（底部弹层）与 `BaseSideSheetDialog`（侧边弹层）在 `setSheet/onStart` 里把 sheet 换成玻璃底（底部弹层只圆上两角）+ 窗口透明/模糊 + 通透变换。
- 弹幕设置面板、弹幕菜单、版本更新卡片的 `shape_danmaku_frost` 参数对齐玻璃稿（`#B3262632` + 2dp `#47FFFFFF`）并加通透变换；`shape_py_dialog_bg` 改为 `#99262632` + 2dp `#47FFFFFF`，`PySourceDialog.onStart` 调 `GlassUi.enhance`。

## 已验证

- 模拟器（Android 16 x86_64，mobile debug）：PY 资源管理弹窗宽度约为屏宽 86%、玻璃底可见；「Image size」单选弹窗玻璃底正常、文字可读（浅色模式自适应）；无崩溃。
- 两端 `compileMobileDebugJavaWithJavac` / `compileLeanbackDebugJavaWithJavac` 编译通过。
