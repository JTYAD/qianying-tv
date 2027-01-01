# 千映影视 2.4.2 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.2-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.2-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.2-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.2-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2402`、`versionName=2.4.2`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.2 改了什么

### 1. 弹幕菜单去掉「时间偏移微调」
- `dialog_danmaku_menu.xml`：删除 `@+id/offset` 行（2.3.6 加的，行尾显示当前偏移值）。
- `DanmakuMenuDialog`：删除对应 `offsetValue` / `offset.setOnClickListener` 代码。
- 菜单剩 4 项：关闭弹幕 / 重新加载弹幕 / 搜索弹幕 / 弹幕设置。偏移滑杆仍在弹幕设置面板里（`DanmakuSettingDialog`）。

### 2. 手机版弹幕搜索弹窗背景
- `DanmakuSearchDialog.onCreateDialog`：`binding.getRoot().setBackgroundResource(R.drawable.shape_danmaku_frost)`。
- 原因：弹窗内文字是白色，但 `GlassUi.glassDrawable` 在手机白天模式取 `GLASS_FILL_DAY`（#D9EEF0F4 浅灰白）→ 白字看不清；改深色磨砂（#B3262632 + 白 28% 描边，20dp 圆角）后与弹幕设置 / 弹幕菜单一致。
