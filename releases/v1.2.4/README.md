# 千映影视 1.2.4 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.4-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| 千映影视-手机版-1.2.4-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| 千映影视-电视版-1.2.4-arm64_v8a.apk | 48.2 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.4-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1204`、`versionName=1.2.4`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.3。

## 1.2.4 改了什么

### 1. 弹幕卡片页与弹幕设置页改磨砂透明底

- 新增 `drawable/shape_danmaku_frost.xml`（半透灰蓝 `#B2333340` + 1dp 白色描边 + 20dp 圆角）。
- `DanmakuSettingDialog` 根布局背景换成它，并在 `applyWindow()` 里对 Android 12+ 设 `window.setBackgroundBlurRadius(24dp)`；窗口背景透明。
- `DanmakuMenuDialog`（播放页弹幕卡片菜单）同样换磨砂底 + 模糊。

### 2. 滑块改回「横线穿过小爱心」

- 重写 `ui/custom/HeartSeekBar.java`：一条 3dp 细横线（已选段粉色高亮）+ 线上 22dp 小爱心；`match_parent` 宽的横线贯穿整个面板宽度，爱心停在当前值位置。
- 按住爱心左右拖动调值；直接点/滑横线上任意位置也能调（点哪跳哪），拖动时爱心放大 1.16× + 震动反馈。
- 字号 / 行距 / 透明度 / 速度 / 显示区域 5 行都是「标签 + 数值」一行，下面紧跟一条横线爱心滑块，恢复上一版的排布。

### 3. 弹幕接口：恢复「自动」开关 + 多条自定义搜索接口

- 新增「自动搜索」行（`autoSwitch` + 状态说明）：开 = 自动采集弹幕（先用你填的搜索接口，拿不到结果再用内置弹弹Play v2）；关 = 只用下面填的搜索接口。
- 「弹幕搜索接口」列表（`apiList`）：点右上「添加」输入 URL 即新增一条，可加多条；点某条可改地址（清空即删除），长按弹确认删除。
- `DanmakuSetting` 新增 `getApiList()/saveApiList()/addApi()/removeApi()`（存 Prefers `danmaku_api_list`，每行「名称|地址」），首次升级会把旧的单条接口自动迁进列表。
- `DanmakuApi.search()`：按列表顺序逐个试；自动开且都没结果时回落内置弹弹Play v2；自动关则不回落。
- 去掉上一版的「弹幕接口」单行（`apiRow` / `nameRow`）。

### 4. 修复：弹幕关闭失效

- 根因：`DanmakuSettingDialog.bindEnable()` 只给 `enableRow`（整行）设了点击，`enableSwitch`（MaterialSwitch）自己会消费点击事件，开关状态翻转了但从不写 Prefers，所以关掉弹幕后实际 `danmaku_enabled` 没变。
- 修：给 `enableSwitch` 挂 `setOnCheckedChangeListener` 落盘并回调；整行点击改成 `enableSwitch.toggle()`。`autoSwitch` 同理（监听写 `danmaku_auto`）。

### 5. 点击版本号刷新版本（从本仓库 Releases 检查更新）

- 新增 `VersionUpdater`：点设置页「版本」行 → 调 GitHub API `repos/JTYAD/qianying-tv/releases/latest`（失败回落 `/releases`），按 `versionName` 比较，挑带本机对应附件（`QianyingTV-<ver>-<mobile|tv>-<abi>.apk`）的最新一条。
- 无更新 → 弹「已是最新版本」提示；有更新 → 弹 `VersionUpdateDialog` 卡片（新版本号 + 更新内容 + 两个按钮：忽略 / 下载新版本）。
- 点「下载新版本」→ `Download` 下载到 `cache/version/`，卡片上显示百分比；下完调系统安装器。忽略会记 `version_ignored`。
- 手机端 `SettingFragment.onVersion`、电视端 `SettingActivity.onVersion` 都接上（原来都是空方法）。
- 仓库 JTYAD/qianying-tv 已改为公开，App 端无需内置任何凭据。

## 已验证

- 模拟器（Android 16 / x86_64 debug 包）：弹幕设置面板磨砂透明底正常、5 条横线爱心滑块显示正常、拖动生效（Display area 60%）；点 `enableSwitch` 后 Prefers `danmaku_enabled=false` 落盘、播放设置里显示「Turn off danmaku」；「自动搜索」开关与「添加」接口入口都在；版本号点击弹出新版本卡片（新版本号 + 忽略/下载两个按钮）无崩溃。
- Release 4 包 `apksigner verify` 全部通过，证书指纹不变。
