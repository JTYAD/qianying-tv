# 千映影视 1.3.0 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.3.0-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.3.0-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.3.0-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.3.0-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1300`、`versionName=1.3.0`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.10。SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.0 改了什么

### 1. 性能优化：识别/加载更快

- **`RuntimeModule.refresh()` 加 5 秒节流**：原来 `App.onActivityResumed` 每次 Activity 切换都对 8 个外部运行时模块做一遍 `PackageManager.getPackageInfo` IPC 查询（切页就卡一下）；现在 5 秒内只查一次，并且改成 `handler.post` 延后到下一帧执行，不挡页面显示。
- **繁简转换加结果缓存**（`catvod/utils/Trans.java`）：站点名/分类名这类短串每次加载配置都会 `convert` 一次，现在按字符 + 原文缓存，命中直接返回（缓存上限 4096 条，超了清空）。
- **站点去重换 LinkedHashMap**：`VodConfig.initSite` 原来用 `stream().distinct()`，每个 Site 都会调 `Objects.hash(key)`；改成 `LinkedHashMap.putIfAbsent` 一遍过，几百个站点时省掉大量无谓哈希。
- **首页内容 15 秒短缓存**：`SiteViewModel` 同一站点 15 秒内重新进首页直接用上次结果（`RecResult` 序列化进 Prefers），不再重发请求；手动刷新走 `notifyCategories=true` 不读缓存。

### 2. TV「关于」页正文可以连续滚动了

- 根因：`activity_about_text.xml` 的 `content` 是 `textIsSelectable="true"`，`ScrollView` 本身不可聚焦 —— 遥控器按一次下键，焦点就被 TextView 的选区/滚动逻辑吃掉，再按没反应。
- 修：`ScrollView` 设 `focusable/focusableInTouchMode=true`，`content` 改 `focusable=false` + `textIsSelectable=false`；`AboutTextActivity` 在 TV 进入时把焦点给 `ScrollView`，并覆写 `dispatchKeyEvent`：上下键每次滚半屏（`canScrollVertically` 判断，能滚就滚，到顶/底再交给系统）。进页面默认焦点就在滚动容器上。
- 模拟器实测：隐私政策页、GPL-3.0 许可页（很长）连按 ↓ 8 次持续滚动；连按 ↑ 10 次回到顶部。

### 3. 手机扫码「推送」页新增弹幕接口配置推送

- `assets/index.html` 的 Push 面板下部新增「弹幕接口」卡片：一个 URL 输入框 + 推送按钮（`danmaku_api_url` / `pushDanmakuApi()`），中英繁三套 i18n 文案补齐。
- 新端点：`POST /action` → `do=danmaku_api&url=<接口地址>`（`server/process/Action.onDanmakuApi`），校验必须是 http/https，去重后写入 `DanmakuSetting.addApi()`（存 `danmaku_api_list`），电视端弹 Toast「已收到手机推送的弹幕接口」。
- 模拟器实测：`POST /action` body `do=danmaku_api&url=https://test.example.com/dm` → `danmaku_api_list = 接口 1|https://test.example.com/dm`；本地服务返回的页面 HTML 里已含 `danmaku_api_url` 输入框。

## 已验证

- 模拟器（Android 16 x86_64，leanback + mobile debug）：关于页 3 个正文页连续滚动正常；`/action` 弹幕接口写入 Prefers 成功；页面 HTML 含新输入框。
- 四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
