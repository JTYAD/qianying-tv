# 千映影视 1.2.5 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.5-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| 千映影视-手机版-1.2.5-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| 千映影视-电视版-1.2.5-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.5-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1205`、`versionName=1.2.5`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.4。

## 1.2.5 改了什么

### 新增「关于」页（设置页最下栏入口）

- 手机端 `fragment_setting.xml`、电视端 `activity_setting.xml` 的版本行下面各加一行「关于」（`about` / `aboutText`），点击进 `AboutActivity`。
- `AboutActivity`（main 源集，两端共用）顶部显示应用名 + 当前版本号，下面三个按钮：
  1. **隐私政策说明** → 点进 `AboutTextActivity` 只读正文页，内容是「不收集、不保存任何账号密码」等大白话说明（6 节：不收集账号密码 / 数据只存在本机 / 联网都用来干什么 / 用到的权限 / 未成年人保护 / 说明更新），文案在 `assets/about_privacy.txt`。
  2. **免责声明** → 点进 `AboutTextActivity` 展示仓库 `DISCLAIMER.md` 原文（全文照搬，Markdown 的 `##` 小标题转成【】），文案在 `assets/about_disclaimer.txt`。
  3. **进入仓库查看** → 用系统浏览器打开 `https://github.com/JTYAD/qianying-tv`（没有浏览器则复制地址并提示）。
- 正文页文本可长按选中复制，可上下滚动；两个页面都已在 `app/src/main/AndroidManifest.xml` 注册。
- 已合并上游 main（`223c4ea`：设置页「免责声明 / 开源许可（GPL-3.0）」两行 + `DisclaimerDialog` / `LicenseDialog`）。设置页底部顺序：版本 → 关于 → 免责声明 → 开源许可（GPL-3.0）。

## 已验证

- 模拟器（Android 16 / x86_64 debug 包）：设置页底部出现「About / Privacy policy」行 → 点进关于页显示 `千映影视 1.2.5` + 三个按钮 → 点「Privacy policy」进入正文页显示隐私说明全文 → 返回 → 点「Disclaimer」进入正文页显示免责声明全文（含【词语约定】【软件性质与内容来源】等小标题）→ 返回关于页，全程无崩溃。
- Release 4 包 `apksigner verify` 全部通过，证书指纹不变。
