# 千映影视 2.4.5 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.5-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.5-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.5-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.5-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2405`、`versionName=2.4.5`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.5 改了什么

### 1. 历史封面被盖没（从历史/最近观看继续播放后旧封面消失）
- 现象：原本有封面的历史记录，从「历史 / 最近观看」点继续播放后变成没封面（站点列表里封面正常）。
- 根因：
  - `VodPlaybackController.applyDetail()` 用的是 `item.checkPic(host.getVodPic())` —— 只在详情没图时补；详情带了 `vod_pic`（部分 PY/猫源是坏地址或相对路径）就直接用那张 → `VodHistoryPolicy.findOrCreate()` 把 `item.getPic()` 写回历史 → 好封面被换成坏图。
  - `VideoActivity.putPic(Intent, pic)` 传空也会 `removeExtra("pic")`：换线路/换源时线路条目没带图，把列表/历史带进来的封面 extra 清掉。
  - `updateHistory()` 会拿播放中 `vod` 的 pic 覆盖历史封面。
- 修法：
  - `applyDetail()`：**host（列表/历史传入）的封面优先**，非空直接 `item.setPic(hostPic)`；详情图只在 host 为空时用。→ 从站点列表重播一次就能把被盖坏的历史封面写回正常。
  - `updateHistory()`：`hasPic && TextUtils.isEmpty(history.getVodPic())` 才写（只补空）。
  - 两端 `putPic()`：`TextUtils.isEmpty(pic)` 直接 return（空值不清旧 extra）。
- 文件：`playback/vod/VodPlaybackController.java`、`leanback|mobile/.../VideoActivity.java`

### 2. 搜索结果页站点顺序：PY 前、点播源后
- `utils/SearchSites.searchable()`：从「PY 站点排最后」改为「PY 站点排最前，点播源等其余站点排后面」（各自保持配置顺序）。
- 手机 `CollectFragment`、TV `CollectActivity` 都调用该方法，两端一致；TV 竖排搜索左列变为「All → PY 源… → 点播源…」。

### 验证
- `./gradlew :app:compileMobileDebugJavaWithJavac :app:compileLeanbackDebugJavaWithJavac` 通过；
- `python3 scripts/check_regression.py` 64 项 PASS（未触碰 TV 焦点矩阵 / 手机 ID / 弹幕参数）。
