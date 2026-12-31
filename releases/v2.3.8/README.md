# 千映影视 2.3.8 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.3.8-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.3.8-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.3.8-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.3.8-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2308`、`versionName=2.3.8`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.3.8 改了什么（两个弹幕弹窗缩小）

### 弹幕设置面板（DanmakuSettingDialog.applyWindow）
| | 之前 | 现在 |
|---|---|---|
| 手机竖屏 | 宽 = 整屏（100%），高 72% | 宽 `min(88% 屏宽, 330dp)`，高 62%（左右留边、底部居中） |
| 横屏 / TV | 宽 `min(420dp, 42%)`，高 86% | 宽 `min(380dp, 38%)`，高 80% |

### 播放弹幕菜单（DanmakuMenuDialog + dialog_danmaku_menu.xml）
- 窗口：`WRAP_CONTENT` → 固定 220dp 宽（2.3.6 新增的「时间偏移微调」行带 `layout_weight=1`，wrap_content 下会把窗口撑到接近整屏）；
- 行内边距 16dp→12dp；文字 16sp→14sp；根容器 padding 8dp→6dp、底部 16dp→8dp。

### 实测
- AVD API 30 手机 debug：面板 330dp 宽（约 84% 屏宽）居中、高 62%，左右有边距，滚动正常、9 色点一行等分。
- AVD API 30 leanback debug：面板在右下 315dp 宽（0.38 屏宽）/ 80% 高，焦点高亮、色点等分正常。
- 弹幕菜单只能从播放页进入，模拟器无片源未截屏；尺寸由代码固定（220dp）与字号调整保证。
