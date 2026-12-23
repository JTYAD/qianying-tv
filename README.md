# 千映影视（Qianying TV）

基于上游项目 `release` 5.9.4 并深度定制的安卓影视播放器，**Python 运行时已完全内嵌进 APK**，装完就能直接跑 CMS 的 `.py` 片源，不需要再装任何模块包。

- 当前版本：**1.2.3**（versionCode 1203）
- 应用包名：`com.fongmi.android.tv`

## 目录

```
千映影视-仓库/
├─ source/            可编译的安卓工程（gradle 项目根）
├─ assets/icons/      5 套 Q 标原图（居中高清 2048 PNG）+ qgram-skeuo-holo.svg
├─ samples/           本地 PY 源测试样例（local_test.py、config.json）
├─ docs/              HANDOFF.md（移植与交接笔记）
├─ releases/v1.2.3/   1.2.3 版 4 个 APK（arm64-v8a / armeabi-v7a × 手机/电视）+ SHA256SUMS.txt + 打包说明 README.md
├─ CHANGELOG.md
└─ .gitignore
```

## 1.2.3 改了什么（当前版本）

1. **修复弹幕显示区域失效 + 弹幕重叠**：`DanmakuView` 改成真正的轨道分配，显示区域百分比决定可用轨道数，同一轨道要等上一条完全进屏（留 28dp 间距）才放下一条，放不下的进待发队列等下一帧；固定弹幕也限制在区域内。
2. **滑块改成小爱心**：新增 `HeartSeekBar`（26dp 迷你爱心，长按左右滑动调值，拖动放大高亮 + 震动反馈），字号/行距/透明度/速度/显示区域 5 个长滑块全部换掉。
3. **去掉弹幕接口的服务类型选择**：删掉「自动 / 搜索接口 / 弹弹Play v2 / LogVar 兼容」那一行，改为内置自动——先用搜索接口，拿不到结果自动回落弹弹Play v2。
4. 版本号 1.2.3（versionCode 1203），体积保持 48MB/42MB。

详细说明见 `releases/v1.2.3/README.md`。

## 之前的版本

- **1.2.2** — 修复弹幕接口点击崩溃（InputDialog 未 attach 调 getString）；弹幕设置面板重排（竖屏贴底浮层 / 横屏右下角小面板 / 可滑动）
- **1.2.1** — 补齐弹幕功能（设置面板、播放界面弹幕按钮、自研渲染、自动搜弹幕）
- **1.2.0** — 安装包精简 99→48MB（删 MPV/FFmpeg 库、按 ABI 裁 Python 资产、不发 x86_64）
- **1.1.9** — 修复 1.1.8 检测解析崩溃（Fragment not attached）；检测简化成本地静态检查（不启 Python、不联网）
- **1.1.8** — PY 资源管理新增隐私分组（长按入口 + 启用开关，隐私组目录 files/py_private）
- **1.1.7** — TV 图标库改 banner 修复点了没反应；TV PY 资源管理条目可聚焦、遥控器 OK 选中后上下键移动排序
- **1.1.6** — PY 资源管理背景改磨砂透明（半透底 + 亮边 + 圆角，Android 12+ 模糊）；PY 源长按拖动排序（RecyclerView + ItemTouchHelper，顺序存 Prefers）
- **1.1.5** — TV 历史页按钮改「清空」；本地 PY 源改名「PY 资源管理」；导入/检测按钮改浅底色描边样式；检测解析一次检测全部 PY 源并给结果与原因；导入 PY 支持多选（系统选择器 + 内置选择器）
- **1.1.4** — 图标库恢复内置 5 套（全息黑/纯白/天蓝/青绿/极光）；TV 设置页加桌面图标入口；TV 首页历史按钮 + 历史页（两段式一键清空）；TV 首页分类行 + 滚动置顶
- **1.1.2/1.1.3** — 尝试过的自定义上传图标（快捷方式方案），实测不可用，已在 1.1.4 回退（旧版 APK 已删，仅留记录）
- **1.1.1** — Python 运行时完全内嵌（chaquo 编进宿主、9 个 .so 进 jniLibs、资产进 assets/python）、取消模块管理、本地 PY 源、桌面图标可切换
- **5.9.4** — 从上游项目 5.9.4 全新移植（千映影视）、固定 Exo 引擎、去掉在线升级、播放界面全屏按钮

## 构建

```
cd source
set JAVA_HOME=D:\软件\Android\android-studio\jbr
set ANDROID_HOME=D:\软件\Android\Sdk
gradlew.bat assembleMobileRelease assembleLeanbackRelease
```

需要 `source/local.properties`（从 `千映影视-签名备份.zip` 里取，`sdk.dir` 按本机改）和 `source/app/libs/oksys-release.jks`。

改 Python 侧代码后，先跑 `python source/scripts/pack_python_app.py` 重打 `app.imy` 并同步 `build.json` 的 sha1，再构建。
