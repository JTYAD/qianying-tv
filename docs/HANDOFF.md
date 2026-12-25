# 千映影视 · 交接与构建说明

<!-- VERSION:BEGIN 由 scripts/sync_version.py 自动维护，勿手工修改 -->
## 现状（版本 1.3.10 / versionCode 1310）

- 工程位置：`source/`（唯一源码副本）。
- 发布产物：`releases/v1.3.10/`（4 个 APK 的 SHA256SUMS.txt + 打包说明 README.md；APK 走 GitHub Releases，不进 git）。
- 远端仓库：<https://github.com/JTYAD/qianying-tv>（公开，main 分支 + `v1.3.10` tag + Release）。
- 签名凭据由维护者本地保管，见 `source/local.properties.example`；私钥（`*.jks`）与 `local.properties` 不进仓库。
<!-- VERSION:END -->

## 构建环境

- JDK 21：`JAVA_HOME` 指向 JDK 21 安装目录（Android Studio 自带 JBR 或 Temurin 均可）。
- Android SDK：`ANDROID_HOME` 指向 SDK 目录；需要的包是 `platforms;android-37.0`（stable channel 的包名带 `.0`）与 `build-tools;37.0.0`。
  `compileSdk` 固定 37（glide 5.0.10 要求 minCompileSdk=37，别降），`targetSdk` 36，`buildTools` 37.0.0。
  CI 里安装命令：`yes | sdkmanager --channel=0 "platforms;android-37.0" "build-tools;37.0.0"`。
- 一次性准备（Windows 示例，跨平台同理）：

  ```bash
  cp source/local.properties.example source/local.properties   # 填 sdk.dir 与 keystore 路径/alias/密码
  cp <你的 release.jks> source/app/libs/release.jks             # 或改 local.properties 里的 storeFile
  ```

- 构建（`source/` 目录下）：

  ```bash
  ./gradlew assembleMobileRelease assembleLeanbackRelease
  # Windows: gradlew.bat assembleMobileRelease assembleLeanbackRelease
  ```

  产物在 `source/app/build/outputs/apk/{mobile,leanback}/release/`。
- 构建后裁剪（按 ABI 删非本 ABI 的 Python 资产并重签）：

  ```bash
  python scripts/strip_other_abi.py app/build/outputs/apk/mobile/release   app/libs/release.jks <alias> <storePass> <keyPass>
  python scripts/strip_other_abi.py app/build/outputs/apk/leanback/release app/libs/release.jks <alias> <storePass> <keyPass>
  ```

  之后删掉 `source/local.properties` 与 `source/app/libs/*.jks`，再提交。

- 模拟器（仅调试用）：AVD `oktv`，`emulator -avd oktv -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 2048`。注意模拟器只有 x86_64，没有内置 Python 原生库，PY 源只能在真机（arm64/armv7）上跑；验证 debug 包时临时把 `x86_64` 加回 `splits.include`，验证后还原。

## 关键架构

- **Python 运行时完全内嵌**：`chaquo` 模块编进宿主（`include ':chaquo'` + `implementation project(':chaquo')`），9 个 Python `.so` 在 `app/src/main/jniLibs/<abi>/`，Python 资产在 `app/src/main/assets/python/<abi>/chaquopy/`（`noCompress += ['imy','pem']`）。
- `com.fongmi.chaquo.Platform` 从宿主 assets 解压/加载；`catvod` 的 `RuntimeModule` 里已无 `PYTHON` 枚举。
- 改 Python 侧代码后必须跑 `python scripts/pack_python_app.py` 重打 `app.imy` 并同步 `build.json` 的 sha1，再构建。
- 模块管理已移除。
- 本地 PY 源：`files/py/`（主）+ `/sdcard/TV/py/`（可见）；`VodConfig.mergeLocalPy()` 排在最前；`PySourceDialog` 带「检测解析」。
- 播放引擎固定为 ExoPlayer（1.2.0 起已删 MPV / FFmpeg 库，安装包 99 MB → 48 MB）。

## 版本要点

- 1.1.x：图标 5 套内置（全息黑 / 纯白 / 天蓝 / 青绿 / 极光）、TV 历史清空、PY 资源管理（磨砂底、拖动排序、隐私分组）、检测解析修复。
- 1.2.0：删 libmpv / FFmpeg、按 ABI 裁 Python 资产与 `splits`（只发 arm64-v8a / armeabi-v7a）。
- 1.2.1：从零补齐弹幕（`danmaku/` 包：Item / Parser / View / Api；`setting/DanmakuSetting`；设置面板、播放页弹幕按钮、自动搜）。
- 1.2.2：弹幕设置面板重排（竖屏贴底 / 横屏右下角小面板 / 可滑动）；修复 `InputDialog` 未 attach 调 `getString()` 的崩溃。
- 1.2.3：轨道分配重写（修显示区域失效与弹幕重叠）；滑块改 26dp 小爱心；去掉服务类型选择。
- 1.2.4：弹幕设置/弹幕卡片磨砂透明底；横线穿小爱心滑块；自动采集开关 + 多条自定义搜索接口；修弹幕关闭失效；点版本号从 Releases 检查更新。
- 1.2.5：设置页最下栏「关于」（隐私政策说明 / 免责声明 / 进仓库查看）；合并上游设置页「免责声明 / 开源许可（GPL-3.0）」两行。

## 发版流程

1. `app/build.gradle` 改 `versionCode`（1.2.x → 12xx）与 `versionName`。
2. 构建 → `strip_other_abi.py` 裁剪重签 → `apksigner verify` 四包。
3. `releases/vX.Y.Z/` 只保留 `SHA256SUMS.txt` 与 `README.md`（旧版本目录删掉，历史留在 CHANGELOG）；4 个 APK 上传到 GitHub Release 附件，不进 git。
4. 更新 `CHANGELOG.md`、`README.md`、`docs/HANDOFF.md`。
5. 提交 → 推送 `main` → 打 tag `vX.Y.Z` → 建 GitHub Release（附件用 ASCII 名 `QianyingTV-<ver>-{mobile,tv}-{arm64_v8a,armeabi_v7a}.apk`）。
