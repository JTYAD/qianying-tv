# 千映影视 1.3.6 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.3.6-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.3.6-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.3.6-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.3.6-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1306`、`versionName=1.3.6`，签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.5。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.3.6 改了什么

### 1. TV 版「PY 资源管理」的「移除」按钮用遥控器右键能选中了

- 现象：遥控器调到某个 PY 条目，按右键焦点纹丝不动，只能按 OK 进移动排序模式，单条删不掉。
- 根因：列表条目根容器是整行宽、可聚焦的 `LinearLayoutCompat`，而「Remove」按钮在它内部靠右。Android 的 `FocusFinder` 找「右侧的焦点」是按几何中心算的——按钮中心落在条目容器范围之内，不算「在它右边」，所以右键永远找不到这个按钮。
- 修（`ui/dialog/PySourceDialog.java` → `FileAdapter.onBindViewHolder`）：
  - 条目根容器 `setOnKeyListener` 里拦 `KEYCODE_DPAD_RIGHT` → `holder.binding.remove.requestFocus(); return true;`；
  - 「Remove」按钮 `setOnKeyListener` 里拦 `KEYCODE_DPAD_LEFT` → 焦点回到该行条目；
  - OK/回车（进/出移动模式、上下换位）逻辑原样保留。

### 2. 手机版同一个视频弹幕 0 条（TV 版正常）

- 根因：手机端 `autoLoadDanmaku` 用 `mHistoryKeyChanged()` 去重，而 `mHistory == null` 时它直接返回 false → 自动加载被短路，一次都不会发起搜索。详情接口慢、从推送链接/历史直达播放、`PLAYER READY` 早于 `renderDetail` 时 `mHistory` 就是 null。TV 端同一处用 `name.hashCode()` 兜底，所以 TV 正常。
- 修（`mobile/.../VideoActivity.java`）：删掉 `mHistoryKeyChanged()`，改为与 TV 端一致：

  ```java
  if (TextUtils.isEmpty(name)) return;
  long id = mHistory == null || mHistory.getVodId() == null ? name.hashCode() : mHistory.getVodId().hashCode();
  if (id == mDanmakuPlaybackId) return;
  mDanmakuPlaybackId = id;
  ```

## 已验证

- 模拟器（Android 11 x86_64，leanback debug）：进设置 → PY 资源管理 → 焦点在第一条 → 按右键，`uiautomator` 显示 `focused="true"` 落在 `com.fongmi.android.tv:id/remove`；左键回条目；右键 + OK 弹确认框，右键 + OK 确认后 `files/py/aaa.py` 从磁盘消失、列表只剩 bbb.py / ccc.py。
- `:app:assembleMobileDebug` / `:app:assembleLeanbackDebug` 编译通过。
- 手机版弹幕修复为同源逻辑（与 TV 端逐行对齐）的静态验证，模拟器无片源未做端到端播放验证。
