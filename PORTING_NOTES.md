# BitChord Now Playing Port Notes

## Scope and architecture mapping

This port keeps Auralis navigation, playback ownership, lyrics providers, and branding. The
portrait route remains `NowPlayingScreen` → `BlendNowPlayingScreen`; the existing art palette,
mesh backdrop, transport controls, queue, menus, and full-screen lyrics flow remain Auralis-owned.

| BitChord concept | Auralis replacement |
|---|---|
| `Song` / player UI model | `Track` and `PlaybackController.State` |
| `PlaybackPosition` | `PlaybackController.State.positionMs`, with monotonic `sampledAtNanos` and a seek generation added for the lyric clock |
| Lyrics repository and providers | Existing Auralis `Lyrics`, `LrcParser`, and lyrics-provider flow |
| Player route and callbacks | `NowPlayingScreen` / `BlendNowPlayingScreen` callbacks and existing navigation |
| BitChord resource strings and icons | Auralis strings and Material icons; no BitChord brand or provider route was added |
| `PlayerSettings` lyric motion controls | Auralis reduce-motion setting; blur toggles use explicit renderer defaults because no equivalent player toggles are exposed here |
| Translation / romanization host | `NowPlayingHost` contract; Auralis has no translation backend, so translation controls are absent |
| BitChord Persian font mapping | Compose/Auralis fallback fonts; paragraph direction is resolved from laid-out text for RTL sweep direction |

## Phase record

| Phase | Main files | Result |
|---|---|---|
| 1 — contracts | `app/src/main/java/com/auralis/ui/nowplaying/NowPlayingContracts.kt` | Added renderer-facing lyrics, playhead, settings, host, haptics, and icon contracts. |
| 2 — lyrics data | `app/src/main/java/com/auralis/ui/nowplaying/lyrics/LyricLine.kt`, `LyricDataTransforms.kt`; `app/src/main/java/com/auralis/app/ui/nowplaying/AuralisLyricsAdapter.kt` | Added timing/growth models, transforms, and Auralis adapter. Line-synced lyrics remain wordless; no synthetic word timestamps are invented. |
| 3 — clock and renderer | `app/src/main/java/com/auralis/ui/nowplaying/lyrics/` and `app/src/main/java/com/auralis/ui/nowplaying/` | Added the steered clock, lyrics renderer, edge fades, focus/gesture helpers, and list helpers. |
| 4 — glass | `app/src/main/java/com/auralis/ui/nowplaying/glass/`, `NOTICE` | Added the glass policy/material and 31 Apache-2.0 backdrop sources. |
| 5 — player wiring | `app/src/main/java/com/auralis/app/ui/screens/NowPlayingBlend.kt`, `LyricsContent.kt`, `app/src/main/java/com/auralis/app/playback/PlaybackController.kt`, adapter and test | Wired synced lyrics, a shared playhead clock, strip, glass strip surface, tap-to-reveal controls, and a dark lyrics scheme into the portrait Auralis player. Existing lyrics retry/import/paste behavior remains the fallback when synced lines are unavailable. |
| 6 — verification | `app/src/main/java/com/auralis/ui/nowplaying/lyrics/PlayerLyricsPreview.kt`, this file | Added a static preview fixture and recorded parity, license, and validation limits. |

The phases are committed separately: `1a1f052`, `f43a6da`, `5d90529`, `465503c`, and
`d125e76`; phase 6 is the commit containing this note.

## License decisions

- The 31 files in `app/src/main/java/com/auralis/ui/nowplaying/glass/backdrop/` retain their
  Apache-2.0 headers. Only package declarations and imports were renamed. The upstream
  Kyant0/backdrop v2.0.0 attribution is in `NOTICE`.
- No GPL-3.0 BitChord implementation was copied. The lyrics and `LiquidGlass.kt` integration are
  independent implementations based on the supplied report and documented behavior.
- The new glass modifier uses the Apache-2.0 backdrop engine. It selects solid tint below API 31,
  blur/saturation on API 31–32, and the lens effect from API 33.

## Report §7.5 parity checklist

“Code-level match” means the requested value or behavior is present in source. It does not mean a
rendered pixel comparison or device test was performed.

