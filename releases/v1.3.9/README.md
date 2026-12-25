# 千映影视 1.3.9 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.3.9-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.3.9-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.3.9-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.3.9-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1309`、`versionName=1.3.9`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.9 改了什么

### 手机版同片源依旧没弹幕、TV 版有

对照了三处：1.2.1（初版补齐弹幕）→ HEAD 的 diff、以及上游 FongMi/TV 的 `fongmi` 分支（`VodPlaybackMedia.searchDanmaku` + `api/DanmakuApi`）。差别有三：

1. **集数来源**：我们两端一直在拿 `mHistory.getVodRemarks()`（「更新至12集」这类整句）当 episode；上游用的是 `history.getVodName()` + `episode.getName()`。
2. **繁转简**：上游 `DanmakuApi.newCall` 先 `Trans.t2s(name)` / `Trans.t2s(episode)`；我们没做。
3. **候选接口互斥**：我们的 `collectApis()` 只要用户接口列表非空就不再读配置 `danmaku` 字段 —— 设备上残留一个失效接口（或 `example.com` 占位地址）就把配置里可用的接口彻底挡住。

改法：

- `mobile/.../VideoActivity.java`
  - 集数优先 `VodPlaybackInfo.get().episodeName()`（真正在播那一集的名字），空了才退回 `mHistory.getVodRemarks()`；片名顺序 intent name → `mHistory.getVodName()` → `VodPlaybackInfo.get().title()`。
  - 去重 key 从 `vodId.hashCode()` 改为字符串 `片名|集数`；失败（空结果/异常/服务未就绪）记 `mDanmakuFailedKey` 并清 `mDanmakuKey`，等集数或片名变了再自动重试。
  - `renderDetail` / `renderHistory` / `renderPlaybackMetadata` 三个回调都补 `autoLoadDanmaku(false)`。
- `danmaku/DanmakuApi.java`
  - `collectApis()` 合并：用户接口列表 + 旧单条接口 + `VodConfig` 的 `danmaku` 字段，去重（跳过 `example.com` 占位）；删除互斥的 `resolveApi()`。
  - 搜索前 `Trans.t2s()` 繁转简（片名 + 集数）。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 静态对照：手机端与 TV 端共用 `DanmakuApi.search()`；TV 端未改动（其 `autoLoadDanmaku` 读 `mHistory.getVodRemarks()` 也是空串起步的情况，加了 `Trans.t2s` 与合并接口后只会更好）。
- 模拟器 oktv 无外网，未做联网端到端播放验证。
