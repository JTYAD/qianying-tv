# 千映影视（Qianying TV）

> **上游来源与二改声明**
> 本项目基于 [FongMi/TV](https://github.com/FongMi/TV) 5.9.4（GPL-3.0）二次开发，
> 二改起始日期：2026-12-20，当前版本见下文。
> 本版本**永久免费、完整源码公开，不收费、不设卡密、不隐藏代码**，
> 并依照 GPL-3.0 以相同协议开放全部修改源码（见 [LICENSE.md](LICENSE.md)）。
> 本项目不内置、不分发任何影音资源；用户自行导入的第三方来源请自行评估合规风险。

基于FongmiTV `release` 5.9.4 并深度定制的安卓影视播放器，**Python/node.js 运行时已完全内嵌进 APK**，装完就能直接跑 `js.md5/py` 文件格式，不需要再装任何模块包。

- 当前版本：**2.5.0**（versionCode 2500）
- 应用包名：`com.fongmi.android.tv`

## 目录

[免责声明](DISCLAIMER.md) | [许可证 GPL-3.0](LICENSE.md) | [源码工程说明](source/README.md)

```
千映影视-仓库/
├─ source/            可编译的安卓工程（gradle 项目根）
├─ assets/icons/      5 套 Q 标原图（居中高清 2048 PNG）+ qgram-skeuo-holo.svg
├─ samples/           本地 PY 源测试样例（local_test.py、config.json）
├─ LICENSE.md         GPL-3.0 许可证全文（仓库级，GitHub 可识别）
├─ docs/              HANDOFF.md（交接与构建说明）
├─ releases/v2.5.0/   2.5.0 版 4 个 APK（arm64-v8a / armeabi-v7a × 手机/电视）+ SHA256SUMS.txt + 打包说明 README.md
├─ CHANGELOG.md
└─ .gitignore
```

## 2.5.0 改了什么（当前版本）

1. **Node.js 标准 CommonJS 单源插件**（TASK-05）：bootstrap.js 加 `catVodRegisterSpider` + 自定义路由分发 + `/__catvod_load_plugin`（token 校验）加载器；`NodeClient` 加 `ensureLocalSpider/loadLocalSpider`（`node:/spider/custom/1?file=/sdcard/xxx.js` 或 `node:file:///…`），`NodeLoader` 建 spider 前自动装载；猫源 bundle 与 `/msg` 鉴权未动。
2. **Node 宿主桥补缓存**（TASK-06）：`getCache/setCache/delCache` 复用 `cache_<rule>_<key>`（与 Python 一致）。
3. 回归脚本 75 项 PASS；Node 自测 26 条 ALL PASS。

详细说明见 `releases/v2.5.0/README.md`。

## 之前的版本

- **2.4.9** — Python 插件兼容（base.spider/app.py/base.*）+ 回归第 5 组
- **2.4.8** — 搜索崩溃一次性加固 + TV 站名去左右键切站点（随版首发）
- **2.4.7** — TV 站名去左右键切站点 + 修 TV 搜索 `ArrayObjectAdapter.size()` NPE（随 2.4.8 首发）
- **2.4.6** — 搜索站点顺序固定（PY 前/点播源后，站点列预建 + 结果填对应页）+ 修 postValue 丢结果
- **2.4.5** — 修历史封面被详情/换源盖掉 + 搜索页站点顺序 PY 前/点播源后（SearchSites）
- **2.4.4** — 弹幕识别精准度：DanmakuMatcher 打分重排 + 高分优先下载 + grace 3s
- **2.4.3** — 回归检测脚本 + CI 接入 lintDebug + 死代码清理（17 drawable）+ 弹幕搜索弹窗改磨砂玻璃
- **2.4.2** — 弹幕菜单去掉「时间偏移微调」行 + 手机弹幕搜索弹窗深色磨砂底
- **2.4.1** — TV 搜索结果页按键焦点逻辑修正（左键回站点列 / 站点列上下键 / isLeftmost）
- **2.4.0** — TV 弹窗底色修白（GlassUi TV 恒深色）+ 修 TV 搜索崩溃（去抖 add/notify 拆开）+ 修 PY 弹窗
- **2.3.9** — 签名改 V1+V2（取消 V3/V4）
- **2.3.8** — 弹幕设置面板与弹幕菜单缩小（竖屏 88%宽/62%高，菜单 220dp）
- **2.3.7** — 弹幕固定颜色色点修复 + 数值弹窗改玻璃样式并收窄 + 滑块焦点核对
- **2.3.6** — 弹幕改造执行书 3：零配置自动弹幕（B站公版）+ 时间偏移 + 数值弹窗 + 源 toast 过滤
- **2.3.5** — 修推送 PY 源 0 条（R8 混淆两端字段名不一致 → 手写 JsonObject）
- **2.3.4** — 手机端「推送到 TV」一键推送同步（点播源含列表 / 直播源 / PY 普通组 / 弹幕接口 / 壁纸接口列表）
- **2.3.3** — 修 2.3.2 壁纸换不了（Glide 旧图缓存 → lastModified 签名）
- **2.3.2** — TV 圆钮压边修（卡高 150dp）+ TV 流畅度（开屏背景去滤波 / 壁纸取色后台 / 搜索页通知合并）
- **2.3.1** — TV 设置页三卡微调 + 停用隧道模式（黑屏）+ PY 源历史封面 + 视频壁纸抽帧容错
- **2.3.0** — 设置页 UI 改版（手机 + TV 方案 C）+ 修 `BaseConfig.load(Callback)` 空配置 NPE
- **2.2.9** — 开屏两行文案：主标题「千映影视」+ 标语「一屏千映  万象光影」
- **2.2.8** — 开屏动画加软件名「千映影视」
- **2.2.7** — TV 历史清空后首页「最近观看」残留修复（同步删库 + 返回刷新）
- **2.2.6** — 开屏动画掉帧优化（背景/柔光/Q 标预渲染 Bitmap）+ 柔光方向修正
- **2.2.5** — 开屏修正：Android 12+ 放大 1.5 倍把 Q 裁成空心 → 启动图改自适应前景规格、动画用完整 Q
- **2.2.4** — 开屏动画：淡紫灰径向渐变 + Q 标呼吸 + 疏朗圆环扩散
- **2.2.3** — TV 设置页遥控焦点链修正（播放设置按下不再跳过 PY 资源管理/桌面图标）
- **2.2.2** — 在线更新：下载线路按实测吞吐选路 + 慢线自动换线 + 检查更新网页兜底
- **2.2.1** — 网页端上传修复（对话框不再压 history，整页后退/重载不再吞掉上传）
- **2.2.0** — 弹幕模块按执行文书三阶段优化（TASK-01～19）+ 网页端上传初修
- **2.1.10** — 弹幕请求跟随 301/302、多接口候选交错合并、未找到只手动提示、文件名风格片名清洗
- **2.1.9** — 弹幕搜索/下载超时统一 60s
- **2.1.8** — 弹幕「检测」更清楚 + 老版 danmu_api 兼容（search/episodes 回退）
- **2.1.7** — 接入 danmu_api（LogVar）部署地址（FongMi 端点）
- **2.1.6** — 弹幕提速（搜索/下载并发）+ 源弹幕优先（自动采集开时）
- **2.1.5** — 同站线路全失败后不换站修复、每线路最多 2 次尝试（20s 超时）
- **2.1.4** — 启动/加载提速 5 处（jar 缓存、后台 refresh、配置 JSON 缓存、线程池、图标）
- **2.1.3** — 猫源配置缓存优先 + 手动「更新配置」
- **2.1.2** — TV 搜索卡顿（FragmentPagerAdapter）、二维码显示不全修复
- **2.1.1** — 播放报错先同集重载一次再换源、超时放宽、爬虫 jar 下载 3 次重试
- **2.1.0** — TV 搜索结果页竖排、PY 站点排最后、猫源配置中心扫码、封面修复、瘦身（56.5MB）、TV 弹幕弹窗焦点高亮
- **2.0.3** — ResumableDataSource 修 1MB 断流（IO Unspecified / Container Unsupported）
- **2.0.2** — 特定源 /init 404 与 manifest 503 修复、NodeBundle 下载改 OkHttp 流式
- **2.0.1** — 猫源 js.md5 添加超时（重试/单连接/UA）与切站点爬虫加载失败（超时放宽、熔断不阻断、session 自愈）
- **2.0.0** — Node.js 内嵌进软件本体（:nodejs 模块 + libnode 两 ABI + bootstrap.js），支持 js.md5 配置与 node: 源
- **1.4.1** — 手机卡片单击生效、弹幕接口编号重排、弹幕协议多格式
- **1.4.0** — 手机弹幕「已加载 0 条」修复：pickAndLoad 逐条候选源、解析放宽、片名去榜单前缀
- **1.3.10** — 手机弹幕：搜索顺序改为先片名再集数（对齐 TV 实际调用）
- **1.3.9** — 手机弹幕：集数取真实集名、去重 key 片名|集数、collectApis 合并去重 + Trans.t2s
- **1.3.8** — 在线更新卡片只显示 `1. 2. 3.` 编号概要，按钮回到屏内
- **1.3.7** — 手机弹幕找不到修复（集数清洗+退回按片名搜）；弹幕接口「检测」按钮；网页推送接口回执；更新说明中文
- **1.3.6** — TV PY 资源管理「移除」右键可选中（按键焦点）；手机版弹幕 0 条修复（history 为空时加载被短路）
- **1.3.5** — 手机版 PY 资源管理弹窗缩小（86%/400dp）；全部弹窗统一透明玻璃样式
- **1.3.4** — 修复弹幕加载中切剧集/返回偶发崩溃（NPE：mService 为 null 时调 player()）
- **1.3.3** — 修复 TV 选完 PY 点「确定」闪退（FileUriExposedException → FileProvider content://）
- **1.3.2** — 恢复下载进度百分比（状态行带 %d%%），只去掉下载按钮上的数字文案
- **1.3.1** — 修 TV FileActivity 焦点（选 PY 点不到确定）；版本行红点；下载文案（1.3.2 已修正百分比）
- **1.3.0** — 性能优化（refresh 节流/繁简缓存/站点去重/首页短缓存）+ TV 关于页正文可连续滚动 + 手机扫码推送页弹幕接口推送
- **1.2.10** — TV 弹幕面板焦点链修复 + 关于页四按钮 focusableInTouchMode/整块高亮；合并上游 targetSdk 36
- **1.2.9** — TV 弹幕设置卡片选中项整块背景高亮（Reset/启用弹幕/颜色/帧率/跟随倍速/自动搜索/添加接口/5 条横线滑块）
- **1.2.8** — TV 版本更新卡片按钮可选中 + 播放页控制卡片磨砂透明 + 仓库自动化（版本真源同步/APK 英文名/CI 门禁/git 瘦身）
- **1.2.7** — 弹幕设置弹窗放大；TV 遥控器可调 HeartSeekBar + 修播放设置焦点链；TV 图标切换改真实 PackageManager；版本检测/下载优化
- **1.2.6** — 仓库合规整改 P0-P2（LICENSE/README 二改声明/CI 门禁等）；设置页只留版本+关于，关于页加开源许可按钮
- **1.2.5** — 设置页最下栏「关于」（隐私政策说明 / 免责声明 / 进仓库查看）
- **1.2.4** — 弹幕设置/弹幕卡片磨砂透明底；滑块改回横线穿小爱心；弹幕接口自动开关+多条自定义；修弹幕关闭失效；点版本号从 GitHub Releases 检查更新
- **1.2.3** — 修弹幕显示区域失效+重叠（轨道分配重写）；滑块改 26dp 小爱心；去掉弹幕接口服务类型选择
- **1.2.2** — 修复弹幕接口点击崩溃（InputDialog 未 attach 调 getString）；弹幕设置面板重排（竖屏贴底浮层 / 横屏右下角小面板 / 可滑动）
- **1.2.1** — 补齐弹幕功能（设置面板、播放界面弹幕按钮、自研渲染、自动搜弹幕）
- **1.2.0** — 安装包精简 99→48MB（删 MPV/FFmpeg 库、按 ABI 裁 Python 资产、不发 x86_64）
- **1.1.9** — 修复 1.1.8 检测解析崩溃（Fragment not attached）；检测简化成本地静态检查（不启 Python、不联网）
- **1.1.8** — PY 资源管理新增隐私分组（长按入口 + 启用开关，隐私组目录 files/py_private）
- **1.1.7** — TV 图标库改 banner 修复点了没反应；TV PY 资源管理条目可聚焦、遥控器 OK 选中后上下键移动排序
- **1.1.6** — PY 资源管理背景改磨砂透明（半透底 + 亮边 + 圆角，Android 12+ 模糊）；PY 源长按拖动排序（RecyclerView + ItemTouchHelper，顺序存 Prefers）
- **1.1.5** — TV 历史页按钮改「清空」；本地 PY 源改名「PY 资源管理」；导入/检测按钮改浅底色描边样式；检测解析一次检测全部 PY 源并给结果与原因；导入 PY 支持多选（系统选择器 + 内置选择器）
- **1.1.4** — 图标库恢复内置 5 套（全息黑/纯白/天蓝/青绿/极光）；TV 设置页加桌面图标入口；TV 首页历史按钮 + 历史页（两段式一键清空）；TV 首页分类行 + 滚动置顶
- **1.1.2/1.1.3** — 尝试过的自定义上传图标（快捷方式方案），实测不可用，已在 1.1.4 回退（旧版 APK 已删，仅留记录）
- **1.1.1** — Python 运行时完全内嵌（chaquo 编进宿主、9 个 .so 进 jniLibs、资产进 assets/python）、取消模块管理、本地 PY 源、桌面图标可切换
- **5.9.4** — 从上游项目 5.9.4 全新移植（千映影视）、固定 Exo 引擎、去掉在线升级、播放界面全屏按钮

## 从源码构建

要求：JDK 21、Android SDK Platform 37 / Build Tools 37.0.0。

1. 生成自己的签名证书（仅示意，密码请自行替换）：

   ```bash
   keytool -genkeypair -v -keystore my-release.jks -alias mykey \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. 复制 `source/local.properties.example` 为 `source/local.properties`，
   填写 `sdk.dir` 与 keystore 路径、alias、密码，并把 keystore 放到 `source/app/libs/`（或把 `storeFile` 写成绝对路径）。

3. 构建手机 / 电视版：

   ```bash
   cd source
   ./gradlew assembleMobileRelease assembleLeanbackRelease
   # Windows: gradlew.bat assembleMobileRelease assembleLeanbackRelease
   ```

产物在 `source/app/build/outputs/apk/`。
签名证书与 `local.properties` 属本地私有文件，不随仓库分发；
使用自签证书构建的包无法覆盖安装官方发布版，需先卸载。

改 Python 侧代码后，先跑 `python source/scripts/pack_python_app.py` 重打 `app.imy` 并同步 `build.json` 的 sha1，再构建。

## 反馈

问题反馈请在本仓库提 Issue（<https://github.com/JTYAD/qianying-tv/issues>），勿提交到上游 FongMi/TV。
