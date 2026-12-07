# BiliWave 架构、性能与交互问题记录（Sync Checklist）

> 本文档用于持续追踪代码审查中发现的架构、性能与交互体验问题，便于跨平台迭代时同步修改与回归验证。

## 1. 已修复的问题

| 编号 | 维度 | 问题描述 | 涉及文件 | 状态 |
| :--- | :--- | :--- | :--- | :--- |
| **A-01** | 架构 | Android `Activity` 重建时 `App()` 内 `remember { BiliWaveAppState }` 重复创建 `AppContainer` 与 `ExoPlayer`，导致旧播放器泄漏且继续发声 | `BiliWaveApplication.kt`, `MainActivity.kt`, `App.kt` | ✅ 已修复 |
| **A-02** | 架构 | `KetchAudioDownloader` 默认独立创建第二个 `HttpClient`，未复用 `AppContainer.httpClient`，且 `dispose()` 未覆盖 | `AppContainer.kt`, `BiliWaveAppState.kt` | ✅ 已修复 |
| **A-03** | 架构 | Desktop 端退出应用 `exitApplication()` 时未调用 `appState.dispose()`，未清理 `mpv`/`vlc` 子进程及 `.sock` | `Main.kt` | ✅ 已修复 |
| **A-04** | 架构/交互 | 缺乏统一导航栈（Back Stack），`activeDetailBvid` / `activeUploaderMid` 互斥切换；移动端未接入系统返回键（`BackHandler`） | `DiscoverySearchStore.kt`, `BiliWaveAppState.kt`, `PlatformBackHandler.*.kt`, `App.kt`, `Main.kt` | ✅ 已修复 |
| **P-01** | 性能 | `App.kt` 根部直接收集包含高频 `positionMs` 的 `playbackState`，导致整棵 UI 树（含 `MobileMiniPlayer`、封面、按钮区）每 500ms 全量重组 | `PlaybackController.kt`, `BiliWaveAppState.kt`, `App.kt`, `AdaptiveShell.kt`, `FullPlayerScreen.kt` | ✅ 已修复 |
| **P-02** | 性能 | `App.kt` 重组期重复调用 `setSingletonImageLoaderFactory` | `App.kt` | ✅ 已修复 |
| **P-03** | 性能 | 收藏夹转存本地歌单串行 N+1 请求 `getVideoCollection` 换取 `cid`，曲目多时耗时极长 | `LibraryStore.kt` | ✅ 已修复 |
| **U-01** | 交互 | 全屏播放器与桌面底栏 `Slider` 拖动时直接触发 `seekTo`，与 500ms 进度轮询冲突导致滑块回弹抖动 | `FullPlayerScreen.kt`, `AdaptiveShell.kt` | ✅ 已修复 |
| **U-02** | 交互 | 歌词 / CC 字幕面板缺少自动滚动到高亮行；LRC 空状态仍显示未接入的过时占位文案 | `FullPlayerScreen.kt` | ✅ 已修复 |
| **U-03** | 交互 | 自定义睡眠定时将 `sleepTimerOption` 硬编码为 `MINUTES_15`，导致弹窗高亮误导 | `TimedTextModels.kt`, `PlaybackController.kt`, `FullPlayerScreen.kt` | ✅ 已修复 |
| **U-04** | 交互 | `FullPlayerScreen` 缺少从当前播放曲目跳转 UP 主主页 / 分P详情、加歌单与离线缓存的快捷入口 | `FullPlayerScreen.kt`, `App.kt`, `MediaDetailScreen.kt` | ✅ 已修复 |
| **U-05** | 交互 | `DiscoverySearchStore.submitSearch()` 写死 `page = 1`，`SearchScreen` 不支持触底分页加载与本地搜索历史 | `BiliWaveDatabase.kt`, `DiscoverySearchStore.kt`, `BiliWaveAppState.kt`, `SearchScreen.kt` | ✅ 已修复 |

---

## 2. 待后续迭代同步的问题

| 编号 | 维度 | 问题描述 | 建议方案 | 优先级 |
| :--- | :--- | :--- | :--- | :--- |
| **A-05** | 架构 | `DesktopAudioPlayer` 启动 `mpv` 设置 `redirectErrorStream(true)` 但未消费输出流，长时间运行有管道阻塞风险；IPC 每次新建短连接 | 增加后台协程异步排空 `inputStream`，将 `mpv` IPC 改为长连接或 `observe_property` 事件流 | P1 |
| **A-06** | 架构 | `IosAudioPlayer` 直接向 `AVURLAsset` 传入 `.m4s` DASH 分片，原生 `AVPlayer` 兼容性受限；锁屏 `MPRemoteCommandCenter` 缺少上/下一首及 `release()` 清理 | 补充本地 HTTP 代理包装 `.m4s`/FLAC；注册 `nextTrackCommand`/`previousTrackCommand` 并在 `release()` 移除 target | P2 |
