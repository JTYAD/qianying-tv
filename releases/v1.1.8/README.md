# 千映影视 1.1.8 打包说明

## 产物（本目录）

| 文件 | 说明 |
|---|---|
| 千映影视-手机版-1.1.8-arm64_v8a.apk | 手机版，arm64-v8a |
| 千映影视-手机版-1.1.8-armeabi_v7a.apk | 手机版，armeabi-v7a |
| 千映影视-手机版-1.1.8-x86_64.apk | 手机版，x86_64（模拟器） |
| 千映影视-电视版-1.1.8-arm64_v8a.apk | 电视版，arm64-v8a |
| 千映影视-电视版-1.1.8-armeabi_v7a.apk | 电视版，armeabi-v7a |
| 千映影视-电视版-1.1.8-x86_64.apk | 电视版，x86_64（模拟器） |
| SHA256SUMS.txt | 6 个包的 SHA-256 |

`versionCode=1118`、`versionName=1.1.8`，6 个包均 `apksigner verify` 通过。

## 1.1.8 改了什么

### 新增：PY 资源管理「隐私分组」

- **入口**：设置页长按「PY 资源管理」→ 进入 **PY 隐私分组** 对话框（普通点击仍是普通组）。手机版 / 电视版都支持（电视版用遥控器长按 OK 键）。
- **隐私组的目录**：应用私有 `files/py_private`（普通组是 `files/py`，并会同步到 `/sdcard/TV/py`）。隐私组的文件**不落到** `TV/py`，只有应用自己能读到。
- **功能**：隐私分组里和普通组一样支持：
  - 「导入 PY」（可多选）→ 导入到 `files/py_private`；
  - 「检测解析」→ 逐个跑 `homeContent(true)`，行内显示成功/失败，并弹「检测解析结果」报告；
  - 单条「移除」→ 确认后删除该条；
  - 拖动排序（触摸长按拖动 / 遥控器 OK 选中后上下键换位），顺序各存一份（`py_private_order`）。
- **开关**：隐私分组对话框顶部多一个「启用隐私分组」开关（`SwitchCompat`，点整行切换）：
  - **启用** → 隐私组的 py 源会作为 CMS 站点进入首页站点列表（排在普通组之后），可以选、可以播；
  - **关闭** → 隐私组的 py 源不进首页站点列表（仍保留在隐私分组里，随时可再启用）。
  - 开关状态存在 `Prefers` 的 `py_private_enabled`，切换后立刻刷新站点列表与首页（`ConfigEvent.vod()` + `RefreshEvent.home()`）。
- **站点 key**：隐私组用 `pyprivate_<md5(名字)>` 前缀，普通组 `pylocal_<md5(名字)>`，两类互不冲突，历史/收藏不受影响。

### 其它

- 版本号 1.1.8（versionCode 1118）。

## 相关文件

| 文件 | 改动 |
|---|---|
| `app/src/main/java/.../utils/PySourceManager.java` | 新增 `privateDir()`、`isPrivateEnabled()/setPrivateEnabled()`、`listPrivate()`、`isPrivate(file)`、`importUri(uri, privateGroup)`、`KEY_PRIVATE` 前缀；`sites()` 仅在启用时把隐私组源注入站点列表；`remove()` 隐私组不动 TV/py；排序 key 支持 `py_private_order` |
| `app/src/main/java/.../ui/dialog/PySourceDialog.java` | 支持 `privateGroup` 模式：标题、空文案、导入落点、检测/移除/排序作用对象；隐私组顶部多「启用隐私分组」开关（`setupPrivateSwitch`） |
| `app/src/main/res/layout/dialog_py_source.xml` | 加标题控件与 `privateRow`（文字 + `SwitchCompat`） |
| `app/src/mobile/java/.../ui/fragment/SettingFragment.java`、`app/src/leanback/java/.../ui/activity/SettingActivity.java` | 设置页 PY 资源管理行长按 → 打开隐私分组；`pyPrivate` 标记位让导入/刷新作用在正确分组 |
| `app/src/main/res/values*/strings.xml` | 新增 `py_private_*`、`py_source_longpress_private` |
| `app/build.gradle` | versionCode 1118 / versionName 1.1.8 |
