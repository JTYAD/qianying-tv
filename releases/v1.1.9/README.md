# 千映影视 1.1.9 打包说明

## 产物（本目录）

| 文件 | 说明 |
|---|---|
| 千映影视-手机版-1.1.9-arm64_v8a.apk | 手机版，arm64-v8a |
| 千映影视-手机版-1.1.9-armeabi_v7a.apk | 手机版，armeabi-v7a |
| 千映影视-手机版-1.1.9-x86_64.apk | 手机版，x86_64（模拟器） |
| 千映影视-电视版-1.1.9-arm64_v8a.apk | 电视版，arm64-v8a |
| 千映影视-电视版-1.1.9-armeabi_v7a.apk | 电视版，armeabi-v7a |
| 千映影视-电视版-1.1.9-x86_64.apk | 电视版，x86_64（模拟器） |
| SHA256SUMS.txt | 6 个包的 SHA-256 |

`versionCode=1119`、`versionName=1.1.9`，6 个包均 `apksigner verify` 通过。

## 1.1.9 修了什么

### 1. 修 1.1.8 的崩溃（`Fragment not attached to a context`）

真机 1.1.8 报错栈：

```
java.lang.IllegalStateException: Fragment xh1c{…} not attached to a context.
  at xvh8.xyiw(...)
  at xicw.xiup(...)        ← Fragment.requireContext()
  at xicw.x3t8(...)        ← Fragment.getString(int, Object[])
  at xicw.xr5n(...)
  at xh1c.x6xq(...)        ← PySourceDialog.updateSummary()
  at x4px.run(...)         ← PySourceDialog.testAll() 的 App.post 回调
```

对照 R8 mapping（`app/build/outputs/mapping/mobileRelease/mapping.txt`）：`xh1c` = `PySourceDialog`，`x6xq` = `updateSummary`，`xicw` = `androidx.fragment.app.Fragment`，`xiup` = `requireContext`，`xr5n` = `getString(int,Object[])`。

**原因**：点「检测解析」后，后台线程跑完所有源的 `homeContent(true)`，再用 `App.post` 回主线程更新 UI；这期间用户可能已经关掉对话框或切走页面，`Fragment` 被 detach。此时 `updateSummary()` 里的 `getString(...)` 会走 `requireContext()` → 抛 `IllegalStateException`，整个 App 崩掉重启。1.1.5 引入批量检测时就有这个隐患，1.1.8 因为多了一个「启用隐私分组」开关，用户在检测期间更容易点走，暴露出来。

**修法**：
- `PySourceDialog` 不再在任何异步回调里用 `Fragment.getContext()` / `requireActivity()`；所有文案、颜色改走 `App.get()` / `ResUtil`（`ResUtil.getString` / `ResUtil.getColor` / `ResUtil.dp2px`）。
- `testAll()` 的 `App.post` 回调开头加 `binding == null || !isAdded()` 守卫；`showReport`、`confirmRemove` 也加 `isAdded()` 守卫。
- 新增 `onDestroyView()`：把 `binding`、`adapter` 置 null，`movingIndex`、`testing` 复位，后台回调回来后直接 return，不碰已销毁的界面。
- `SettingFragment` / `SettingActivity` 的导入回调里 `getString(...)` 也换成 `ResUtil.getString(...)`，并给 `mBinding` 的访问加空值/`isAdded()` 守卫。

### 2. 检测解析简化（原检测会起 Python + 联网，慢且容易失败）

按需求把「检测解析」从「真跑一遍 Python 的 `homeContent(true)`」简化成**纯本地静态检查**：

- 不再启动 Python、不再发网络请求、不再弹进度框 / 结果报告框；
- 检查内容：文件存在、非空、可读；文本里有 `class Spider`；有 `homeContent`；
- 每行右侧直接显示 `正常` / `有问题` 标签（颜色区分），列表下方汇总「检测结果：正常 N 个，有问题 M 个」；
- 有问题时标签和汇总带上具体原因：文件不存在 / 文件是空的 / 读不出来：xxx / 没有找到 class Spider / 没有找到 homeContent()；正常时显示「看起来正常（N 行）」。

### 3. 其它

- 版本号 1.1.9（versionCode 1119）。

## 相关文件

| 文件 | 改动 |
|---|---|
| `app/src/main/java/.../ui/dialog/PySourceDialog.java` | 静态检查版 `testAll` / `check`；异步回调改用 `App` / `ResUtil`；`isAdded()`、`binding == null` 守卫；新增 `onDestroyView` 释放引用；移除 Python/JSON 相关 import |
| `app/src/mobile/java/.../ui/fragment/SettingFragment.java`、`app/src/leanback/java/.../ui/activity/SettingActivity.java` | 导入回调改用 `ResUtil.getString`，加 `isAdded()` / `mBinding != null` 守卫 |
| `app/src/main/res/values*/strings.xml` | 新增 `py_check_*` 文案，更新 `py_source_test_summary`、`py_source_status_*` |
| `app/build.gradle` | versionCode 1119 / versionName 1.1.9 |
