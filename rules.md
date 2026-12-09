# AURALIS — Project Engineering & Design Rules

> **Co-located Memory Files:** [index.md](./index.md) (architectural map) · [features.md](./features.md) (feature status & known UI issues) · [docs/AGENT_BRIEF.md](./docs/AGENT_BRIEF.md) (historical working brief).
> **Code is truth.** If any doc disagrees with the Kotlin/Compose source, follow the source and update the memory files.

---

## 1. Project Identity & Naming Conventions

- **Package & Application ID:** `com.auralis.app` (single `:app` Android module; companion Cloudflare Worker in `auralis-sync-worker/`).
- **SDK & Toolchain:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 36`, JDK 21 (source/target JVM 17), AGP `8.13.2`, Kotlin `2.4.21`, KSP `2.3.12`, Compose BOM `2025.06.01`, Media3 `1.7.1`, Room `2.7.2`, DataStore `1.1.7`, Coil `3.2.0`.
- **Folder Placement Rules:**
  - `app/src/main/java/com/auralis/app/core/` — Pure utilities (`Format.kt`, `Notifications.kt`).
  - `app/src/main/java/com/auralis/app/domain/` — Pure domain models (`model/`), audio specs (`audio/`), LRC parser (`lyrics/`), listening stats (`stats/`). No Android framework/UI imports where avoidable.
  - `app/src/main/java/com/auralis/app/data/` — Persistence (`db/`), settings (`settings/`), media scanning (`sources/`), lyrics providers & parsers (`lyrics/`), YouTube Music (`youtube/`), downloads (`download/`), metadata (`metadata/`), artwork (`artwork/`), artists (`artists/`), backup (`backup/`), Spotify CSV (`spotify/`), auth (`auth/`), sync (`sync/`), updates (`update/`).
  - `app/src/main/java/com/auralis/app/playback/` — Media3 `MediaLibraryService`, `PlaybackController`, audio effects, crossfade, history tracking, shuffle orders.
  - `app/src/main/java/com/auralis/app/ui/` — Compose UI shell (`AuralisRoot.kt`, `AppViewModel.kt`), navigation (`nav/`), theme (`theme/`), glass system (`glass/`), performance tiers (`performance/`), shared components (`components/`), home (`home/`), explore (`explore/`), lyrics (`lyrics/`), settings (`settings/`), screens (`screens/`), update dialog (`update/`).
- **File & Component Naming Patterns:**
  - Screens end in `Screen.kt` (e.g., `HomeScreen.kt`, `SettingsScreen.kt`, `ExploreScreen.kt`).
  - Glassmorphic counterparts/helpers live under `ui/glass/` and are prefixed with `Glass` (e.g., `GlassNowPlaying.kt`, `GlassSettings.kt`, `GlassControls.kt`, `GlassScreens.kt`).
  - Theme tokens and typography live in `ui/theme/` (`Theme.kt`, `GlassTheme.kt`, `Color.kt`, `Type.kt`, `AuralisMotion.kt`).
  - Vendored liquid-glass engine lives under `app/src/main/java/com/auralis/app/ui/glass/backdrop/` (Kyant0/AndroidLiquidGlass). **Do not edit** unless explicitly instructed.
- **State Management & DI Conventions:**
  - Manual DI singleton in `AppContainer.kt`, initialized in `AuralisApp.kt` (skipped in `:crash` process).
  - `ui/AppViewModel.kt` is the central state owner (`StateFlow`s for library, playback mirror, queue, YouTube Music, lyrics, downloads, metadata, settings, updates). Screens are stateless composables fed by `AppViewModel` via `AuralisRoot.kt`.
  - Playback queue, next/previous, repeat, and anchored shuffle are **service-owned** in `PlaybackService.kt` (`TransportPlayer`), bridged to UI by `PlaybackController.kt`.
  - Settings persistence uses DataStore (`SettingsRepository.kt`); library/queue/playlists/history/lyrics/provider cache use Room (`AuralisDatabase.kt`, currently v11 with exported schemas in `app/schemas/`).

---

## 2. Design System & Visual Consistency

- **Dual Theme Architecture:**
  - **Normal Theme (`ThemeStyle.NORMAL`):** Defined in `ui/theme/Color.kt` (`DarkPalette` canvas `#0A0C0F`, surface `#13161A`, surface2 `#1E2226`; `LightPalette` canvas `#F5F7F9`, surface `#FFFFFF`) and `ui/theme/Theme.kt` (`AuralisAppTheme`, `AuralisExtras` via `LocalAuralisExtras`, selectable `Accents`: Teal, Green, Violet, Blue, Amber, Rose).
  - **Glassmorphic Theme (`ThemeStyle.GLASSMORPHIC`, current code default):** Defined in `ui/theme/GlassTheme.kt` (`GlassTokens`). Uses **three base colors only**:
    - `GlassTokens.Canvas` (`#000000` pure black) — the single app background; every page draws transparently on top of it.
    - `GlassTokens.Cream` (`#F0E7D5` Vanilla Cream) — primary text, icons, borders, and the sole accent, with fixed opacity steps (`Cream6`, `Cream10`, `Cream14`, `Cream20`, `Cream30`, `Cream40`, `Cream55`, `Cream60`, `Cream65`).
    - `GlassTokens.Indigo` (`#212842` Midnight Indigo) — inverted foreground on cream fills (selected chips, primary buttons, active nav icon, switch thumbs) and panel/dock tint base (`TINT_COLOR_PANEL`, `TINT_COLOR_DOCK`).
