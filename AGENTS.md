# BiliWave Agent 协作与防漂移规范 (AGENTS.md)

本文件用于约束所有 AI Agent 与开发者在 `BiliWave` 仓库中的行为，避免跨平台架构退化、视觉风格漂移或进度失焦。

---

## 1. 架构红线（KMP 硬性约束）

1. **`commonMain` 严禁引入 JVM / Android 专属库**：
   - 禁止在 `commonMain` 使用 `java.net.*`、`java.io.*`、`OkHttp`、`Gson`、`org.json`、`android.content.Context`。
   - 网络统一使用 **Ktor Client**；JSON 统一使用 **kotlinx.serialization**；时间/协程使用 **kotlinx-coroutines**；数据库使用 **Room KMP**。
2. **纯音频优先原则**：
   - B 站取流严禁拉取视频流轨道，所有播放与缓存仅解析 DASH `audio` 轨（`fnval=16` / `4048` 等仅取音频字段）。
   - 严禁将有时效性的 CDN 直链持久化到数据库；数据库只存 `bvid` / `aid` / `cid` / `pageIndex` / `lastPositionMs`。
3. **跨端播放器边界**：
   - `composeApp` 与业务逻辑只依赖 `core:player` 的 `AudioPlayer` 接口与 `PlaybackState`，不直接耦合 Media3 / AVPlayer / libmpv。
4. **隐私与合规边界**：
   - 默认游客可用；播放历史与断点进度默认仅存本地，**禁止**未经用户显式开启就向 B 站回写播放记录。

---

## 2. 视觉与交互红线（防风格漂移）

- **唯一主基调**：**极致暗色专业音频风**（参考 `BiliWaveColors`：`#0A0A0C` 纯黑主背景、`#141418` 抬升卡片、`#1E1E24` 悬停/高亮、`#FB7299` 强调色）。
- **禁止回退为默认 Material 3 浅色/紫色主题**。
- **等宽数字**：播放进度、总时长、倍速（`1.5x`）、比特率标签统一使用等宽数字排版（`fontFeatureSettings = "tnum"`）。
- **双端响应式**：基于 `AdaptiveShell`（`< 840dp` 走移动端底部导航 + MiniPlayer；`>= 840dp` 走桌面端左侧 NavigationRail + 底部常驻播放条）。

---

## 3. 参考项目复用映射表

在实现新功能前，优先查阅邻近参考仓库的对应实现，避免重复踩坑：

| 能力域 | 优先参考位置 | 迁移注意事项 |
| :--- | :--- | :--- |
| B 站 API / WBI / Cookie / QR 登录 | `../NeriPlayer/modules/platform/.../bilibili/api/` | 将 OkHttp + `org.json` 改为 Ktor + `kotlinx.serialization` |
| 音质筛选与 CDN 节点排序 | `../NeriPlayer/modules/platform/.../bilibili/playback/quality/BiliAudioSelector.kt` & `BiliStreamUrls.kt` | 纯 Kotlin 逻辑，可直接移植（去除 `java.net.URI`） |
| B 站 CC 字幕 & 歌词解析 | `../NeriPlayer/modules/platform/.../bilibili/lyrics/` | 直接移植解析器到 `commonMain` |
| SponsorBlock 跳过 | `../NeriPlayer/modules/platform/.../bilibili/skip/` | Phase 2 接入 |
| 漫游推荐 / 收藏同步 / 桌面托盘产品形态 | `../bilimusic/lib/features/` (`roam`, `fav_sync`, `offline`) | 参考其交互流程与状态边界 |

---

## 4. 进度对齐

所有开发进度以 [docs/04-roadmap-milestones.md](./docs/04-roadmap-milestones.md) 为准。每次完成一个子任务，需同步更新对应里程碑状态，并确保 `commonMain` 编译与核心单元测试通过。
