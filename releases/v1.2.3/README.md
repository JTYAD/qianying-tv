# 千映影视 1.2.3 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.3-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| 千映影视-手机版-1.2.3-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| 千映影视-电视版-1.2.3-arm64_v8a.apk | 48.2 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.3-armeabi_v7a.apk | 42.0 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1203`、`versionName=1.2.3`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.2.2。

## 1.2.3 改了什么

### 1. 修复：显示区域（Display area）调节失效

- 根因：`DanmakuView` 里 `topArea` 算出来后根本没被用——滚动弹幕用 `pickLine()`（`start % 12` 取模）随便找行，`y = lineHeight * line + lineHeight` 可以画到屏幕外；`drawFixed()` 也完全忽略 `topArea`。所以滑块写进 Prefers 的值对画面毫无影响。
- 修：`DanmakuView` 改成**真正的轨道分配**：
  - `trackCount(topArea) = clamp(topArea / lineHeight, 1, 12)`，显示区域百分比直接决定可用轨道数；
  - `tracks[]` 记录每条轨道上正在飞的那条弹幕，新弹幕只往空闲轨道放（上一条尾巴离右边缘 ≥ 28dp 或已飞完才算空闲）；
  - 放不下的进 `pending` 队列等下一帧，不再叠着画；
  - 顶部固定弹幕限制在显示区域内，底部固定限制在剩余区域，都不越界。
- 验证：模拟器里把 Display area 爱心往右拖，值 50% → 100%，写入生效；代码里该值现在直接决定轨道数。

### 2. 滑块改成「小爱心」：长按左右滑动

- 新增 `ui/custom/HeartSeekBar.java`：26dp 的迷你爱心，按住（约 0.3s 进入拖动，拖动时放大 1.18× + 粉色高亮 + 震动反馈）左右滑动调值，横向 120dp 走完全量程；单击 +1 步微调。
- `view_danmaku_setting_panel.xml` 里 5 个 Material Slider（字号 / 行距 / 透明度 / 速度 / 显示区域）全部删除，换成 `HeartSeekBar`（`textSizeSeek` / `lineSpacingSeek` / `alphaSeek` / `speedSeek` / `areaSeek`），放在各自行右侧数值后面，整块面板高度从 ~1.5 屏压到一屏内。
- 三套 strings 新增 `danmaku_seek_desc`（无障碍描述）。

### 3. 弹幕重叠修复

- 同上的轨道分配：同一轨道上必须等上一条完全进屏（尾巴离开右边缘 + 28dp 间距）才放下一条；不同弹幕不会再叠在一行。
- 每帧最多取 6 条进待发队列，队列上限 60 条，超时/切集/seek 时清空，不会堆积。

### 4. 去掉「弹幕接口」的服务类型选择（内置自动）

- 界面删除「弹幕接口（自动 / 搜索接口 / 弹弹Play v2 / LogVar 兼容）」那一行（`serviceLabel` / `serviceRow` 从布局和 Dialog 里移除），只留「Search API URL」和「Custom name」两行。
- `DanmakuApi.search()` 改成内置自动策略：先用用户填的搜索接口（或配置里的 danmaku）搜，拿不到结果自动回落弹弹Play v2；`searchLogvar()` 删除。
- `DanmakuSetting` 删掉 `SERVICE_*` 常量、`getService()/putService()/serviceName()`，`apiLabel()` 改为「自定义名 > 接口地址 > 搜索接口 + 弹弹Play（自动）」。

## 已验证

- 模拟器（Android 16 / x86_64 debug 包）：弹幕设置面板 5 个小爱心显示正常、数值文本正常；拖动 Display area 爱心 50% → 100% 生效；面板可滑动到底部；点「Search API URL」弹出输入框无崩溃；面板里已没有服务类型那一行。
- Release 4 包 `apksigner verify` 全部通过，证书指纹与 1.2.2 一致。
