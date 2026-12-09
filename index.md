# AURALIS — Codebase Architectural Index

> **Co-located Memory Files:** [rules.md](./rules.md) (engineering & design rules) · [features.md](./features.md) (feature status & known UI issues) · [docs/AGENT_BRIEF.md](./docs/AGENT_BRIEF.md) (historical working brief).

---

## 1. High-Level Folder Tree

```text
Auralis/
├── rules.md                          # Project engineering, design, & agent workflow rules
├── index.md                          # This architectural map & key file registry
├── features.md                       # Feature inventory, status, & known UI polish/bugs
├── README.md                         # Public project overview & build instructions
├── CHANGELOG.md                      # Historical stage-by-stage changelog
├── build.gradle.kts / settings.gradle.kts
├── gradle/libs.versions.toml         # Pinned dependency catalog (AGP 8.13.2, Kotlin 2.4.21, Media3 1.7.1, Room 2.7.2)
├── docs/AGENT_BRIEF.md               # Detailed historical agent brief
├── auralis-sync-worker/              # Companion Cloudflare Worker (TypeScript) for YouTube connection sync
└── app/
    ├── schemas/                      # Exported Room database schemas (v1–v11)
    └── src/
        ├── androidTest/java/com/auralis/app/data/db/AuralisDatabaseMigrationTest.kt
        ├── test/java/com/auralis/app/...   # ~45+ JVM unit tests (lyrics, youtube, glass, playback, settings)
        └── main/
            ├── AndroidManifest.xml
            ├── assets/youtubejs/     # Embedded QuickJS YouTube.js scripts
            ├── res/font/             # Manrope, Sora, & selectable lyrics fonts
            └── java/com/auralis/app/
                ├── core/             # Formatting & notification helpers
                ├── data/             # Repositories, Room DB, DataStore, lyrics, YouTube, downloads, metadata
                ├── domain/           # Pure models, audio specs, LRC parser, listening stats
                ├── logging/          # AppLog, CrashHandler, diagnostics, session log buffer
                ├── playback/         # MediaLibraryService, PlaybackController, EQ/effects, crossfade
                └── ui/               # Compose shell, ViewModel, nav, theme, glass, performance, screens
```

---

## 2. Core Modules & Package Responsibilities

- **Root / App Entry (`com.auralis.app`):** Process bootstrap (`AuralisApp`), manual DI container (`AppContainer`), single-activity Compose host (`MainActivity`), and crash recovery (`CrashReportActivity`).
- **Domain (`com.auralis.app.domain`):** Immutable domain models (`Track`, `AppSettings`, `Lyrics`, `ThemeStyle`, `PerformanceMode`, `StreamQuality`), `LrcParser`, `AudioQuality`/`EqPresets`, and `ListeningStats`.
- **Data (`com.auralis.app.data`):**
  - `db/`: Room v11 (`AuralisDatabase`, `Entities`, `Daos`, `Mappers`).
  - `settings/`: DataStore `SettingsRepository`, `PlaybackSnapshotRepository`, `SecretStore`.
  - `youtube/`: `InnerTubeClient`, `StreamResolver` (NewPipe / InnerTube / QuickJS race), `YouTubeRepository`, `HomeCurator`, `LiveSyncManager`, auth/session healing & history sync.
  - `lyrics/`: `LyricsRepository` parallel aggregator, 18 provider catalog (`providers/*`), `TtmlParser`, `QrcParser`, `LrclibParser`, `EmbeddedLyrics`, `LyricsMatcher`/`LyricsQuality`.
  - `sources/`, `artwork/`, `artists/`, `download/`, `metadata/`, `spotify/`, `backup/`, `auth/`, `sync/`, `update/`.
- **Playback (`com.auralis.app.playback`):** Service-owned Media3 `MediaLibraryService` (`PlaybackService`), `PlaybackController` UI bridge, `AudioEffectsEngine`, `CrossfadeController`, `ShuffleOrders`, `PlaybackHistoryTracker`.
- **UI (`com.auralis.app.ui`):** `AuralisRoot` shell, `AppViewModel` central state hub, `NavState`, `theme/` tokens, `glass/` engine & themed components, `home/` feed components, `lyrics/` renderers, `settings/` hub & sub-pages, `screens/` feature screens, and `components/` shared widgets.

