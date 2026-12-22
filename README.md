# 千映影视（Qianying TV）

基于 FongMi/TV `release` 5.9.4 改名换标并深度定制的安卓影视播放器，**Python 运行时已完全内嵌进 APK**，装完就能直接跑 CMS 的 `.py` 片源，不需要再装任何模块包。

- 当前版本：**1.1.7**（versionCode 1117）
- 应用包名：`com.fongmi.android.tv`
- 签名证书 SHA-256：`2eb4390470ad04fad4107afd627eb5fa77a2d19d63300e3ace83ed104086b93e`

## 目录

```
千映影视-仓库/
├─ source/            可编译的安卓工程（gradle 项目根）
├─ assets/icons/      5 套 Q 标原图（居中高清 2048 PNG）+ qgram-skeuo-holo.svg
├─ samples/           本地 PY 源测试样例（local_test.py、config.json）
├─ docs/              HANDOFF.md（移植与交接笔记）
├─ releases/v1.1.7/   1.1.7 版 6 个 APK + SHA256SUMS.txt + 打包说明 README.md（只保留当前版本）
├─ CHANGELOG.md
└─ .gitignore
```

> 签名密钥（`oksys-release.jks`）与 `local.properties` **不在本仓库**，单独存在 `千映影视-签名备份.zip` 里，别传公开仓库。

## 1.1.7 改了什么（当前版本）

1. **TV 图标库点了没反应**：TV 桌面读的是 `android:banner` 而不是 `icon`。5 套图标各生成 320×180 banner，5 个 `activity-alias` 各挂自己的 banner，application banner 换全息黑；TV 设置页图标名即时刷新。
2. **TV 版 PY 资源管理**：条目整行可聚焦（焦点高亮）；遥控器 OK 选中某条进入移动模式（高亮），上下键换位，再按 OK 保存顺序；「移除」按钮可确认删除单条。触摸模式仍为长按拖动排序。

详细说明见 `releases/v1.1.7/README.md`。

## 之前的版本

- **1.1.6** — PY 资源管理背景改磨砂透明（半透底 + 亮边 + 圆角，Android 12+ 模糊）；PY 源长按拖动排序（RecyclerView + ItemTouchHelper，顺序存 Prefers）
- **1.1.5** — TV 历史页按钮改「清空」；本地 PY 源改名「PY 资源管理」；导入/检测按钮改浅底色描边样式；检测解析一次检测全部 PY 源并给结果与原因；导入 PY 支持多选（系统选择器 + 内置选择器）
- **1.1.4** — 图标库恢复内置 5 套（全息黑/纯白/天蓝/青绿/极光）；TV 设置页加桌面图标入口；TV 首页历史按钮 + 历史页（两段式一键清空）；TV 首页分类行 + 滚动置顶
- **1.1.1** — Python 运行时完全内嵌（chaquo 编进宿主、9 个 .so 进 jniLibs、资产进 assets/python）、取消模块管理、本地 PY 源、桌面图标可切换
- **1.1.2 / 1.1.3** — 尝试过的自定义上传图标（快捷方式方案），实测不可用，已在 1.1.4 回退（旧版 APK 已删，仅留记录）
- **5.9.4** — 从 FongMi/TV 5.9.4 改名换标（千映影视）、固定 Exo 引擎、去掉在线升级、播放界面全屏按钮

## 构建

```
cd source
set JAVA_HOME=D:\软件\Android\android-studio\jbr
set ANDROID_HOME=D:\软件\Android\Sdk
gradlew.bat assembleMobileRelease assembleLeanbackRelease
```

需要 `source/local.properties`（从 `千映影视-签名备份.zip` 里取，`sdk.dir` 按本机改）和 `source/app/libs/oksys-release.jks`。

改 Python 侧代码后，先跑 `python source/scripts/pack_python_app.py` 重打 `app.imy` 并同步 `build.json` 的 sha1，再构建。
