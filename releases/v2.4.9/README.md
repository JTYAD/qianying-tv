# 千映影视 2.4.9 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.4.9-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.4.9-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.4.9-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.4.9-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2409`、`versionName=2.4.9`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.4.9 改了什么（Python / Node 插件兼容增强）

### TASK-01 `chaquo/src/main/python/base/spider.py`
- `proxy(params)` → `self.localProxy(params)`；补默认 `localProxy(self, param)` 返回 `[404,"text/plain",""]`。
- `getProxyUrl(params=None, local=True)`：`dict` → `proxyUrl(params, local)`；`bool` → `Proxy.getUrl(bool)`；其它 → `Proxy.getUrl(local)`。
- 新增 `postJson(...)`（Content-Type application/json；`data` 也可叫 `json`）。
- `fetch` / `post` 默认 `timeout=15`；`fetch` 加 `_fix_positional_args`（cookies 位置传入的 headers dict 且 headers 为空时互换）。
- 保留 `html/regStr/removeHtmlTags/cleanText/str2json/json2str/getCache/setCache/delCache/link/page` 不动。

### TASK-02 `chaquo/src/main/python/app.py`
- 新增 `call_compat(fn, *args)`；八个入口（init/homeContent/categoryContent/detailContent/searchContent/playerContent/liveContent/action）改用 `call_compat`。
- `encode_json` 接受 JSON 字符串；`boolean_result` 接受 None/bool/int/str；`action` None → `"{}"`；
- `categoryContent` extend、`playerContent` vipFlags 支持 None/空串；`detailContent` array 支持已是 list；
- `proxy()` 支持第 5 项 base64 标记。

### TASK-03 新增 `base/htmlParser.py` / `base/localProxy.py` / `base/common.py`

### TASK-07
- `python scripts/pack_python_app.py`：app.imy 16264 字节 / sha1 `9156a5bec2c1db05121ba54b43e95951a7032926`，两 ABI build.json 同步；
- `scripts/check_regression.py` 新增 `group_python_node()` 7 项 → 71 项全 PASS；
- `py_compile` 全过；`assembleMobileDebug assembleLeanbackDebug` 成功。

### 未做（如实）
- TASK-04 `jsonpath/rsa/six/brotli`：离线无 Chaquopy 17.2.0 对应 ABI wheel、需同步改 native.lock.json 校验 → 整项跳过，requirements 未改；
- TASK-05 Node CommonJS 单源 / TASK-06 Node 桥 getCache 等：P2，未在本版执行。