---

## 3. Key File Registry (Grouped by Domain)

### App Entry, DI & Navigation
- `app/src/main/java/com/auralis/app/AuralisApp.kt` — `Application` entry point; initializes `AppContainer` (skipped in `:crash` process) and opens DB early for recovery.
- `app/src/main/java/com/auralis/app/AppContainer.kt` — Manual DI singleton wiring repositories, database, HTTP clients, and playback dependencies.
- `app/src/main/java/com/auralis/app/MainActivity.kt` — Single Activity Compose host; binds/unbinds `MediaController` to `PlaybackService` in `onStart`/`onStop`.
- `app/src/main/java/com/auralis/app/ui/AuralisRoot.kt` — Root Compose shell owning theme, glass locals, performance profile, navigation transitions, `AppDock`, Now Playing overlay, and global dialogs/snackbars.
- `app/src/main/java/com/auralis/app/ui/AppViewModel.kt` — Central `StateFlow` owner for library, playback mirror, queue, YouTube Music, lyrics, downloads, metadata, and settings.
- `app/src/main/java/com/auralis/app/ui/nav/NavState.kt` — Pure `Tab` enum (`HOME`, `EXPLORE`, `SEARCH`, `LIBRARY`, `EQUALIZER`, `SETTINGS`), sealed `Destination` hierarchy, and back-stack state machine.

### Home & Explore Feeds / YouTube Music Data Layer
- `app/src/main/java/com/auralis/app/ui/screens/HomeScreen.kt` — Home tab router switching between `YouTubeHomeScreen` (when personalized YouTube feed is enabled) and `LocalHomeFeed`.
- `app/src/main/java/com/auralis/app/ui/screens/YouTubeHomeScreen.kt` — Personalized YouTube Music home feed screen rendering `HomeRowUi` shelves and pull-to-refresh.
- `app/src/main/java/com/auralis/app/ui/screens/ExploreScreen.kt` — Explore tab screen with mood/genre discovery (`ExploreMoods.kt` & `MoodShapes.kt`).
- `app/src/main/java/com/auralis/app/ui/home/HomeFeed.kt` — Local library home feed composable (`LocalHomeFeed`) and shared home row layout.
- `app/src/main/java/com/auralis/app/ui/home/HomeCards.kt` — Home discovery cards (`TopPickCard`, shelf cards) with artwork reveal animations and placeholders.
- `app/src/main/java/com/auralis/app/ui/home/HomeRows.kt` — Horizontal/grid shelf row builders and ordering helpers (`HomeRowBlock`, `orderHomeRows`).
- `app/src/main/java/com/auralis/app/ui/home/HomeStates.kt` — Home loading skeletons (`HomeSkeleton`), empty states, connect card, and error banners.
- `app/src/main/java/com/auralis/app/data/youtube/InnerTubeClient.kt` — InnerTube API client for YouTube Music home, explore, search, playlists, and account endpoints.
- `app/src/main/java/com/auralis/app/data/youtube/YouTubeRepository.kt` — High-level YouTube Music data repository coordinating `InnerTubeClient`, caching, and auth state.
- `app/src/main/java/com/auralis/app/data/youtube/StreamResolver.kt` — Three-way stream URL resolver racing NewPipeExtractor, InnerTube, and embedded QuickJS (`YouTubeJsEngine`).
- `app/src/main/java/com/auralis/app/data/youtube/HomeCurator.kt` — Curates and orders YouTube Music home shelves (`HomeShelfLayout.kt`).

