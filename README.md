<div align="center">
  <img src="./design/biliwave_icon.svg" width="120" height="120" alt="BiliWave Logo" />
  <h1>BiliWave</h1>
  <p>A Bilibili Pure-Audio Music & Long-Audio Player built with <strong>Kotlin Multiplatform (KMP) + Compose Multiplatform</strong></p>
  <p>
    <strong>English</strong> · <a href="./README.zh-CN.md">简体中文</a>
  </p>
</div>

---

## Overview

**BiliWave** is a cross-platform (Android / macOS Desktop / iOS) audio-only client tailored for Bilibili music, ASMR, podcasts, and multi-part audio collections. It extracts DASH pure-audio tracks (`fnval=16`) without downloading video streams, paired with a dark studio-grade UI (`#0A0A0C` / `#FB7299`) and tabular numeric typography.

## Features

- **Pure-Audio DASH Streaming**: Parses Bilibili `view` & `playurl` (WBI-signed) for audio-only streams (`Hi-Res` / `192K` / `132K` / `64K`), with automatic guest `buvid3` initialization.
- **Bilibili Native Scenarios**:
  - Multi-part (`pages`) & UGC Season (`ugc_season`) expansion, ordering, and continuous playback.
  - Direct parsing of `BV` / `av` IDs, full URLs, and `b23.tv` short links.
  - Long-audio (`> 5 min`) per-part resume position persistence.
  - Built-in **SponsorBlock** auto-skip (`Sha256` privacy prefix) with toggle.
  - Optional Bilibili play-history heartbeat sync (disabled by default for privacy).
- **Daily Listening Experience**:
  - **Shuffle** (with listening history for previous-track rollback), **Repeat** (`OFF` / `ALL` / `ONE` / `PAUSE_AFTER_CURRENT`), **Sleep Timer**, and **Playback Queue Persistence** across restarts.
  - Dual-source **Timed Text** panel: Bilibili CC Subtitles + **LRCLIB** online LRC lyrics with tap-to-seek.
  - Discover feed (Music Hot Rank & Roam), Uploader Audio Space, and Local Playlists + Bilibili Favorites sync.
  - **Offline Audio Download** powered by `linroid/Ketch` (KMP) + Room KMP for offline playback.
- **Cross-Platform Audio Engines**:
  - **Android** (`:androidApp`): `Media3 ExoPlayer` + `MediaSessionService` foreground service + Adaptive Icon.
  - **Desktop (macOS / Linux / Windows)**: `mpv` JSON IPC or `VLC` (`oldrc` + local HTTP reverse proxy) + System Tray + Dock icon + keyboard shortcuts (`Space`, `Left/Right`, `Cmd+Left/Right`, `Esc`).
  - **iOS** (`iosApp/`): `AVPlayer` + `AVAudioSession` background playback + `MPNowPlayingInfoCenter` / `MPRemoteCommandCenter` lock-screen controls.

## Module Architecture

- `androidApp`: Standalone Android application entry module (`com.android.application`) for AGP 9 compatibility.
- `composeApp`: Shared KMP + Compose Multiplatform UI library (Android library / Desktop JVM / iOS framework).
- `core:model`: Domain models (`BiliAudioTrack`, `PlaybackState`, `RepeatMode`, etc.).
- `core:network`: Ktor API client, pure-KMP `MD5` / `Sha256` / `WbiSigner`, `BiliStreamPolicy`, `LrcLibClient`, `BiliSponsorBlockClient`, and `KetchAudioDownloader`.
- `core:database`: Room KMP persistence (`BiliWaveDatabase`, local playlists, queue, progress, offline index, settings).
- `core:player`: Unified `AudioPlayer` interface and platform implementations (`AndroidAudioPlayer`, `DesktopAudioPlayer`, `IosAudioPlayer`).

## Build & Run

### Desktop (macOS / Linux / Windows)
> Note: On macOS, install `mpv` or `VLC` (`/Applications/VLC.app`) for audio output.

```bash
./gradlew :composeApp:run
./gradlew :composeApp:desktopJar
./gradlew :composeApp:packageDmg   # macOS DMG
```

### Android
```bash
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:assembleRelease
```

### iOS
Open `iosApp/iosApp.xcodeproj` in Xcode (requires full `Xcode.app` installed) and run on an iPhone simulator or device.

### Tests
```bash
./gradlew :core:network:desktopTest
```
