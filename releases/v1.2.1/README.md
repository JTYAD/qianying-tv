# 千映影视 1.2.1 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.1-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| 千映影视-手机版-1.2.1-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| 千映影视-电视版-1.2.1-arm64_v8a.apk | 48.2 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.1-armeabi_v7a.apk | 42.0 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1201`、`versionName=1.2.1`，4 个包均 `apksigner verify` 通过；签名证书不变，可直接覆盖安装 1.2.0。

## 1.2.1 改了什么：弹幕功能（新实现）

上游 5.9.4 的弹幕只有布局和文案，Java 实现是空壳（`PORT_NOTES.md` 也记了这一点）。这次补齐整套弹幕：

### 1. 设置 → 播放设置 → 弹幕设置（新入口）

新增 `DanmakuSettingDialog`（共用 `view_danmaku_setting_panel.xml`），手机/电视都能进：

- **启用弹幕**开关（`danmaku_enabled`）
- **弹幕颜色**：一排色点可点（白/黄/青/粉/紫/淡紫/青绿/橙/红），右侧文字切换模式：默认 / 随机 / 固定颜色 / 渐变色
- 字号、行距、透明度、速度、显示区域 5 个滑块，实时写 Prefers
- 帧率（点一下在 30/60/90/120 循环）、跟随倍速开关
- **弹幕接口**：自动 / 搜索接口 / 弹弹Play v2 / LogVar 兼容，四选一；「搜索接口」一行可填自定义 URL（支持 `{name}` / `{episode}` 占位符）；「自定义名称」一行给接口起名字
- 设置页「播放设置」里新增「弹幕设置」行并显示当前开关状态

### 2. 播放界面弹幕按钮（手机 + 电视）

控制条上的弹幕图标点开 `DanmakuMenuDialog`：

- 关闭弹幕 / 启用弹幕（按当前状态切换文案）
- 重新加载弹幕（按当前片名重新搜）
- 搜索弹幕（`DanmakuSearchDialog`：片名 + 集数两个输入框，列出结果点一条就加载）
- 弹幕设置（直接打开上面的设置面板）

手机版控制条上的 `danmaku` ImageView 之前是 `gone`，现在显示并把点击接到菜单；电视版 `control.action.danmaku` 也接上。

### 3. 弹幕渲染（不依赖第三方库）

- `DanmakuView`：透明 Canvas 层盖在播放器上，滚动 / 顶部 / 底部三种模式，自己排轨道、算 x 坐标；颜色支持随机 / 固定 / 渐变色（LinearGradient），透明度、字号、行距、速度、显示区域、帧率全按设置生效；跟随倍速开关会联动播放速度
- `DanmakuParser`：支持 B 站 XML（`<d p="秒,模式,字号,颜色">`）、逐行 TXT（`[秒,模式,字号,颜色]文本`）、弹弹Play / 通用 JSON（`comments` / 数组）
- `DanmakuApi`：三种服务
  - 通用搜索接口：URL 带 `{name}`/`{episode}` 走 GET，否则 POST 表单；响应 `[{name,url}]` 或 `{data:[...]}`，之后按 url 下载弹幕文件
  - 弹弹Play v2：`/api/v2/search/episodes?anime=` 拿 episodeId，`/api/v2/comment/{id}` 取弹幕；带 X-AppId / X-Signature
  - LogVar 兼容：同通用结构，默认 `https://api.logvar.com/api/v1/search`

### 4. 识别正在播放的视频，自动联动弹幕

播放器 `STATE_READY` 时用**当前播放的片名（`getName()` / `History.getVodName()`）+ 集数备注（`History.getVodRemarks()`）** 自动调用 `DanmakuApi.search()`，取第一条结果下载并加载；`DanmakuView.seek(player().getPosition())` 对齐当前位置。`mDanmakuPlaybackId` 用当前集 id 判断，切集后会自动重新搜（手机 `getVodId().hashCode()`，电视 `History` 的 id 或片名 hash）。`onTimeChanged` 每秒 `syncDanmakuPosition()` 把播放位置和倍速同步给弹幕层。

### 5. 其它

- 版本号 1.2.1（versionCode 1201）
- 体积保持 1.2.0 的水平（48 MB / 42 MB，Python 资产按 ABI 裁剪、MPV 库已删）

## 新增/修改文件

| 文件 | 说明 |
|---|---|
| `danmaku/DanmakuItem.java`、`DanmakuParser.java`、`DanmakuView.java`、`DanmakuApi.java` | 新增弹幕模型 / 解析 / 渲染层 / 接口客户端 |
| `setting/DanmakuSetting.java` | 新增弹幕设置存取 |
| `ui/dialog/DanmakuSettingDialog.java`、`DanmakuMenuDialog.java`、`DanmakuSearchDialog.java`、`InputDialog.java` | 新增弹幕设置面板 / 弹幕菜单 / 搜索 / 通用输入框 |
| `res/layout/view_danmaku_setting_panel.xml`、`dialog_danmaku_menu.xml`、`dialog_danmaku_search.xml`、`adapter_danmaku_item.xml`、`drawable/shape_danmaku_card.xml` | 新增弹幕 UI 资源 |
| `ui/adapter/DanmakuAdapter.java` | 改用新 item 布局 |
| mobile/leanback `VideoActivity.java`、两端 `activity_video.xml` | 加 `DanmakuView`、弹幕按钮接线、自动加载与进度同步 |
| mobile `SettingPlayerFragment.java` + `fragment_setting_player.xml`、leanback `SettingPlayerActivity.java` + `activity_setting_player.xml` | 播放设置里新增「弹幕设置」入口 |
| 三套 `strings.xml` | 新增 23 条弹幕文案 |
| `app/build.gradle` | versionCode 1201 / versionName 1.2.1 |

> 原先 5.9.4 留下的 18 个「空壳」弹幕布局/XML 已删除（`dialog_danmaku*.xml`、`view_danmaku_*.xml`、`fragment_setting_danmaku.xml`、`activity_setting_danmaku.xml`、旧的 `adapter_danmaku.xml` 等），换成上面这套新实现。
