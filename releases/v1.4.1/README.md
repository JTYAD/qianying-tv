# 千映影视 1.4.1 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.4.1-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.4.1-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.4.1-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.4.1-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1401`、`versionName=1.4.1`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.4.1 改了什么

### 1. 手机版 PY 资源管理 / 弹幕设置面板：卡片要点两次

- 根因：卡片布局带了 `android:focusableInTouchMode="true"`（为遥控器准备的），触摸模式下第一下只给焦点、第二下才触发点击。
- 修：`utils/Util.oneTapClicks(root, skipIds...)` 递归把「可点击且可聚焦」的控件的 `focusableInTouchMode` 关掉；`DanmakuSettingDialog` 跳过 `enableRow`，`PySourceDialog` 跳过 `remove`、`list`；只在 `Util.isMobile()` 时执行 —— **TV 一行没动**。
- 模拟器验证（mobile debug）：单点「Test all」直接出结果、单点「Danmaku setting」直接开面板、单点「帧率」60→90、单点 Add 直接弹输入框。

### 2. 弹幕接口编号都是「接口 2」

- `DanmakuSetting.addApi` 之前把「接口 N」当名字存盘，删一条再加一条就撞名。
- 现在自动名不落盘（`normalizeName` 把「接口 N」归一为空，读旧数据时同样归一），显示按当前位置重新编号。旧数据两条「接口 2」→ 显示「接口 1」「接口 2」。

### 3. 弹幕协议兼容

- `DanmakuParser.parseBytes(byte[])`：识别 gzip → 先按 B 站 seg.so protobuf 解析（`DmSegMobileReply.elems`：progress(ms)/mode/fontsize/color/content，手写 wire-format）→ 不行再当 UTF-8 文本走 B 站 XML / JSON / TXT。
- JSON 字段别名：`time/t/progress`、`mode/type`、`color/c`、`size/fontsize/s`、`text/content/msg/body/m`；时间按量级区分秒/毫秒。
- `DanmakuApi`：下载改 `fetchBytes()`（带 Referer），`load()` / `loadDandan()` 都走 `parseBytes`。
