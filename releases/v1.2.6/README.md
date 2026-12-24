# 千映影视 1.2.6 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.6-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| 千映影视-手机版-1.2.6-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| 千映影视-电视版-1.2.6-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.6-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1206`、`versionName=1.2.6`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.5。

## 1.2.6 改了什么

### 1. 仓库合规整改（P0 六项）

- 根目录新增 `LICENSE.md`（GPL-3.0 全文，GitHub 可识别仓库级许可证）。
- `docs/HANDOFF.md` 重写为「交接与构建说明」：删除明文签名密码 / alias，去掉本机硬编码路径，改 `JAVA_HOME` / `ANDROID_HOME` 写法；补充 `strip_other_abi.py` 参数说明与发版流程。
- 删除 `source/.github/FUNDING.yml`（原指向上游作者赞助）。
- 重写 `source/README.md`：去掉上游文档站、Telegram 群、Star History、CatVodSpider 链接，标注「FongMi/TV 5.9.4 二改 + 构建说明」。
- 新增 `source/local.properties.example`；根 `README.md` 构建段改为跨平台 + 自备 keystore 说明（不再提「签名备份.zip」）。
- 根 `README.md` 顶部加「上游来源与二改声明」块；App「关于」页新增一行 `about_source`：「上游来源：FongMi/TV 5.9.4（GPL-3.0）二次开发，永久免费开源，不收费、不设卡密」。

### 2. 仓库整洁整改（P1）

- `source/PORT_NOTES.md` 归档到 `docs/archive/PORT_NOTES-oktv-mpv.md`。
- 删除 `app/build.gradle` 的 `runtimeCatalog` 占位与 `AndroidManifest.xml` 对应 meta-data（指向上游的 catalog 地址）。
- 删除未 include 的上游目录：`source/nodejs`、`source/thunder`、`source/quickjs`、`source/runtime`、`source/newpipe`、`source/website`、`source/other/tools/{bfg.jar,cleaner.bat}`；保留 `source/other/image/` 与 `app/libs/{hook-release.aar,tvbus-release.aar}`。
- 删除 `source/.github/workflows/pages.yml`。
- 重写 `.gitignore`（不再误伤 `gradle-wrapper.properties`，去掉 `libmpv.aar` 残留）；`source/.gitignore` 加 `!gradle/wrapper/gradle-wrapper.properties`、`!local.properties.example`，`gradle-wrapper.properties` 入库。
- 新增 `source/gradle.properties`（JVM 内存、caching、configuration-cache、parallel）。

### 3. 工程质量整改（P2）

- 新增 `.github/workflows/build-check.yml`（push/PR 自动构建 mobile + leanback debug，临时 debug keystore，无需私钥）。
- 新增 `.github/workflows/release.yml`（tag `v*` 触发；需要 Secrets：`KEYSTORE_BASE64` / `KEY_ALIAS` / `KEY_PASSWORD` / `STORE_PASSWORD`；跑 strip_other_abi 后发 Release）。
- 新增 `scripts/sync_disclaimer.py`：从 `DISCLAIMER.md` 生成 `assets/about_disclaimer.txt`，避免两份手抄。
- Issue 模板移到仓库根 `.github/ISSUE_TEMPLATE/`（GitHub 只认根目录），内容改为本仓库链接；`config.yml` 加仓库主页链接；已打开仓库 Issues。
- 根 README 加「反馈请提本仓库 Issue，勿提交上游」。

### 4. 设置页与关于页调整

- 设置页只保留「版本」与「关于」两行：去掉上游合并进来的「免责声明」「开源许可（GPL-3.0）」两行（外面不再出现）。
- 「关于」页现在四个按钮：隐私政策说明 / 免责声明 / 开源许可（GPL-3.0）/ 进入仓库查看；开源许可点进 `AboutTextActivity` 展示 `assets/license.md`（GPL-3.0 全文）。

## 已验证

- 清理目录与 runtimeCatalog 后，mobile / leanback 两个 flavor 均编译通过。
- Release 4 包 `apksigner verify` 全部通过，证书指纹 `2eb43904…6b93e` 不变。
