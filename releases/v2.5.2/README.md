# 千映影视 2.5.2 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.5.2-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.5.2-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.5.2-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.5.2-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2502`、`versionName=2.5.2`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.5.2 改了什么（设置页图标换新）

### 按《千映设置页按钮图标包》落地
- 新增 `main/res/drawable/ic_setting_{player,py_source,app_icon,size,incognito,doh,cache,version,about,backup,restore,theme_color,source,wall_default}.xml`（24 网格 / 描边 1.8 / tint #B9F2DC 线性风格）。
- 覆盖 `ic_setting_home / ic_setting_history / ic_setting_refresh` 与两端 `ic_setting_card_{vod,live,wall}`。
- 两端设置行行首插入 22dp 图标（`marginEnd=14dp`、装饰属性齐全）：TV → player / pySource / appIcon / size / incognito / doh / backup|restore / cache / version / about；手机 → 再加 themeColor。
- 手机 backup/restore（id 在 TextView）：`app:drawableStartCompat` + `drawablePadding=8dp` + `gravity=center`；TV backup/restore 行 `gravity=center`。
- `wallDefault` 圆钮 `src` 改 `ic_setting_wall_default`。

### 补充（脚本未覆盖）
- 填源按钮源地址文字两端 `vodUrl/liveUrl/wallUrl` 加 `app:drawableStartCompat="@drawable/ic_setting_source"` + `drawablePadding=4dp`（TV 布局补 `xmlns:app`），`ic_setting_source.xml` 不留死资源。
- 修脚本在 Windows 写 CRLF 导致整文件 diff 的问题（还原 LF）。

### 红线 / 验证
- Java 零改动；所有 id、TV 23 项 nextFocus 矩阵未动；`scripts/check_regression.py` 88 项 PASS；两端编译通过。
- AVD API 30 leanback / mobile debug 截图核对：TV 三卡与各行图标、手机各行与 backup/restore 图标均正常显示。
