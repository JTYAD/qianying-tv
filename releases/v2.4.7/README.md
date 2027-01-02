# 千映影视 2.4.7 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.7-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.7-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.7-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.7-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2407`、`versionName=2.4.7`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.7 改了什么

### 1. TV 首页站点选择
- `CustomTitleView.hasEvent()` 只留「上键刷新（冷却 3s）」；左右键不再拦截（`dispatchKeyEvent` 里还给系统正常移焦点）。
- 去掉 `KEYCODE_DPAD_LEFT/RIGHT → listener.setSite(getSite(...))` 与 `getSite()/getSites()`。
- 点标题 / 标题焦点上按 OK → `listener.showDialog()` → `SiteDialog`（站点列表里选）。
- 效果：站名焦点上左右键不再切换首页源（误触问题消除）。

### 2. TV 搜索空指针（2.4.6 引入）
- 报错：`NullPointerException: Attempt to invoke virtual method 'int androidx.leanback.widget.ArrayObjectAdapter.size()' on a null object reference`
- 根因：`fillPage()` 在 `CollectFragment.isReady()`（当时是 `mBinding != null && getActivity() != null`）为真时调 `addVideo()`，但 `mAdapter` 是在 BaseFragment 的 lazyLoad → `initView()` → `setRecyclerView()` 里才 new 的；`onCreateView` 后 mBinding 已非空而 mAdapter 仍为 null。
- 修：`isReady()` = `mAdapter != null && getView() != null && getActivity() != null`；`addVideo()` 开头 `if (mAdapter == null) return;`（结果已存进 Collect 列表，稍后 `initView()` 的 `addVideo(mCollect)` 会带出来）。

### 实测（AVD API 30 leanback debug + 假 TVBox 源）
- 搜索「测试」出结果、无 FATAL；
- 首页 title 聚焦 → 右右左 → 站名仍是 aaa_new；title 按 OK → 弹出站点列表（aaa_new / bbb / ccc / my_spider / 测试站一）。
