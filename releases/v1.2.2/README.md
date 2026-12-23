# 千映影视 1.2.2 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.2-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| 千映影视-手机版-1.2.2-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| 千映影视-电视版-1.2.2-arm64_v8a.apk | 48.2 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.2-armeabi_v7a.apk | 42.0 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1202`、`versionName=1.2.2`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.1。

## 1.2.2 改了什么

### 1. 修复致命崩溃：弹幕接口填写进不去（点一下直接闪退）

- **根因**：`DanmakuSettingDialog.bindApi()` 里 `new InputDialog().title(R.string.danmaku_api)`。`InputDialog.title(int)` 内部直接调 `getString(titleRes)`，而此刻 `InputDialog` 刚被 new 出来、还没 attach 到 Activity，`getString()` 走 `requireContext()` 抛 `IllegalStateException: Fragment … not attached to a context`。手机上报错栈 `xckm.xdsw → xa9q.xmd6 → xfhof.onClick` 就是这条链路（点「Search API URL」/「Custom name」两行都中招）。
- **修**：`InputDialog.title(int)` 只保存资源 id，改到 `onCreateDialog()`（已 attach）里才 `getString(titleRes)`；`DanmakuSettingDialog` 打开输入框改走统一的 `openInput(...)`，不再在点击回调外提前取字符串；输入框回调里补 `binding != null` 守卫。
- 模拟器复测：点「Search API URL」正常弹出「Search API」输入框（占位 `https://example.com/danmaku/search?name={name}&episode={episode}`），输入保存后行文本同步更新，无崩溃。

### 2. 重排弹幕设置界面（尺寸缩小、可滑动、按钮统一）

- **尺寸**：竖屏 → 贴底浮层，宽度铺满、高度 60% 屏高，底部给系统导航条留出 inset；横屏/电视 → 固定在**右下角**的小面板，宽 300dp（不超过屏宽 30%）、高 78% 屏高，只占屏幕一角，不再铺满。窗口尺寸取 `Configuration.screenWidthDp/screenHeightDp`，`onConfigurationChanged` 重新应用，旋转后自动跟着变。
- **可滑动**：内容整体包进 `NestedScrollView`（`fillViewport` 关、`scrollbars=vertical` 且常显），从标题行到「Custom name」整条能上下滑；标题行固定在顶部不随内容滚动，右侧带「重置」按钮（一键恢复 `DanmakuSetting.reset()` 并刷新全部控件）。
- **按钮统一**：所有可点行统一成 `shape_danmaku_card` 圆角卡片（高一致、左右 padding 一致、`maxLines=1` 防换行）；「弹幕接口」行改成左标签右值的单行（原来整行文字挤成两行）；滑块统一 `height=32dp`、`thumbRadius=7dp`、`trackHeight=4dp`，标签与数值同行两端对齐。
- **颜色行**：标题与模式文字同行（右对齐），色点单独一行，9 个色点统一 19dp、间距 3dp，全部放得下不再被挤掉；未选中色点加淡描边。
- **文案/字号**：面板标题 14sp 粗体，其余统一 13sp，数值 13sp，整体更紧凑。

## 已验证

- 模拟器（Android 16 / x86_64 debug 包）：
  - 竖屏：设置 → 播放设置 → 弹幕设置，面板贴底显示，所有项可见；向下滑 3 次到底，露出 帧率 / 跟随倍速 / 弹幕接口 / Search API URL / Custom name。
  - 点「Search API URL」弹出输入框，无崩溃（logcat 无 FATAL / not attached）。
  - 横屏：面板收在右下角，宽约屏宽 30%，标题、Reset、Enable 行、色点、Text scale 等正常显示。
- Release 4 包：`apksigner verify` 全部通过，证书指纹与 1.2.1 一致。
