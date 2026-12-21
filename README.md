# 千映影视（Qianying TV）

基于 FongMi/TV `release` 5.9.4 改名换标并深度定制的安卓影视播放器，**Python 运行时已完全内嵌进 APK**，装完就能直接跑 CMS 的 `.py` 片源，不需要再装任何模块包。

- 当前版本：**1.1.5**（versionCode 1115）
- 应用包名：`com.fongmi.android.tv`
- 签名证书 SHA-256：`2eb4390470ad04fad4107afd627eb5fa77a2d19d63300e3ace83ed104086b93e`

## 目录

```
千映影视-仓库/
├─ source/            可编译的安卓工程（gradle 项目根）
├─ assets/icons/      5 套 Q 标原图（居中高清 2048 PNG）+ qgram-skeuo-holo.svg
├─ samples/           本地 PY 源测试样例（local_test.py、config.json）
├─ docs/              HANDOFF.md（移植与交接笔记）
├─ releases/v1.1.5/   1.1.5 版 6 个 APK + SHA256SUMS.txt + 打包说明 README.md（只保留当前版本）
├─ CHANGELOG.md
└─ .gitignore
```

> 签名密钥（`oksys-release.jks`）与 `local.properties` **不在本仓库**，单独存在 `千映影视-签名备份.zip` 里，别传公开仓库。

## 1.1.5 改了什么（当前版本）

1. **TV 版历史页按钮**：顶部按钮文案「一键清空」改为「清空」，功能不变。
2. **本地 PY 源 → PY 资源管理**：设置页入口和对话框标题改名为「PY 资源管理」。
3. **导入 / 检测按钮样式**：改成浅底色 + 细描边胶囊按钮，按下加深，和设置页其它按钮风格协调又能区分。
4. **检测解析：一次检测全部 PY 源**：逐个跑 `homeContent(true)`，列表每行显示成功/失败，汇总「成功 N 个，失败 M 个」，并弹报告列出每个源的结果与失败原因。
5. **导入 PY 支持多选**：系统文件选择器加 `EXTRA_ALLOW_MULTIPLE`，内置文件选择器（TV 版兜底）也能多选，一次导入多个 `.py`。

详细说明见 `releases/v1.1.5/README.md`。

## 之前的版本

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
