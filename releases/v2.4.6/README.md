# 千映影视 2.4.6 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.6-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.6-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.6-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.6-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2406`、`versionName=2.4.6`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.6 改了什么（搜索结果页排序固定 PY 在前）

### 根因
2.4.5 只改了 `SearchSites.searchable()` 的顺序，但两端搜索页的站点列表是「哪个站点先返回就把结果追加进站点列」——**顺序 = 结果到达顺序**（`ViewModelSearchRunner` 所有站点并发跑）。所以 PY 源经常被更早返回的点播源挤到后面；另外多站点的 `Result` 用 `search.postValue()` 派发，同帧内多个结果会被 LiveData 合并，只剩最后一个（其余站点整页空白）。

### 改动
- **TV `CollectActivity`**
  - `search()`：`mAdapter.clear(); mAdapter.add(Collect.all()); for (Site s : mSites) mAdapter.add(new Collect(s, new ArrayList<>()));` 然后 `pager.adapter.notifyDataSetChanged()`（页数一次到位，站点列按 SearchSites 顺序：PY 前、点播源后）。
  - `mPagerNotify`：批量结果逐个 `fillPage(0, items)`（「全部」页）+ `fillPage(siteIndex, items)`；`fillPage` 先 `Collect.getList().addAll(items)`，`fragmentAt(index)` 找到已实例化的 `CollectFragment` 且 `isReady()`（`mBinding != null && getActivity() != null`）才 `addVideo(items)` —— 避免 fragment 还没 attach 时 `addVideo` 被 `getActivity()==null` 丢掉；删除每批结果的 `notifyDataSetChanged()` 与 `getFragment()`。
  - `fragmentAt(index)` 用 `findFragmentByTag("android:switcher:" + pager.getId() + ":" + index)`；`indexOfSite(key)` 1 起（0 是「全部」）。
- **手机 `CollectFragment` / `CollectAdapter`**
  - `search()`：`setItems([Collect.all(), 每个 mSites 一个空 Collect…])`（SearchSites 顺序）。
  - `setCollect()`：按站点 key 找 index → `mCollectAdapter.addTo(index, result.getList())`；当前页就是该站点时 `mSearchAdapter.setItems(...)`。
  - 新增 `CollectAdapter.addTo(int, List<Vod>)`、`indexOfSite(String)`。
- **`SiteViewModel.searchContent(List<Site>…)`**：`search::postValue` → `App.post(() -> search.setValue(result))`（逐条派发，不合并丢失）。
- **TV `CollectFragment`**：新增 `isReady()`。

### 实测（AVD API 30 leanback debug + 本机假 TVBox 源 + 本地 PY 源）
- 站点列顺序：All → aaa_new / bbb / ccc / my_spider（本地 PY 源）→ 测试站一…四（点播源）。
- 4 个点播站结果全部到达（fillPage ×4，全部页累计 96 条）；切到测试站四页有结果；切到无结果的 PY 页为空、不崩。
