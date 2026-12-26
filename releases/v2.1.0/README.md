# 千映影视 2.1.0 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.1.0-mobile-arm64_v8a.apk | 手机版，arm64-v8a（≈84.9 MB） |
| QianyingTV-2.1.0-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a（≈83.3 MB） |
| QianyingTV-2.1.0-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.1.0-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=2100`、`versionName=2.1.0`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 2.1.0 改了什么

### 1. TV 搜索结果页竖排（左站点 / 右结果）

- `leanback/res/layout/activity_collect.xml`：删掉顶部 `HorizontalGridView`，改为 `LinearLayout(horizontal)` 内 `VerticalGridView(collectSites, 180dp)` + `CustomViewPager(pager, weight=1)`。
- 新增 `leanback/.../ui/adapter/CollectSiteAdapter.java`（站点列，`AdapterTypeBinding`，`selected` 高亮）。
- `leanback/.../CollectActivity`：改用 `collectSites`；选中项同步 `setSelected` + `setSelectedPosition`；新增 `focusSites()`。
- `leanback/.../fragment/CollectFragment`：结果网格 `setOnKeyListener`，最左列按左键 → `activity.focusSites()`。

### 2. 搜索结果页 PY 站点排最后

- 新增 `utils/SearchSites.java`：`searchable()` 取 `VodConfig.get().getSites()` 中可搜索的站点，`.py` 接口或本地 py 源（`pylocal_` / `pyprivate_`）排最后，其余保持原顺序。
- `leanback/CollectActivity.setSites()`、`mobile/CollectFragment.setSites()` 都改用 `SearchSites.searchable()`。

### 3. TV 猫源「配置中心 / 我的网盘」可扫码

- 新增 `ui/dialog/WebQrCodeDialog.java` + `res/layout/dialog_web_qrcode.xml`：二维码（`QRCode.getWhiteBitmap`）+ 地址 + 「在电视上打开」「取消」。
- `WebActivity.handleAction`：`Util.isLeanback()` 且宿主是 `FragmentActivity` 时先弹二维码弹窗；「在电视上打开」回调走原来的 `WebActivity` 启动。二维码地址就是猫源 Node 服务的网页地址（`http://<lan-ip>:<node-port>/website/...`），手机扫码在网页端配置网盘，写回同一 Node 服务，电视端自动同步。
- 三套 `strings.xml` 加 `web_qrcode_title / web_qrcode_hint / web_qrcode_open`。

### 4. 猫源封面解析不出

- 猫源（JmServer 风格）把封面写成内网 IP：`http://192.168.3.232:49762/img?u=…`，换网络后访问不到。
- `NodeClient.rewriteLoopback` 在原有 `127.0.0.1:9978` 重写之外，新增「与 Node 服务同端口的内网 IP / localhost → loopback 地址」重写（`nodePort()` 解析端口）。

### 5. 安装包瘦身

- `app/build.gradle` 增加 `packaging { jniLibs { useLegacyPackaging = true } }`：原生库压缩存储（`extractNativeLibs=true`，装包时解压）。
- 实测 `:app:assembleMobileRelease`：arm64 96.9MB → **84.9MB**（libnode.so 46.5→15.4MB，libpython3.10.so 3.4→1.2MB，libcrypto_python.so 4.3→1.6MB 等），armv7 83.3MB。

### 6. TV 弹幕弹窗焦点高亮

- `adapter_danmaku_item.xml`（弹幕搜索结果条目）背景 `shape_danmaku_card` → `selector_danmaku_card`，加 `focusable/clickable`。
- `dialog_danmaku_search.xml` 的「搜索」按钮同样处理。
- `dialog_danmaku_menu.xml` 四个按钮 `?attr/selectableItemBackground` → `selector_danmaku_card` + `focusable`。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- `:app:assembleMobileRelease` 成功，APK 内 `lib/arm64-v8a/libnode.so` 为 deflated（46.5→15.4MB），`extractNativeLibs=true`。
- 模拟器 oktv 是 x86_64，无法跑 arm64 libnode，真机端到端（TV 竖排搜索、扫码、封面）未验证。