### Audio Player, Queue & Output Device State
- `app/src/main/java/com/auralis/app/playback/PlaybackService.kt` — `MediaLibraryService` owning ExoPlayer, `TransportPlayer` queue/shuffle/repeat policy, `MediaSession`, Android Auto browse tree, and sleep timer.
- `app/src/main/java/com/auralis/app/playback/PlaybackController.kt` — UI-side `MediaController` bridge exposing playback state, queue, and transport actions to `AppViewModel`.
- `app/src/main/java/com/auralis/app/playback/AudioEffectsEngine.kt` — Platform Equalizer, BassBoost, and Virtualizer attached to ExoPlayer's audio session.
- `app/src/main/java/com/auralis/app/playback/CrossfadeController.kt` — Volume crossfade controller between consecutive tracks.
- `app/src/main/java/com/auralis/app/playback/ShuffleOrders.kt` — Anchored shuffle permutation helpers keeping the current track anchored.
- `app/src/main/java/com/auralis/app/ui/components/BluetoothOutput.kt` — Audio output device detection and Bluetooth output switcher UI.
- `app/src/main/java/com/auralis/app/ui/screens/NowPlayingBlend.kt` — Primary blended Now Playing screen (portrait/landscape), artwork atmosphere, controls, queue, and lyrics panel.
- `app/src/main/java/com/auralis/app/ui/glass/GlassNowPlaying.kt` — Glassmorphic Now Playing layout and queue/lyrics surface helpers.

### Synced Lyrics (Unison Parser, Syllable Tokenizer & Renderer)
- `app/src/main/java/com/auralis/app/data/lyrics/LyricsRepository.kt` — Parallel staged lyrics aggregator (USER → EMBEDDED → sidecar LRC → SAF `.lrc` → 18 online providers) with `ProviderCache`.
- `app/src/main/java/com/auralis/app/data/lyrics/providers/UnisonProvider.kt` — Unison (`unison.betterlyrics.org`) lyrics provider returning TTML (word/syllable-timed) or LRC.
- `app/src/main/java/com/auralis/app/data/lyrics/TtmlParser.kt` — Converts Apple/Unison/BetterLyrics TTML `<p>` and `<span>` tags into enhanced LRC (`[mm:ss.mmm]<mm:ss.mmm>word`).
- `app/src/main/java/com/auralis/app/domain/lyrics/LrcParser.kt` — Parses standard and enhanced LRC (`<mm:ss.xx>` inline word tags) into `Lyrics`, `LrcLine`, and `LrcWord`.
- `app/src/main/java/com/auralis/app/ui/lyrics/KaraokeLyrics.kt` — Frame-interpolated `rememberLyricsPosition`, `canKaraoke`, `wordRanges`, and `LYRICS_LOOKAHEAD_MS` (`60L`).
- `app/src/main/java/com/auralis/app/ui/lyrics/WordByWordKaraokeText.kt` — Word/syllable-level karaoke renderer (`FlowRow` over `line.words` with `ActiveKaraokeWord` and `sweepText`).
- `app/src/main/java/com/auralis/app/ui/lyrics/CinematicKineticLyricsView.kt` — Kinetic/cinematic synced lyrics list view.
- `app/src/main/java/com/auralis/app/ui/lyrics/ClassicLyricsView.kt` — Classic line-synced/plain lyrics list view.
- `app/src/main/java/com/auralis/app/ui/screens/LyricsContent.kt` — Now Playing lyrics container wiring display mode, auto-scroll, font resolver, offset, and provider picker.

### Settings Screen & Theme / Surface Configuration
- `app/src/main/java/com/auralis/app/ui/settings/SettingsHub.kt` — Unified Settings hub (`SettingsHubScreen`), `SettingsPage` collapsing header chrome, and `SettingsActions`.
- `app/src/main/java/com/auralis/app/ui/settings/SettingsSubPages.kt` — Settings sub-pages (`SettingsSubScreen` for Playback, Metadata & Lyrics, Downloads, YouTube Music, Appearance, Performance, Storage, About).
- `app/src/main/java/com/auralis/app/ui/screens/SettingsScreen.kt` — Legacy/Normal-theme settings screen and shared setting dialogs.
- `app/src/main/java/com/auralis/app/ui/glass/GlassSettings.kt` — Glassmorphic settings components (`GlassSettingsScreen`, `GlassConfig` preview/sliders, glass panels & toggles).
- `app/src/main/java/com/auralis/app/ui/theme/Theme.kt` — `AuralisAppTheme` Material 3 color schemes and `AuralisExtras` (`LocalAuralisExtras`).
- `app/src/main/java/com/auralis/app/ui/theme/GlassTheme.kt` — `GlassTokens` (`Canvas` `#000000`, `Cream` `#F0E7D5`, `Indigo` `#212842`, blur/lens/rim constants).
- `app/src/main/java/com/auralis/app/ui/theme/Color.kt` — `DarkPalette`, `LightPalette`, and `Accents`.
- `app/src/main/java/com/auralis/app/data/settings/SettingsRepository.kt` — DataStore keys, defaults, and migrations for `AppSettings`.

