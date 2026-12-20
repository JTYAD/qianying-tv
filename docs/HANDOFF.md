# 千映影视 · 交接摘要

## 现状（2026-12-20，版本 1.1.4 / versionCode 1114）

- 工程：`千映影视-仓库/source/`（唯一源码副本；工作工程 `OK影视-5.9.4/` 与参考源码、交付包、无关项目均已清理）。
- 交付：`千映影视-仓库/releases/v1.1.4/`（6 个 release APK + SHA256SUMS.txt + README）；旧版本 APK 已删。
- 还原构建环境：把 `千映影视-签名备份.zip` 里的 `oksys-release.jks` 放回 `source/app/libs/`、`local.properties` 放回 `source/`（`sdk.dir` 按本机改）。
- 构建：`cd 千映影视-仓库/source`；`JAVA_HOME=D:\软件\Android\android-studio\jbr`；`ANDROID_HOME=D:\软件\Android\Sdk`；`gradlew.bat assembleMobileRelease assembleLeanbackRelease`（每次约 6–11 分钟）。
- 签名：`app/libs/oksys-release.jks`（alias oksys / oksys123456）；单独备份在 `千映影视-签名备份.zip`（**不进仓库**）。
- 模拟器：AVD `oktv`（Android 11 x86_64）；`emulator -avd oktv -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 2048`。
- 注意：模拟器能上网（slirp 丢 ICMP，ping 不通不代表没网）；但只有 x86_64，没有内置 Python 原生库，py 源只能在真机（arm64/armv7）上跑。

## 1.1.1 起的关键架构

- **Python 运行时完全内嵌**：`chaquo` 模块编进宿主（`include ':chaquo'` + `implementation project(':chaquo')`），9 个 Python .so 在 `app/src/main/jniLibs/<abi>/`，Python 资产在 `app/src/main/assets/python/<abi>/chaquopy/`（`noCompress += ['imy','pem']`）。
- `com.fongmi.chaquo.Platform` 从宿主 assets 解压/加载；`catvod` 的 `RuntimeModule` 里已无 `PYTHON` 枚举。
- 改 Python 侧代码后必须跑 `python 源码/scripts/pack_python_app.py` 重打 `app.imy` 并同步 `build.json` 的 sha1，再构建。
- 模块管理已移除。
- 本地 PY 源：`files/py/`（主）+ `/sdcard/TV/py/`（可见）；`VodConfig.mergeLocalPy()` 排在最前；`PySourceDialog` 带「检测解析」。

## 1.1.4 改动

- 图标库恢复内置 5 套（全息黑 / 纯白 / 天蓝 / 青绿 / 极光，图源 `图标库/居中高清/`）；自定义上传已在 1.1.4 移除（1.1.2/1.1.3 试过，实测不行）。
- TV 设置页加「桌面图标」入口。
- TV 首页加 History 按钮 → 新增 leanback `HistoryActivity`（两段式一键清空：第一次进入删除模式、再点确认清空）。
- TV 首页功能行下面加站点分类行；首页向下滚动时功能行隐藏、分类条置顶。

## 遗留 / 注意

- 全屏按钮在模拟器上点后横屏立刻回竖屏（logcat 有 ROTATION_90 又回 ROTATION_0），手机上待验证。
- 自定义图标「上传图片后不变」已确认是 Android 系统限制 + 快捷方式缓存，方案整体回退。
- 临时 `_` 脚本都已清理；`HANDOFF.md` 在工作区根目录与仓库 `docs/` 各一份。
