# 千映影视 2.4.3 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.3-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.3-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.3-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| QianyingTV-2.4.3-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2403`、`versionName=2.4.3`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.3 改了什么

### TASK-01 回归检测脚本 scripts/check_regression.py
- 纯 Python 3 标准库；`ROOT = Path(__file__).resolve().parent.parent`；标签粒度解析 XML 标签（不跨标签贪婪）；输出 `[PASS]/[FAIL] <组>/<名>`，末尾 `汇总: N 项通过, M 项失败`，失败退出 1。
- 组 A（TV 焦点矩阵）：23 个 ID 唯一/存在、focusable + focusableInTouchMode、card* clickable=false、填源按钮/圆钮 clickable + 对应 selector、23 项 nextFocus* 全矩阵、目标存在性、横向出框总则、6 个 TV drawable 存在。
- 组 B（手机设置页）：37 个 ID、groupTitle* 纯装饰、6 个热区按钮 shape_setting_op_touch、8 个手机 drawable、底栏 activity_home/menu_nav 未被污染、SettingFragment/SettingActivity 绑定子串（及不含 cardVod 引用）。
- 组 C（弹幕参数）：DanmakuApi 9 常量 + 两个 LruCache 容量 + DanmakuSetting TIMEOUT_DEFAULT/TIMEOUTS/TIMEOUT_MIN/TIMEOUT_MAX。
- 自检：64 项 PASS 退出 0；临时改错 nextFocusRight → `[FAIL] TV焦点/cardVod 焦点矩阵: nextFocusRight: 期望 cardLive, 实际 cardWall`，退出 1（已还原）。

### TASK-02 / TASK-03 CI
- `.github/workflows/build-check.yml`：`Check version sync` 后加 `Check regression assertions`（working-directory: .）；`Assemble debug variants` 后加 `Android lint (debug)`（./gradlew lintDebug）。
- 本地 `./gradlew lintDebug` BUILD SUCCESSFUL，无 error；未建 lint baseline（build.gradle 的 lint {} 块未改）。

### TASK-04 死代码清理
- 删除 17 个 drawable（均有 grep 复核 0 引用）：
  `ic_module_{nodejs,info,newpipe,silero,mpv,bdj,quickjs,thunder,python,update,ocr}.xml`（main/drawable）、
  `mobile/drawable/ic_control_danmaku_off.xml`、`mobile/drawable/ic_danmaku_setting.xml`、`leanback/drawable/ic_danmaku_setting.xml`、
  `main/drawable/shape_danmaku_menu_bg.xml`、`leanback/drawable/shape_item_selected.xml`、`main/drawable/ripple_translation_service_tab.xml`。
- **materialdesigncolors 未删除**：执行书说 0 引用，实测 `source/app/src/mobile/res/values/styles.xml:33` 的 `android:windowBackground="@color/grey_700"` 用的就是该库定义的颜色（该库不是 md_ 前缀）；删掉两行后 `assembleMobileDebug` 报 `resource color/grey_700 not found`。已还原 build.gradle / libs.versions.toml 两行，依赖保留。
- 删除后：`assembleMobileDebug assembleLeanbackDebug` 与 `assembleMobileRelease assembleLeanbackRelease` 均成功，`lintDebug` 通过，`check_regression.py` 64 项通过。

### 手机版弹幕搜索弹窗（追加需求）
- 撤回 2.4.2 的 `shape_danmaku_frost`（70% 深色太灰暗），回到 `GlassAlertBuilder` 的磨砂玻璃底（GlassUi 半透玻璃 + 24dp 圆角 + S+ 背景模糊，白天浅底/夜间深底）。
- 文字颜色改 `?attr/colorOnSurface`（dialog_danmaku_search.xml：标题、搜索按钮、进度条；adapter_danmaku_item.xml：列表项），白天深字、夜间白字。