### Shared UI Components (Glassmorphic Nav Bar, Mini-Player, Image Loader / Placeholders)
- `app/src/main/java/com/auralis/app/ui/components/AppDock.kt` — Shared bottom floating navigation dock and mini-player pill (`DockStyle.GLASS` / `DockStyle.SOLID`).
- `app/src/main/java/com/auralis/app/ui/components/ArtworkImage.kt` — Multi-candidate Coil 3 image loader with `NeutralArtworkTile` placeholder, previous-bitmap retention, and size clamping.
- `app/src/main/java/com/auralis/app/data/artwork/ArtworkResolver.kt` — Square album art resolver (MusicBrainz/Deezer/iTunes) + `smallerVariant` URL helper.
- `app/src/main/java/com/auralis/app/ui/components/ArtistAvatar.kt` — Circular artist avatar loader backed by `ArtistImageRepository.kt`.
- `app/src/main/java/com/auralis/app/ui/glass/AuralisGlass.kt` — `Modifier.auralisGlass(shape, role)` entry point and glass surface builder.
- `app/src/main/java/com/auralis/app/ui/glass/PlayerGlass.kt` — `Modifier.playerGlass` for Now Playing glass controls.
- `app/src/main/java/com/auralis/app/ui/glass/GlassConfig.kt` — `GlassConfig`, `LocalGlassConfig`, `LocalGlassDrag`, `LocalAppBackdrop`, and `GlassConfigRepository.kt`.
- `app/src/main/java/com/auralis/app/ui/glass/backdrop/` — Vendored Kyant0 liquid-glass backdrop engine (**do not modify**).

---

## 4. Audio & DSP Readiness

- **Playback Engine:** AndroidX Media3 `1.7.1` (`media3-exoplayer`, `media3-session`, `media3-datasource-okhttp` in `gradle/libs.versions.toml`). `PlaybackService.kt` builds `ExoPlayer.Builder(this)` with default `RenderersFactory` and default `AudioSink` (no custom `DefaultRenderersFactory`, no `DefaultAudioSink.Builder`, no `setEnableFloatOutput(true)`, and no audio offload configured).
- **Existing Audio Effects:** `AudioEffectsEngine.kt` attaches platform `android.media.audiofx` effects (`Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`) to `ExoPlayer.audioSessionId`. No `DynamicsProcessing` and no custom Media3 `AudioProcessor` are wired up.
- **NDK / Native Build Setup:** Not configured. `app/build.gradle.kts` has no `externalNativeBuild` / `cmake` / `ndkVersion` block, and `app/src/main/cpp/` and `CMakeLists.txt` do not exist. `ndk.abiFilters` is already set to `["arm64-v8a", "armeabi-v7a", "x86_64"]` (for QuickJS `libquickjs.so`).
- **Output Device Detection:** `ui/components/BluetoothOutput.kt` (`rememberBluetoothAudioOutputName()`) uses `AudioManager` + `AudioDeviceCallback` (`getAudioDevicesForAttributes` on API 33+, `getDevices(GET_DEVICES_OUTPUTS)` on older APIs); `ui/screens/NowPlayingBlend.kt` consumes it and displays the active output route/device name (`outputTitle`, `outputIcon`).
- **License Compatibility:** `LICENSE` is **GNU GPL v3** (`GPL-3.0-only` per `README.md`), which is compatible with `libjamesdsp` (GPL-3.0).
