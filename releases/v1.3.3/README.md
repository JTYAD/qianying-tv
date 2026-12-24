# 千映影视 1.3.3 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| QianyingTV-1.3.3-mobile-arm64_v8a.apk | 48.1 MB | 手机版，arm64-v8a |
| QianyingTV-1.3.3-mobile-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a |
| QianyingTV-1.3.3-tv-arm64_v8a.apk | 48.3 MB | 电视版，arm64-v8a |
| QianyingTV-1.3.3-tv-armeabi_v7a.apk | 42.1 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256（文件名与 Release 附件一致，`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1303`、`versionName=1.3.3`，4 个包均 `apksigner verify` 通过；签名证书 SHA-256 `2eb43904…6b93e` 不变，可直接覆盖安装 1.3.2。SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 1.3.3 改了什么（致命崩溃修复）

### TV 端 PY 源导入：选完文件点「确定」直接崩溃

- **崩溃原文**：`android.os.FileUriExposedException: file:///storage/emulated/0/…py exposed beyond app through ClipData.Item.getUri()`，调用链 `Activity.finish → Intent.prepareToLeaveProcess → ClipData.prepareToLeaveProcess → StrictMode.onFileUriExposed`。
- **根因**：`FileActivity.confirmSelection()`（和单选的 `onItemClick`）把 `Uri.fromFile(file)` 直接塞进了返回的 `Intent`（`setData` + `ClipData`）。Android 7.0+ 的 StrictMode 会在 `finish()` 时检查「这个 `file://` URI 是否要跨进程交出去」，一查就抛异常 —— 之前的版本因为焦点走不到「确定」按钮，反而一直没触发到这条路径；1.3.1 把焦点修好能点到确定之后，这条崩溃就露出来了。
- **修法**：
  - `FileChooser` 新增 `toShareUri(File)`：用 `FileProvider.getUriForFile(context, <包名>.provider, file)` 生成 `content://` URI；文件不在 FileProvider 配置根目录下（外置存储等）时，先拷一份到 `cache/chooser/` 再生成。
  - `FileActivity`（TV 与手机两端）的 `confirmSelection()` 和单选返回全部改成 `FileChooser.toShareUri(...)`，并在返回 Intent 上加 `FLAG_GRANT_READ_URI_PERMISSION`。
  - 消费方（`FileChooser.getUris → PySourceManager.importUri`、`ConfigDialog`、`TrackDialog`、`WebActivity`）本来就支持 `content://`（走 `ContentResolver.openInputStream`），不用改。
- **模拟器实测**：TV 设置 → PY 资源管理 → Import PY → 文件选择器勾选文件 → 按 ↑ 到「OK」→ 按确认键：正常返回 SettingActivity，PY 列表新增导入项，logcat 无 `FileUriExposedException` / FATAL。

## 已验证

- 模拟器（Android 16 x86_64，leanback debug）：勾选文件 → 点 OK → 回到 SettingActivity，PY 列表出现导入的文件，无崩溃。
- 四包 `apksigner verify` 通过，指纹不变；`sha256sum -c` 全 OK。
