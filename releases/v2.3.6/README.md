# 千映影视 2.3.6 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.3.6-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.3.6-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.3.6-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.3.6-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2306`、`versionName=2.3.6`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.3.6 改了什么（弹幕改造执行书 3）

> 注：执行书里列的「工作区交付 Java 文件」未随附件提供，以下为按执行书规格与现有 2.2.0 弹幕代码重写的实现（公开方法签名保持兼容）。

### 零配置自动弹幕
- 新增 `danmaku/BiliPublicSource.java`：B 站公版免鉴权 `search/type`（先取 buvid3 cookie，否则 412）→ `player/pagelist` 按集号选 cid → `x/v1/dm/list.so`（raw-deflate）→ `DanmakuParser.parse`；片名相似度 + 集号命中打分选候选；bvid/cid 缓存。
- 新增 `danmaku/BuiltinDanmakuSource.java`：内置采集器（Tier 2），10 分钟缓存；空结果短缓存 45 秒。
- `DanmakuApi.load(name, episode, force, budget)`：Tier 1 用户接口 + 弹弹Play（复用 `search` 的并发竞速与 `pickAndLoadWithDetail`）→ 空则 Tier 2/3 内置采集；`HARD_BUDGET_MS = 20s` 硬截止；并发池 6→12、接口 >4 只跑 1 个关键词、最多 12 个接口。
- 两端 `VideoActivity`：源自带弹幕优先 → `DanmakuApi.load`；失败只清 key 不拉黑；加载成功记 `mDanmakuRawItems`、按片名偏移后 `setItems + seek`。

### 时间偏移
- 新增 `danmaku/DanmakuOffset.java`（Prefers 存 `danmaku_offsets_json`，最多 100 部，±180 秒；`apply()` 平移、负时间丢弃）。
- 面板：显示区域下方「时间偏移」值 + 爱心滑杆（±180/步进 1；TV 左右键短按 1 秒、长按 2×/5× —— `HeartSeekBar.setKeyStep`）+ `-5 秒 / 偏移归零 / +5 秒`。
- `Listener` 加默认方法 `onDanmakuOffsetChanged(long)`，VideoActivity 覆写即时平移。
- 播放菜单新增「时间偏移微调」行（行尾显示当前值），点击 `DanmakuSettingDialog.createForOffset()` 定位偏移滑杆。

### 帧率 / 超时 / 色点 / 焦点链
- 原两行合并为 `fpsBtn` / `timeoutBtn` 一排；点击弹 `DanmakuValuePicker` 浅色圆角单选弹窗（#F0F0F2 / 24dp / 19sp / 选中 #ADC2E9 + #1A5FD6 / 缩进细线；TV 聚焦当前档）。
- 9 个色点 28dp、weight 等分槽位；焦点放大 1.15 + 白粗边；TV 焦点链：颜色模式 ↓ 进当前色点，色点 ←→ 逐点，↓ 进字号滑杆。
- 焦点链：`areaSeek ↓ offsetSeek ↓ offsetReset → fpsBtn/timeoutBtn ↓ followRow`；背景 `shape_danmaku_frost` / `GlassUi` 未动。

### 源 toast 过滤
- 新增 `utils/SourceToastFilter.java`，接到 `Runtime.toast`（App.java）与 `NodeRuntime.onToast`：「请勿上当受骗 / 上当受骗 / 谨防受骗 / 谨防诈骗 / 接口免费 / 软件接口免费」命中即静默；App 自身提示不受影响。

### 实测（AVD API 30，mobile / leanback debug）
- 手机：面板出现「时间偏移」值/滑杆/三按钮；帧率弹窗显示 30/60/90/120 FPS，点选 60 后按钮 `帧率 60 ▼`、`danmaku_fps=60`；超时弹窗 15/25/40/60 秒，点选 40 后按钮 `加载超时 40s ▼`、`danmaku_timeout_ms=40000`。
- TV：焦点 `启用弹幕 ↓ 颜色模式 → 色点 → 字号滑杆 → 行距 → 透明度 → 速度 → 区域 → 时间偏移滑杆 → 偏移归零 → 帧率 → 跟随倍速 → 自动采集`；在时间偏移弹窗里 ↓ 选 60s + OK 后 `timeoutBtn` 与偏好同步为 60000。
- 公版 B 站接口已从宿主 curl 验证（search code=0 / pagelist / list.so inflate 出 XML）；模拟器无外网，端到端「零配置出弹幕」需真机验证。
