# 千映影视 2.4.1 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.1-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.1-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.1-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.1-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2401`、`versionName=2.4.1`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.1 修了什么（TV 搜索结果页按键选择逻辑）

### 现象
- 进了右边结果网格后，按左键进不了左边站点列；要「把站点切换完」才能进；
- 进了站点列后，上下键按了会出现没反应。

### 根因（2.1.0 竖排搜索结果页起）
1. Leanback 的网格会把「走不通」的方向键自己吞掉（返回 true）；`recycler.setOnKeyListener` 在最左列收不到 DPAD_LEFT。另外 `isLeftmost` 是拿 `recycler.getChildAt(i)`（行容器）跟卡片比 `getTop()/getLeft()` —— 两个坐标系，恒 true/误判。
2. `CollectFragment.setRecyclerView()` 的 `setHeader(getActivity(), R.id.result, R.id.recycler)`：`getActivity().findViewById(R.id.recycler)` 找到的是某个 fragment 的 recycler（Activity 没有这个 id）。切页时 `setUserVisibleHint(false) → moveToTop()` 里 `if (id == R.id.recycler) view.requestFocus()` 把焦点从站点列抢到结果网格 → 上下键移动的是网格，站点列表不动（看起来没反应）。

### 改动
- `CustomVerticalGridView`：加 `OnEdgeKeyListener` + `setOnEdgeKeyListener()`，`dispatchKeyEvent`（ACTION_DOWN）里先问它（在网格自己处理/吞掉之前）。
- `CollectFragment`：
  - 用 `setOnEdgeKeyListener` 处理 `DPAD_LEFT`：`findFocus()` 不是网格自身 且 `isLeftmost(focused)` → `activity.focusSites()`；
  - `isLeftmost` 改成和 `focused.getParent()`（行里的 HorizontalGridView）里兄弟比 `getLeft()`；
  - `setHeader(getActivity(), R.id.result)`。
- `CollectActivity.focusSites()`：若站点列还没有选中项，先按当前页 `setSelectedPosition` 再 `requestFocus`。

### 实测（AVD API 30 leanback debug + 本地假 TVBox 采集源）
- 站点列 →（→）结果网格第 1 张 →（→）第 2 张 →（←）第 1 张 →（←）回站点列（All/测试站一）；
- 站点列 ↑/↓ 切换正常；切页后焦点仍在站点列（不再被 moveToTop 抢走）。
