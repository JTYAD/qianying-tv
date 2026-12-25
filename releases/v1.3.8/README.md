# 千映影视 1.3.8 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.3.8-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.3.8-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.3.8-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.3.8-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1308`、`versionName=1.3.8`，签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.7。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.8 改了什么

### 在线更新卡片太长、忽略/下载按钮看不见

- 根因：1.3.7 把整篇 CHANGELOG 当 Release 正文，`VersionUpdater.notes()` 逐行塞进「发现新版本」卡片 → 卡片高过屏幕、无滚动，「忽略 / 下载新版本」按钮被顶到可视区外。
- 修：
  - `scripts/release_notes.py` 只生成每段加粗一句的概要（最多 6 条、每条截断 64 字，`1. 2. 3.` 编号），Release 正文用它；线上 v1.3.7 的 Release 正文已同步改成 4 条编号概要。
  - `VersionUpdater.notes()` 只取加粗概要行、清洗 markdown 记号（`cleanNote` 去掉 `#`、`-`、`**`、反引号与行首残留 `*`），截断 64 字；没有加粗行时退回取前几行。
  - `VersionUpdateDialog` 改成 `1. 2. 3.` 编号列表、去掉 ScrollView，`desc` 限 12 行、超长省略 —— 卡片高度有上限，按钮永远在屏内。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 用线上 v1.3.7 正文模拟新抽取逻辑：只出 4 条中文概要（截断 64 字内），不再有整段根因/代码细节。
- `python scripts/release_notes.py 1.3.7 out.md` 输出 4 条概要 + 「完整说明见仓库 CHANGELOG.md。」
