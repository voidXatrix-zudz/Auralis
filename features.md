# AURALIS — Feature Inventory & Known Issues

> **Co-located Memory Files:** [index.md](./index.md) (architectural map) · [rules.md](./rules.md) (engineering & design rules) · [docs/AGENT_BRIEF.md](./docs/AGENT_BRIEF.md) (historical working brief).

---

## 1. Implemented Features

### Core Playback & Audio Engine
- **Local Music Library & Scanning:** MediaStore + SAF folder scanning (`MusicScanner.kt`, `SourceRepository.kt`, `AutoScanWorker.kt`, `LibraryAutoScanner.kt`) with cancellation propagation and Room v11 persistence (`AuralisDatabase.kt`).
- **Service-Owned Media3 Playback:** `PlaybackService` (`MediaLibraryService`) owns ExoPlayer, `TransportPlayer` queue/next/repeat/shuffle policy, anchored shuffle (`ShuffleOrders.kt`), `MediaSession` headset/Bluetooth commands, audio focus, and pause-on-disconnect (`PlaybackController.kt`).
- **Audio Effects & Crossfade:** Platform Equalizer, BassBoost, and Virtualizer (`AudioEffectsEngine.kt`) wired to `EqualizerScreen` (`Stage4Screens.kt`), plus volume crossfade (`CrossfadeController.kt`).
- **Sleep Timer & Queue Persistence:** Preset and custom (1–720 min) sleep timer in `PlaybackService.kt`; queue persisted in Room and playback position/state checkpointed in DataStore (`PlaybackCheckpoint.kt`, `PlaybackSnapshotRepository.kt`).
- **Bluetooth / Output Device Switching:** Audio output device picker (`BluetoothOutput.kt`).

### Synced Lyrics & Metadata
- **Multi-Source Lyrics Pipeline:** Priority order `USER → EMBEDDED → sidecar LRC → SAF .lrc → 18 online providers` via `LyricsRepository.kt` with `ProviderCache`, manual provider selection (`LyricsProviderPickerSheet.kt`), per-song ±5 s offset (`LyricsOffsetDialog.kt`), and adjustable font/size (`LyricsFontResolver.kt`, `LyricsSettingsBottomSheet.kt`).
- **Word-by-Word & Line-Synced Rendering:** `LrcParser.kt`, `TtmlParser.kt`, `QrcParser.kt`, `LrclibParser.kt`, `UnisonProvider.kt`, `KaraokeLyrics.kt`, `WordByWordKaraokeText.kt`, `CinematicKineticLyricsView.kt`, `ClassicLyricsView.kt`, and `LyricsContent.kt`.
- **Metadata & Tag Editing:** MP3 ID3v2 / FLAC tag read/write with backup and verification (`MetadataEditor.kt`, `Id3v2.kt`, `FlacTags.kt`, `AutoTagManager.kt`), plus `MetadataEditorScreen` and `AudioAnalysisScreen`.

### YouTube Music & Cloud Integrations
- **Optional YouTube Music Integration:** `InnerTubeClient.kt`, `YouTubeRepository.kt`, `LoginFlow.kt`, `SessionHealer.kt`, `YouTubeSilentRefresh.kt`, `YouTubeHistorySync.kt`, `YouTubeSearchHistorySync.kt`, and `LiveSyncManager.kt` (`auralis-sync-worker/`).
- **Three-Way Stream Resolution:** `StreamResolver.kt` racing NewPipeExtractor, InnerTube, and embedded QuickJS (`YouTubeJsEngine.kt`).
- **Home & Explore Feeds:** Personalized YouTube Music shelves (`YouTubeHomeScreen.kt`, `HomeCurator.kt`, `HomeCards.kt`, `HomeRows.kt`), local fallback (`HomeFeed.kt`), and Explore moods (`ExploreScreen.kt`, `ExploreMoods.kt`).
- **Offline Downloads:** WorkManager + `ChunkedDownloader.kt` + `AudioTagWriter.kt` via `DownloadManager.kt`.
- **Spotify CSV Import:** `SpotifyCsv.kt`, `SpotifyImportManager.kt`, `SpotifyMatcher.kt`, and `SpotifyImportScreen.kt`.
- **Backup & Listening Stats:** Versioned SAF JSON backup/restore (`BackupRepository.kt`, `BackupScreen`) and AURALIS Wrapped listening aggregation (`ListeningStats.kt`, `WrappedScreen`).
- **Authentication & Updates:** Optional Clerk auth (`ClerkAuthRepository.kt`) and GitHub release update checker (`UpdateChecker.kt`, `UpdateManager.kt`, `UpdateDialog.kt`).

