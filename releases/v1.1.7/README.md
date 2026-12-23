# 千映影视 1.1.7 打包说明

## 产物（本目录）

| 文件 | 说明 |
|---|---|
| 千映影视-手机版-1.1.7-arm64_v8a.apk | 手机版，arm64-v8a |
| 千映影视-手机版-1.1.7-armeabi_v7a.apk | 手机版，armeabi-v7a |
| 千映影视-手机版-1.1.7-x86_64.apk | 手机版，x86_64（模拟器） |
| 千映影视-电视版-1.1.7-arm64_v8a.apk | 电视版，arm64-v8a |
| 千映影视-电视版-1.1.7-armeabi_v7a.apk | 电视版，armeabi-v7a |
| 千映影视-电视版-1.1.7-x86_64.apk | 电视版，x86_64（模拟器） |
| SHA256SUMS.txt | 6 个包的 SHA-256 |

`versionCode=1117`、`versionName=1.1.7`，6 个包均 `apksigner verify` 通过。

## 1.1.7 改了什么（TV 版）

### 1. 修 TV 桌面图标切换没反应

**根因**：TV 桌面（Leanback launcher）显示的是应用的 **banner**（`android:banner`，320×180 的横图），不是 `icon`。1.1.4 里 6 个 `activity-alias` 只设了 `icon` / `roundIcon`，`banner` 还挂在 `<application>` 上（还是 FongMi/TV 原版立方体图 `@mipmap/ic_banner`）——所以点内置图标虽然切了 alias、`icon` 变了，但 TV 桌面读的 banner 没变，看起来"没反应"。另外 `AppIconDialog` 之前只通知 `getParentFragment()`，TV 是从 `SettingActivity` 打开的，设置页的图标名不会刷新。

**修法**：
- 用 5 套图标各生成一张 320×180 的 banner（`leanback/res/drawable/ic_banner_{holo,white,sky,mint,aurora}.png`，左图标 + 右「千映影视」文字）。
- 5 个 `activity-alias` 各加 `android:banner="@drawable/ic_banner_<style>"`，`<application android:banner>` 改成 `@drawable/ic_banner_holo`。
- `AppIconDialog` 通知改成同时支持 Fragment 和 Activity（`SettingActivity implements AppIconDialog.Listener`），设置页的图标名点完就更新。
- 手机版行为不变（手机桌面读 `icon`，之前是好的）。

### 2. TV 版 PY 资源管理：可选单个源、可移除、遥控器上下移动排序

之前 TV 上焦点只能落在「移除」按钮上，条目本身不可聚焦，没法选中某条去排序。现在：

- 列表项整行可聚焦（`focusable`），焦点样式加了 `state_focused` 高亮（`shape_py_item_bg`）。
- 遥控器 **OK / 确认键**：选中某条 → 该条高亮（`state_selected` 更亮）+ 底部提示变「按上下键移动位置，再按 OK 完成」→ **上/下键**把这条和相邻项换位 → 再按 **OK** 结束并保存顺序（`Prefers` `py_source_order`，站点列表跟着刷新）。移动中再按一次 OK 等于结束。
- 焦点移到「移除」按钮按 OK 仍走原来的确认删除（单条删除）。
- 触摸模式下行为不变：长按条目拖动排序，点条目不会误触发移动模式（`isInTouchMode()` 判断）。
- 底部提示文案按状态切换：平时「长按条目拖动即可自由排序」，移动模式「按上下键移动位置，再按 OK 完成」，结束时提示「顺序已保存」。

### 3. 其它

- 版本号 1.1.7（versionCode 1117）。

## 相关文件

| 文件 | 改动 |
|---|---|
| `app/src/leanback/res/drawable/ic_banner_{holo,white,sky,mint,aurora}.png`（新增） | 5 套 TV 桌面 banner |
| `app/src/leanback/AndroidManifest.xml` | 5 个 alias 加 `android:banner`；application banner 换 `@drawable/ic_banner_holo` |
| `app/src/main/java/.../ui/dialog/AppIconDialog.java` | 通知同时支持 Fragment / Activity |
| `app/src/leanback/java/.../ui/activity/SettingActivity.java` | 实现 `AppIconDialog.Listener`，图标名即时刷新 |
| `app/src/main/res/layout/item_py_source.xml` | 条目整行 `focusable`/`clickable` |
| `app/src/main/res/drawable/shape_py_item_bg.xml` | 加 `state_focused` 高亮 |
| `app/src/main/java/.../ui/dialog/PySourceDialog.java` | 遥控器移动模式（OK 选中 / 上下换位 / OK 结束）、触摸模式不受影响 |
| `app/src/main/res/values*/strings.xml` | 新增 `py_source_move_tip` / `py_source_move_done` |
| `app/build.gradle` | versionCode 1117 / versionName 1.1.7 |