- **Glass System Single Source of Truth:**
  - `GlassConfig` is provided once at the root via `LocalGlassConfig` (and live slider previews via `LocalGlassDrag`). Sub-components must never read DataStore or hardcode blur/alpha/outline values.
  - Use `Modifier.auralisGlass(shape, role)` (`GlassRole.Dock` or `GlassRole.Panel`) in `ui/glass/AuralisGlass.kt`, or `Modifier.playerGlass(...)` in `ui/glass/PlayerGlass.kt` for Now Playing controls.
  - Blur is gated by `GlassBlurPolicy.allowed` (`SDK >= 31 && !reduceBlurAndEffects`), falling back cleanly to translucent tint + 1 dp cream hairline on older APIs or when `LocalAppBackdrop` is `null`.
- **Typography (`ui/theme/Type.kt`):**
  - Display & headings: `Sora` (Regular, SemiBold, Bold) with `-0.02.em` letter spacing.
  - Body, labels & UI chrome: `Manrope` (Regular, Medium, SemiBold, Bold, ExtraBold).
  - Lyrics fonts: resolved dynamically via `LyricsFontResolver.kt` and `LyricsTypography.kt` (bundled fonts in `res/font/`).
- **Motion (`ui/theme/AuralisMotion.kt`):**
  - "Creamy" motion curve (`CubicBezierEasing(0.22f, 1f, 0.36f, 1f)`) for fades/size changes (`tweenCreamy`) and low-damping springs (`springSoft`, `springMedium`, `springSlide`, `springPress`, `springColor`) for spatial motion.
  - Always respect `rememberReduceMotion()` / `PerformanceProfile` transition scale (`transitionScale == 0f` disables animations).
- **Floating Dock & Mini-Player (`ui/components/AppDock.kt`, `ui/AuralisRoot.kt`):**
  - `AppDock` is shared by both themes (`DockStyle.GLASS` vs `DockStyle.SOLID`).
  - In Glassmorphic mode, content draws edge-to-edge under the dock and lists must reserve `LocalDockBottomInset.current`; dock siblings remain outside the recorded backdrop layer to avoid self-sampling.
  - Now Playing (`NowPlayingBlend.kt` / `GlassNowPlaying.kt`) renders as an overlay above the shell and provides `LocalAppBackdrop = null` to menus/sheets so overlays don't double-sample.

---

## 3. UI & Performance Guardrails

