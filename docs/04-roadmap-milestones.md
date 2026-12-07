# BiliWave MVP 研发里程碑看板

> 进度基准文档：按顺序推进，每个 Milestone 需有可验证产出。

## Milestone 1：B 站纯音频核心链路（已完成 ✅）
- [x] KMP 多模块骨架与 `AGENTS.md` 规范建立
- [x] 纯 KMP MD5 / WBI 签名器（`commonMain`，不依赖 `java.security`）
- [x] `BiliStreamPolicy` 纯 KMP 移植（音质筛选与 CDN 优先级排序，去 `java.net.URI`）
- [x] `KtorBiliApiClient` 实现：
  - [x] WBI `img_key` & `sub_key` 获取与签名
  - [x] 视频详情与分P/合集解析（`view` 接口）
  - [x] 纯音频 DASH 流解析（`playurl` 接口）
  - [x] 综合搜索（关键词 + BV/av 号直达）与游客 `buvid3` 初始化
- [x] `core:network` 核心解析与选流单元测试（`:core:network:desktopTest` 与 `:composeApp:desktopJar` 编译通过）

## Milestone 2：暗色 UI 交互闭环（已完成 ✅）
- [x] 搜索页（关键词搜索 + 音乐区筛选 + BV/av 号直达解析）
- [x] 分P / 合集详情页（分P列表、正/倒序、当前播放高亮）
- [x] 全屏沉浸播放页（大封面、进度拖拽、15s 快进退、倍速、循环模式、队列切换）
- [x] CC 字幕 / LRC 歌词双模视图（点击跳转进度）与睡眠定时弹窗（`:core:network:desktopTest`、`:composeApp:desktopJar`、`:composeApp:assembleDebug` 编译与测试通过）

## Milestone 3：三端音频内核与后台保活（已完成代码落地 ✅）
- [x] Android：`Media3 ExoPlayer` + `DefaultHttpDataSource` (Referer/UA) + `MediaSessionService` 前台服务
- [x] Desktop：`mpv` JSON IPC 播放内核 + 系统托盘（最小化后台播放/菜单控制）+ 键盘快捷键（Space / 左右快进退 / Cmd+左右切歌 / Esc）
- [x] iOS：`AVPlayer` + `AVAudioSession` 后台播放 + `MPNowPlayingInfoCenter` / `MPRemoteCommandCenter` 锁屏控制（代码已落地；首次 Kotlin/Native 工具链下载超时，待 Xcode/konan 缓存就绪后验证编译）

## Milestone 4：账号、曲库与离线闭环（已完成 ✅）
- [x] B 站二维码扫码登录（Web QR + `QrCodeImage` 二维码弹窗）+ Cookie 导入与 Room KMP 持久化
- [x] B 站个人收藏夹同步 + 本地歌单管理（Room KMP，`LibraryScreen` + `ProfileScreen`）
- [x] 分P断点续播持久化（长音频 > 5min 自动每 5 秒记忆、恢复与 `PartRow` 断点显示）
- [x] 离线音频下载与断网播放（`linroid/Ketch` + `OfflineFileStore` + `DefaultDataSource` 断网直连本地播放）
- [x] 发现页（音乐分区热门榜 + 随机漫游）、UP 主音频主页（`UploaderScreen`）与播完自动连播（`trackCompleted`）

## Phase 1.5：日常听音体验补全（已完成 ✅）
- [x] LRC 在线歌词匹配源（`LrcLibClient` 接入 `TimedTextPanel`）
- [x] `b23.tv` 短链 302 重定向解析
- [x] 桌面端底栏可拖拽进度条与「最近播放」Tab（`RecentPlayEntity` + `LibraryScreen`）
- [x] Ketch 实时下载百分比透出 + 本地歌单重命名与单曲移除

## Phase 2：特定音频场景与多端收尾（核心已落地 🚧）
- [x] 设置页「播放历史同步回 B 站」可选开关（`heartbeat` + `history/shadow` 隐私尊重）
- [x] 视频合集 (`ugc_season`) 列表展开与连播（`MediaDetailScreen` 分P / 合集切换）
- [x] SponsorBlock 自动跳过（纯 KMP `Sha256` + `BiliSponsorBlockClient` + 设置开关）
- [x] iOS `CoreImage` 二维码生成 + `AVPlayer` 音量/完播 + `:composeApp:compileKotlinIosSimulatorArm64` 编译通过
- [x] Desktop 底栏音量滑块与右侧可折叠队列/歌词侧栏（`:composeApp:desktopJar` 编译通过）
- [ ] 自定义 10 段 EQ 音效 & GitHub / WebDAV 元数据同步

## Phase 2.5：架构重构、稳定性与发布优化（进行中 🚧）
- [x] 开启 Android Release R8 混淆与资源压缩（`isMinifyEnabled = true`、`isShrinkResources = true` + ProGuard 规则）
- [x] 架构与状态管理重构：拆分 `BiliWaveAppState` 单体状态、修复切歌/字幕/SponsorBlock 并发竞态、优化 `App.kt` 重组与播放器生命周期
- [x] 播放器内核修复：修复 Android `RepeatMode.ALL` 单曲循环冲突、提升 `MediaSessionService` 持有者健壮性、补齐 iOS/Desktop CDN 备用节点回退
- [x] 数据与网络优化：Room KMP 开启 `exportSchema` 与迁移保护、降低高频写库开销、全局共享 `HttpClient`
- [x] 下一首音频流预解析：曲尾 20 秒内内存预解析下一首 DASH 纯音频流，降低切歌等待
- [ ] 核心状态机与数据库 `commonTest` 单元测试补齐
