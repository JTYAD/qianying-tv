# 千映影视 1.2.9 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.2.9-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.2.9-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.2.9-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.2.9-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1209`、`versionName=1.2.9`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.8。

## 1.2.9 改了什么

### TV 弹幕设置卡片：选中项整块背景高亮

原来弹幕设置面板里只有「启用弹幕 / 自动搜索」这类行有卡片底，而且只有里面的 `MaterialSwitch` 可聚焦——TV 遥控器选中时只有那个小开关在变，**整块卡片背景不变，看不清停在哪一项**。现在全部改成「整行/整块 = 焦点单元」：

- 新增 `selector_danmaku_card.xml` + `shape_danmaku_card_focused.xml`：焦点/按下 = 亮底 `#66FFFFFF` + 2dp 白描边、圆角 16dp（和设置页其它 `selector_item` 的高亮观感一致）；普通态沿用 `shape_danmaku_card`。
- `view_danmaku_setting_panel.xml` 里全部交互项换成 `selector_danmaku_card` + `clickable/focusable/focusableInTouchMode`：
  - Reset 按钮、启用弹幕行（`enableRow`）、弹幕颜色模式（`colorModeText`）、帧率行（`fpsRow`，新增 id）、跟随倍速行（`followRow`，新增 id）、自动搜索行（`autoRow`）、添加接口（`apiAdd`）。
  - 5 条横线小爱心滑块（`textSizeSeek / lineSpacingSeek / alphaSeek / speedSeek / areaSeek`）也加整条背景，选中时整条横线区域亮底 + 白描边。
  - 9 个颜色点：可聚焦，焦点态用 `StateListDrawable` 画 3dp 白粗圈（选中 2dp 白圈、其它淡圈）。
  - 内部的 `enableSwitch / followSwitch / autoSwitch` 改为 `focusable=false`，不再抢焦点，整行才是选中单元。
- `DanmakuSettingDialog`：帧率、跟随倍速从左边的值文本改成整行点击（`fpsRow` / `followRow`）；API 列表每一行也换成 `selector_danmaku_card` 并设为可聚焦；`setOnShowListener` 里 TV 默认把焦点放到 `enableRow`，打开面板就能看到整块高亮。

### 在线版本刷新卡片（复核）

`VersionUpdateDialog` 的两个按钮已经是 `selector_dialog_button`（普通 `#33FFFFFF` ↔ 焦点 `#66FFFFFF` + 2dp 白描边）、`focusable/focusableInTouchMode/clickable` 全套，弹窗默认聚焦「下载新版本」，左右键切换高亮——这是 1.2.8 已做的，本次复核不变。

## 已验证

- 模拟器（Android 16 x86_64，leanback debug）：TV 播放设置 → Danmaku setting 打开面板，焦点默认在 `enableRow` 且整块亮底白边；DPAD 下移依次到 `colorModeText` → 色点 → `textSizeSeek…areaSeek` → `fpsRow` → `followRow` → `autoRow` → `apiAdd`，每一项都整块高亮；上移到顶回到 `reset`。
- 四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
