# 千映影视 1.1.6 打包说明

## 产物（本目录）

| 文件 | 说明 |
|---|---|
| 千映影视-手机版-1.1.6-arm64_v8a.apk | 手机版，arm64-v8a |
| 千映影视-手机版-1.1.6-armeabi_v7a.apk | 手机版，armeabi-v7a |
| 千映影视-手机版-1.1.6-x86_64.apk | 手机版，x86_64（模拟器） |
| 千映影视-电视版-1.1.6-arm64_v8a.apk | 电视版，arm64-v8a |
| 千映影视-电视版-1.1.6-armeabi_v7a.apk | 电视版，armeabi-v7a |
| 千映影视-电视版-1.1.6-x86_64.apk | 电视版，x86_64（模拟器） |
| SHA256SUMS.txt | 6 个包的 SHA-256 |

`versionCode=1116`、`versionName=1.1.6`，6 个包均 `apksigner verify` 通过。

## 1.1.6 改了什么

### 1. PY 资源管理：对话框背景改磨砂透明

- 原来用的是 MaterialAlertDialog 默认的深色底（`colorSurfaceContainerHigh`），文字对比度差。现在对话框窗口背景设为透明（`window.setBackgroundDrawable(TRANSPARENT)` + 自绘 `shape_py_dialog_bg`：半透明灰 `#B23A3A45` + 1dp 亮边 `#4DFFFFFF` + 24dp 圆角），Android 12+ 再叠一层 `window.setBackgroundBlurRadius(24)` 拿系统自带的模糊效果；列表项也用半透明浅底 `shape_py_item_bg`。
- 文字对比度随之提高：标题、文件名用纯白；汇总与提示用 `white_70`；状态标签成功 `#FFFFFF`、失败 `#FF7A7A`。

### 2. PY 源支持长按拖动自由排序

- 列表从 `ListView` 换成 `RecyclerView` + `ItemTouchHelper`（`DragCallback`）：长按任意条目即可上下拖动，其他条目实时让位；松手时把新顺序存进 `Prefers`（key `py_source_order`），并调用 `PySourceManager.apply()` 刷新站点列表。
- 顺序存在 `PySourceManager` 里：`list()` 会按 `Prefers` 记录的 `py_source_order` 排序（没记录过的追加在后面），所以首页/站点列表里本地 py 源的顺序跟着变。
- 列表项左边加了拖动把手图标 `ic_py_drag`，底部加一行提示「长按条目拖动即可自由排序」（只有 2 个及以上才显示）。
- 拖动中条目会高亮（`shape_py_item_bg` 的 `state_selected`）。
- 排序不改文件名，所以站点 key（`pylocal_<md5(名字)>`）保持不变，历史记录/收藏不受影响。

### 3. 其它

- 版本号 1.1.6（versionCode 1116）。

## 相关文件

| 文件 | 改动 |
|---|---|
| `app/src/main/res/drawable/shape_py_dialog_bg.xml`（新增） | 对话框磨砂半透底 + 亮边 + 圆角 |
| `app/src/main/res/drawable/shape_py_item_bg.xml`（新增） | 列表项半透底（选中高亮） |
| `app/src/main/res/drawable/ic_py_drag.xml`（新增） | 拖动把手图标 |
| `app/src/main/res/layout/dialog_py_source.xml` | 加标题、改用 RecyclerView、加拖动提示、挂磨砂底 |
| `app/src/main/res/layout/item_py_source.xml` | 加拖动把手，改成带背景的条目 |
| `app/src/main/java/.../ui/dialog/PySourceDialog.java` | 重写：RecyclerView + ItemTouchHelper 拖拽排序、透明窗口 + 模糊 |
| `app/src/main/java/.../utils/PySourceManager.java` | 新增 `saveOrder` / `applyOrder`（顺序存 Prefers） |
| `app/src/main/res/values*/strings.xml` | 新增 `py_source_drag_hint` / `py_source_drag_tip` |
| `app/build.gradle` | versionCode 1116 / versionName 1.1.6 |
