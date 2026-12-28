# Koreplay

Public website, Android plugin market index, and desktop releases for the **Koreplay** cross-platform media client (Windows / macOS / Linux desktop + Android phones & tablets).

- **Android client (Open Source · AGPL-3.0)**: [ingriddaleusag-dotcom/Koreplay](https://github.com/ingriddaleusag-dotcom/Koreplay) — full Android source code, APK/plugin releases, and Android issue tracker. **Once `Koreplay` reaches 888 GitHub Stars, the Koreplay PC source code will also be open-sourced!**
- **Plugin SDK (Open Source)**: [ingriddaleusag-dotcom/koreplay-plugin-sdk](https://github.com/ingriddaleusag-dotcom/koreplay-plugin-sdk) — Android plugin SDK, runnable debug host, and unsigned review package builder.

Koreplay uses user-configured media sources. Its optional Trakt integration lets users manage watchlists, sync episode watch history and watched progress, and view their personal episode calendar. Metadata comes from TMDB and other configured services. Koreplay does not host or provide video content.

## Public information

- [Official website / 官方网站](https://ingriddaleusag-dotcom.github.io/Koreplay-site/)
- [Android Source, Releases & Issues / 安卓源码、下载与反馈](https://github.com/ingriddaleusag-dotcom/Koreplay)
- [Android Downloads / 安卓安装包](https://github.com/ingriddaleusag-dotcom/Koreplay/releases/latest)
- [Desktop Downloads / 桌面端安装包](https://github.com/ingriddaleusag-dotcom/Koreplay-site/releases)
- [Plugin SDK / 插件开发 SDK](https://github.com/ingriddaleusag-dotcom/koreplay-plugin-sdk)
- [Privacy policy / 隐私政策](https://ingriddaleusag-dotcom.github.io/Koreplay-site/privacy/)
- [Trakt integration / Trakt 接入说明](https://ingriddaleusag-dotcom.github.io/Koreplay-site/trakt/)

Android issues and download requests belong in [Koreplay Issues](https://github.com/ingriddaleusag-dotcom/Koreplay/issues). Keep passwords, tokens, authorization URLs, account history, and other sensitive details out of public issues.

Koreplay uses Trakt but is not endorsed or certified by Trakt.

## 关于此仓库

此仓库发布 Koreplay 官网（同时服务 PC 桌面端与 Android 移动端）、Android 插件市场索引、桌面端安装包、隐私政策及 Trakt 接入说明。

**Android 端已达成千星目标并遵循 AGPL-3.0 协议开源**：源码、安装包发布与移动端问题反馈均已迁移至 [ingriddaleusag-dotcom/Koreplay](https://github.com/ingriddaleusag-dotcom/Koreplay)。**Android 源码仓库满 888 Star 将解锁 PC 端开源**，欢迎前往点亮 ★ Star！

---

## TimeTv（Android TV 客户端）

基于本仓库生态新增的 **TimeTv Android TV 空壳影视客户端**，工程位于 [`android-tv/`](./android-tv/)。当前代码在 `0.0.1` 分支上继续开发。

**空壳 = 应用本身不含任何站点、影片或播放地址**：所有分类、列表、详情与播放链接都来自用户在「设置 → 内容源订阅」中自行配置的源。仓库不内置任何默认源、API Key 或订阅地址。

### 本次改造内容

- **顶部六项导航**：首页、直播、搜索、历史、收藏、设置；移除原来的电影 / 剧集入口，「我的片单」统一更名为「收藏」。
- **内置脚本运行时，无需手动下载模块**：
  - Dex / JAR（猫源）：沿用 `DexClassLoader`，按订阅的 `spider` / 站点 `jar` 字段自动下载、校验 MD5 并加载。
  - 为 JAR 源补齐常见 CatVod 宿主库：Gson、OkHttp、JSoup、NanoHTTPD。切到其他订阅的猫源时，不再因为宿主缺少 Gson 等基础类而整页崩溃。
  - JavaScript：内置 QuickJS，支持订阅里相对配置路径的 `./xxx.js`、`js`/`jar` 入口和 `export default` 默认导出。
  - Python：内置 CPython 3.8（Chaquopy 15，为兼容 API 21 / armeabi-v7a 的 lxml wheel）与 `base.spider.Spider` 兼容层，支持 `./xxx.py`，无需安装 Python 或额外插件。
  - 不再有「脚本运行时（实验性）」开关；设置页只展示运行时已内置。运行时库随 APK 打包，**源脚本本身**仍由你配置的订阅按需下载。
- **首页去品牌化**：移除「TimeTv 精选」、操作提示条和「当前站点」页脚，Hero 只保留 TMDB / 站源返回的信息与 TMDB 艺术字标题；不再显示「电影」等站源分类备注。
- **全宽沉浸 Hero**：首页大海报宽度铺满屏幕、左右无留白、无圆角与边框，并一直延伸到屏幕顶部；顶部导航叠在 Hero 上而不是占用布局高度，向下滚动后导航切换为实底避免文字透出。Hero 底部增加向页面背景色的渐变，让图片自然过渡到下方片单。配置 TMDB Key 后，Hero 标题优先使用 TMDB `logos` 艺术字（透明 PNG/SVG，Coil 已启用 SVG 解码），无 Logo 或加载失败时回退纯文本；同时展示 TMDB 评分与 TMDB 简介。
- **首页片单纯海报**：首页内容行的海报卡片不再叠加片名、年份、评分、排名和备注文字，也不在焦点/非焦点状态绘制边框或光晕；聚焦只通过图片放大表现，缩放比例提升到 1.16，并为行内上下留足放大空间避免裁切。Hero 聚焦同样只做图片放大。
- **Netflix / HBO Max 风格**：更深的黑色背景、低存在感分割线、紧凑圆角海报与红色强调色；顶部导航聚焦项为白色边框 + 白色半透明底，选中项为红色边框 + 红色半透明底。
- **详情页更聚焦背景**：移除右上角小海报和可见的返回按钮（使用遥控器返回键），只保留铺满屏幕的背景图；大幅减淡黑色渐变遮罩，让海报更清晰。简介区仍使用不透明深色背景保证可读性。
- **详情页标题与高清图**：配置 TMDB Key 后详情页标题优先使用 TMDB 艺术字 Logo；站源片名带「第二季 / 剧版 / 更新至」等后缀时，会先尝试基础片名再精确匹配 TMDB，优先使用 TMDB 的 original 尺寸高清横图，并把首页已取得的 TMDB 结果带入详情首帧。
- **详情页换源**：源只返回影片信息、没有播放线路时，显示「该内容源中没有播放地址」与「搜索其他源」按钮。从首页进入的这种情况会在短暂展示提示后自动切换到搜索页并带入片名；搜索页的「搜索源」按钮可切换搜索源（不会改动首页当前内容源）。详情页已移除返回按钮，统一使用遥控器返回键。
- **加载动效**：所有「正在加载」状态都增加旋转圆环图标（红色弧 + 半透明轨道），不再只有文字。
- **TMDB 图片链路修复**：
  - 未配置 TMDB Key 时，海报、详情背景只使用站源图片；站源没提供横图时用站源海报充当详情背景。
  - 配置 TMDB Key 后，详情页与首页 Hero 优先使用 TMDB 图片，站源图作为加载失败的兜底；首页片单优先显示站源海报（按需求），站源图片缺失或加载失败时自动回退 TMDB。
  - TMDB 图片与站源图片分开保存，加载失败时 Coil 会真的切换到备用地址，而不是只显示占位图。
  - 修复无前导 `/` 的 TMDB path、`//` 协议相对图片、`/upload/...` 与 `upload/...` 站源相对图片无法解析的问题。
  - 解析 TVBox 猫源常见的 `图片URL@Referer=...@User-Agent=...` 后缀，在 Coil 发起请求前拆出真实 URL 并添加对应请求头（豆瓣等防盗链图片）。
  - TMDB Key 同时支持 **v3 32 位十六进制 API Key** 与 **v4 Read Access Token（JWT）**；v4 使用 `Authorization: Bearer` 验证和请求。
  - 首页加载站源后异步按标题 + 年份匹配 TMDB，补齐海报、背景（前 20 张/行、总计 100 张）、Hero 的 TMDB 艺术字 Logo、评分与简介，不阻塞首页首屏；详情页使用同一套片名归一化匹配逻辑。
- **直播页**：解析当前订阅根 `lives[]`（优先当前站点所属订阅，否则合并全部订阅）的 M3U / TXT 直播列表，按分组展示频道并可直接播放；不计入点播历史。
- **历史页**：本地保存最近 80 条点播播放记录（影片、集数、时间）；点击记录会优先回到详情页重新解析最新播放地址。直播不记入历史，设置页可清空。
- **脚本源播放**：选集后会调用脚本的 `playerContent(flag, id, vipFlags)` 获取最终播放 URL 与 `header` 请求头，不再只能播放详情里恰好是直链的集数。
- **搜索源选择**：搜索页可单独选择搜索使用的内容源，不必切换首页源；已修复 Wex 系脚本源在聚合搜索时因 `quick=false` 返回空列表的问题。

### 架构与兼容性

- **Compose for TV**：UI 基于 `androidx.tv:tv-material:1.0.1`，单 Activity 路由栈统一管理返回与焦点；顶部导航为自绘组件，显式声明左右焦点映射。
- **32 位 Android TV 兼容**：`minSdk 21`，`abiFilters = armeabi-v7a`；APK 中的 CPython、QuickJS 等原生库均为 32 位 ARM，不包含 64 位独占库。声明 `LEANBACK_LAUNCHER` 与 `android.software.leanback`。
- **遥控器焦点**：首页、设置、弹窗等页面保持统一的放大 + 白描边焦点反馈；只有按要求取消了首页海报 / Hero 的白边。从详情/播放返回时首页不销毁组合树，内容、滚动位置和海报焦点均原位恢复；首页被其他页面覆盖时会把首页节点移出焦点树，避免遥控器向上移动到不可见内容导致当前页无法继续向下滚动。所有单选弹窗的列表首尾增加安全留白，聚焦放大后的描边与光晕不再被裁切。
- **TMDB 设置集中管理**：设置页只保留入口「TMDB 设置」，进入独立二级页面后统一管理 API Key、地区、数据语言与图片清晰度，并提供可见的「返回设置」按钮和完整焦点路径。

### 内容源支持范围

订阅地址支持 TVBox 生态的配置格式（JSON 或 base64(JSON)），读取 `sites[]` 与 `lives[]`；保留图载加密订阅（如嗷呜系，调用订阅同源 `/api/decode.php`）、中文 / IDN 域名转 punycode、HTTP→HTTPS 手动重定向与 TVBox 通用 UA。

| 站点类型 | 说明 | 当前版本 |
| --- | --- | --- |
| `type=0` CMS JSON | 最常见的 TVBox 源，`api.php/provide/vod` 类接口 | ✅ 分类 / 列表 / 搜索 / 详情 / 播放地址 |
| `type=1` CMS XML | 老式苹果 CMS XML 接口 | ✅ 基础字段与播放地址 |
| 直接填 API 地址 | 单个 `provide/vod` 或带 `ac=` 的地址 | ✅ 作为单站点导入 |
| `type=3` 猫源 JAR / Dex | 站点 `jar` 或订阅根 `spider` 指向 JAR/DEX 包 | ✅ 分类 / 列表 / 搜索 / 详情 / `playerContent`；见下方边界 |
| `type=3` JavaScript | `api: "./xxx.js"` 或绝对 URL | ✅ 分类 / 列表 / 搜索 / 详情 / `playerContent`（同步型脚本） |
| `type=3` Python | `api: "./xxx.py"` 或绝对 URL，继承 `base.spider.Spider` | ✅ 分类 / 列表 / 搜索 / 详情 / `playerContent`（常用旧/新接口） |
| `lives[]` 直播 | M3U / TXT（`分组,#genre#`） | ✅ 分组列表与直链播放 |

### 第三方脚本兼容边界（请先阅读）

运行时已经随 APK 内置，不再需要安装模块；但 TVBox 脚本生态非常庞大，当前实现不等于官方 TVBox/FongMi 的全量能力：

- **Python**：已内置 `requests`、`beautifulsoup4`、`lxml`（含 libxml2 / libxslt 原生库）、`jsonpath-ng`、`pycryptodome` 以及 `base.spider` 常用方法（`fetch`/`post`/`html`/`regStr`/`page`/`net.req`/`net.json`/`local` 等）。未内置 `cryptography`、NumPy 等原生扩展；依赖它们的脚本会报缺少模块。`self.fetch` 返回真实的 `requests.Response`，`self.net.req` 返回 CatVod 风格的 dict。旧脚本的 `getProxyUrl`/`proxyUrl` 只能尽量透传原 URL，不提供本地代理伪装。
- **QuickJS**：支持 `export default {...}`、`module.exports`、`__jsEvalReturn()`、全局函数以及 `home`/`category`/`detail`/`search`/`play` 别名；宿主提供同步 `fetch`/`post`/`req`/`base64`/`md5` 等，`local`/`cache` 按站点持久化。依赖 ES module `import`、Node.js 内置模块、异步 Promise 网络、`catvod` 类继承或完整 `this.net` 对象的现代脚本可能无法运行。
- **JAR / Dex**：已随 APK 提供 `com.github.catvod.crawler.Spider` 基类及 Gson、OkHttp、JSoup、NanoHTTPD 等常用宿主库，但仍不包含完整 CatVod SDK 的专有本地代理、配置中心、嗅探与全部 Java 辅助类；加固/混淆包能否加载取决于它实际使用到的宿主能力，第三方源自身的远程配置/接口也可能独立失败。
- **播放解析**：播放器已迁移到 Media3 / ExoPlayer，支持 http(s) MP4、HLS 与 RTSP，并会应用 `playerContent` 返回的请求头（`header` / `headers`，支持 JSON 对象或序列化字符串）。`parse: 1`、`jx: 1`、`playUrl` 二次解析、字幕、弹幕、DRM 等播放参数仍未接入；RTMP 不在此播放器的支持范围。
- **直播**：只解析常见的 M3U / TXT；EPG、回看、台标、分组筛选与部分自定义 JSON 直播格式尚未实现。

### 构建

```bash
cd android-tv
# 在 local.properties 中写入：
# sdk.dir=/path/to/Android/Sdk
# TMDB_API_KEY=你的 TMDB v3 API Key（可选，也可在 TV 端「设置」中填写）
# BUILD_PYTHON=/path/to/python3.12（可选；构建机默认 python3，需为 Python 3.8~3.12）
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

构建环境：JDK 17、Android SDK Platform 34 / Build Tools 34.0.0、Python 3.8~3.12（Chaquopy 15 自带 pip 暂不兼容 Python 3.13；当前工程关闭了 `.pyc` 预编译，APK 内运行时仍为 Python 3.8）。如果默认 `python3` 不满足要求，在 `local.properties` 设置 `BUILD_PYTHON=/path/to/python3.x`，或通过环境变量 `TVBOX_BUILD_PYTHON` 指定。Chaquopy 会从 Maven Central 与 Chaquopy 的本地 wheel 仓库解析 CPython/依赖。

> 仓库不含任何 API Key、订阅地址或播放源；全部由用户在 TV 端「设置」中填写，仅保存在设备本地 `SharedPreferences`。TMDB Key 可以通过 `local.properties` 的 `TMDB_API_KEY` 在构建期注入，用户填写的值优先。

### 首次使用

1. 打开应用 →「设置 → 内容源订阅 → 添加订阅地址」，填 TVBox / 猫源 / py 源订阅地址或单个 API 地址。
2. 应用拉取并解析配置，列出可加载站点与直播列表；在「当前内容源」中选择站点。脚本类源不再需要额外开关，选中后直接使用内置运行时。
3. 返回首页即按当前站点加载内容。首页海报行无片名文字、无白边；OK 进入详情、播放、收藏。
4. （可选）「设置 → TMDB 设置 → TMDB API Key」填 v3 Key 或 v4 Read Access Token，用于详情页与 Hero 高清图、艺术字标题、评分与简介，并在站源图片失败时兜底。
5. 首页 Hero 可用 ← → 切换，OK 进入详情；直播页直接选择频道；历史页可继续观看或清空。

### 遥控器操作

| 按键 | 行为 |
| --- | --- |
| 方向键 | 在顶部导航、Hero、海报行、设置项、直播频道与弹窗之间移动焦点；首页最上方按↑回到当前选中导航，在首页导航按↓回到 Hero / 第一排内容 |
| OK / 确认 | 切换导航页面、打开详情、播放、收藏、选择频道 |
| 返回 | 关闭弹层或返回上一页；首页连按两次退出 |
| 首页 ← → | 切换 Hero；海报行左右浏览 |
| 详情页 ← → | 剧照画廊切换 |
| 播放页 OK / ← → | 隐藏状态下显示控制条；← → 快退/快进 10 秒；控制条中可暂停/继续、重播、重试或搜索其他源；控制条 5 秒无操作自动隐藏 |
| 输入框 / 搜索页 | 聚焦输入框不会自动弹输入法；按 OK 进入编辑并唤起系统输入法；输入时由系统 IME 接管方向键，按返回键收起 IME 后再用↓移到「保存/搜索」等按钮。搜索输入框按IME的“搜索”键或页面“搜索”按钮提交。 |

### 后续优化

- 为 Media3 播放器接入外挂字幕、m3u8 多码率切换、更完整的直播协议，以及 `parse: 1` / `jx: 1` 等脚本解析链路。
- 为 Python 源补齐更多可选原生依赖（如 `cryptography`、NumPy）的 32 位 wheel，以及完整的 `net` / `proxy` 宿主接口。
- 为 QuickJS 增加 ES module import、异步网络与 `this.net` / `catvod` 模块兼容层。
- 为 JAR 源继续补齐插件式本地代理、嗅探、配置中心等专有宿主能力（Wex 等加密源依赖其自身的厂商运行时，取决于源实际需要）。
- 直播 EPG、回看与更丰富的直播列表格式。

> 合规说明：本项目仅使用用户自行配置的源与可选的 TMDB 元数据/图片，不托管、不内置、不提供任何视频内容。脚本与 JAR 由用户配置的订阅方提供，启用即表示你信任该订阅。