- **Image Loading & Placeholders (`ui/components/ArtworkImage.kt`, `data/artwork/ArtworkResolver.kt`):**
  - Paint a modern, low-contrast diagonal shimmer (`Modifier.auralisShimmer`) over `NeutralArtworkTile` (`#151518`) or `surfaceContainerHigh` while the initial bitmap is fetching (falling back to a calm static surface in reduced motion or `PerformanceMode` Low tier). Keep the previous painted bitmap underneath while the incoming image crossfades (`300 ms` when `profile.artworkCrossfade` is enabled) so queue changes and restorations never flash back to shimmer.
  - Prefetch upcoming Home/Explore artwork URLs via `prefetchArtworkUrls(context, urls, targetPx)` (Coil 3 `SingletonImageLoader.enqueue`) using the exact `normalizeArtworkUrl` + clamped `targetPx` dimensions as `ArtworkImage` so cache keys match.
  - Resolve artwork candidates in order: playback URI → track `artworkUrl` / local `artwork/$key.jpg` → smaller square variant (`ArtworkResolver.smallerVariant`) → YouTube fallback thumbnail (`fallbackThumbnailUrl`).
- **Lyrics Rendering (`ui/lyrics/`, `data/lyrics/`):**
  - Word/syllable-synced lyrics must preserve exact whitespace and `begin`/`end` timestamps (`TtmlParser.kt` → `LrcParser.kt` via `LrcWord.joinsNext` and `endMs`) and group consecutive intra-word syllables into indivisible `WordCluster`s (`groupWordClusters` in `WordByWordKaraokeText.kt`) so `FlowRow` never inserts mid-word spaces or wraps mid-word.
  - Active-line word motion uses **Apple Music monotonic lift-and-hold physics** (`ActiveKaraokeCluster` lifts `-2.2.dp` smoothly on sweep and holds until line transition; zero mid-line bounce/drop; disabled in reduced motion / Low tier).
  - Instrumental gaps strictly `> 3000 ms` (`isInstrumentalGap`) render the Apple Music-style 3 floating dots (`InstrumentalGapIndicator`) for both intro and interlude gaps.
  - Use `rememberLyricsPosition` (frame-interpolated clock with `LYRICS_LOOKAHEAD_MS = 60L`) only inside active lyric lines so inactive lines do not recompose on every frame.
- **Lyrics Studio & Settings Backdrop Contract:**
  - `LyricsSettingsBottomSheet` (Lyrics Studio) uses `GlassSheet` (`DialogBackdropBlur` + `glassWindowPanelColor` + `GlassTokens.Cream14` hairline) with an atmospheric gradient from the active `ArtPalette` (falling back to dynamic theme palette), matching `PlayerMoreMenu`'s liquid-glass surface.
  - `AuralisRoot.kt` records a separate background-only `settingsBackdrop` (`LayerBackdrop`) for Settings screens so `GlassPanel` / `GlassSearchField` blur the live background without self-sampling, and overlaps fade-through transitions (`overlapDelay = outMs * 0.45f`) to prevent `#000000` black voids.

---

## 4. Agent Workflow Rules

1. **Read Memory First:** Always read `index.md`, `rules.md`, and `features.md` before modifying any code.
2. **Keep `index.md` Current:** Update `index.md` whenever files, packages, or modules are added, moved, renamed, or deleted.
3. **Keep `features.md` Current:** Update `features.md` whenever a feature is added, changed, or fixed, or when a known bug is resolved or discovered.
4. **Never Invent Paths or Symbols:** Never reference or create file paths, dependencies, DataStore keys, or component names that violate the project's existing conventions. Verify exact paths and symbols in the codebase first.
5. **Respect Protected Areas:** Do not edit `ui/glass/backdrop/**` (vendored Kyant0 engine), `app/build/**`, or `*.bak_*` files unless explicitly asked. Do not introduce a second source of truth for glass tokens, playback queue policy, settings keys, or lyrics provider order.