| Check | Report expectation | Auralis result |
|---|---|---|
| Unsynced lyric alpha (panel) | 0.45 | Code-level match. |
| Unsynced lyric alpha (strip) | 0.55 | Partial: the ported strip uses 0.55 for its no-current-line label; Auralis retains its existing preview row for plain/missing lyrics. |
| Glow alpha / radius / room | 0.62 / 6 dp / 10 dp | Code-level match; glow is limited to held words. |
| Sweep feather | 30 dp, ahead of boundary | Code-level match; applied only to the active line. |
| Word rise | 2 dp | Code-level match. |
| Synced panel type | 34 sp / 41 sp ExtraBold | Code-level match. |
| Unsynced panel type | 30 sp / 38 sp ExtraBold | Code-level match. |
| Strip line height | 20 sp | Code-level match. |
| Panel blur steps | 0 / 1 / 1 / 1.7 / 2.4 dp | Code-level match; blur is enabled by the renderer’s explicit default. |
| Panel alpha steps | Wide 1 / .8 / .7 / .58 / .46; phone 1 / .74 / .6 / .48 / .4 / .34 | Code-level match. |
| Scroll easing | cubic-bezier (0.41, 0, 0.12, 0.99) | Code-level match. |
| Scroll settle | 400 ms | Code-level match. |
| Sub line | 20 / 25 sp, alpha .85, tuck 6 dp, open 460 / close 260 ms | Renderer code-level match; Auralis does not currently supply translation/romanization data. |
| Backing vocal | 23 / 29 sp, alpha .72, open 400 / close 450 ms, lead 250 ms, rise 6 dp, rest .94 | Renderer code-level match; parser-derived backing text is supported. |
| Translation motion | 540 ms linear, 18 particles | Renderer code-level match; no translation toggle/backend is wired in Auralis. |
| Glass blur | 8 dp × 0.33 | Code-level match on the Now Playing lyric strip. |
| Glass saturation | 1.5 | Code-level match. |
| Glass tint | #FAFAFA / #121212 at .4 | Code-level match. |
| Glass edge | 0.5 dp white at .10 | Code-level match. |
| Lens | height/amount 0.5 × 48 dp × 0.33, depth and chromatic effects | Code-level match from API 33. |
| Menu frost | 24 dp × 0.25, saturation 1.8 | Not ported; Auralis menus and sheets remain their existing components. |

Other limits: the renderer can display a duet lane when `LyricLine.alignment` is supplied, but the
current Auralis lyric payload does not carry singer-lane metadata. The strip is wired for synced
lyrics; the existing Auralis preview remains for plain/missing data. Landscape Now Playing and
menus/sheets were not replaced.

## Verification

- `:app:assembleDebug` succeeded after the renderer wiring and again after the preview was added.
- Focused tests passed for `AuralisLyricsAdapterTest`, `LyricLineModelTest`, and
  `LiquidGlassPolicyTest`.
- The full `:app:testDebugUnitTest` run completed 436 tests with two failures in unchanged code:
  `SessionClearRulesTest` expects “Clerk sign-out” not to clear the session, while
  `SessionClearRules.mayClear` allows it; `GlassMappingTest` expects 10 dp blur for HIGH/MEDIUM,
  while the existing `GlassTokens` mapping returns 8 dp. The other 434 tests passed.
- D8 emitted non-fatal Kotlin metadata rewrite warnings with the project’s Kotlin 2.4.21 / R8
  8.13 toolchain. The APK builds completed successfully. Gradle 8.14.3 also reports a deprecation
  warning for future Kotlin Gradle Plugin releases.
- `:app:assembleRelease` succeeded. `app/build/outputs/apk/release/app-release.apk` and the copied
  `C:\Users\Dipanjan\Downloads\AURALIS-release-signed.apk` are 27,922,524 bytes, SHA-256
  `336F07614F4B22EC002CFC766B0C504E4FA4B09E18A500674AC1A29E36EA0131`. `apksigner verify`
  confirmed APK Signature Scheme v2 with one signer. The ignored local keystore configuration
  resolves to Android’s debug keystore, so this is a signed, installable local build, not a
  production/store signing identity. The APK was built from the committed port plus the user’s
  existing fast-playback changes in the working tree.
- The preview source compiles; it has not been visually rendered. No emulator or device validation
  was performed. Pause/seek, background lifecycle, rotation, API 30/31/33 rendering, and reduced
  motion still need device checks.

## Unresolved report values and TODOs

No `TODO(NOT FOUND)` marker was introduced. The report lists `PLAYER_ART_PX` and
`FADE_CURVE_STOPS` as outside its analyzed files; this port does not need either value because the
Auralis artwork sizing and palette backdrop remain in place. Auralis translation/romanization
backend support is also absent and is intentionally not represented by visible controls.

## Owner questions

1. Should future work continue with clean-room GPL-independent implementations, or does the owner
   want to authorize direct GPL-3.0 source reuse?
2. Should the release be re-signed with a production signing key? The configured local signing
   material must be reported by the build verification; a debug certificate is not a store release
   identity.
