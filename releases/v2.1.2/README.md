# 千映影视 2.1.2 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.1.2-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.1.2-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.1.2-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.1.2-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2102`、`versionName=2.1.2`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.1.2 改了什么

### 1. TV 搜索结果页卡顿、点进视频也卡

- `leanback/.../ui/activity/CollectActivity.contentPageAdapter` 由 `FragmentStatePagerAdapter` → `FragmentPagerAdapter`（`BEHAVIOR_SET_USER_VISIBLE_HINT`）。每来一个站点结果都会 `notifyDataSetChanged()`；`FragmentStatePagerAdapter` 对每个位置都 `destroyItem` + 重建（原代码还覆写了空的 `destroyItem/saveState/restoreState`），重建时 `CollectFragment.initView` 又把整页结果 `addVideo` 一遍 → N 个站点的卡片创建量 O(N²)，TV 上出结果卡死、点进视频也被拖住。`FragmentPagerAdapter` 用 attach/detach 复用已有页面，只有新增位置才新建。
- `mBinding.pager.setOffscreenPageLimit(1)`，去掉空实现的 `destroyItem/saveState/restoreState`。
- `CollectSiteAdapter.setSelected`：从 `notifyItemRangeChanged(0, size)`（每次全列刷新）改为只刷新旧/新两项，并记住 `selectedIndex`。
- `leanback/.../ui/fragment/CollectFragment.onItemClick`：打开视频/文件夹前 `mViewModel.stopSearch()`，剩余站点结果不再往后台页面继续塞卡片。
- `CollectActivity` 的 `onPageSelected` 与站点列定时器之间加 `syncing` 标记，避免「选中→切页→再选中」的来回刷新。

### 2. TV 猫源配置中心/网盘中心二维码显示不全

- `ui/dialog/WebQrCodeDialog`：
  - `getBuilder()` 原写 `builder().setView(binding.getRoot())`，但 `BaseAlertDialog.onCreateDialog` 里 `getBuilder()` 早于 `initView()`（`binding` 为 null）→ 改 `setView(getBinding().getRoot())`；
  - 二维码尺寸按屏幕自适应：`min(220dp, 屏高×0.38, 屏宽×0.22)`（下限 110dp），TV 上不会被窗口高度裁掉一半；
  - 改用 `QRCode.getThemedBitmap(...)`（浅底深码），深色主题下对比度够、更好扫；
  - 弹窗宽度 `min(420dp, 屏宽×0.5)`。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 模拟器 oktv 是 x86_64，无法在 TV 环境实测搜索滚动/二维码显示，需真机确认。
