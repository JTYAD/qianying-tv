# 千映影视 2.3.7 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.3.7-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.3.7-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.3.7-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.3.7-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2307`、`versionName=2.3.7`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.3.7 修了什么

### 1. 固定颜色色点整排消失（2.3.6 引入）
- `DanmakuSettingDialog.bindColors()`：色点槽位用了 `android.widget.LinearLayout.LayoutParams(0, WRAP, 1f)`，但 `colorGroup` 是 `androidx.appcompat.widget.LinearLayoutCompat`（不是 android.widget.LinearLayout 的子类）——`addView` 时 params 被转成 `LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams)`，weight 丢失 → 槽位宽度 0 → 9 颗色点只剩 28dp 行高、整排看不见（手机/TV 都有）。
- 改成 `LinearLayoutCompat.LayoutParams(0, WRAP_CONTENT, 1f)`：28dp 色点、weight 等分铺满整行，间距随面板宽度自动拉开（「一排拉长舒缓」）。
- 点选色点后 `bindColors()` 重建整排，TV 焦点现在放回刚选中的色点（以前重建后焦点掉回标题行）。

### 2. 帧率 / 加载超时弹窗
- `DanmakuValuePicker` 重写：改用 `GlassAlertBuilder(requireActivity()).setSingleChoiceItems(items, checked, ...)` —— 与「添加弹幕接口」弹窗同一套玻璃样式背景（`GlassUi.glassDrawable(24)` + 模糊），无标题；点选即回调写入并关闭；TV 打开聚焦当前档位，上下键切换、OK 确认。
- `onStart()` 将窗口宽度收到 240dp（Material 单选列表默认约 413dp），高度自适应。

### 3. TV 滑块焦点 / 左右键
- `HeartSeekBar` 焦点态绘制白色描边 + 爱心放大不变；左右键逐次调用 `stepBy` 调值不变（偏移滑杆 `setKeyStep(1)` 每按一次 ±1 秒，长按加速 2×/5×）。
- 实测：偏移滑杆聚焦时白圈可见，左键连按 0 → -4 秒；左右键各键都生效。

### 实测（AVD API 30，mobile / leanback debug）
- 手机弹幕面板：9 颗色点在整宽内均匀铺开（选中颗白圈）；TV 面板：9 颗色点在一行内均匀铺开。
- TV：色点 OK → `danmaku_color_mode=2`、`danmaku_color` 写入，焦点留在所选色点；↓ 继续到字号滑杆。
- TV：帧率弹窗列表 240dp 宽（30/60/90/120 FPS），聚焦当前档 90 FPS，↓/OK 生效。
