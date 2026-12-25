# 千映影视 1.4.0 打包说明

## 产物

4 个 APK 由 GitHub Actions「Release」工作流构建、按 ABI 裁剪重签后上传到 GitHub Release 附件（不进 git）：

| 文件 | 说明 |
|---|---|
| QianyingTV-1.4.0-mobile-arm64_v8a.apk | 手机版，arm64-v8a |
| QianyingTV-1.4.0-mobile-armeabi_v7a.apk | 手机版，armeabi-v7a |
| QianyingTV-1.4.0-tv-arm64_v8a.apk | 电视版，arm64-v8a |
| QianyingTV-1.4.0-tv-armeabi_v7a.apk | 电视版，armeabi-v7a |
| SHA256SUMS.txt | 4 个包的 SHA-256（`sha256sum -c SHA256SUMS.txt` 可直接校验） |

`versionCode=1400`、`versionName=1.4.0`，签名证书 SHA-256 `2eb43904…6b93e` 不变。SDK 口径不变：**compileSdk 37 / targetSdk 36 / buildTools 37.0.0**。

## 1.4.0 改了什么

### 手机版「弹幕已加载：0 条」

「0 条」意味着搜索拿到了候选、但**下载或解析出空**。逐条补：

- `DanmakuApi.pickAndLoad(candidates)`：逐条候选源（最多 10 条）`load()`，返回第一个非空结果；两端 `autoLoadDanmaku` 都改用它，不再只看 `list.get(0)`。
- `DanmakuApi.load()` 的 http 下载改走 `fetch()`：非 2xx 抛错（原来 `OkHttp.string` 吞异常返回空串，错误被掩成 0 条）。
- `parseList()` 放宽搜索响应解析：`url/link/file/src` 字段、纯字符串数组、`data/list/danmaku/danmakus/comments/result` 数组、`data.list/data.comments` 嵌套；相对 URL 按搜索接口地址补全；非 URL 的 id 不当地址。
- `search()` 汇总多个片名变体的候选并去重：原名 + 去掉「No.1 / 热播#1 / 1.」这类榜单前缀的名字，每种都「先片名、后集数」。
- `DanmakuParser.parseJson()`：补弹弹Play 官方 `{cid,p,m}` 格式（`p` = 「秒,模式,字号,颜色,…」），包裹字段扩展到 `comments/data/danmaku/danmakus/list/result/items` 及 `data.comments` 等嵌套。
- 两端 `autoLoadDanmaku`：搜到候选但一条都下不到时不清 key 也不拉黑；只有「一个源都没有」才记失败 key。

## 已验证

- `:app:compileMobileDebugJavaWithJavac` / `:app:compileLeanbackDebugJavaWithJavac` 编译通过。
- 模拟器 oktv 无外网，未做联网端到端播放验证。
