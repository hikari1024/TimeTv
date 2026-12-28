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

基于本仓库生态新增的 **TimeTv Android TV 影视客户端**，工程位于 [`android-tv/`](./android-tv/)。

### 特性
- **32 位 Android TV 兼容**：`minSdk 21`，纯 Kotlin/Java 实现，无 64 位独占 native 库，`abiFilters = armeabi-v7a`，声明 `LEANBACK_LAUNCHER` 与 `android.software.leanback`
- **完整遥控器焦点适配**：全局焦点引擎统一处理放大/抬升/描边、横向行平滑居中、纵向滚动跟随、显式上下行列焦点映射、焦点位置记忆；支持方向键 / OK / 返回 / 媒体按键
- **Apple TV / Netflix 风格 UI**：全屏 Hero 轮播、2:3 高清海报行、排名徽章、详情页高清横幅与海报、高清剧照画廊（原图全屏查看，左右键切换）、演员表、剧集季切换与分集列表、相似推荐
- **TMDB API 驱动**：趋势榜、热映、高分电影/剧集、搜索、详情、剧照与分集均来自 TMDB；图片使用 `w500 / w1280 / original` 多档清晰度
- **可配置播放源**：设置中填写直链或 URL 模板（`{id}` `{type}` `{season}` `{episode}` `{title}`），播放器支持 HLS/MP4 与遥控器快进快退
- **本地片单**：收藏状态持久化在设备本地

### 构建
```bash
cd android-tv
# 在 local.properties 中写入：
# sdk.dir=/path/to/Android/Sdk
# TMDB_API_KEY=你的 TMDB v3 API Key（可选，也可在 TV 端「设置」中填写）
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```
> 仓库不含任何 API Key 或播放源地址；TV 端「设置」页可直接输入 TMDB API Key 与播放源模板。

### 遥控器操作
| 按键 | 行为 |
| --- | --- |
| 方向键 | 移动焦点（卡片放大高亮，横向行自动居中） |
| OK / 确认 | 打开详情 / 播放 / 确认输入 |
| 返回 | 关闭弹层或返回上一页；首页连按两次退出 |
| 详情页 ← → | 全屏剧照画廊切换 |
| 播放页 OK / ← → / ↑ ↓ | 暂停播放 / ±10 秒 / ±60 秒 |

### 首次使用：填写你自己的 TMDB API Key

应用**不内置任何密钥**。首次启动会自动跳转到「设置 → TMDB API Key」的填写界面：

1. 在 [themoviedb.org](https://www.themoviedb.org/settings/api) 免费申请 v3 API Key（32 位十六进制字符串）
2. 用遥控器在屏幕键盘上输入，或直接用带键盘的遥控器 / `adb shell input text <key>` 输入
3. 按「保存」：应用会先校验格式，再请求 TMDB `/3/configuration` 联网验证；网络不可达时也会先本地保存，恢复后自动重试
4. 保存后返回首页即自动加载数据

Key 只保存在设备本地 `SharedPreferences`，设置页以掩码（`••••••••abcd`）显示，编辑器支持「显示/隐藏」与「清除」；也支持通过 `local.properties` 的 `TMDB_API_KEY` 在构建期注入（用户填写的值优先）。

> 合规说明：本项目仅使用 TMDB 提供的元数据与图片，不托管、不提供任何视频内容；播放源由用户自行配置。

