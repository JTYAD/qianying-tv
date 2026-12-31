# 千映影视 2.3.5 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.3.5-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.3.5-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.3.5-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.3.5-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2305`、`versionName=2.3.5`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.3.5 修了什么（推送 PY 源 0 条）

### 现象
手机勾选 PY 源推送，TV 确认框显示「PY sources 0」，一条也写不进去（手机 9 个、TV 原来 6 个，多出来的 3 个没推过去）。点播 / 直播 / 壁纸 / 弹幕 正常。

### 根因
- `ConfigPushDialog.PyFile`（手机）和 `PushSync.PyFile`（TV）是两个不同类的内部静态类，字段 `name`/`code` 都不在 `proguard-rules.pro` 的 `-keep class com.fongmi.android.tv.bean.**` 范围内；
- release 包 R8 按各自类布局把两端字段改成**不同的短名**（对照 mapping.txt：`DanmakuSetting$ApiItem` 的 `name`/`url` 在两端恰好都是 `x790`/`xlw3`，所以弹幕没坏；两个 `PyFile` 改的名不一样）；
- 手机 `Gson.toJson` 发出的 key（短名）与 TV `Gson.fromJson` 认的 key（另一个短名）对不上 → 解析出 `name=null, code=null` → 被过滤掉 → `py.size()==0`。
- debug 包不混淆，所以模拟器上测不出来。

### 改法
- 手机端 `ConfigPushDialog`：py / 弹幕接口改用 `JsonObject.addProperty("name"/"code"/"url")` 手写数组（字符串字面量，R8 改不了）；
- TV 端 `PushSync`：用 `JsonParser` + `str(o,"name")`/`str(o,"code")`/`str(o,"url")` 按字面 key 读；
- 点播 / 直播 / 壁纸 Config 仍走 Gson（Config 在被 keep 的 `bean` 包里，字段名不会被改）。
- 另修 `writePy`：先写私有目录 `files/py`（播放只认它），可见目录 `TV/py` 单独 try/catch（没有存储权限时不再连带跳过私有目录）。

### 实测
AVD API 30 leanback debug + adb forward 9978：
- POST 3 个 py（含与 TV 已有同名的 `my_spider.py`）→ 确认框「PY sources 3」→ 点 OK → `files/py` 与 `/sdcard/TV/py` 均有 `aaa_new.py` / 覆盖后的 `my_spider.py` / `bbb.py`，设置页 PY resource manager 计数 2→4；
- 弹幕接口手写 JSON 推 1 条，确认框「Danmaku APIs 1」，写入 `danmaku_api_list`。
