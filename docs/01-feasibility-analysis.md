# BiliWave KMP 可行性分析报告

> 目标：在 `/Users/rendong/code/bilibili_music/b_music` 下基于 **Kotlin Multiplatform (KMP) + Compose Multiplatform** 构建专为 Bilibili 音频场景打造的跨平台播放器（覆盖 **Android / iOS / Desktop [Windows/macOS/Linux]**）。
> 参考基线：`bilimusic`（Flutter 跨端 B 站音乐播放器）与 `NeriPlayer`（Kotlin + Jetpack Compose + Media3 原生 Android 播放器）。

---

## 1. 参考项目能力基线对比

| 维度 | `bilimusic` (Flutter) | `NeriPlayer` (Kotlin / Android) | `BiliWave` (KMP 目标方案) |
| :--- | :--- | :--- | :--- |
| **核心定位** | 专注 B 站音源的纯粹音乐播放器 | 多源聚合（网易云 / B站 / YT Music / 本地 / 自建服） | **专注 B 站纯音频生态（音乐 + 长音频/播客）** |
| **技术栈** | Dart / Flutter + Riverpod + `mpv_audio_kit` | Kotlin + Compose + Media3 + OkHttp + Room | **Kotlin Multiplatform + Compose Multiplatform + Ktor + Room KMP** |
| **可复用资产** | 业务流程与产品交互（漫游、收藏同步、分P整理、离线） | 大量现成 Kotlin B站模块（`BiliClient`、QR登录、WBI、`BiliAudioSelector`、CC字幕、SponsorBlock） | **直接复用/移植 `NeriPlayer` 的 B 站领域逻辑到 `commonMain`** |
| **音频播放内核** | `libmpv`（桌面/移动统一） | `Media3 (ExoPlayer)` + 自研 DSP | **统一 KMP `AudioPlayer` 接口 + 分端最优内核** |
| **网络与存储** | 纯 Dart HTTP + SQLite | OkHttp + Room (Android) | `Ktor Client` + `kotlinx.serialization` + `Room KMP` |

---

## 2. KMP 技术栈可行性矩阵

| 模块 | 选型方案 | Android | iOS | Desktop (Win/macOS/Linux) | 成熟度与风险评估 |
| :--- | :--- | :---: | :---: | :---: | :--- |
| **UI 框架** | Compose Multiplatform | ✅ 原生 | ✅ Skiko/Metal | ✅ Skiko/JVM | **高**：适合暗色专业音频风、自定义波形/进度条与响应式双端布局 |
| **网络层** | Ktor Client (`OkHttp` / `Darwin`) | ✅ | ✅ | ✅ | **高**：可完整替换 `NeriPlayer` 的 OkHttp 请求，统一注入 `Referer`/`User-Agent`/`Cookie` |
| **序列化** | `kotlinx.serialization` | ✅ | ✅ | ✅ | **高**：替代 Gson/org.json，全端零反射编译期安全 |
| **本地数据库** | Room KMP (`androidx.room`) + Bundled SQLite | ✅ | ✅ | ✅ | **中高**：官方支持 KMP，可直接对齐 `NeriPlayer` 的表结构与 DAO 习惯 |
| **播放内核** | 分端原生封装 (`expect/actual` / DI) | Media3 | AVPlayer (+本地代理) | `libmpv` / `vlcj` | **中（核心难点）**：见第 3 节详细拆解 |
| **图片加载** | Coil 3 (`coil-compose` + Ktor) | ✅ | ✅ | ✅ | **高**：原生支持 KMP，需配置 B 站封面防盗链 `Referer` Header |
| **文件与缓存** | `okio` / `kotlinx-io` | ✅ | ✅ | ✅ | **高**：用于离线音频文件存储、分片缓存与断点续传 |

---

## 3. 核心技术难点与解决方案

### 3.1 B站纯音频流（DASH `m4s` / FLAC）与防盗链 Header
* **现状与难点**：
  * 从 `NeriPlayer` 的 `BiliStreamUrls.kt` 与 `BiliAudioSelector.kt` 可知，B 站 `playurl` 返回的纯音频流主要为 DASH 分段格式（`.m4s`，编码为 AAC / FLAC / Dolby），域名集中在 `bilivideo.com`、`bilivideo.cn`、`mountaintoys.cn`。
  * CDN 请求**强依赖** HTTP 请求头：`Referer: https://www.bilibili.com`、`User-Agent` 以及可选登录态 `Cookie (SESSDATA)`，且 URL 带有时效性签名。
