# 千映影视（源码工程）

本项目为 [FongMi/TV](https://github.com/FongMi/TV) 5.9.4 的免费开源二次开发版本，
遵循 GPL-3.0，完整源码公开，不收费、不内置任何影音资源。

二改起始日期：2026-12-20；当前版本见 `../CHANGELOG.md`。

- 项目主页与说明：<https://github.com/JTYAD/qianying-tv>
- 免责声明：`../DISCLAIMER.md`
- 许可证：`../LICENSE.md`
- 构建说明：见根目录 `README.md` 与 `../docs/HANDOFF.md`

## 从源码构建

要求：JDK 21、Android SDK Platform 37 / Build Tools 37.0.0。

1. 生成自己的签名证书（仅示意，密码请自行替换）：

   ```bash
   keytool -genkeypair -v -keystore my-release.jks -alias mykey \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. 复制 `local.properties.example` 为 `local.properties`，填写 `sdk.dir` 与 keystore 路径、alias、密码。

3. 构建手机 / 电视版：

   ```bash
   ./gradlew assembleMobileRelease assembleLeanbackRelease
   # Windows: gradlew.bat assembleMobileRelease assembleLeanbackRelease
   ```

产物在 `app/build/outputs/apk/`。签名证书与 `local.properties` 属本地私有文件，不随仓库分发；
使用自签证书构建的包无法覆盖安装官方发布版，需先卸载。

## 修改说明

本工程为 FongMi/TV 5.9.4 的修改版（GPL-3.0 第 5(a) 条），主要改动：内嵌 Python 运行时、去掉 MPV/FFmpeg 引擎、
按 ABI 裁剪、新增弹幕功能与「关于」页等。逐版本改动见根目录 `CHANGELOG.md`。
