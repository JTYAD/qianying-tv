# 千映影视 2.5.0 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-2.5.0-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-2.5.0-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-2.5.0-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-2.5.0-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256 |

`versionCode=2500`、`versionName=2.5.0`；SDK 口径不变：compileSdk 37 / targetSdk 36 / buildTools 37.0.0。

## 2.5.0 改了什么（Node.js 插件兼容 TASK-05 + TASK-06）

### TASK-05 Node.js 标准 CommonJS 单源插件

**bootstrap.js**
- `catVodRegisterSpider(route, spider)`（spider 可以是导出对象或 class，自动 `new` / 取 `default`）；`customSpiders` 路由表（最长前缀匹配）。
- http server：`/__catvod_health` 原样；`/__catvod_load_plugin`（POST + `X-CatVod-Token` 校验，否则 403）；已注册自定义路由交给 `handleCustom`；其余回原猫源 `handler`。
- 自定义路由动作与 `NodeSpider` 字段对齐：`init(extend|ext)`、`home(filter)`、`homeVod()`、`category(id,page,filter,filters)`、`detail([id])`、`search(wd,quick,page)`、`play(flag,id,flags)`、`live(url)`、`action(action)`、`support(clip)`（空→manualVideoCheck，非空→isVideoFormat）、`proxy`（GET query → `[status,mime,content,headers?,base64?]`）。
- 缺方法 → 404；异常 → 500 + `{message: 错误首行}`；`proxy` 第 5 项为 1/`"1"` 时 base64 解码为 Buffer（Content-Length 取 buffer 长度）。
- 加载器：`vm.compileFunction` + `Module` 壳（`Module.createRequire` 提供 require），`<dataRoot>/plugins/<filename>` 作 `__filename`；重复加载同 route 直接覆盖。

**NodeClient.java**
- `ensureLocalSpider(api)`：解析 `node:/spider/custom/1?file=/sdcard/x.js`（推荐）或 `node:file:///sdcard/x.js`（route 取 `/spider/local/<sha前12>`）；拒绝 `..`、非 `.js`、不存在、空文件或 >2MB。
- `loadLocalSpider(route, source, filename)`：`route|sha256(source)` 去重后 POST `/__catvod_load_plugin`（`X-CatVod-Token`）；`clearRuntime()/invalidateRuntime()` 清空已加载缓存（Node 重启自动重装）。
- `NodeLoader.newSpider()`：先 `ensureLocalSpider(api)` 再取 spider（失败抛 `Node local plugin load failed: …`）。

**未动**：`NodeBundle.isConfig` 仍按 `index.js.md5` 判定订阅；RSA 验签 / `trusted-key.sha256` / `/msg` 鉴权原样。

### TASK-06 Node 宿主桥
- `NodeRuntime.onMessage` 加 `getCache`（返回 `value`）/ `setCache` / `delCache`，键为 `cache_<rule>_<key>`（与 `Cache.java`、Python `base/spider.py` 一致）。`getProxyUrl`、`danmuPush/clearDanmu` 按执行书保持不实现（仍 FAILURE）。
- `toast` 过滤、`getCookie/setCookie/getUserAgent/openWeb` 未动。

### 验证
- 本机 Node（v26）跑真 `bootstrap.js` + 假 bridge + 假猫源 bundle：26 条 ALL PASS（加载/12 个动作/403/404/500/base64/覆盖注册/health/未知路由回 bundle）；
- `node --check bootstrap.js` 通过；两端 `assembleDebug` 成功、APK 内 `assets/nodejs/bootstrap.js` 为新版；
- `scripts/check_regression.py` 75 项 PASS。
