# 千映影视 1.2.10 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.2.10-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.2.10-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.2.10-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.2.10-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1210`、`versionName=1.2.10`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.9。

> 打包前已合并上游 PR #7~#9：`targetSdk` 37 → 36（`compileSdk` 保持 37、`buildTools` 37.0.0）、CI SDK 包名修正（`platforms;android-37.0` + `build-tools;37.0.0`，stable channel）、`gradlew` 可执行位。

## 1.2.10 改了什么

### 1. TV 弹幕设置面板：上下键焦点链修好

- 根因：面板的 `nextFocus` 没写，焦点走的是系统自动推导——`reset` 与下面的 `enableRow` 之间被 `enableSwitch`（已 `focusable=false`）等不可聚焦节点打断，导致在 `reset` 上按 ↓ 跳不到「启用弹幕 / 颜色模式」，得按右键绕过去。
- 修：在 `view_danmaku_setting_panel.xml` 里把纵向焦点链显式写死：
  `reset ↓ enableRow ↓ colorModeText ↓ 色点组 ↓ textSizeSeek ↓ lineSpacingSeek ↓ alphaSeek ↓ speedSeek ↓ areaSeek ↓ fpsRow ↓ followRow ↓ autoRow ↓ apiAdd`（并补上对应的 `nextFocusUp` 反向链）。`reset` 另加 `nextFocusDown/Left → enableRow`。
- 模拟器实测（TV）：打开面板焦点在 `enableRow`；按 ↑ 到 `reset`；按 ↓ 回 `enableRow` → `colorModeText` → 色点 → `textSizeSeek` → `lineSpacingSeek` → `alphaSeek` → `speedSeek` → `areaSeek` → `fpsRow` → `followRow` → `autoRow` → `apiAdd`，全程一按一档，不再需要按右键。

### 2. TV「关于」页：遥控器可选 + 选中整块背景高亮

- 根因：四个按钮（隐私政策说明 / 免责声明 / 开源许可 / 进入仓库查看）只有 `focusable="true"`，缺 `focusableInTouchMode`，TV 遥控器无法把焦点给它们；背景还是静态 `shape_danmaku_card`，没有焦点态。
- 修：四个按钮背景换 `selector_danmaku_card`（焦点亮底 + 2dp 白描边），补 `focusableInTouchMode="true"`；`AboutActivity.initView` 在 TV（`Util.isLeanback()`）进入页面后把焦点放到第一个按钮 `privacyRow`。
- 模拟器实测（TV）：进关于页焦点默认在 `privacyRow`，按 ↓ 依次 `disclaimerRow` → `licenseRow` → `repoRow`，每项整块亮底白边。
- 版本号 1.2.10（versionCode 1210）。

## 已验证

- 模拟器（Android 16 x86_64，leanback debug）：弹幕面板焦点链一按一档（列表见上）；关于页默认焦点 + 上下切换正常。
- 四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
