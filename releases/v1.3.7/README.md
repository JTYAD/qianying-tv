# 千映影视 1.3.7 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.3.7-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.3.7-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.3.7-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.3.7-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1307`、`versionName=1.3.7`，签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.6。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.7 改了什么

### 1. 手机版弹幕「没有找到当前视频的弹幕源」而 TV 版正常

- 根因：两端都用 `mHistory.getVodRemarks()` 当集数，但时机不同 —— TV 第一次 `STATE_READY` 时 `mHistory` 常常还没到，`episode` 是空串，只按片名能搜到；手机端 `mHistory` 先到，`episode` 是「更新至12集」这类备注整句，接口按 `episode` 一过滤就把结果全筛掉。两边都没填接口、走自动采集时表现就是「同视频 TV 有弹幕、手机 0 条」。
- 修（`danmaku/DanmakuApi.java`）：`search()` 先用清洗过的集数搜 —— `cleanEpisode()` 只放行 ≤6 字且不含「更新/完结/共/全集/集数/正片/预告/花絮/HD/TC/TS/BD」的干净集数，否则当空；带集数搜不到时再退回只按片名搜一次。两端走同一条路径。

### 2. 弹幕设置面板新增「检测」按钮

- 布局：搜索接口区拆成标题一行 + 「检测 / 添加」两个按钮各占半行（原来标题/检测/添加挤一行，窄面板里「添加」被挤出屏幕）。
- 逻辑：`DanmakuSettingDialog.testApis()` 在后台线程逐条调 `DanmakuApi.searchApi(api, 片名, 集数)`（片名优先取最近一次自动加载弹幕的真实片名/集数 `DanmakuSetting.getLastName()/getLastEpisode()`，没播过才用样例），显示「正常 · 名称 → N 个结果，M 条弹幕」/「无结果 · 名称」/「失败 · 名称：原因」；最后再走一遍真正的自动采集路径 `DanmakuApi.search()`，显示「自动采集：搜到 N 个源，共 M 条弹幕」或「自动采集没搜到这个片名的弹幕」。

### 3. 手机网页端推送弹幕接口写不进 TV

- `server/process/Action.java`：`do=danmaku_api` 从 fire-and-forget 改成同步回执（缺 url / 非 http(s) 返回 400 带原因，重复返回 `DUPLICATE`，成功返回 `OK`），并照旧 Toast 提示。
- `DanmakuSetting` 增加接口列表变化监听（`addListener/removeListener`，`addApi` 时通知）；`DanmakuSettingDialog` 注册监听，面板开着时被网页推送也能立刻刷新出新的接口行。

### 4. 在线版本更新说明只剩英文字母

- 根因：Release 正文改成 `generate_release_notes` 后只剩 GitHub 那句 `**Full Changelog**: …`。
- 修：新增 `scripts/release_notes.py`；Release 工作流用 `body_path` 从 `CHANGELOG.md` 该版本段落生成正文；`VersionUpdater.notes()` 丢掉含 `Full Changelog` 的行并去掉 markdown 记号；`VersionUpdateDialog` 说明区包 `ScrollView`、最大高度 45% 屏高。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 模拟器 leanback debug（临时加 x86_64）：弹幕设置面板搜索接口区布局正常，「Check」「Add」都在屏内；按 Check 显示「Failed · 接口 1: Unable to resolve host "bad.invalid"…」+「Auto collect found nothing for this title」；按 Add 输入 `https://dm.test/api` 点 OK 后 `danmaku_api_list` 写入成功、列表出现该行。
- 手机端弹幕修复为两端同源逻辑（`DanmakuApi.search()` 共用）的静态验证，模拟器无片源未做端到端播放验证。
