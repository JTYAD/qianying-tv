# 千映影视 1.1.5 打包说明

## 产物（本目录）

| 文件 | 说明 |
|---|---|
| 千映影视-手机版-1.1.5-arm64_v8a.apk | 手机版，arm64-v8a |
| 千映影视-手机版-1.1.5-armeabi_v7a.apk | 手机版，armeabi-v7a |
| 千映影视-手机版-1.1.5-x86_64.apk | 手机版，x86_64（模拟器） |
| 千映影视-电视版-1.1.5-arm64_v8a.apk | 电视版，arm64-v8a |
| 千映影视-电视版-1.1.5-armeabi_v7a.apk | 电视版，armeabi-v7a |
| 千映影视-电视版-1.1.5-x86_64.apk | 电视版，x86_64（模拟器） |
| SHA256SUMS.txt | 6 个包的 SHA-256 |

`versionCode=1115`、`versionName=1.1.5`，6 个包均 `apksigner verify` 通过。

## 1.1.5 改了什么

### 1. TV 版历史页「清空」按钮

历史页顶部按钮文案从「一键清空」改为「清空」，功能不变（第一次点进入删除模式、每张卡片显示删除按钮可单个删；再点一次弹确认框全清）。删除模式下按钮文案也不再变长。

### 2. 本地 PY 源 → 「PY 资源管理」

设置页入口和对话框标题都改名为「PY 资源管理」（三套 strings 同步）。

### 3. 导入 / 检测按钮样式

「导入 PY」和「检测解析」两个按钮换成浅底色 + 细描边的胶囊按钮（`@color/white_10` 底 + `@color/white_20` 描边，按下时底色加深），跟设置页其它文字按钮区分开，又不抢风格。

### 4. 检测解析：一次检测全部 PY 源，并给出结果与原因

- 点「检测解析」后逐个跑一遍所有已导入 PY 源的 `homeContent(true)`，不再只测第一个；
- 列表每行右侧显示该源的结果标签（成功 / 失败），下方汇总「检测结果：成功 N 个，失败 M 个」；
- 检测完成后弹出「检测解析结果」报告，逐条列出每个源：成功时显示「解析成功 · 分类 N 个，视频 M 个」（若返回不是 JSON 则显示原始片段），失败时显示「解析失败 · 具体原因」（优先 Python 侧报错，其次根因异常信息）。

### 5. 导入 PY 支持多选

- 系统文件选择器（`ACTION_OPEN_DOCUMENT`）加 `EXTRA_ALLOW_MULTIPLE`，一次可选多个 `.py`；
- 结果用 `ClipData` 解析（`FileChooser.getUris`），逐个导入并汇总提示「已导入 N 个文件」；
- 内置文件选择器（无可用系统选择器时兜底，TV 版必用）也支持多选：列表项显示勾选标记，右上角「确定」一次性返回所选文件。

## 相关文件

| 文件 | 改动 |
|---|---|
| `app/src/main/res/drawable/shape_py_button_normal.xml` / `_pressed.xml` / `selector_py_button.xml`（新增） | 导入/检测按钮的浅底色描边样式 |
| `app/src/main/res/drawable/shape_py_button_small_normal.xml` / `_pressed.xml` / `selector_py_button_small.xml`（新增） | 列表项「移除」按钮样式 |
| `app/src/main/res/layout/dialog_py_source.xml`（新增） | PY 资源管理对话框布局（列表 + 汇总 + 两个按钮） |
| `app/src/main/res/layout/item_py_source.xml`（新增） | 列表项：文件名 + 结果标签 + 移除 |
| `app/src/main/java/.../ui/dialog/PySourceDialog.java` | 重写：批量检测、结果标签与报告、按钮回调 |
| `app/src/main/java/.../utils/FileChooser.java` | 新增 `showMultiple` / `getUris`（多选） |
| `app/src/main/java/.../utils/PySourceManager.java` | 无改动（复用 importUri） |
| `app/src/mobile/java/.../ui/fragment/SettingFragment.java`、`app/src/leanback/java/.../ui/activity/SettingActivity.java` | 导入改为多选、批量导入汇总提示 |
| `app/src/mobile/java/.../ui/activity/FileActivity.java`、`app/src/leanback/java/.../ui/activity/FileActivity.java`、两端 `FileAdapter`、`adapter_file.xml`、`activity_file.xml`、`menu/menu_file_multiple.xml` | 内置文件选择器支持多选 |
| `app/src/leanback/java/.../ui/activity/HistoryActivity.java` | 清空按钮文案调整 |
| 三套 `strings.xml`（main + leanback） | 「清空」「PY 资源管理」及批量检测/多选文案 |
| `app/src/main/res/values/colors.xml` | 新增 `py_status_ok` / `py_status_fail` |
