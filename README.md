# 千映影视（Qianying TV）

基于FongmiTV `release` 5.9.4 并深度定制的安卓影视播放器，**Python 运行时已完全内嵌进 APK**，装完就能直接跑 CMS 的 `.py` 片源，不需要再装任何模块包。

- 当前版本：**1.2.4**（versionCode 1204）

## 目录

[免责声明](DISCLAIMER.md) | [GPL-3.0 说明](source/LICENSE.md)

```
千映影视-仓库/
├─ source/            可编译的安卓工程（gradle 项目根）
├─ assets/icons/      5 套 Q 标原图（居中高清 2048 PNG）+ qgram-skeuo-holo.svg
├─ samples/           本地 PY 源测试样例（local_test.py、config.json）
├─ docs/              HANDOFF.md（移植与交接笔记）
├─ releases/v1.2.4/   1.2.4 版 4 个 APK（arm64-v8a / armeabi-v7a × 手机/电视）+ SHA256SUMS.txt + 打包说明 README.md
├─ CHANGELOG.md
└─ .gitignore
```

## 1.2.4 改了什么（当前版本）

1. **磨砂透明底**：弹幕设置面板、播放页弹幕卡片菜单改半透磨砂底（Android 12+ 窗口模糊）。
2. **滑块改回横线 + 小爱心**：一条横线贯穿面板，22dp 小爱心在线上，按住爱心左右滑（或点横线任意位置）调字号/行距/透明度/速度/显示区域。
3. **弹幕接口：自动开关 + 多条自定义搜索接口**：自动开 = 自动采集（搜索接口 + 弹弹Play）；关 = 只用填写的搜索接口，可添加多条。
4. **修复弹幕关闭失效**：开关监听写 Prefers，关弹幕立即生效。
5. **点击版本号刷新版本**：从 GitHub 仓库 Releases 检查，无更新提示已是最新，有更新弹卡片（新版本号 + 忽略/下载新版本）。
6. 版本号 1.2.4（versionCode 1204），体积 48MB/42MB。

详细说明见 `releases/v1.2.4/README.md`。

## 之前的版本

- **1.2.3** — 修弹幕显示区域失效+重叠（轨道分配重写）；滑块改 26dp 小爱心；去掉弹幕接口服务类型选择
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
