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

基于本仓库生态新增的 **TimeTv Android TV 空壳影视客户端**，工程位于 [`android-tv/`](./android-tv/)。

**空壳 = 应用本身不含任何站点、影片或播放地址**：所有分类、列表、详情与播放链接都来自用户在「设置 → 内容源订阅」中自行配置的源。仓库不内置任何默认源、API Key 或订阅地址。

### 特性
- **32 位 Android TV 兼容**：`minSdk 21`，纯 Kotlin/Java 实现，无 64 位独占 native 库，`abiFilters = armeabi-v7a`，声明 `LEANBACK_LAUNCHER` 与 `android.software.leanback`
- **完整遥控器焦点适配**：全局焦点引擎统一处理放大/抬升/描边、横向行平滑居中、纵向滚动跟随、显式上下行列焦点映射、焦点位置记忆；弹窗显示时屏蔽底层焦点，方向键只在弹窗内移动
- **Apple TV / Netflix 风格 UI**：全屏 Hero 轮播、2:3 高清海报行、排名徽章、详情页高清横幅与海报、高清剧照画廊（原图全屏查看，左右键切换）、演员表、播放线路与选集、相似推荐
- **内容源驱动**：首页/电影/剧集/搜索/详情/播放全部走用户配置的源；源返回的海报、简介、播放线路直接渲染
- **TV 输入交互**：设置弹窗与搜索页均只有一个输入框，聚焦后按 OK 唤起系统输入法（可输入中文）；不再内置屏幕键盘
- **TMDB 可选增强**：填写 TMDB v3 API Key 后，用标题匹配补充高清海报、剧照、演员与评分；**不填写也能正常观影**，且启动时不会弹出任何设置弹窗
- **本地片单与播放源模板回落**：收藏状态持久化在本机；源未给出播放地址时可回落到 URL 模板

### 内容源支持范围

订阅地址支持 TVBox 生态的配置格式（JSON 或 base64(JSON)，读取 `sites[]`），也支持直接填一个单站点 API 地址。

| 站点类型 | 说明 | 当前版本 |
| --- | --- | --- |
| `type=0` CMS JSON | 最常见的 TVBox 源，`api.php/provide/vod` 类接口 | ✅ 分类 / 列表 / 搜索 / 详情 / 播放地址 |
| `type=1` CMS XML | 老式苹果 CMS XML 接口 | ✅ 基础字段与播放地址 |
| 直接填 API 地址 | 单个 `provide/vod` 或带 `ac=` 的地址 | ✅ 作为单站点导入 |
| `type=3` spider（猫源 / js / jar / py 源） | 需要 JS 或 Python 脚本运行时执行 spider | ⚠️ 配置可导入、站点可展示并标注「需脚本运行时」，但当前 32 位纯 Kotlin 版本不执行脚本 |

> 说明：猫源与 py 源大多以 `type=3` + `ext`（`.js` / `.jar` / `.py`）形式提供，必须靠 QuickJS/Rhino/Python 运行时执行。为保持 32 位兼容与「无 native so」，本版本不引入脚本引擎；订阅中这类站点会被识别并列出，但不会加载内容。后续若引入 `armeabi-v7a` 版脚本运行时可平滑补齐。

配置入口：**设置 → 内容源订阅 → 添加订阅地址**，支持添加/删除/单条刷新/全部刷新；**设置 → 当前内容源** 可切换已导入的可用站点。

### 构建
```bash
cd android-tv
# 在 local.properties 中写入：
# sdk.dir=/path/to/Android/Sdk
# TMDB_API_KEY=你的 TMDB v3 API Key（可选，也可在 TV 端「设置」中填写）
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```
> 仓库不含任何 API Key、订阅地址或播放源；全部由用户在 TV 端「设置」中填写，仅保存在设备本地 `SharedPreferences`。

### 遥控器操作
| 按键 | 行为 |
| --- | --- |
| 方向键 | 移动焦点（卡片放大高亮，横向行自动居中） |
| OK / 确认 | 打开详情 / 播放 / 唤起输入框输入法 |
| 返回 | 关闭弹层或返回上一页；首页连按两次退出 |
| 输入弹窗 方向键下 | 从输入框移到「保存 / 显示隐藏 / 清除 / 取消」按钮行 |
| 详情页 ← → | 全屏剧照画廊切换 |
| 播放页 OK / ← → / ↑ ↓ | 暂停播放 / ±10 秒 / ±60 秒 |

### 首次使用

1. 打开应用后进入「设置 → 内容源订阅 → 添加订阅地址」，填入订阅配置地址或单个 API 地址
2. 应用拉取并解析配置，列出可加载站点；在「当前内容源」中选择一个
3. 返回首页即自动加载该站点的分类与影片，详情页可选集并直接播放
4. （可选）「设置 → TMDB API Key」填写自己的 v3 Key（32 位十六进制），用于补充海报与剧照；应用不会在启动时自动弹出该弹窗

编辑器支持掩码显示/隐藏与清除；设置页以 `••••••••abcd` 显示 Key。也支持通过 `local.properties` 的 `TMDB_API_KEY` 在构建期注入（用户填写的值优先）。

### 后续优化

- 手机扫码输入：在输入弹窗增加二维码入口，手机扫码后在网页填写并回填到 TV，减少遥控器输入长 URL / Key 的成本（`TvDialogHost` 已预留回填接口）
- 脚本运行时：补齐 `type=3` 猫源 / py 源的 spider 执行能力

> 合规说明：本项目仅使用用户自行配置的源与可选的 TMDB 元数据/图片，不托管、不内置、不提供任何视频内容。
