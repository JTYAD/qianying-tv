# 千映影视 2.4.4 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.4-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.4-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.4-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.4-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2404`、`versionName=2.4.4`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.4 改了什么（弹幕识别精准度，执行文书 TASK-01~03）

### TASK-01 新增 `danmaku/DanmakuMatcher.java`（纯静态、无 Android 依赖）
- `normalize(String)`：null→""；`Trans.t2s(false, s)` 强制繁→简（见下）→ 全角转半角 → `toLowerCase(Locale.ROOT)` → 只留 `[a-z0-9\u4e00-\u9fff]`。
- `parseSeason(String)`：`S\d{1,2}(E\d{1,3})?` 先，再 `第N季|期|部` + `cnToInt`；返回 `Integer`（null=未声明，0=S00）。
- `cnToInt(String)`：0–99 中文数字（含大写）及阿拉伯数字 → int，失败 -1。
- `stripNoise(String)`：执行书噪声词表原样，仅用于清洗变体与打分，不删候选。
- `parseQuery(name, episode)` → `TitleQuery(rawNorm, baseNorm, yearQuery, hasYear, querySeason, qList)`。
- `match(candidateTitle, q)`：空 → 严格(100) → 季度校验(-100) → 包含(80) → 有序子序列(50+30k/len) → 去年份兜底(40) → 未命中(0)。
- `episodeScore(epTitle, queryEpisode, expectedSeason)` + `digitsOf(s)`：噪声 -50、季号不符 -100、集号命中 +60。
- **落地取舍（与执行书文本的两处差异，为让验收断言全过）**：
  1. `Trans.t2s` 单参在非 TW 系统上是直通（`pass()=!ENABLE`），改用两参重载 `t2s(false, s)` 强制繁→简，否则「漫長的季節 == 漫长的季节」断言不成立；
  2. `episodeScore`：集标题未写季号时按第 1 季看待（`("第5集","第5集",2) → -100`）；命中噪声词时不再给 +60（否则 `("第5集 预告","第5集",1) = -50+60 = 10`，断言要求 <0）。
- JVM 临时自测 21 条 ALL PASS（含 6 条执行书断言）；临时测试文件已删。

### TASK-02 候选打分重排
- `bean/Danmaku.java`：`private transient int matchScore` + `getMatchScore/setMatchScore`（transient，不进 Gson / toString）。
- `DanmakuApi.rankCandidates(items, name, episode)`：`matchScore = clamp(match(标题)+episodeScore(集号), -100, 160)`，`items.sort(Comparator.comparingInt(Danmaku::getMatchScore).reversed())`（TimSort 稳定，仅排序不删/不加）。
- 接入：`search()` 缓存写入前 `rankCandidates`；`searchDandan()` / `searchDanmuApiEpisodes()` 的季号取 `parseSeason(animeTitle)`（退回 `parseSeason(name)`），`episodeScore(epTitle, episode, season)`，`score>=60` 分 matched/others 各自稳定降序，40 条上限不变；`episodeDigits()/episodeHit()` 保留。

### TASK-03 下载择优
- `pickAndLoadWithDetail()`：收到非空 → `winners.add(result)`，首个非空起 `graceEnd = now + SEARCH_GRACE_MS(3000)`；循环 `remain = min(deadline, graceEnd) - now`；结束取 `matchScore` 最高（同分先到）；`winners` 空仍走 `failures` 汇总；`detect`/`ACTIVE_CALLS/DETECT_CALLS`/`cancel(true)` 不变。

### 验证
- `./gradlew :app:compileMobileDebugJavaWithJavac :app:compileLeanbackDebugJavaWithJavac` BUILD SUCCESSFUL；
- `python3 scripts/check_regression.py` 64 项 PASS（15 项弹幕红线参数逐字未动）；
- 算法自测 21 PASS（临时 JVM 驱动，非仓库文件）。