### UI, Glassmorphic Theme & Performance
- **Dual Visual Themes:** Normal (`Theme.kt`, `Color.kt`, selectable `Accents`) and Glassmorphic (`GlassTheme.kt` `GlassTokens`, `AuralisGlass.kt`, `PlayerGlass.kt`, vendored `ui/glass/backdrop/`).
- **Floating Dock & Blended Now Playing:** Shared `AppDock.kt` (`DockStyle.GLASS` / `DockStyle.SOLID`, hold-and-swipe liquid pill with pop/settle springs), `NowPlayingBlend.kt`, `GlassNowPlaying.kt`, `NowPlayingPalette.kt`, and `ArtworkImage.kt`.
- **Predictive Back Navigation:** `PredictiveBackHandler` wired across `AuralisRoot.kt` (Now Playing overlay & navigation stack) and `NowPlayingBlend.kt` (panels, full-screen lyrics, and dismiss) alongside `ModalBottomSheet` predictive back.
- **Performance Tiering:** Automatic / High / Medium / Low visual performance modes (`PerformanceResolver.kt`, `DevicePerformanceMonitor.kt`, `GlassBlurPolicy.kt`).
- **Unified Settings Hub:** `SettingsHub.kt`, `SettingsSubPages.kt`, `GlassSettings.kt`, and `SettingsScreen.kt`.

---

## 2. In-Progress / Partial Features

- **Android Auto Shell:** `PlaybackService` implements `MediaLibraryService` with a browse tree and exported `MediaSessionService`, but `androidx.car.app` automotive manifest/UI integration is still pending.
- **Release Minification:** `isMinifyEnabled = false` in `app/build.gradle.kts` (`release` buildType); R8 keep rules for Room/Media3 are deferred until device verification.
- **Glass Mapping Consolidation:** Two parallel mapping objects exist (`GlassMappings` in `GlassConfigMappings.kt` and `GlassMapping` in `LiquidGlass.kt`/`GlassKit.kt`), which is noted as fragile and pending cleanup.

---

## 3. Resolved UI Polish & Bugs

1. **Syllable-Level Lyrics Spacing, Mid-Word Wrapping & Bounce Physics (Fixed):**
   - `TtmlParser.kt` now preserves exact whitespace boundaries and `begin`/`end` timestamps on `<p>` and `<span>` nodes; `LrcParser.kt` & `LrcWord.joinsNext` reconstruct clean words; `WordByWordKaraokeText.kt` groups syllables into indivisible `WordCluster`s and uses Apple Music monotonic lift-and-hold physics (`-2.2.dp` lift held until line transition, zero mid-word wrap or mid-line drop).
   - `InstrumentalGapIndicator.kt`, `ClassicLyricsView.kt`, `LyricsContent.kt`, and `CinematicKineticLyricsView.kt` render Apple Music-style 3 floating dots (`• • •`) for intro & interlude gaps strictly `> 3000 ms`.
   - `NowPlayingBlend.kt` auto-hides bottom playback controls on lyrics scroll/idle (~2.8s) with tap-to-reveal.
2. **Lyrics Studio & Settings Black Background / Blur Artifact (Fixed):**
   - `LyricsSettingsBottomSheet.kt` upgraded to `GlassSheet` with `ArtPalette` atmospheric tinting matching `PlayerMoreMenu`.
   - `AuralisRoot.kt` provides a separate background-only `settingsBackdrop` (`LayerBackdrop`) to Settings routes and overlaps fade-through transitions; `GlassSettings.kt` collapsed header uses `GlassTokens.TINT_COLOR_DOCK` instead of `Obsidian`.
3. **Home Screen Artwork Shimmer & Coil 3 Prefetching (Fixed):**
   - `ArtworkImage.kt` provides `Modifier.auralisShimmer` (low-contrast diagonal shimmer, reduced-motion aware) and `prefetchArtworkUrls` (`SingletonImageLoader.enqueue` with matching clamped dimensions), wired into `HomeCards.kt` (`TopPickCard`, `LibraryTile`) and `YouTubeHomeScreen.kt`.

---

## 4. Audio & DSP Readiness

- **Current State:** Media3 ExoPlayer `1.7.1` runs with default `RenderersFactory` / `AudioSink` (no float PCM output or offload enabled) in `playback/PlaybackService.kt`, and platform `android.media.audiofx` effects (`Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`) in `playback/AudioEffectsEngine.kt`.
- **Gaps for Custom DSP / EQ:**
  - No `DefaultRenderersFactory` / `DefaultAudioSink` override (`setEnableFloatOutput(true)`) or custom `AudioProcessor` pipeline is wired yet.
  - No `externalNativeBuild` / `CMakeLists.txt` / `app/src/main/cpp/` NDK setup exists yet (though `ndk.abiFilters` already includes `arm64-v8a`, `armeabi-v7a`, `x86_64`).
  - Per-device EQ presets can hook into `ui/components/BluetoothOutput.kt` (`AudioDeviceCallback`) and `ui/screens/NowPlayingBlend.kt`.
- **Licensing:** `LICENSE` is GNU GPL v3 (`GPL-3.0-only`), compatible with `libjamesdsp` (GPL-3.0).
