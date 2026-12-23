# 千映影视 1.2.0 打包说明

## 产物（本目录）

| 文件 | 大小 | 说明 |
|---|---|---|
| 千映影视-手机版-1.2.0-arm64_v8a.apk | 48.0 MB | 手机版，arm64-v8a（新手机用这个） |
| 千映影视-手机版-1.2.0-armeabi_v7a.apk | 41.9 MB | 手机版，armeabi-v7a（老 32 位设备） |
| 千映影视-电视版-1.2.0-arm64_v8a.apk | 48.2 MB | 电视版，arm64-v8a |
| 千映影视-电视版-1.2.0-armeabi_v7a.apk | 42.0 MB | 电视版，armeabi-v7a |
| SHA256SUMS.txt | — | 4 个包的 SHA-256 |

`versionCode=1200`、`versionName=1.2.0`，4 个包均 `apksigner verify` 通过；签名证书不变（SHA-256 `2eb43904…86b93e`），可直接覆盖安装 1.1.9。

**体积对比**：手机版 arm64 从 1.1.9 的 **99.3 MB → 48.0 MB**（-52%）；v7a 92.9 → 41.9 MB。

## 1.2.0 改了什么（精简安装包）

### 1. 删除已废弃的 MPV / FFmpeg 库（-24.8 MB / arm64）

1.1.1 起播放引擎已固定 ExoPlayer，`app/libs/libmpv.aar` 里的 libmpv 8.2 MB + libavcodec 11.5 MB + libavformat 2.9 MB + libavutil/libswscale/libswresample/libavfilter/libavdevice/libplayer 加起来 24.8 MB 从来不会加载。这次整块删掉：

- 删 `app/libs/libmpv.aar`、`app/src/main/java/.../player/mpv/`（MpvPlayer / MpvPlayerEngine / MpvConfigFile / MpvScripts）、`assets/mpv/`（Lua 脚本）；
- 删 `MpvConfDialog`（手机 + 电视）、`dialog_mpv_conf.xml`、`adapter_mpv_script.xml`、`dialog_mpv_script_button.xml`、`view_mpv_video_output.xml`；
- 设置页去掉「MPV 配置」行（手机 `fragment_setting_player.xml` + `SettingPlayerFragment`、电视 `activity_setting_player.xml` + `SettingPlayerActivity`）；
- 输出设置去掉 MPV GPU-next / Vulkan 两行（手机 `fragment_setting_output.xml`、电视 `activity_setting_output.xml` 及对应 Java）；
- 视频设置弹窗去掉「mpv 输出」include（两端 `dialog_video_setting.xml`）；
- `PlayerEngineFactory` 的 `isMpv` / `isMpvAvailable` 恒返回 false（保留方法签名，调用方不用大改）；`app/build.gradle` 去掉 `implementation files('libs/libmpv.aar')`。

### 2. 每个包只保留当前 ABI 的 Python 资产（-25 MB / arm64）

`assets/python/` 原来把 arm64-v8a（27.3 MB）和 armeabi-v7a（25.1 MB）各放一份，但设备只会用自己 ABI 那一份。AGP 的 ABI splits 不会裁 assets，所以加了构建后处理脚本：

`source/scripts/strip_other_abi.py` —— 对每个 release APK 删掉非本 ABI 的 `assets/python/<abi>/`，再用 `zipalign -P 4 4` 对齐、用同一 keystore `apksigner sign` 重签，并 `verify`。
用法：

```
python scripts/strip_other_abi.py app/build/outputs/apk/mobile/release app/libs/oksys-release.jks oksys oksys123456 oksys123456
python scripts/strip_other_abi.py app/build/outputs/apk/leanback/release app/libs/oksys-release.jks oksys oksys123456 oksys123456
```

跑完 arm64 包里 `assets/python` 只剩 arm64-v8a（27.3 MB），v7a 包只剩 armeabi-v7a（25.1 MB）；`.so` 仍全部 STORED 且 4K 对齐。

### 3. 不再发布 x86_64 包

`app/build.gradle` 的 ABI splits 从 `arm64-v8a, armeabi-v7a, x86_64` 改成 `arm64-v8a, armeabi-v7a`；x86_64 只给模拟器用，不再出包（需要时可临时把 x86_64 加回 include 构建 debug）。

### 4. 其它

- 版本号 1.2.0（versionCode 1200，比 1.1.9 的 1119 大，能覆盖升级）。
- 没动 numpy / lxml / cryptography / pycryptodome 这些 Python 库（`requirements-common.imy` 仍 18 MB 左右），这类库有源会用到，裁了容易出问题。

## 相关文件

| 文件 | 改动 |
|---|---|
| `source/app/build.gradle` | 去掉 libmpv.aar 依赖；ABI splits 去 x86_64；版本号 1200 / 1.2.0 |
| `source/scripts/strip_other_abi.py`（新增） | 按 ABI 裁 Python 资产 + 重新对齐 + 重签 |
| `source/app/src/main/java/.../player/engine/PlayerEngineFactory.java` | isMpv / isMpvAvailable 恒 false，去掉 MpvPlayerEngine import |
| 删：`player/mpv/`、`MpvConfDialog.java`（×2）、`assets/mpv/`、`libmpv.aar`、`view_mpv_video_output.xml`、`dialog_mpv_conf.xml`、`adapter_mpv_script.xml`、`dialog_mpv_script_button.xml` | — |
| `SettingPlayerFragment.java` / `SettingPlayerActivity.java`、`SettingOutputFragment.java` / `SettingOutputActivity.java`、`fragment_setting_player.xml` / `activity_setting_player.xml`、`fragment_setting_output.xml` / `activity_setting_output.xml`、`dialog_video_setting.xml`（×2） | 去掉 MPV 相关行与代码 |
