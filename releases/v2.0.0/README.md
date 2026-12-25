# 千映影视 2.0.0 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 | 大小 |
|---|---|---|
| QianyingTV-2.0.0-mobile-arm64_v8a.apk | 手机版，arm64-v8a | ≈128 MB |
| QianyingTV-2.0.0-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a | ≈117 MB |
| QianyingTV-2.0.0-tv-arm64_v8a.apk | 电视版，arm64-v8a | ≈128 MB |
| QianyingTV-2.0.0-tv-armeabi_v7a.apk | 电视版，armeabi-v7a | ≈117 MB |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） | — |

`versionCode=2000`、`versionName=2.0.0`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。
只打 arm64-v8a / armeabi-v7a（`splits.abi.include`），不含 x86。

## 2.0.0 改了什么

### Node.js 运行时内嵌进软件本体

照 1.1.4 内嵌 Python 的路子，新增 `source/nodejs/` 模块（`settings.gradle` 加 `:nodejs`，`app/build.gradle` 加 `implementation project(':nodejs')`）：

| 内容 | 来源 | 说明 |
|---|---|---|
| `nodejs/src/main/jniLibs/arm64-v8a/libnode.so` | FongMi runtime-nodejs 1.0.9 插件（arm64 × 8951…） | 48.8 MB，ELF arm64，p_align 16 KB |
| `nodejs/src/main/jniLibs/armeabi-v7a/libnode.so` | 同上 armv7 | 42.6 MB |
| `libnodebridge.so` × 2 | 同上 | JNI 桥：`Java_com_fongmi_nodejs_NodeService_startNodeWithArguments` → `node::Start` |
| `libc++_shared.so` × 2 | Maven `com.facebook.fbjni:fbjni:0.7.0` | libnode 依赖的 C++ 运行库（NDK libc++，符号全对上；另 1 个 `_ZTHN…` 弱符号缺失不影响加载） |
| `assets/nodejs/bootstrap.js` | 上游 | 启动 Node server + 桥接 `/msg` |
| `nodejs/src/main/java/com/fongmi/nodejs/*.java` | 上游 fongmi 分支 | NodeClient / NodeBundle / NodeManifest / NodeSpider / NodeBridge / NodeConfigMapper / NodeRoute / NodeService / RuntimeEntry |

改动点：

- 新增 `NodeEmbedded`：替代原 `RuntimeModule.NODEJS` 的 require / load / readAsset。
  - `load()`：`System.loadLibrary("c++_shared")` → `"node"` → `"nodebridge"`（仅在 `:nodejs` 进程调用）。
  - `extractBootstrap()`：`assets/nodejs/bootstrap.js` → `files/nodejs/runtime/bootstrap-v1.js`。
  - `require()`：按 APK zip 条目判断 libnode 是否在包里（release 包 `extractNativeLibs=false`，原生库不落盘）。
- `nodejs` 模块的 `NodeClient` / `NodeService` / `RuntimeEntry` 里的 `RuntimeModule.NODEJS.*` 调用全部换成 `NodeEmbedded.*`。
- app 侧 `NodeRuntime.client()` 用 `new com.fongmi.nodejs.RuntimeEntry().create(...)`、`NodeService` 用 `new RuntimeEntry().startProcess(...)`；`BaseLoader` 的 node 分支调用 `NodeEmbedded.require()`（去掉 `RuntimeModule.NODEJS.require()`）；`RuntimeModule.moduleForClass` 不再把 `com.fongmi.nodejs.*` 分派到外部模块。
- 打包：`AbiApkPackaging.configureNativeLibraries` 不再 exclude `libnode.so`（之前是为了避免误打外部模块）；`scripts/strip_other_abi.py` zipalign 改 `-P 16`（libnode.so 是 16 KB 页对齐，适配 Android 15 的 16 KB page）。
- `nodejs/consumer-rules.pro`：`-keep class com.fongmi.nodejs.**` / `fi.iki.elonen.**`（R8 保留，release 已确认 dex 含 NodeClient/RuntimeEntry）。

### 现在能做什么

- 配置地址填 `.../index.js.md5` 的 **FongMi Node 插件格式 JS 配置**（`index.js` + `index.config.js` + 两个 `.md5`，可选 `index.manifest.json` 签名）可以直接加载，不再需要装 `com.fongmi.runtime.nodejs` 模块 APK。
- `node:` 开头的 JS 爬虫源（`type:3` + `api: "node:/spider/..."`）可以直接用。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- `:app:assembleMobileRelease` 成功；release APK（arm64/armv7）里含 `lib/…/libnode.so`、`libnodebridge.so`、`libc++_shared.so`、`assets/nodejs/bootstrap.js`，dex 里保留 `com/fongmi/nodejs/NodeClient`、`RuntimeEntry`。
- 模拟器 oktv 是 x86_64（不在 splits ABI 内），无法本地跑 arm64 的 libnode；真机端到端（加载 index.js.md5 配置）未验证。
