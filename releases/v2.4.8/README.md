# 千映影视 2.4.8 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.8-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.8-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.8-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.8-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2408`、`versionName=2.4.8`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.8 改了什么（搜索结果页崩溃一次性加固）

> 2.4.7 只推到 main 没打 tag，本版一起首发：TV 站名去掉左右键切站点（改 OK 弹站点列表）、修 2.4.6 引入的 `ArrayObjectAdapter.size()` NPE。

### 加固点（TV）
- `CollectActivity.mPagerNotify`：`mAdapter == null` 返回；每条结果 `try/catch` 隔离；`result == null` / 列表空跳过。
- 新增 `keyOf(List<Vod>)`（`Vod.getSite()` 可空，原来 `items.get(0).getSite().getKey()` 直连会 NPE）。
- `fillPage()`：`mAdapter` / index / `Collect` 判空；`indexOfSite()`：key 为空返回 -1、`TextUtils.equals` 比较；
- `fragmentAt()`：`mBinding` / `pager` 判空；`search()` 判 adapter；`onChildSelected` / `mRunnable`（延迟切页）判空 + try/catch。
- `CollectFragment`：`addVideo()` 判 `mAdapter/items`；`getResult()` 观察者 `result == null` 返回；`isReady()` = mAdapter 非空。

### 加固点（手机）
- `CollectFragment.setCollect()` 整段 try/catch + adapter 判空；`keyOf()`；`indexOfSite` 用 `TextUtils.equals`；`setSearch()` 判 `activated`；`onLoadMore()` / `search()` 判 `mCollectAdapter`/`mViewModel`。

### 压测（AVD API 30，假 TVBox 源）
- TV：3 轮「搜索→站点列上下→右进结果→左回→返回」+ 1 轮站点列扫 8 格来回+OK/右进结果 → 无 FATAL/NPE/IllegalStateException；
- 手机：进搜索页 → 结果正常，无崩溃。
