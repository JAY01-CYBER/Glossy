# Project memory

## Overview
Glossy: 3rd-party YouTube Music client (Metrolist fork), Kotlin + Jetpack Compose, Material 3. Package `com.jay.glossy`. Multi-module Gradle; app module at `app/`.

## Commands
- Build (per AGENTS.md): `./gradlew :app:assembleFossDebug` from repo root. APK at `app/build/outputs/apk/universalFoss/debug/`.
- The repo tree carries many committed/modified `build/` artifacts; when committing, stage only source files explicitly (never `git add -A`).

## Conventions
- Screens: each is an `object` in `app/src/main/kotlin/com/jay/glossy/ui/screens/Screens.kt` (titleId, iconIdInactive, iconIdActive, route).
- Bottom nav is data-driven: `Screens.MainScreens` list -> MainActivity builds `navigationItems` -> `GlossyBottomNav`/`AppNavigationBar` in `ui/component/AppNavigation.kt` auto-renders tabs + search orb. Adding a screen to MainScreens is enough; do not add per-item nav code.
- Routes are registered in `ui/screens/NavigationBuilder.kt` via `composable(...)`.
- Screen padding uses `LocalPlayerAwareWindowInsets.current.asPaddingValues()`.
- Design tokens: `ui/theme/GlossyDesign.kt` -> `GlossyPalette`, `GlossyDimens` (ScreenPadding 24, Section 20, CornerHero 24, CornerPill 999), typography clamped to SemiBold(600) max. Use palette/MaterialTheme colors.
- Fonts/resources: drawables in `app/src/main/res/drawable/`.

## Decisions
- AGENTS.md rule 3 says new string edits belong in `app/src/main/res/values/glossy_strings.xml`, NOT `strings.xml`. Legacy nav strings (home, mix, filter_library) still live in `strings.xml`. Flag this conflict when a task explicitly says edit strings.xml.
- Offline lyrics: `LyricsHelper` now injects `MusicDatabase`. When offline, `getLyrics` returns cached lyrics (memory caches then the persisted `lyrics` table via `cachedLyrics`), never a bare `LYRICS_NOT_FOUND` if a copy exists; `getAllLyrics` callbacks the stored row offline. Callers upsert the result, so returning NOT_FOUND offline used to overwrite good lyrics and they vanished offline. `DownloadUtil` init backfills lyrics for `STATE_COMPLETED` downloads lacking a row.

## Pitfalls
- CI `:app:generateProto` downloads protoc from Maven Central; `repo1.maven.org` frequently returns HTTP 429 in CI. `app/build.gradle.kts` `GenerateProtoTask` now takes `ListProperty<String> protocUrls` (getProtocUrl returns 3 mirrors: repo.maven.apache.org, repo1, Google maven-central mirror) and retries each 3x with backoff, downloading to a `.part` temp then renaming. This was an infra failure, unrelated to code.
- Lyrics UI views (`Player`, `PlayerSyncedLyricsView`, `AppleMusicLyricsView`) fetch when `currentLyrics == null` (initial value null before Room emits). An offline fetch returning NOT_FOUND gets upserted and wipes the cached row — hence the offline branch must serve cached lyrics.
- No build/test in some sessions (user may forbid); verify statically — XML well-formedness via `[xml](Get-Content -Raw <file>)`, check imports/refs by reading.
- Nav to an unregistered route crashes at runtime; when a task navigates to a new route, register it in NavigationBuilder.
- `DetectTapGestures` in `pointerInput` can read `size` (IntSize); `Float / Int` yields Float.

## Open threads
- Moods feature on branch `feat/moods-screen`: MoodScreen.kt restyled to match design ref (gradient headline, featured "Happy" card w/ halftone dots, Magic Strip w/ dragging emoji knob + tick marks, horizontal quick-playlist cards). Moods IS in `MainScreens` (`listOf(Home, Mix, Moods, Library)`), so it shows as a bottom-nav tab via the data-driven bar. `mood/{name}` reuses MoodAndGenresScreen. `mood.xml` drawable + strings (moods, moods_subtitle, featured_*, magic_strip, quick_playlists, mood_* incl sad/melancholy/happy/euphoric) live in strings.xml. `MoodMusicScreen.MoodVisuals` MUST include every slug (romantic/calm/chill/hype/focus/sleep/sad/melancholy/happy/euphoric) — `visualFor` falls back to `MoodVisuals.first()` (= Romantic) for unknown slugs, which made every featured-band tap show Romantic before the band visuals were added. Motion: staggered `Modifier.entrance` (alpha+translationY via graphicsLayer), moving sheen Canvas (featured + each quick card), pulsing knob glow, emoji float/rotation, press bounce. All GPU-only, animation state read only in graphicsLayer/draw lambdas. Featured card is dynamic: `featuredBandIndex` derived from `stripPosition` across `MoodBands` (derivedStateOf), NOT `MoodCards`. `MoodBands` has 4 bands matching the strip's sad→happy emoji thresholds (`bandIndexFor`: <0.25 sad, <0.45 melancholy, <0.65 happy, else euphoric) with slugs sad/melancholy/happy/euphoric so the featured playlist always matches the knob emotion; `emojiFor` returns `MoodBands[bandIndexFor(pos)].emoji`. Quick-playlist card emoji is `Alignment.Center` (floats in place). Mood cards carry a stable English `slug` (romantic/calm/chill/hype/focus/sleep); navigation uses `card.slug`, NOT localized text. `mood/{name}` is rendered by `MoodMusicScreen` (NOT MoodAndGenresScreen anymore): `MoodMusicViewModel` reads `SavedStateHandle["name"]` slug, maps to a search query, runs `YouTube.search(..., FILTER_FEATURED_PLAYLIST)` + `FILTER_ALBUM` concurrently, and the screen shows a gradient hero + `GlossyMixCard` grids of playlists (→ `online_playlist/{id}`) and albums (→ `album/{browseId}`).

## Map
- Screens/nav: `app/src/main/kotlin/com/jay/glossy/ui/screens/{Screens,NavigationBuilder,MixScreen,MoodScreen}.kt`
- Nav bar UI: `ui/component/AppNavigation.kt`; host wiring: `MainActivity.kt`
- Theme: `ui/theme/GlossyDesign.kt`
- Strings: `app/src/main/res/values/{strings,glossy_strings,metrolist_strings}.xml`
