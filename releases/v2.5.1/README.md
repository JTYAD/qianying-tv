# 千映影视 2.5.1 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.5.1-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.5.1-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.5.1-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.5.1-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2501`、`versionName=2.5.1`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.5.1 改了什么（TV 搜索先到先出 + 空站点页签隐藏）

### TASK-01 BrowseSearch
- 完成顺序收集：`Futures.addCallback(..., directExecutor())`；首批「2 站返回 或 2s 到点」→ 之后每站完成即 `publish()` 回调 `onUpdate(size)`，8s 收尾；常量 `FIRST_BATCH_COUNT=2/FIRST_BATCH_SECONDS=2/TOTAL_SECONDS=8/SITE_TIMEOUT_SECONDS=8/MAX_SEARCH_SITES=15/CACHE_TTL_MS=60s`。
- `submitSearches`：`SearchSites.searchable().limit(15)`（PY 优先），`Task.submitLarge(..., 8000)` 单站限时。
- `publish` 校验 generation；`getResults` 取 `CacheEntry.items`；同词 60s 缓存。

### TASK-02 BrowseTree / BrowseLibrary
- `BrowseTree.search(query, Consumer<Integer> onUpdate)`；`BrowseLibrary.search()` 用 `onUpdate` → `App.post` → `notifySearchResultChanged(browser, query, count, params)`（首批与增量各通知一次，`Futures.addCallback` 不再重复通知）。

### TASK-07 站点完成信号
- `ViewModelSearchRunner.start(..., Consumer<Site> onFinish)`（`future.addListener`）；失败不补空 Result。
- `SiteViewModel.finishedSites` LiveData。

### TASK-08 TV 站点栏过滤空站
- `CollectSiteAdapter`：`hiddenKeys/setHidden/isHidden/toVisible/toReal/getRealCount/getVisibleCount/getSelectedIndex`；`getItemCount()` 可见数；`onBind` 用 `toReal`；`setSelected`/`add` 按可见位置 notify。
- `CollectActivity`：`mHasResultKeys`、`applyHidden()`（150ms 合并）、`onDestroy` 清回调；页面↔站点行映射 `toReal/toVisible`；`PageAdapter.getCount()` 用 `getRealCount()`；选中页被隐藏回落「全部」。

### TASK-09 手机站点条
- `CollectFragment`：`mHasResultKeys`、`mSiteBarRefresh`（150ms 合并）、`refreshSiteBar()`（复用旧 Collect，按 mSites 原序，传空 Runnable）；结果同时累计进「全部」Collect 列表。

### 回归 / 实测
- `scripts/check_regression.py` 新增 `group_tv_search()` 13 项 → 88 项 PASS。
- AVD API 30（假源：有果站 24 条 + 空果站 0 条）：TV 2s 出结果、随后只剩 All+有果站，焦点切换正常；手机站点条同样过滤、结果正常，无 FATAL。
