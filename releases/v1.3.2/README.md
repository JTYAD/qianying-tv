# 千映影视 1.3.2 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.3.2-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.3.2-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.3.2-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.3.2-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1302`、`versionName=1.3.2`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.1。SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.2 改了什么（快速修复）

- **下载进度百分比恢复**：状态行重新显示「正在下载 45%」（`version_downloading` 带 `%d%%`，三语都改回来），进度数字照常更新，功能不变。
- **只去掉按钮上的 `%d%%` 文案**：新增 `version_downloading_btn`（en `Downloading…` / zh `正在下载` / tw `正在下載`），下载中「下载新版本」按钮改成这个不带数字的固定文案。
- 其它与 1.3.1 一致（TV 选 PY 的「确定」焦点修复、版本行红点）。

## 已验证

- 编译通过（mobile / leanback）；四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
