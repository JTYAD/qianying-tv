# 千映影视 2.3.9 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.3.9-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.3.9-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.3.9-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.3.9-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2309`、`versionName=2.3.9`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.3.9 改了什么（签名 V1 + V2）

### 之前的签名
2.3.8 及以前的发版包：AGP 本地只签 v2，CI 里 `strip_other_abi.py` 用 apksigner 默认方案重签 → `v1 false / v2 true / v3 true`（V2+V3）。

### 现在
- `source/scripts/strip_other_abi.py`：`apksigner sign` 加
  `--v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false`；
  签完 `apksigner verify --verbose --min-sdk-version 21` 复核（v1=true、v2=true、v3=false），不符合就报错不落盘。
  注：APK minSdk=24，`verify` 默认按 24 只验 v2，会报 `v1 false`；带 `--min-sdk-version 21` 才会去验 v1 的 JAR 签名。
- `source/app/build.gradle`：`signingConfigs.release` 加 `enableV1Signing = true`、`enableV2Signing = true`、`enableV3Signing = false`、`enableV4Signing = false`，本地也签 v1+v2。
- 密钥/证书不变（SHA-256 `2eb4390470ad04fad4107afd627eb5fa77a2d19d63300e3ace83ed104086b93e`），新旧版本同签名，可互相覆盖升级。

### 本地实测
- 用签名备份 keystore 在临时目录跑 `strip_other_abi.py`：
  `apksigner verify --verbose --min-sdk-version 21` → `v1 true / v2 true / v3 false / v4 false`；
  APK 内 `META-INF/OKSYS.SF`、`META-INF/OKSYS.RSA` 存在。
