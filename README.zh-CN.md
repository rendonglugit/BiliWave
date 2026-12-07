<div align="center">
  <img src="./design/biliwave_icon.svg" width="120" height="120" alt="BiliWave Logo" />
  <h1>BiliWave</h1>
  <p>基于 <strong>Kotlin Multiplatform (KMP) + Compose Multiplatform</strong> 构建的 Bilibili 专属纯音频播放器</p>
  <p>
    <a href="./README.md">English</a> · <strong>简体中文</strong>
  </p>
</div>

---

## 项目简介

**BiliWave** 是一款面向 B 站音乐、翻唱、助眠、播客与多 P 音频合集的跨端纯音频播放器（覆盖 **Android / macOS Desktop / iOS**）。取流过程严格仅解析 DASH 纯音频轨（`fnval=16`），不拉取视频流；界面采用极致暗色专业音频美学（`#0A0A0C` / `#FB7299`）与等宽数字排版。

## 核心特性

- **纯音频 DASH 取流**：支持 WBI 签名解析与音质档位优选（`Hi-Res` / `192K` / `132K` / `64K`），默认支持游客 `buvid3` 免登录播放。
- **B 站音频深度场景**：
  - 完整支持视频分 P（`pages`）与视频合集（`ugc_season`）正/倒序列表与连续播放。
  - 支持关键词搜索、`BV` / `av` 号、完整链接及 `b23.tv` 短链直达解析。
  - 长音频（`> 5 分钟`）自动按分 P 记忆断点并在重启后精确续播。
  - 内置 **SponsorBlock** 片段自动跳过（纯 KMP `Sha256` 前缀隐私查询），支持设置开关。
  - 可选开启「播放历史同步回 B 站」（默认关闭，充分尊重本地隐私）。
- **日常听音体验**：
  - 支持 **随机播放（Shuffle，含上一首历史回退）**、**循环模式（单曲 / 列表 / 播完当前暂停）**、**睡眠定时** 与 **播放队列冷启动持久化**。
  - **CC 字幕 / LRC 歌词** 双源切换（接入 B 站字幕与 **LRCLIB** 在线歌词），支持点击歌词跳转进度。
  - 音乐分区热门榜与随机漫游、UP 主音频主页、B 站个人收藏夹同步与本地歌单管理。
  - 基于 `linroid/Ketch` (KMP) + Room KMP 的 **离线音频下载** 与断网本地直连播放。
- **三端原生音频内核**：
  - **Android**（`:androidApp`）：`Media3 ExoPlayer` + `MediaSessionService` 前台服务 + Adaptive Icon。
  - **Desktop（macOS / Linux / Windows）**：优先 `mpv` JSON IPC，未安装时自动回落至 `VLC`（`oldrc` + 本地 HTTP 反向代理绕过 macOS SecureTransport TLS 限制），支持系统托盘、Dock 图标与键盘快捷键（空格、左右快进退、`Cmd+左右` 切歌、`Esc`）。
  - **iOS**（`iosApp/`）：`AVPlayer` + `AVAudioSession` 后台播放 + `MPNowPlayingInfoCenter` / `MPRemoteCommandCenter` 锁屏控制。

## 模块结构

- `androidApp`：独立 Android 应用入口模块（`com.android.application`），适配 AGP 9 架构演进。
- `composeApp`：KMP + Compose Multiplatform 共享 UI 库（Android Library / Desktop JVM / iOS Framework）。
- `core:model`：跨端领域模型（`BiliAudioTrack`、`PlaybackState`、`RepeatMode` 等）。
- `core:network`：Ktor API 客户端、纯 KMP `MD5` / `Sha256` / `WbiSigner`、`BiliStreamPolicy`、`LrcLibClient`、`BiliSponsorBlockClient` 与 `KetchAudioDownloader`。
- `core:database`：Room KMP 本地持久化（`BiliWaveDatabase`、本地歌单、队列持久化、断点进度、离线索引与设置）。
- `core:player`：跨端统一 `AudioPlayer` 接口与三端实现（`AndroidAudioPlayer`、`DesktopAudioPlayer`、`IosAudioPlayer`）。

## 构建与运行

### Desktop（macOS / Linux / Windows）
> 提示：macOS 端建议安装 `mpv` 或 `VLC`（`/Applications/VLC.app`）以获得音频输出支持。

```bash
./gradlew :composeApp:run
./gradlew :composeApp:desktopJar
./gradlew :composeApp:packageDmg   # 打包 macOS DMG 安装包
```

### Android
```bash
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:assembleRelease
```

### iOS
在已安装完整 `Xcode.app` 的 macOS 上打开 `iosApp/iosApp.xcodeproj`，即可编译运行到 iPhone 模拟器或真机。

### 单元测试
```bash
./gradlew :core:network:desktopTest
```