* **分端解决方案**：
  1. **Android (`Media3 / ExoPlayer`)**：直接复用 `NeriPlayer` 验证过的架构，通过自定义 `DataSource.Factory`（对应 `BiliClientAudioDataSource`）在底层 HTTP 请求注入 `Referer`/`Cookie`，支持 `m4s` 与 FLAC 无缝起播、缓存与无缝切歌。
  2. **Desktop (`libmpv` via JNA/JNI 或 `vlcj`)**：`libmpv` 原生支持 `--http-header-fields` 注入 `Referer` 与 `User-Agent`，且内置 FFmpeg 解码器，完美通吃 `.m4s`、AAC、FLAC、Dolby 及倍速不变调（scaletempo2）。`bilimusic` 已在桌面端验证过 `libmpv` 的稳定性。
  3. **iOS (`AVPlayer`)**：`AVURLAsset` 支持通过 `AVURLAssetHTTPHeaderFieldsKey` 传递 Header，但原生 `AVPlayer` 对部分无标准容器封装的 DASH `.m4s` 或 `audio/flac` 兼容性有限。
     * **可行兜底方案**：在 iOS 端内置轻量级本地 HTTP 环回代理（`127.0.0.1` Local Proxy，类似 `NeriPlayer` 中使用 `NanoHTTPD` 的思路），或通过 `AVAssetResourceLoaderDelegate` 拦截请求并补充 Header/转封装；若后续需支持 Hi-Res FLAC，可在 iOS 端评估接入 `MobileVLCKit` / `libmpv`。

### 3.2 URL 过期与断点续播
* **问题**：B 站音视频直链通常在数小时后过期，长音频或暂停许久后恢复播放会遇到 `403 Forbidden`。
* **方案**：队列与数据库仅持久化元数据（`bvid`、`cid`、`pageIndex`、`lastPositionMs`），不持久化直链。每次起播或切歌前由 `commonMain` 的 `BiliSongResolver` 实时解析最新可用音频流并按 `prioritizeBiliStreamUrls`（优先 `upos-*` 节点）与 `selectStreamByPreference` 选流降级。

### 3.3 后台播放与系统级媒体控制
* **Android**：`MediaSessionService` + 前台通知栏（媒体控件、封面、进度条），支持耳机线控、蓝牙断连暂停与音频焦点管理。
* **iOS**：配置 `AVAudioSession.Category.playback`，接入 `MPNowPlayingInfoCenter`（锁屏封面/进度/倍速）与 `MPRemoteCommandCenter`（锁屏与 AirPods 控制）。
* **Desktop**：通过系统托盘（Tray Icon）支持最小化后台驻留，配合全局/应用内媒体快捷键（空格播放/暂停、左右方向键快进退、上下切歌）。

### 3.4 B 站 WBI 签名与登录鉴权迁移
* `NeriPlayer` 已完整实现 `BiliClient`、`BiliQrLoginClient`（扫码登录）、`BiliCookieSession`（`SESSDATA` / `bili_jct` / `buvid3` 管理）及 WBI 签名算法。
* 这些逻辑均不依赖 Android SDK，仅依赖 HTTP 与加密哈希（MD5/SHA256），迁移至 KMP `commonMain`（`Ktor` + `korlibs/krypto` 或纯 Kotlin MD5）**可行性极高，几乎可 1:1 复刻协议逻辑**。

---

## 4. 风险评估与缓解策略

| 风险项 | 等级 | 影响 | 缓解策略 |
| :--- | :---: | :--- | :--- |
| iOS `AVPlayer` 播放特定 `.m4s` / FLAC 失败 | 中 | iOS 端部分高音质音频无法播放 | MVP 阶段 iOS 默认优选 AAC (`192K`/`132K`) 流保证 100% 可播；预留 Local Proxy / `VLCKit` 替换接口 |
| Desktop 端 `libmpv` 动态库打包体积与跨平台分发 | 中 | Win/macOS/Linux 需各自打包对应架构动态库 | Gradle 构建脚本按 OS/Arch 打包原生库，开发期优先检测系统已安装 `mpv` 或使用 `vlcj` 作为快速验证备选 |
| B 站风控（无 `buvid3` / 高频请求触发 `-352` / `-412`） | 中 | 游客搜索或取流受限 | 迁移 `NeriPlayer` 的 `buvid3/buvid4` 初始化与 Cookie 轮换策略，增加请求节流与退避重试 |
| Room KMP 与 Compose Multiplatform 版本对齐 | 低 | 编译期 KSP/Gradle 配置复杂 | 使用统一 Version Catalog 锁定兼容版本，先在 Android + Desktop 跑通编译，再联调 iOS |

---

## 5. 结论

采用 **KMP + Compose Multiplatform** 构建 `BiliWave` **完全可行**。
依托 `NeriPlayer` 已经验证的 Kotlin B 站协议栈，结合 `bilimusic` 沉淀的 B 站纯音频产品范式，项目能够以最高的代码复用率（约 80%+ 业务逻辑与 UI 共享）实现三端一致的暗色专业音频体验。
