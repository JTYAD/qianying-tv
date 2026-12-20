# 更新日志

## 1.1.4（2026-12-20）

**桌面图标恢复为内置图标库（去掉自定义上传）**
- 删掉 1.1.2/1.1.3 的自定义上传图片功能（`AppIconManager`、`CustomIconShortcut`、`ic_action_upload` 及相关文案全部移除）。
- `AppIconDialog` 回到纯内置列表：全息黑 / 纯白 / 天蓝 / 青绿 / 极光 5 套，点选即切 `activity-alias`。
- 图标图片换成 `图标库/居中高清/` 的 5 张（2048×2048）；上一版的黑金（IMG_15076）去掉：`ic_launcher_obsidian*.png`、`IconObsidian` alias、`icon_style` 数组项都删除，默认 `ic_launcher.png` 换成新的全息黑。

**TV 版设置页加「桌面图标」入口**（之前只有手机版有）。

**TV 版首页历史按钮 + 历史页**
- 首页功能行新增 History（`ic_home_history`），点进新增的 `HistoryActivity`（网格列表 + 顶部「一键清空」）。
- 一键清空两段式：第一次点进入删除模式（每张卡片显示删除按钮，点卡片单个删，按钮文字变「再点一次清空」）；再点一次弹确认框，确认后清空全部。长按卡片可切换删除模式。

**TV 版首页分类行 + 滚动置顶**
- 功能行下面新增站点分类行（`CategoryPresenter`），点一下直接进 `VodActivity` 的对应分类页。
- 首页向下翻动时功能行（点播/直播）自动隐藏，分类条置顶显示。

## 1.1.3（2026-12-20）

- 修复自定义图标换图不生效：快捷方式 ID 带图片哈希、禁用旧快捷方式、动态快捷方式 + 老 ROM 广播兜底。
- （该自定义图标功能在 1.1.4 整体移除）

## 1.1.2（2026-12-20）

- 桌面图标新增「自定义 / 上传图片…」入口（走桌面快捷方式）。
- 版本号 1.1.2，APK 文件名统一带版本号。
- （该自定义图标功能在 1.1.4 整体移除）

## 1.1.1（2026-12-20）

**Python 运行时完全内嵌**
- 不再需要用户单独安装 Python 模块 APK；把 `chaquo` 模块（chaquopy 桥接 + Python 启停逻辑）编进宿主 APK，9 个 Python 原生库进 `jniLibs`，Python 资产进 `assets/python/<abi>/chaquopy/`。
- 重写 `com.fongmi.chaquo.Platform`；`RuntimeModule` 删除 `PYTHON` 枚举。
- 新增 `source/scripts/pack_python_app.py`：改 Python 源码后重打 `app.imy` 并同步 `build.json`。

**取消模块管理**：设置页「模块管理」入口与相关页面/类全部删除。

**本地 PY 源**：导入 `.py` → 存到 `files/py/` + `/sdcard/TV/py/` → 注入为 CMS 站点并排在站点列表最前 → 直接解析播放；带「检测解析」。

**桌面图标 6 套可切换**：全息黑（默认）/ 黑金 / 纯白 / 天蓝 / 青绿 / 极光。

**其它**：版本号 1.1.1（versionCode 1111）；播放引擎固定 ExoPlayer，去在线升级，播放界面去掉「切换播放器」按钮。

## 5.9.4（2026-12-19）

- 以 FongMi/TV release 5.9.4 为底，改名「千映影视」、换图标、静态启动页。
- 固定 ExoPlayer 引擎，去掉在线升级。
- 播放界面新增全屏按钮。
