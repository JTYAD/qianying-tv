# 千映影视 1.1.4 打包说明

## 产物（本目录）

| 文件 | 说明 |
|---|---|
| 千映影视-手机版-1.1.4-arm64_v8a.apk | 手机版，arm64-v8a |
| 千映影视-手机版-1.1.4-armeabi_v7a.apk | 手机版，armeabi-v7a |
| 千映影视-手机版-1.1.4-x86_64.apk | 手机版，x86_64（模拟器） |
| 千映影视-电视版-1.1.4-arm64_v8a.apk | 电视版，arm64-v8a |
| 千映影视-电视版-1.1.4-armeabi_v7a.apk | 电视版，armeabi-v7a |
| 千映影视-电视版-1.1.4-x86_64.apk | 电视版，x86_64（模拟器） |
| SHA256SUMS.txt | 6 个包的 SHA-256 |

`versionCode=1114`、`versionName=1.1.4`，6 个包均 `apksigner verify` 通过。

## 1.1.4 改了什么

### 1. 图标库恢复为「只能从内置图标库选」，去掉自定义上传

- 删掉 1.1.2/1.1.3 的自定义上传图片功能：`AppIconManager`、`CustomIconShortcut`、`ic_action_upload` 以及相关字符串全部移除。
- `AppIconDialog` 回到纯内置列表：全息黑 / 纯白 / 天蓝 / 青绿 / 极光 5 套，点选即切 `activity-alias`。
- 图标库图片换成 `图标库/居中高清/` 的 5 张（2048×2048）：IMG_15084→全息黑、IMG_15080→纯白、IMG_15081→天蓝、IMG_15082→青绿、IMG_15083→极光。
- 上一版的「黑金」（IMG_15076）已去掉：`mipmap-*/ic_launcher_obsidian*.png`、`IconObsidian` alias、`icon_style` 数组里的那一项全部删除。
- 应用默认图标 `ic_launcher.png` 同步换成新的全息黑。

### 2. TV 版设置页加了「桌面图标」入口

之前只有手机版有，电视版 `SettingActivity` 没有。现在 TV 设置页也有「桌面图标」一行，点开同一个图标库弹窗。

### 3. TV 版首页加了「历史」按钮 + 历史页（含一键清空）

- 首页功能行新增 `History`（`home_history`）按钮，图标 `ic_home_history`。
- 新增 `HistoryActivity`（leanback）：网格列表 + 顶部「一键清空」按钮。
- 一键清空是两段式：第一次点进入删除模式（每张卡片右上角显示删除按钮，点卡片可单个删除），按钮文字变成「再点一次清空」；再点一次弹确认框 → 确认后清空全部历史。
- 长按卡片可切换删除模式；返回键先退出删除模式再退出页面。

### 4. TV 版首页分类行 + 滚动置顶

- 站点选好后，首页「点播/直播」功能行下面多一行「站点分类」（`CategoryPresenter`），每个分类一个标签，点一下直接进 `VodActivity` 的对应分类页（`VodActivity.start(..., category)`）。
- 首页向下翻动时，「点播/直播」那一行（工具栏 + 功能行）自动隐藏，站点分类条置顶显示（`activity_home.xml` 里独立的 `HorizontalGridView category`，由 `RecyclerView.OnScrollListener` 控制显示/隐藏）。

## 相关文件

| 文件 | 改动 |
|---|---|
| `app/src/main/res/mipmap-*/ic_launcher_*.png` | 5 套新图标（全息黑/纯白/天蓝/青绿/极光），删掉 obsidian |
| `app/src/main/java/.../utils/AppIconSwitcher.java` | 回到纯内置切换 |
| `app/src/main/java/.../setting/Setting.java` | `IconStyles` 改为 5 项 |
| `app/src/main/java/.../ui/dialog/AppIconDialog.java` | 5 项内置列表 |
| `app/src/leanback/java/.../ui/activity/HistoryActivity.java`（新增） | TV 历史页 + 两段式一键清空 |
| `app/src/leanback/java/.../ui/adapter/HistoryAdapter.java`（新增） | TV 历史列表适配器 |
| `app/src/leanback/res/layout/activity_history.xml`（新增） | 历史页布局 |
| `app/src/leanback/java/.../ui/presenter/CategoryPresenter.java`（新增） | 首页分类标签 |
| `app/src/leanback/java/.../ui/activity/HomeActivity.java` | 历史按钮、分类行、滚动置顶 |
| `app/src/leanback/res/layout/activity_home.xml` | 新增置顶分类条 |
| `app/src/leanback/res/layout/activity_setting.xml`、`SettingActivity.java` | TV 设置页桌面图标入口 |
| `app/src/leanback/res/values*/strings.xml` | 历史页与分类相关文案（三套） |
