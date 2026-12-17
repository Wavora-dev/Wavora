<div align="center">
  <img src="composeApp/appimage/wavora.png" alt="Wavora logo" width="140"/>

  # Wavora

  **A free, open-source, cross-platform YouTube Music client — built with Kotlin Multiplatform & Compose.**

  [![Version](https://img.shields.io/badge/version-2.3.0-00D4FF?style=flat-square)](https://github.com/Wavora-dev/Wavora/releases)
  [![License](https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square)](LICENSE)
  [![Kotlin](https://img.shields.io/badge/Kotlin-2.4.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
  [![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.11.1-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/lp/compose-multiplatform/)
  [![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin%20Multiplatform-Android%20%7C%20Desktop-7F52FF?style=flat-square)](https://kotlinlang.org/docs/multiplatform.html)
  [![Platform: Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/Wavora-dev/Wavora/releases)
  [![Platform: Desktop](https://img.shields.io/badge/Desktop-Windows%20%7C%20macOS%20%7C%20Linux-0078D4?style=flat-square&logo=windows&logoColor=white)](https://github.com/Wavora-dev/Wavora/releases)
  [![GitHub Repo](https://img.shields.io/badge/GitHub-Wavora--dev%2FWavora-181717?style=flat-square&logo=github)](https://github.com/Wavora-dev/Wavora)
  [![Stars](https://img.shields.io/github/stars/Wavora-dev/Wavora?style=flat-square&color=yellow)](https://github.com/Wavora-dev/Wavora/stargazers)
  [![Forks](https://img.shields.io/github/forks/Wavora-dev/Wavora?style=flat-square)](https://github.com/Wavora-dev/Wavora/network/members)
  [![Issues](https://img.shields.io/github/issues/Wavora-dev/Wavora?style=flat-square)](https://github.com/Wavora-dev/Wavora/issues)

  [![Android Downloads](https://img.shields.io/endpoint?url=https://wavora-badges.wavora-lyrics.workers.dev/badge/android&style=flat-square)](https://github.com/Wavora-dev/Wavora/releases)
  [![Windows Downloads](https://img.shields.io/endpoint?url=https://wavora-badges.wavora-lyrics.workers.dev/badge/windows&style=flat-square)](https://github.com/Wavora-dev/Wavora/releases)
  [![Android TV Downloads](https://img.shields.io/endpoint?url=https://wavora-badges.wavora-lyrics.workers.dev/badge/androidtv&style=flat-square)](https://github.com/Wavora-dev/Wavora/releases)
  [![Total Downloads](https://img.shields.io/endpoint?url=https://wavora-badges.wavora-lyrics.workers.dev/badge/total&style=flat-square)](https://github.com/Wavora-dev/Wavora/releases)

  [Releases](https://github.com/Wavora-dev/Wavora/releases) · [Report a bug](https://github.com/Wavora-dev/Wavora/issues) · [Español ↓](#-wavora-en-español)

</div>

---

<div align="center">
  <sub>🇺🇸 English</sub>
</div>

## Hero

Wavora is a music player that streams directly from YouTube Music — no ads, no subscription, no account required to start listening. It runs natively on **Android**, **Windows**, **macOS**, and **Linux** from a single Kotlin Multiplatform codebase, sharing virtually all of its business logic, data layer, and UI between every target.

The project's philosophy is simple: **one shared brain, native everywhere.** Instead of a web wrapper or a Java-to-JS bridge, Wavora's playback engine, database, networking layer, and 20+ full screens of Compose UI are the *same Kotlin code* running against ExoPlayer/Media3 on Android and libVLC on desktop — with only the thin platform edges (`expect`/`actual`) written per target.

Wavora's goal isn't to be "yet another YouTube Music wrapper." It exists to push a self-hosted, community-driven alternative to paid streaming: real crossfade with DJ-style mixing, a synced-lyrics ecosystem with AI translation, a genuinely native desktop app (not Electron), and a codebase that's continuously audited and hardened rather than left to bit-rot.

## Why Wavora?

**The problem:** most "free YouTube Music" clients are either Android-only, poorly maintained forks that break every few months, or Electron wrappers on desktop that eat gigabytes of RAM to play an MP3.

**What Wavora does differently:**

- **Genuinely native on every platform.** The desktop build isn't a browser in a box — it's a Compose Desktop application backed by libVLC through JNA/vlcj, with a real system tray, a floating always-on-top miniplayer window, and OS-level media integrations (macOS Now Playing Center, Windows protocol handler for `wavora://` deep links). The one deliberate exception: on Windows, logging into YouTube Music opens a real, lazily-loaded embedded Chromium browser (via [KCEF](https://github.com/DatL4g/KCEF)) purely to capture the session cookie — it's disposed right after a successful login, so it isn't a persistent Electron-style engine sitting in the background.
- **A real crossfade engine**, not a fade-in/fade-out hack — equal-power volume curves, an optional biquad-filter DJ Mode, and BPM/key-aware AutoMix, implemented in parallel on both the ExoPlayer (Android) and VLC (Desktop) backends.
- **A community lyrics ecosystem** with its own Cloudflare Workers backend, AI-powered translation, and a voting system — instead of only scraping a single third-party source.
- **No telemetry by default**, an optional non-Sentry crash-reporting build flavor (`crashlytics-empty`), proxy support, and a Piped-instance fallback for restricted networks.
- **A codebase that's actively being hardened**, not just feature-added: memory leaks, race conditions, main-thread database access, and startup performance have all been systematically found and fixed (see [What's new compared to SimpMusic](#whats-new-compared-to-simpmusic)).

## Features

### 🆕 Recently added
- **Listen together** — from the home top bar or Settings, create a room or join one with a code or an invite link (copy or share it); the host controls playback for everyone (guests can suggest songs or ask to become host, and the host can hand over the room, remove members or close it). Members show with avatars and a crown for the host, a banner lets the host accept join requests from any screen, and rooms reconnect automatically after a dropped connection. Uses the free community server shared with Metrolist and SimpMusic (third-party, no uptime guarantee)
- **Playlists** — duplicate warning when adding a song that is already there, "Remove duplicates", and export as CSV (re-importable)
- **Share playlists** with a link (no server needed); open it on Android or paste it into Import playlist on PC
- **Import playlists** from an Exportify CSV (Spotify) or a pasted "Artist - Title" list
- **Lyrics** — per-lyric sync offset, romanization (Korean, Japanese kana, Cyrillic, Greek) and sharing selected lines as an image
- **Queue and radio** — save the queue as a playlist, hide artists from radio ("Not interested in this artist", reversible in Settings), and a gradual volume fade-out when the sleep timer ends
- **Downloads** — failed downloads offer a Retry button
- **Notifications** — a red badge with the number of unread items on the bell (Wavora announcements and new releases from followed artists) that clears when you open it; announcements also arrive as system notifications (Android, Windows), once and in your app language
- **Home screen** — support button, and an occasional support reminder (every 10 launches or 3 hours of use, at most once a day); History, Local Mix and Settings moved into a menu
- **Desktop** — "Start with Windows" (minimized in the tray), right-click menu on songs, Space to play/pause and arrow keys to change track, playlist sidebar in wide windows, audio output selection
- **Languages** — new texts translated to Portuguese, French, German, Italian, Russian, Turkish, Japanese, Korean, Chinese and Indonesian
- **Settings** reorganized by topic (appearance, playback, lyrics, social, integrations, data, advanced) and searchable, a Local Mix shortcut on the offline screen, more translated strings and button descriptions
- **Fixes** — Android pausing after a crossfade; partially downloaded songs treated as complete; some downloads failing; an Android crash while a song was loading; the welcome screen and the star request repeating after updates

### 🎵 Playback
- Stream any song, album, playlist, or podcast from YouTube Music
- Background playback with a persistent media-session notification (Android) and system tray (Desktop)
- **Crossfade** between tracks, configurable from 1–30 seconds or fully automatic
  - **DJ Mode** — biquad low-pass/high-pass filter sweep layered on top of the volume fade
  - **AutoMix** — reads BPM/key metadata to adjust crossfade duration and blend tempo
- Next-track precaching for gapless-style transitions
- Repeat (off / one / all), shuffle, and an endless queue (auto-radio once the queue ends)
- Sleep timer (fixed minutes or "end of current song")
- Skip-silence and SponsorBlock (automatic sponsor-segment skipping on music videos)
- **Android**: optional toggle to keep playing through other apps' audio (ignores transient/permanent audio focus loss) — for when Instagram, a game, or any other app grabs the system's audio focus and you don't want Wavora to pause
- **Android**: **Google Cast (Chromecast)** support — cast to any TV or Cast-ready speaker, with automatic switching between local and remote playback and crossfade disabled while casting
- Loudness normalization across tracks
- **Desktop**: built-in 10-band graphic equalizer (60 Hz–16 kHz) with preamp, 9 curated presets (Bass/Vocal/Treble Boost, V-Shape, Podcast, Rock, Pop, Electronic, Acoustic), two user-editable "Custom" slots, and a reset-to-default button — all persisted across restarts
- **Android**: built-in graphic equalizer using the device's own native audio-effect engine — bands, presets, and preamp behavior are whatever the phone's manufacturer/chipset expose (via `android.media.audiofx.Equalizer`), applied to the global audio output mix so it keeps working seamlessly through crossfade transitions between two simultaneous players; same two user-editable "Custom" slots and reset-to-default button as Desktop, persisted across restarts
- Selectable audio/video quality tiers
- Offline downloads for songs, videos, full albums, and full playlists, with an "audio-only for video tracks" toggle
- Playback state (track, queue, shuffle/repeat) is restored across app restarts

### 🎤 Lyrics
- **Wavora community lyrics** — synced lyrics served by Wavora's own Cloudflare Workers backend, with an opt-in "help build the database" contribution flow
- **LRCLIB** and **BetterLyrics** as additional open fallback providers
- **Spotify** synced lyrics via the user's own `sp_dc` cookie
- **YouTube** auto-generated captions as a last-resort fallback
- **AI translation** of any synced lyric set to any language, via OpenAI, Gemini, or a custom model endpoint
- Word-level highlight for rich synced lyrics, with binary-search line lookup
- Upvote/downvote voting on original and translated lyrics
- Blurred, fullscreen lyrics view; lyrics are cached for offline access

### ❤️ Library
- Favorites (liked songs), downloaded tracks, followed artists
- Local and YouTube-synced albums and playlists — create, edit, reorder, delete
- Recently played, most played, and top tracks/artists/albums with a date-range filter (analytics)
- Podcasts
- Two-way sync of liked music and playlists with your YouTube Music account
- Offline "keep" — cache YouTube playlists for offline browsing without downloading every track

### 🔍 Search & Discovery
- Search songs, albums, artists, playlists, videos, and podcasts, filterable by type
- Search history shown as quick-tap chips
- Real-time YouTube Music search suggestions
- **Customizable genre quick-filter chips** on the home feed — 10 defaults (Pop, Rock, Reggaeton, Hip-Hop/Rap, Cumbia, Trap, Rock Nacional, Electronic, Indie, Salsa) pulled live from the user's own YouTube Music account (never hardcoded), plus "All"; add or remove any genre your account actually has from a picker
- Moods & genres browser, personalized recommendations on the home feed
- YouTube-style radio ("start radio" from any track)
- **Mix by genre** — a "Mix" button on every genre/mood screen that pulls real tracks from several of the curated playlists YouTube Music shows for that category, fetched in parallel, shuffled together, and queued up as a single ready-to-play mix (Android & Desktop)
- **Local Mix** — a locally-generated, no-network mix built from your own listening history, refreshed with a weighted shuffle each time you regenerate it (see "How Local Mix works" below). Three modes: **For you**, **For this time of day** and **Rediscover**, plus a **Mix radio** button
- **Your year in Wavora** — a yearly recap built only from your on-device listening history: minutes listened, plays, different songs, days with music, longest streak, your favorite time to listen, top songs and top artists (open it from Analytics)

### 🤖 AI
- AI-powered lyrics translation (OpenAI, Gemini, or self-hosted/custom model endpoint), configurable per-provider with your own API key
- Community-sourced BPM/key metadata feeding the AutoMix crossfade engine

### ☁ Cloud & Social Integration
- **YouTube / Google account** login (cookie-based, no OAuth app registration needed), with multi-account support and listening-history upload for better recommendations — on Android via the system WebView, on Windows via a lazily-loaded embedded Chromium browser that's disposed right after a successful login
- **Discord Rich Presence** — shows the current track, artist, and elapsed time in your Discord status via a direct WebSocket gateway connection (uses your own user token, not a bot)
- **Spotify integration** — `sp_dc` cookie login for synced lyrics and animated Spotify Canvas backgrounds on the Now Playing screen
- **Scrobbling** to Last.fm and/or ListenBrainz (Android & Desktop), with standard scrobble-eligibility thresholds (30s minimum, 50% listened or 4 minutes, whichever comes first) and a direct link to create a Last.fm account if you don't have one

### 🎨 UI & Personalization
- Material 3 (Expressive) design system with full light/dark theming that follows the OS
- Liquid Glass blur/refraction effect on supported Android versions
- Animated, album-art-driven blurred background on the Now Playing screen
- Translucent, configurable bottom navigation bar
- Animated 3-page onboarding flow shown once on first launch
- Skeleton loading states and retry-capable error states across Artist/Album/Library/Playlist screens
- Haptic feedback on every playback control (Android)
- Configurable app language and content region

### 📱 Platform
- **Android** — background service with media-session notification, home-screen widget (Glance), Discord/Spotify/YouTube login flows, **Google Cast (Chromecast)** support — cast to any TV or Cast-ready speaker, with automatic switching between local and remote playback and crossfade disabled while casting
- **Android TV** — separate build (own product flavor and APK) with a Leanback launcher entry and remote-control-friendly focus navigation across the app
- **Desktop (Windows / macOS / Linux)** — standalone windowed app, floating draggable miniplayer window, full-screen player, custom title bar, scrollbars, VLC-based playback (libVLC)
  - macOS Now Playing Center + Remote Command Center (media keys, lock-screen widget)
  - Windows custom protocol handler (`wavora://`) for deep links
  - **Windows keyboard media keys** (play/pause, next, previous, stop) that work even when Wavora is minimized or in the tray — uses the standard `RegisterHotKey` API, not a keyboard hook
  - **Configurable keyboard shortcuts** (Settings › Performance (PC) › Keyboard shortcuts: turn them on/off, change or remove each one, restore defaults). Defaults: Ctrl+Alt+Space play/pause · Ctrl+Alt+→/← next/previous · Ctrl+Alt+↑/↓ volume · Ctrl+Alt+L like · Ctrl+Alt+M mini player. By default they work while a Wavora window is in front, and every shortcut must use Ctrl/Alt (or F1–F12) so it never interferes with typing
  - **Global shortcuts (Windows, off by default)** — turn on *Work in any window (global)* in the same dialog to use those shortcuts from any window while Wavora is running, even minimized or in the tray. Uses `RegisterHotKey` (no keyboard hook). Global shortcuts must use Ctrl or Alt, combinations reserved by Windows or common editing (Ctrl+C, Alt+F4…) are refused, and a combination another app already owns is flagged in the dialog instead of being taken over
  - **Hardware acceleration on Windows** (Automatic / On / Off) with automatic fallback to compatibility mode — see "Performance" and "Troubleshooting (Windows)"
  - System tray integration
  - YouTube Music login on Windows via a lazily-loaded embedded Chromium browser (KCEF), just to capture the session cookie — no persistent browser engine left running afterward

### 💾 Data
- Full backup and restore of library, playlists, and settings (zip export/import)
- Automatic backups on a configurable schedule (daily / weekly / monthly)
- Granular cache management: player cache, thumbnail cache, lyrics-Canvas cache, downloaded-files cache
- Backward-compatible with pre-existing SimpMusic local databases

### 🛡 Privacy & Network
- No analytics and no telemetry by default
- A separate build flavor (`crashlytics-empty`) that removes Sentry crash reporting entirely — for users who want zero outbound diagnostic traffic
- HTTP/SOCKS5 proxy support with authentication, for restricted network environments
- Optional Piped-instance backend as an alternative streaming data source
- Opt-in-only contribution to the community lyrics database

### ⚙ Configuration
- Manual and automatic update checks with a toggle for the auto-check-on-launch behavior
- Optional Android "keep background service alive" setting to reduce playback interruptions from battery optimization
- Per-feature toggles for crossfade, SponsorBlock, normalization, silence-skip, quality tiers, and more, all under Settings
- **Settings › Performance (PC)**: hardware acceleration, keyboard media keys, keyboard shortcuts and **Diagnostic mode** (detailed logs only when you turn it on)

### How Local Mix works
Local Mix looks at your own local play-history analytics (already used for the
Library "most played" view) over the last 60 days, weighted by how many times
you played each song (using a square-root weighting so your single
most-replayed track doesn't crowd out everything else), and picks 25 of them
with a random weighted draw — so a full regeneration can shuffle in different
songs each time rather than always returning the identical list. It needs at
least 10 songs to work well: if the last 60 days don't have enough it widens to
your all-time history, and if that is still short it completes the mix with
each song's play counter (`song.totalPlayTime`, which is updated on every play
even with the listening history turned off), so the mix works from day one.

Modes:
- **For you** — the weighted mix described above.
- **For this time of day** — what you play most within ±2 hours of the current
  time, based on the last 120 days.
- **Rediscover** — songs you used to play a lot and haven't played in the last
  60 days (no filler: if there are none yet, it says so).
- **Mix radio** — starts a YouTube Music radio seeded with a song from the mix.

The local listening history is **on by default** since v2.3 (it never leaves
the device). If you turned it off, the Local Mix screen offers a one-tap button
to turn it back on. The song that is playing when you close the app is now
recorded too. It's entirely local (no network call, no server), so it keeps
working offline and **persists across app updates** — it's built from the same
on-device Room database used for Library, which app updates don't wipe.

## What's new compared to SimpMusic

Wavora started as a fork of [SimpMusic](https://github.com/maxrave-dev/SimpMusic) — the original Android YouTube Music client this project owes its playback and data foundations to. But over the course of development, the codebase went through a sustained audit-and-rewrite cycle rather than a simple rebrand, and a large share of the app has since been rewritten, replaced, or newly built.

**What was inherited from SimpMusic:** the original architectural approach (Compose + Media3 + Room + Koin + a YouTube Music scraping layer), the core screen set, and the general product concept (ad-free YouTube Music streaming with downloads and a library).

**What was rebuilt into a genuinely multiplatform app:**
- A full **Kotlin Multiplatform / Compose Multiplatform desktop target** was added from scratch — Windows, macOS, and Linux, with a VLC-based playback backend (`core/media/media-jvm`) written in parallel to the Android ExoPlayer/Media3 backend (`core/media/media3`), behind a shared `PlayerSession`/`PlayerController` abstraction so the rest of the app (ViewModels, screens) talks to a single unified playback contract regardless of platform.
- The **crossfade engine** (equal-power volume curves, DJ Mode's biquad filter sweep, and BPM/key-aware AutoMix) was implemented twice, independently, once per platform's native player.
- The **lyrics backend** was migrated off a dead first-party API to a new Cloudflare Workers service (D1 + KV + Queues + a Durable Object), with a clean provider-registry architecture (`core/service/lyricsService`) so Wavora's own lyrics, LRCLIB, and BetterLyrics are pluggable fallbacks instead of hardcoded calls.
- The monolithic ~2000-line `SharedViewModel` was split into focused, single-responsibility ViewModels (`PlayerViewModel`, `NowPlayingViewModel`, `AppViewModel`) coordinated by a thin backward-compatible `SharedViewModel` facade, so every existing screen kept working unchanged.
- Discord Rich Presence, Spotify integration, and YouTube account login all gained **guided, in-app, step-by-step setup flows** (cookie copy helpers, connection diagnostics) instead of requiring manual browser DevTools work.
- A from-scratch **onboarding flow**, skeleton loading states, retry-capable error states, and a consistent haptic-feedback layer were added across the UI.
- A **home-screen Android widget** (Glance) and a **desktop floating miniplayer window** were both added as new surfaces that didn't exist before.

**What was fixed, hardened, and optimized:**
- A production out-of-memory leak in the Koin-singleton ViewModel graph (fixed with an explicit `forceClear()` lifecycle hook)
- Multiple `LazyColumn`/`LazyRow` duplicate-key crashes on both platforms
- Database access moved off the main thread across all repositories
- A cross-platform race condition where the next track in a crossfade could start already paused
- ExoPlayer buffer sizing halved (was buffering up to ~800 s of audio across 4 simultaneous player instances)
- Startup-time work audited and deferred/lazily-loaded where it wasn't needed on the critical path
- Typography and color-token duplication consolidated into single sources of truth
- Room indices added for frequently-filtered columns (`liked`, `downloadState`, `totalPlayTime`, `inLibrary`)

**What was newly added, with no SimpMusic equivalent:** the entire desktop application, the AI lyrics translation pipeline, the community lyrics voting system, SponsorBlock integration, backup/restore with scheduled auto-backup, analytics-style top tracks/artists/albums with date filtering, Discord/Spotify guided setup, and the `wavora://` deep-link protocol handler on Windows.

None of this is meant to diminish SimpMusic — it's the foundation this project was built on, and its architectural choices (Compose, Media3, Koin, Room) are still visible throughout Wavora today. The goal of this section is simply to be transparent about how far the codebase has moved since the fork.

## Architecture

Wavora is a **Kotlin Multiplatform** project. Shared Kotlin code targets both `android` and `jvm` (desktop) from a single source tree, with platform-specific code isolated behind `expect`/`actual` declarations only where truly unavoidable (media playback backend, file pickers, clipboard, window chrome, etc.).

```
┌──────────────────────────────────────────────────────────────┐
│  androidApp / desktopApp   — thin platform entry points       │
│  (Activity / main(), widgets, notification channels)          │
├──────────────────────────────────────────────────────────────┤
│  composeApp (commonMain)   — UI layer                         │
│  Compose Multiplatform screens · ViewModels · navigation      │
│  PlayerViewModel · NowPlayingViewModel · AppViewModel          │
│  (coordinated by a thin SharedViewModel facade)                │
├──────────────────────────────────────────────────────────────┤
│  core/data                 — repositories, Room DB, DataStore  │
│  core/domain                — domain models, repository        │
│                                interfaces, use-case contracts  │
│  core/common                — shared constants/utilities       │
├──────────────────────────────────────────────────────────────┤
│  core/media/media3          — Android playback (ExoPlayer)     │
│  core/media/media-jvm       — Desktop playback (libVLC/vlcj)   │
│  core/media/media3-ui       │
│  core/media/media-jvm-ui    — platform player-UI adapters      │
├──────────────────────────────────────────────────────────────┤
│  core/service/*             — kotlinYtmusicScraper (YT Music   │
│                                API client), lyricsService,      │
│                                aiService, spotify, kizzy        │
│                                (Discord RPC gateway), ktorExt   │
├──────────────────────────────────────────────────────────────┤
│  crashlytics / crashlytics-empty — pluggable crash-reporting   │
│                                     build flavor (Sentry / no-op)│
└──────────────────────────────────────────────────────────────┘
```

- **Dependency injection:** [Koin](https://insert-koin.io) across every layer. Most screen ViewModels are scoped per-navigation-entry via `viewModel {}`; the playback-related ViewModels are registered as `single {}` singletons so they survive navigation, with an explicit lifecycle hook (`forceClear()`) to avoid leaking on Activity recreation.
- **Networking:** [Ktor](https://ktor.io) client, shared across platforms, used by the YouTube Music scraper, the lyrics backend client, the AI service client, and Spotify integration.
- **Persistence:** [Room](https://developer.android.com/jetpack/androidx/releases/room) (via the KMP-compatible `androidx.sqlite` bundled driver) for the local database, and Jetpack [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) (Preferences) for settings/flags.
- **Background work:** Android `WorkManager` for periodic artist-update notifications and scheduled auto-backups.
- **Media pipeline:** a shared `PlayerSession` / `PlayerController` contract (queue, playback state, progress, repeat/shuffle/volume/buffering/error) is derived from each platform's native player handler, so ViewModels and UI never talk to ExoPlayer or VLC directly.
- **State:** unidirectional data flow with Kotlin `StateFlow`/`SharedFlow`, consumed in Compose via `collectAsStateWithLifecycle`.

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin 2.4.0 |
| UI | Compose Multiplatform 1.11.1, Material 3 (Expressive), Material 3 Adaptive |
| Multiplatform | Kotlin Multiplatform (Android + JVM/Desktop targets) |
| Dependency Injection | Koin 4.2.1 (koin-core, koin-android, koin-compose-viewmodel) |
| Networking | Ktor Client 3.5.0 (CIO / OkHttp engines), OkHttp 5.3.2 |
| Serialization | kotlinx.serialization, kotlinx.datetime |
| Local Database | Room 2.8.4 + androidx.sqlite (bundled driver, KMP-compatible) |
| Key-Value Storage | Jetpack DataStore (Preferences) 1.2.1 |
| Android Playback | Media3 / ExoPlayer 1.10.1 |
| Desktop Playback | VLC via vlcj 4.12.1 + JNA |
| Background Work | WorkManager 2.11.2 |
| Image Loading | Coil 3.4.0 |
| Crash Reporting | Sentry 8.43.1 (pluggable, no-op flavor available) |
| Logging | Kermit 2.1.0 |
| Android Widgets | Jetpack Glance 1.1.1 |
| YouTube Extraction | NewPipeExtractor, BravePipeExtractor, PipePipeExtractor (fallback chain) |
| Discord RPC | Kizzy (WebSocket Discord Gateway client) |
| AI / Translation | OpenAI & Gemini-compatible client (`gemini-kotlin`) |
| Blur / Effects | Haze 1.7.2, Liquid Glass (`backdrop`/`shapes`) |
| Animations | Compottie 2.2.1 (Lottie for Compose Multiplatform) |
| Navigation | Jetpack Navigation Compose 2.9.2 |
| Paging | Jetpack Paging 3.5.0 |
| Desktop Packaging | Compose Desktop native distributions + Hydraulic Conveyor |
| Build System | Gradle 9.5.1, JDK 21 toolchain |

## Screenshots

<h3 align="center">🖥️ Windows</h3>

<p align="center">
  <img src="docs/screenshots/001.png" width="220"/>
  <img src="docs/screenshots/002.png" width="220"/>
  <img src="docs/screenshots/003.png" width="220"/>
</p>

<p align="center">
  <img src="docs/screenshots/004.png" width="220"/>
  <img src="docs/screenshots/005.png" width="220"/>
  <img src="docs/screenshots/006.png" width="220"/>
</p>

<br>

<h3 align="center">📱 Android</h3>

<p align="center">
  <img src="docs/screenshots/1.png" width="220"/>
  <img src="docs/screenshots/2.png" width="220"/>
  <img src="docs/screenshots/3.png" width="220"/>
</p>

<p align="center">
  <img src="docs/screenshots/5.png" width="220"/>
  <img src="docs/screenshots/6.png" width="220"/>
</p>

<p align="center">
  <img src="docs/screenshots/7.png" width="220"/>
  <img src="docs/screenshots/8.png" width="220"/>
  <img src="docs/screenshots/9.png" width="220"/>
</p>


## Installation

### Android
Download the latest `.apk` from [Releases](https://github.com/Wavora-dev/Wavora/releases). Requires **Android 8.0 (API 26) or newer**.

### Windows
1. Download `AppwavoraWindows.zip` from [Releases](https://github.com/Wavora-dev/Wavora/releases) and extract it.
2. Run `install-wavora.bat` and accept the administrator prompt (one time only — it's needed to trust the app's certificate).
3. From then on Wavora updates itself in the background. VLC's libraries are bundled, no separate VLC install is needed.

#### Troubleshooting (Windows)
- **Blank or glitchy window** — Wavora detects it and switches to compatibility mode on its own. You can also force it: tray icon › *Restart in compatibility mode*, Settings › Performance (PC) › Hardware acceleration › Off, or launch with `--software-render`.
- **Detailed logs for a bug report** — turn on Settings › Performance (PC) › Diagnostic mode and restart (or launch with `--diagnostics`, or set `WAVORA_DIAGNOSTICS=1`). Logs are in `%LOCALAPPDATA%\Wavora\logs`.
- **Media keys go to another player** — if another app (e.g. Spotify) already registered a media key, that key stays with it. You can turn Wavora's media keys off in Settings › Performance (PC).
- **A global shortcut does nothing** — if another app or Windows already owns that combination (some graphics drivers use Ctrl+Alt+arrows), the shortcut is marked *In use by another app* in Settings › Performance (PC) › Keyboard shortcuts. Pick another combination. Global shortcuts only work while Wavora is running (it can be minimized or in the tray).
- **Window cut off or larger than the screen** — Wavora fits its window to the usable area of the monitor (taskbar excluded), also with Windows display scaling above 100 %, and corrects it after opening. If it still happens, send the `Ventana abierta:` line from the log (turn on Diagnostic mode) with your screen resolution and scaling.

### macOS
Download the `.dmg` from [Releases](https://github.com/Wavora-dev/Wavora/releases). Requires VLC installed.

### Linux
Download the `.AppImage` from [Releases](https://github.com/Wavora-dev/Wavora/releases), mark it executable, and run it. Requires VLC (`libvlc`) installed on the system.

## Building

### Requirements
- **JDK 21** (Gradle toolchain is pinned to 21)
- **Android SDK** (`compileSdk 37`, `minSdk 26`, `targetSdk 36`) for the Android target — install via Android Studio
- **VLC** installed locally, for running/testing the Desktop target
- Gradle Wrapper is included (Gradle 9.5.1) — no local Gradle install needed

### With Android Studio / IntelliJ IDEA
Open the project root — both IDEs will pick up the Kotlin Multiplatform + Compose Multiplatform Gradle configuration automatically. Select the `androidApp` run configuration for Android, or run the `desktopApp` Gradle `run` task for Desktop.

### From the command line

```bash
git clone https://github.com/Wavora-dev/Wavora
cd Wavora

# One-time: download and stage VLC's native libraries for the desktop target
./gradlew :composeApp:vlcSetup --no-configuration-cache

# Android — debug/release APK
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:assembleRelease

# Desktop — run directly
./gradlew :desktopApp:run

# Desktop — native installers (per-OS, run on the matching host)
# These produce UNSIGNED, non-auto-updating installers — useful for a quick
# local smoke test only.
./gradlew :desktopApp:packageMsi        # Windows
./gradlew :desktopApp:packageDmg        # macOS
./gradlew :desktopApp:packageAppImage   # Linux
```

> On Windows, use `gradlew.bat` instead of `./gradlew`.

> **Official releases** (signed, auto-updating) are built by
> `.github/workflows/release.yml` via Hydraulic Conveyor (`conveyor make
> site`), triggered by pushing a `vX.Y.Z` tag. See that workflow for the full
> pipeline — the commands above are for local development only.

## Project Structure

```
Wavora/
├── androidApp/            Android entry point (Activity, widget, background workers)
├── desktopApp/             Desktop entry point (main(), Conveyor packaging config)
├── composeApp/             Shared Compose Multiplatform UI (screens, ViewModels, DI wiring)
│   └── src/
│       ├── commonMain/     Shared UI code (screens, components, theming, i18n resources)
│       ├── androidMain/    Android-only UI glue (expect/actual)
│       └── jvmMain/        Desktop-only UI glue (miniplayer window, title bar, tray)
├── core/
│   ├── common/             Shared constants and small utilities
│   ├── domain/             Domain models, repository interfaces
│   ├── data/                Room database, DataStore, repository implementations
│   ├── media/
│   │   ├── media3/          Android playback engine (ExoPlayer/Media3)
│   │   ├── media3-ui/       Android player UI adapters
│   │   ├── media-jvm/       Desktop playback engine (VLC/vlcj)
│   │   └── media-jvm-ui/    Desktop player UI adapters
│   └── service/
│       ├── kotlinYtmusicScraper/  YouTube Music API client
│       ├── lyricsService/         Lyrics provider registry (Wavora / LRCLIB / BetterLyrics)
│       ├── aiService/              AI translation client (OpenAI/Gemini-compatible)
│       ├── spotify/                Spotify cookie-based integration
│       ├── kizzy/                  Discord Rich Presence WebSocket gateway client
│       └── ktorExt/                Shared Ktor client extensions
├── crashlytics/            Sentry-backed crash reporting
├── crashlytics-empty/      No-op crash reporting build flavor
├── config/                 License/library metadata for the in-app credits screen
├── fastlane/               Android store metadata
└── scripts/windows/        Windows-specific build helper scripts
```

## Performance

Real, code-verified optimizations, not aspirational claims:

- **Reduced player buffer footprint** — ExoPlayer's target buffer was halved after auditing that up to 4 simultaneous player instances (crossfade + precache) could otherwise buffer ~800 seconds of audio in parallel.
- **Cached typography** — `Typography` is computed once via a `CompositionLocal` instead of being recreated on every composable call site.
- **Bounded image cache** — Coil's `MemoryCache` is explicitly capped at 10% of available heap instead of the platform default.
- **Deferred/lazy service construction** — Spotify, AI, and lyrics HTTP clients are only constructed on first real use instead of eagerly at app startup (`createdAtStart` audited and removed where unnecessary).
- **Off-main-thread database access** — all Room repository operations run on `Dispatchers.IO`.
- **Reduced unnecessary recomposition** — the shared `PlayerSession` adapter applies targeted `distinctUntilChanged()` filtering so unrelated `ControlState` changes (e.g. a volume drag) don't force a shuffle/repeat recomputation, and `TimeLine` fields that rarely change are isolated from the 10×/second position tick with `derivedStateOf` in the Now Playing screens.
- **Fixed a Koin-singleton ViewModel leak** that caused a cumulative out-of-memory condition after repeated app open/close cycles in production, via an explicit `forceClear()` lifecycle hook.
- **Throttled background integrations** — Discord Rich Presence updates are rate-limited instead of firing on every state tick.
- **Scrobbling moved off the playback thread** — on Android, `maybeScrobble()` used to run on the same `Dispatchers.Main` scope ExoPlayer's playback looper uses; on Desktop it ran on VLC's own single-threaded player scope. Both now force the Last.fm/ListenBrainz network call onto `Dispatchers.IO`, so a slow scrobble request can no longer contend with the thread actually driving playback.
- **Sentry breadcrumb batching** — the crossfade audit log's highest-frequency internal events (buffering-progress and periodic playback-position heartbeats, which could otherwise fire hundreds of times per track) are no longer forwarded to Sentry as breadcrumbs, so the events that actually matter for diagnosing a broken crossfade don't get pushed out of the trail.
- **Local Mix parity fix on Android** — the "endless queue" auto-radio feature used to ignore what kind of queue it was extending, so a Local Mix or local playlist running out on Android could get silently replaced by an unrelated YouTube radio. Android now shares Desktop's guard: endless queue only kicks in for actual YouTube-sourced queues, never local ones.

**New in v2.3 (Desktop / low-end PCs):**
- **Hardware acceleration on Windows** — previous versions forced CPU (software) rendering on every Windows PC to avoid a blank-window bug on some GPUs. Now Wavora reads the graphics card from the Windows registry before opening the window (< 5 ms, no external process) and uses Direct3D when it is safe (real GPU with a driver from 2018 or newer, not a remote/virtual session). After opening, it looks for the brand dot in the title bar to confirm the window is really visible and positioned correctly (it ignores points covered by another window, and needs three failed readings in a row); if not, it shows a native notice and the next launch goes back to compatibility mode. If a hardware-accelerated launch crashes or hangs before being confirmed, the next launch also falls back automatically; closing Wavora normally does not count as a failure. The fallback is not permanent: acceleration is tried again after a Wavora update or a graphics card/driver change. Settings › Performance (PC) lets you pick Automatic / On / Off.
- **Diagnostic logging only on demand** — the session log used to receive every Debug line, written and flushed to disk one by one from the calling thread (UI and VLC threads included), plus a per-thread CPU sampler every 5 s and a full process census every 5 s during the first 2 minutes. Now, by default, only Warn/Error lines are logged, written by a single background thread with buffering (errors are flushed immediately so crashes keep their stack trace), old logs are pruned (last 10 files, max 14 days), and the samplers only run in **Diagnostic mode**. The Android session log is also written asynchronously now.
- **No `runBlocking` on the VLC thread at track changes** — the endless-queue and explicit-content settings are read from an in-memory copy seeded at startup and kept in sync, instead of blocking the player thread on DataStore.
- **Lighter splash** — the splash halos skip the `blur()` when rendering on the CPU and all splash animations are read in the draw phase (no recomposition per frame).
- **JVM memory flags** — `G1PeriodicGCInterval` returns unused memory to the OS while the app idles, `Min/MaxHeapFreeRatio` keeps the heap from staying inflated after a peak, and `UseStringDeduplication` shares repeated strings. No hard `-Xmx` cap (to avoid OutOfMemory risks).

## Accessibility

- `contentDescription` labels are set on interactive and image-only elements across the shared UI (buttons, artwork, playback controls) so screen readers (TalkBack on Android, VoiceOver on macOS) can announce them correctly.
- The app is localized into **25+ languages** (see `composeApp/src/commonMain/composeResources/values-*`), with per-language string resources kept in sync as part of ongoing maintenance, so accessibility tooling and translated content ship together.
- Theming respects the OS-level light/dark mode preference.
- Haptic feedback provides a non-visual confirmation channel for every playback control on Android.

## Privacy

- **No analytics or telemetry are collected by the app itself.**
- Crash reporting is powered by [Sentry](https://sentry.io) and is **opt-out at the build level**: the `crashlytics-empty` module is a drop-in, no-op replacement for the Sentry-backed `crashlytics` module, for anyone who wants a build with zero outbound diagnostic traffic.
- Login to YouTube, Discord, or Spotify is entirely **cookie/token-based and local** — Wavora does not run its own OAuth backend or proxy your credentials through a third-party server.
- HTTP/SOCKS5 **proxy support** (with authentication) is available for users on restricted or monitored networks.
- An optional **Piped instance** can be configured as an alternative source for streaming data, for users who prefer not to hit YouTube's endpoints directly.
- Contribution to the community lyrics database is **strictly opt-in** and disabled by default.
- The self-hosted lyrics backend (Cloudflare Workers) only receives lyrics-related requests (fetch/vote/contribute) — it is a separate project from the app itself and does not proxy general YouTube Music traffic.

## Roadmap

Sourced directly from `// TODO` markers currently present in the codebase, plus features already planned for upcoming versions — nothing here is invented:

- **Shuffle order persistence** — the shuffle-order logic (`core/media/media3/.../BetterShuffleOrder.kt`) has known rough edges: "play next" ordering doesn't currently survive an unshuffle operation, and the underlying algorithm is flagged internally for a cleaner rewrite.
- **Discord Gateway connection-wait strategy** — the Discord Rich Presence WebSocket client (`core/service/kizzy`) currently uses a workaround while waiting for the socket to report as connected to the user's account; a more robust wait strategy is planned.
- **JVM (Desktop) loudness enhancer** — desktop playback normalization currently mirrors Android's behavior at the application level; a native VLC-side loudness enhancer is a known gap, noted directly in `JvmMediaPlayerHandlerImpl.kt`.
- **Desktop UI extension hook** — a platform-specific UI extension point on the JVM target (`UIExt.jvm.kt`) is currently a stub, reserved for a future desktop-specific enhancement.
- **Windows media overlay (SMTC)** — showing the current song with cover art in the Windows volume/lock-screen media panel needs the WinRT `SystemMediaTransportControls` API; v2.3 ships the keyboard media keys, the full panel is planned.
- **Local music files** — playing audio files from your own folders (MP3/FLAC/…) is planned; it needs a dedicated playback path and database changes, so it was not rushed into v2.3.

## Credits

Wavora is built on top of [**SimpMusic**](https://github.com/maxrave-dev/SimpMusic) by **maxrave-dev**, licensed under GPL-3.0 — the original Android YouTube Music client this project's playback pipeline, data layer, and general architecture trace back to.

Wavora would not be possible without the following open-source projects: **Jetpack Compose** & **Compose Multiplatform**, **Media3/ExoPlayer**, **VLC** & **vlcj**, **Koin**, **Ktor**, **Room**, **Coil**, **NewPipeExtractor**, **BravePipeExtractor**, **PipePipeExtractor**, **Kizzy**, **Sentry**, **Kermit**, **Haze**, **Compottie**, **KCEF** & **compose-webview-multiplatform** (embedded Chromium browser for YouTube login on Windows), and every other library listed under **Settings → Third-party libraries** inside the app itself, powered by AboutLibraries.

## License

Wavora is licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE) for the full text.

---
---

<div align="center">
  <sub id="-wavora-en-español">🇪🇸 Español</sub>
</div>

## Presentación

Wavora es un reproductor de música que transmite directamente desde YouTube Music — sin publicidad, sin suscripción, y sin necesidad de cuenta para empezar a escuchar. Funciona de forma nativa en **Android**, **Windows**, **macOS** y **Linux** desde una única base de código en Kotlin Multiplatform, compartiendo prácticamente toda la lógica de negocio, la capa de datos y la interfaz entre cada plataforma.

La filosofía del proyecto es simple: **un solo cerebro compartido, nativo en todos lados.** En lugar de un wrapper web o un puente Java-a-JS, el motor de reproducción, la base de datos, la capa de red y más de 20 pantallas completas hechas en Compose son *el mismo código Kotlin* corriendo sobre ExoPlayer/Media3 en Android y sobre libVLC en escritorio — con solo los bordes específicos de cada plataforma (`expect`/`actual`) escritos por separado cuando es estrictamente necesario.

El objetivo de Wavora no es ser "otro wrapper más de YouTube Music". Existe para impulsar una alternativa autoalojada y guiada por la comunidad frente al streaming pago: crossfade real con mezcla estilo DJ, un ecosistema de letras sincronizadas con traducción por IA, una app de escritorio genuinamente nativa (no Electron), y una base de código que se audita y endurece de forma continua en vez de quedar abandonada.

## ¿Por qué Wavora?

**El problema:** la mayoría de los clientes "gratuitos de YouTube Music" son o bien exclusivos de Android, forks mal mantenidos que se rompen cada pocos meses, o wrappers de Electron en escritorio que consumen gigabytes de RAM solo para reproducir un MP3.

**Qué hace Wavora distinto:**

- **Genuinamente nativo en cada plataforma.** La build de escritorio no es un navegador metido en una caja — es una aplicación de Compose Desktop respaldada por libVLC a través de JNA/vlcj, con una bandeja del sistema real, una ventana de miniplayer flotante siempre-encima, e integraciones nativas del sistema operativo (Now Playing Center en macOS, manejador de protocolo `wavora://` para deep links en Windows). La única excepción deliberada: en Windows, al iniciar sesión en YouTube Music se abre un navegador Chromium real embebido (vía [KCEF](https://github.com/DatL4g/KCEF)), cargado solo cuando hace falta, únicamente para capturar la cookie de sesión — se libera apenas el login es exitoso, así que no queda un motor tipo Electron corriendo en segundo plano.
- **Un motor de crossfade real**, no un simple fundido de entrada/salida — curvas de volumen de potencia constante, un Modo DJ opcional con barrido de filtro biquad, y AutoMix consciente del BPM/tonalidad, implementado en paralelo tanto en el backend de ExoPlayer (Android) como en el de VLC (Escritorio).
- **Un ecosistema de letras comunitario** con su propio backend en Cloudflare Workers, traducción impulsada por IA, y un sistema de votación — en lugar de depender de un único proveedor externo.
- **Sin telemetría por defecto**, una variante de build sin Sentry (`crashlytics-empty`) para no enviar ningún reporte de errores, soporte de proxy, y una instancia Piped como alternativa en redes restringidas.
- **Una base de código que se sigue endureciendo activamente**, no solo se le agregan funciones: fugas de memoria, condiciones de carrera, acceso a la base de datos desde el hilo principal, y el rendimiento de arranque fueron encontrados y corregidos de forma sistemática (ver [Novedades respecto a SimpMusic](#novedades-respecto-a-simpmusic)).

## Funcionalidades

### 🆕 Agregado recientemente
- **Escuchar juntos** — desde la barra del inicio o Ajustes, creá una sala o unite con un código o un enlace de invitación (para copiar o compartir); el anfitrión controla la reproducción de todos (los invitados pueden sugerir canciones o pedir ser anfitrión, y el anfitrión puede pasar la sala, expulsar miembros o cerrarla). Los miembros se ven con avatar y una corona para el anfitrión, un aviso permite aceptar solicitudes de ingreso desde cualquier pantalla, y las salas se reconectan solas si se corta la conexión. Usa el servidor comunitario gratuito que comparten Metrolist y SimpMusic (de terceros, sin garantía de disponibilidad)
- **Playlists** — aviso al agregar una canción repetida, "Quitar duplicadas" y exportar como CSV (se puede volver a importar)
- **Compartir playlists** con un enlace (sin servidor); se abre en Android o se pega en Importar playlist en PC
- **Importar playlists** desde un CSV de Exportify (Spotify) o una lista pegada "Artista - Título"
- **Letras** — ajuste de sincronización por letra, romanización (coreano, kana japonés, cirílico, griego) y compartir versos como imagen
- **Cola y radio** — guardar la cola como playlist, ocultar artistas de la radio ("No me interesa este artista", reversible en Ajustes) y bajada gradual de volumen al terminar el temporizador de sueño
- **Descargas** — las descargas fallidas ofrecen un botón Reintentar
- **Notificaciones** — un círculo rojo con la cantidad de novedades sin leer en la campana (avisos de Wavora y nuevos lanzamientos de artistas seguidos) que desaparece al abrirla; los avisos también llegan como notificación del sistema (Android, Windows), una sola vez y en el idioma de la app
- **Pantalla de inicio** — botón de apoyo y un recordatorio ocasional (cada 10 aperturas o 3 horas de uso, máximo una vez por día); Historial, Mix local y Ajustes pasaron a un menú
- **Escritorio** — "Iniciar con Windows" (minimizada en la bandeja), menú con clic derecho en canciones, Espacio para pausar y flechas para cambiar de tema, barra lateral de playlists en ventanas anchas, elección de salida de audio
- **Idiomas** — textos nuevos traducidos a portugués, francés, alemán, italiano, ruso, turco, japonés, coreano, chino e indonesio
- **Ajustes** reorganizados por tema (apariencia, reproducción, letras, social, integraciones, datos, avanzado) y con buscador, acceso al Mix local en la pantalla sin conexión, más textos traducidos y botones con descripción
- **Arreglos** — pausa en Android al terminar un crossfade; canciones descargadas a medias tratadas como completas; descargas que fallaban; cierre de la app en Android mientras cargaba una canción; la bienvenida y el pedido de estrella que se repetían tras actualizar

### 🎵 Reproducción
- Reproducí cualquier canción, álbum, playlist o podcast de YouTube Music
- Reproducción en segundo plano con notificación persistente de sesión de medios (Android) y bandeja del sistema (Escritorio)
- **Crossfade** entre canciones, configurable de 1 a 30 segundos o totalmente automático
  - **Modo DJ** — barrido de filtro biquad pasa-bajos/pasa-altos superpuesto al fundido de volumen
  - **AutoMix** — lee metadatos de BPM/tonalidad para ajustar la duración del crossfade y mezclar el tempo
- Precarga de la siguiente canción para transiciones estilo "sin cortes"
- Repetir (desactivado / una / todas), aleatorio, y cola infinita (radio automática al terminar la cola)
- Timer de sueño (minutos fijos o "al terminar la canción actual")
- Omitir silencios y SponsorBlock (salteo automático de segmentos de patrocinadores en videos musicales)
- **Android**: interruptor opcional para seguir sonando aunque otra app reproduzca audio (ignora la pérdida de audio focus transitoria o permanente) — para cuando Instagram, un juego u otra app le pide el audio focus al sistema y no querés que Wavora se pause
- **Android**: soporte de **Google Cast (Chromecast)** — transmití a cualquier TV o parlante compatible, con cambio automático entre reproducción local y remota, y crossfade desactivado mientras transmitís
- Normalización de volumen entre canciones
- **Escritorio**: ecualizador gráfico de 10 bandas (60 Hz–16 kHz) con preamplificación, 9 presets propios (Bass/Vocal/Treble Boost, V-Shape, Podcast, Rock, Pop, Electronic, Acoustic), dos ranuras "Custom" editables por el usuario, y un botón de restablecer — todo persistido entre reinicios
- **Android**: ecualizador gráfico integrado que usa el motor de efectos de audio nativo del propio dispositivo — bandas, presets y comportamiento del preamp son los que exponga el fabricante/chip de audio del teléfono (vía `android.media.audiofx.Equalizer`), aplicado a la mezcla de salida de audio global para que siga funcionando sin cortes durante las transiciones de crossfade con dos reproductores simultáneos; mismas dos ranuras "Custom" editables y botón de restablecer que en Escritorio, persistido entre reinicios
- Niveles de calidad de audio/video seleccionables
- Descargas offline de canciones, videos, álbumes completos y playlists completas, con un interruptor de "solo audio en pistas con video"
- El estado de reproducción (canción, cola, aleatorio/repetir) se restaura entre reinicios de la app

### 🎤 Letras
- **Letras comunitarias de Wavora** — letras sincronizadas servidas por el propio backend de Wavora en Cloudflare Workers, con un flujo opcional de "ayudar a construir la base de datos"
- **LRCLIB** y **BetterLyrics** como proveedores adicionales de respaldo, abiertos
- Letras sincronizadas de **Spotify** vía la cookie `sp_dc` propia del usuario
- Subtítulos autogenerados de **YouTube** como último recurso
- **Traducción con IA** de cualquier conjunto de letras sincronizadas a cualquier idioma, vía OpenAI, Gemini, o un endpoint de modelo propio
- Resaltado palabra por palabra en letras sincronizadas enriquecidas, con búsqueda binaria de línea actual
- Votación (a favor/en contra) sobre letras originales y traducidas
- Vista de letras en pantalla completa con fondo difuminado; las letras se cachean para acceso sin conexión

### ❤️ Biblioteca
- Favoritos (canciones que te gustan), pistas descargadas, artistas seguidos
- Álbumes y playlists locales y sincronizados con YouTube — crear, editar, reordenar, eliminar
- Reproducidas recientemente, más reproducidas, y top de canciones/artistas/álbumes con filtro por rango de fechas (analíticas)
- Podcasts
- Sincronización bidireccional de música que te gusta y playlists con tu cuenta de YouTube Music
- "Mantener" sin conexión — cachear playlists de YouTube para navegarlas offline sin descargar cada pista

### 🔍 Búsqueda y descubrimiento
- Buscá canciones, álbumes, artistas, playlists, videos y podcasts, filtrable por tipo
- Historial de búsqueda mostrado como chips de acceso rápido
- Sugerencias de búsqueda de YouTube Music en tiempo real
- **Chips de género rápidos personalizables** en la pantalla principal — 10 por defecto (Pop, Rock, Reggaetón, Hip-Hop/Rap, Cumbia, Trap, Rock Nacional, Electrónica, Indie, Salsa) traídos en vivo de la propia cuenta de YouTube Music del usuario (nunca fijos a mano), más "Todo"; se puede agregar o quitar cualquier género que tu cuenta realmente tenga desde un selector
- Explorador de estados de ánimo y géneros, recomendaciones personalizadas en la pantalla principal
- Radio estilo YouTube ("iniciar radio" desde cualquier canción)
- **Mix por género** — un botón "Mix" en cada pantalla de género/estado de ánimo que trae canciones reales de varias de las playlists curadas que YouTube Music muestra para esa categoría, pedidas en paralelo, mezcladas entre sí, y armadas en una sola cola lista para reproducir (Android y Escritorio)
- **Mix local** — un mix armado 100% en el dispositivo (sin red) a partir de tu propio historial de reproducción, que se mezcla con peso distinto cada vez que lo regenerás (ver "Cómo funciona el Mix local" más abajo). Tres modos: **Para vos**, **Para esta hora** y **Redescubrir**, más un botón de **Radio del mix**
- **Tu año en Wavora** — un resumen anual armado solo con tu historial local de escucha: minutos escuchados, reproducciones, canciones distintas, días con música, racha más larga, tu hora favorita para escuchar, canciones y artistas más escuchados (se abre desde Analíticas)

### 🤖 IA
- Traducción de letras impulsada por IA (OpenAI, Gemini, o un endpoint de modelo propio/autoalojado), configurable por proveedor con tu propia API key
- Metadatos de BPM/tonalidad aportados por la comunidad que alimentan el motor de crossfade AutoMix

### ☁ Integración en la nube y social
- Inicio de sesión con cuenta de **YouTube/Google** (basado en cookies, sin necesidad de registrar una app OAuth), con soporte multicuenta y subida del historial de escucha para mejores recomendaciones — en Android vía el WebView del sistema, en Windows vía un navegador Chromium embebido que se carga solo cuando hace falta y se libera apenas el login es exitoso
- **Discord Rich Presence** — mostrá la canción actual, el artista y el tiempo transcurrido en tu estado de Discord vía una conexión directa por WebSocket al Gateway (usa tu propio token de usuario, no un bot)
- **Integración con Spotify** — inicio de sesión con cookie `sp_dc` para letras sincronizadas y fondos animados de Spotify Canvas en la pantalla de reproducción
- **Scrobbling** a Last.fm y/o ListenBrainz (Android y Escritorio), con el umbral estándar de la industria (mínimo 30s, 50% escuchado o 4 minutos, lo que pase antes) y un link directo para crear cuenta de Last.fm si no tenés una

### 🎨 UI y personalización
- Sistema de diseño Material 3 (Expressive) con theming completo claro/oscuro que sigue al sistema operativo
- Efecto de blur/refracción Liquid Glass en versiones compatibles de Android
- Fondo animado y difuminado impulsado por la portada del álbum en la pantalla de reproducción
- Barra de navegación inferior translúcida y configurable
- Flujo de bienvenida (onboarding) animado de 3 páginas, mostrado una sola vez en el primer inicio
- Estados de carga tipo skeleton y estados de error con reintento en las pantallas de Artista/Álbum/Biblioteca/Playlist
- Feedback háptico en cada control de reproducción (Android)
- Idioma de la app y región de contenido configurables

### 📱 Plataforma
- **Android** — servicio en segundo plano con notificación de sesión de medios, widget de pantalla de inicio (Glance), flujos de inicio de sesión de Discord/Spotify/YouTube, soporte de **Google Cast (Chromecast)** — transmití a cualquier TV o parlante compatible, con cambio automático entre reproducción local y remota, y crossfade desactivado mientras transmitís
- **Android TV** — build separado (flavor y APK propios) con entrada en el launcher de Leanback y navegación por foco pensada para control remoto en toda la app
- **Escritorio (Windows / macOS / Linux)** — app de ventana independiente, miniplayer flotante y arrastrable, reproductor en pantalla completa, barra de título personalizada, scrollbars, reproducción basada en VLC (libVLC)
  - Now Playing Center + Remote Command Center en macOS (teclas multimedia, widget de pantalla de bloqueo)
  - Manejador de protocolo personalizado (`wavora://`) para deep links en Windows
  - **Teclas multimedia del teclado en Windows** (reproducir/pausar, siguiente, anterior, detener) que funcionan aunque Wavora esté minimizada o en la bandeja — usa la API estándar `RegisterHotKey`, no un hook de teclado
  - **Atajos de teclado configurables** (Ajustes › Rendimiento (PC) › Atajos de teclado: activarlos/desactivarlos, cambiar o quitar cada uno, restaurar los predeterminados). Por defecto: Ctrl+Alt+Espacio reproducir/pausar · Ctrl+Alt+→/← siguiente/anterior · Ctrl+Alt+↑/↓ volumen · Ctrl+Alt+L me gusta · Ctrl+Alt+M mini reproductor. Por defecto funcionan con una ventana de Wavora al frente, y todo atajo usa Ctrl/Alt (o F1–F12) para no interferir al escribir
  - **Atajos globales (Windows, desactivados por defecto)** — activá *Funcionar en cualquier ventana (global)* en el mismo diálogo para usar esos atajos desde cualquier ventana mientras Wavora esté abierta, incluso minimizada o en la bandeja. Usa `RegisterHotKey` (sin hook de teclado). Los atajos globales necesitan Ctrl o Alt, se rechazan las combinaciones reservadas por Windows o por la edición común (Ctrl+C, Alt+F4…) y, si otra app ya tiene una combinación, se marca en el diálogo en vez de quitársela
  - **Aceleración por hardware en Windows** (Automático / Activada / Desactivada) con vuelta automática al modo compatible — ver "Rendimiento" y "Solución de problemas (Windows)"
  - Integración con la bandeja del sistema
  - Inicio de sesión de YouTube Music en Windows vía un navegador Chromium embebido (KCEF) que se carga solo cuando hace falta, únicamente para capturar la cookie de sesión — no queda ningún motor de navegador corriendo en segundo plano después

### 💾 Datos
- Backup y restauración completos de biblioteca, playlists y configuración (exportación/importación en zip)
- Backups automáticos con frecuencia configurable (diaria / semanal / mensual)
- Gestión granular de caché: caché del reproductor, de miniaturas, de Canvas de letras, y de archivos descargados
- Compatible hacia atrás con bases de datos locales preexistentes de SimpMusic

### 🛡 Privacidad y red
- Sin analíticas ni telemetría por defecto
- Una variante de build separada (`crashlytics-empty`) que elimina por completo el reporte de errores de Sentry — para quienes quieran una build sin ningún tráfico de diagnóstico saliente
- Soporte de proxy HTTP/SOCKS5 con autenticación, para entornos de red restringidos
- Instancia opcional de **Piped** como fuente alternativa de datos de streaming
- La contribución a la base de datos comunitaria de letras es **estrictamente opcional** y está desactivada por defecto

### ⚙ Configuración
- Chequeo manual y automático de actualizaciones, con interruptor para el comportamiento de auto-chequeo al iniciar
- Ajuste opcional en Android para "mantener el servicio en segundo plano activo" y reducir interrupciones de reproducción por la optimización de batería del sistema
- Interruptores por función para crossfade, SponsorBlock, normalización, salteo de silencios, niveles de calidad, y más, todo dentro de Ajustes
- **Ajustes › Rendimiento (PC)**: aceleración por hardware, teclas multimedia, atajos de teclado y **Modo diagnóstico** (logs detallados solo cuando lo activás)

### Cómo funciona el Mix local
El Mix local mira tu propio historial local de reproducción (el mismo que ya
se usa para la vista "más reproducidas" de Biblioteca) de los últimos 60
días, ponderado por cuántas veces escuchaste cada canción (con un peso de
raíz cuadrada para que tu canción más repetida no acapare todo el mix), y
elige 25 con un sorteo aleatorio ponderado — así una regeneración completa
puede traer canciones distintas cada vez. Necesita al menos 10 canciones para
funcionar bien: si los últimos 60 días no alcanzan amplía a todo tu historial,
y si igual faltan completa con el contador de reproducciones de cada canción
(`song.totalPlayTime`, que se actualiza en cada reproducción aunque el
historial esté apagado), así el mix funciona desde el primer día.

Modos:
- **Para vos** — el mix ponderado de arriba.
- **Para esta hora** — lo que más escuchás a ±2 horas de la hora actual, según
  los últimos 120 días.
- **Redescubrir** — canciones que escuchabas mucho y no sonaron en los últimos
  60 días (sin relleno: si todavía no hay, lo dice).
- **Radio del mix** — arranca una radio de YouTube Music a partir de una
  canción del mix.

Desde la v2.3 el historial local de escuchas viene **activado por defecto**
(nunca sale del dispositivo). Si lo apagaste, la pantalla del Mix local ofrece
un botón para volver a activarlo. Además ahora también se registra la canción
que estaba sonando al cerrar la app. Es 100% local (sin ningún pedido de red,
sin servidor), así que sigue funcionando sin conexión y **persiste entre
actualizaciones de la app** — se arma desde la misma base de datos Room en el
dispositivo que ya usa Biblioteca, que las actualizaciones no borran.

## Novedades respecto a SimpMusic

Wavora comenzó como un fork de [**SimpMusic**](https://github.com/maxrave-dev/SimpMusic) — el cliente original de YouTube Music para Android al que este proyecto le debe sus bases de reproducción y capa de datos. Pero a lo largo del desarrollo, la base de código pasó por un ciclo sostenido de auditoría y reescritura en vez de un simple cambio de marca, y una parte importante de la app fue reescrita, reemplazada, o construida desde cero.

**Qué se heredó de SimpMusic:** el enfoque arquitectónico original (Compose + Media3 + Room + Koin + una capa de scraping de YouTube Music), el conjunto base de pantallas, y el concepto general de producto (streaming de YouTube Music sin publicidad, con descargas y biblioteca).

**Qué se reconstruyó para volverlo una app genuinamente multiplataforma:**
- Se agregó desde cero un **target completo de escritorio en Kotlin Multiplatform / Compose Multiplatform** — Windows, macOS y Linux, con un backend de reproducción basado en VLC (`core/media/media-jvm`) escrito en paralelo al backend de ExoPlayer/Media3 de Android (`core/media/media3`), detrás de una abstracción compartida `PlayerSession`/`PlayerController` para que el resto de la app (ViewModels, pantallas) hable con un único contrato de reproducción sin importar la plataforma.
- El **motor de crossfade** (curvas de volumen de potencia constante, barrido de filtro biquad del Modo DJ, y AutoMix consciente del BPM/tonalidad) se implementó dos veces, de forma independiente, una por cada reproductor nativo de cada plataforma.
- El **backend de letras** se migró de una API propia ya inactiva a un nuevo servicio en Cloudflare Workers (D1 + KV + Queues + un Durable Object), con una arquitectura limpia de registro de proveedores (`core/service/lyricsService`) para que las letras propias de Wavora, LRCLIB y BetterLyrics sean respaldos intercambiables en vez de llamadas hardcodeadas.
- El monolítico `SharedViewModel` de ~2000 líneas se dividió en ViewModels enfocados y con responsabilidad única (`PlayerViewModel`, `NowPlayingViewModel`, `AppViewModel`), coordinados por una fachada `SharedViewModel` delgada y retrocompatible, de modo que cada pantalla existente siguió funcionando sin cambios.
- Discord Rich Presence, la integración con Spotify, y el login de cuenta de YouTube incorporaron **flujos de configuración guiados, paso a paso, dentro de la app** (ayudantes para copiar cookies, diagnóstico de conexión) en lugar de requerir trabajo manual con las DevTools del navegador.
- Se agregó un **flujo de onboarding** construido desde cero, estados de carga tipo skeleton, estados de error con reintento, y una capa consistente de feedback háptico en toda la interfaz.
- Se sumaron un **widget de Android para la pantalla de inicio** (Glance) y una **ventana de miniplayer flotante en escritorio**, ambas superficies completamente nuevas que no existían antes.

**Qué se corrigió, endureció y optimizó:**
- Una fuga de memoria de producción en el grafo de ViewModels registrados como singleton en Koin (corregida con un hook de ciclo de vida explícito `forceClear()`)
- Múltiples crashes por claves duplicadas en `LazyColumn`/`LazyRow` en ambas plataformas
- Acceso a la base de datos movido fuera del hilo principal en todos los repositorios
- Una condición de carrera multiplataforma donde la siguiente canción de un crossfade podía arrancar ya pausada
- El tamaño del buffer de ExoPlayer se redujo a la mitad (llegaba a bufferear hasta ~800 s de audio en paralelo con 4 instancias de reproductor simultáneas)
- Se auditó y difirió/hizo perezoso el trabajo de arranque que no era necesario en el camino crítico
- Se consolidó la duplicación de tokens de tipografía y color en fuentes únicas de verdad
- Se agregaron índices de Room para columnas frecuentemente filtradas (`liked`, `downloadState`, `totalPlayTime`, `inLibrary`)

**Qué se agregó de cero, sin equivalente en SimpMusic:** toda la aplicación de escritorio, el pipeline de traducción de letras con IA, el sistema de votación de letras comunitarias, la integración de SponsorBlock, el backup/restauración con auto-backup programado, las analíticas de top canciones/artistas/álbumes con filtro por fecha, la configuración guiada de Discord/Spotify, y el manejador de protocolo de deep link `wavora://` en Windows.

Nada de esto busca desmerecer a SimpMusic — es la base sobre la que se construyó este proyecto, y sus decisiones arquitectónicas (Compose, Media3, Koin, Room) siguen siendo visibles en toda la app hoy. El objetivo de esta sección es simplemente ser transparente sobre cuánto avanzó la base de código desde el fork.

## Instalación

### Android
Descargá el `.apk` más reciente desde [Releases](https://github.com/Wavora-dev/Wavora/releases). Requiere **Android 8.0 (API 26) o superior**.

### Windows
1. Descargá `AppwavoraWindows.zip` desde [Releases](https://github.com/Wavora-dev/Wavora/releases) y descomprimilo.
2. Ejecutá `install-wavora.bat` y aceptá el permiso de administrador (una sola vez — hace falta para confiar en el certificado de la app).
3. De ahí en más Wavora se actualiza sola en segundo plano. Las librerías de VLC vienen incluidas, no hace falta instalar VLC aparte.

#### Solución de problemas (Windows)
- **Ventana en blanco o con fallas** — Wavora lo detecta y pasa sola a modo compatible. También podés forzarlo: ícono de la bandeja › *Reiniciar en modo compatible*, Ajustes › Rendimiento (PC) › Aceleración por hardware › Desactivada, o abrirla con `--software-render`.
- **Logs detallados para reportar un error** — activá Ajustes › Rendimiento (PC) › Modo diagnóstico y reiniciá (o abrila con `--diagnostics`, o con la variable `WAVORA_DIAGNOSTICS=1`). Los logs están en `%LOCALAPPDATA%\Wavora\logs`.
- **Las teclas multimedia van a otro reproductor** — si otra app (por ejemplo Spotify) ya registró una tecla, esa tecla queda para ella. Podés apagar las teclas multimedia de Wavora en Ajustes › Rendimiento (PC).
- **Un atajo global no hace nada** — si otra app o Windows ya tiene esa combinación (algunos drivers de video usan Ctrl+Alt+flechas), el atajo aparece marcado *En uso por otra app* en Ajustes › Rendimiento (PC) › Atajos de teclado. Elegí otra combinación. Los atajos globales solo funcionan mientras Wavora esté abierta (puede estar minimizada o en la bandeja).
- **Ventana cortada o más grande que la pantalla** — Wavora ajusta su ventana al área útil del monitor (sin la barra de tareas), también con escala de Windows mayor a 100 %, y la corrige después de abrir. Si igual pasa, mandá la línea `Ventana abierta:` del log (activá el Modo diagnóstico) junto con la resolución y la escala de tu pantalla.

### macOS
Descargá el `.dmg` desde [Releases](https://github.com/Wavora-dev/Wavora/releases). Requiere VLC instalado.

### Linux
Descargá el `.AppImage` desde [Releases](https://github.com/Wavora-dev/Wavora/releases), marcalo como ejecutable, y ejecutalo. Requiere VLC (`libvlc`) instalado en el sistema.

## Compilación

### Requisitos
- **JDK 21** (el toolchain de Gradle está fijado a la versión 21)
- **Android SDK** (`compileSdk 37`, `minSdk 26`, `targetSdk 36`) para el target de Android — se instala desde Android Studio
- **VLC** instalado localmente, para correr/probar el target de Escritorio
- El Gradle Wrapper ya está incluido (Gradle 9.5.1) — no hace falta instalar Gradle aparte

### Con Android Studio / IntelliJ IDEA
Abrí la raíz del proyecto — ambos IDEs detectan automáticamente la configuración de Gradle de Kotlin Multiplatform + Compose Multiplatform. Seleccioná la configuración de ejecución `androidApp` para Android, o corré la tarea Gradle `run` de `desktopApp` para Escritorio.

### Desde la línea de comandos

```bash
git clone https://github.com/Wavora-dev/Wavora
cd Wavora

# Una sola vez: descarga y prepara las librerías nativas de VLC para el target de escritorio
./gradlew :composeApp:vlcSetup --no-configuration-cache

# Android — APK debug/release
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:assembleRelease

# Escritorio — correr directamente
./gradlew :desktopApp:run

# Escritorio — instaladores nativos (por SO, ejecutar en el host correspondiente)
# Estos generan instaladores SIN FIRMAR y sin auto-update — sirven solo para
# una prueba local rápida.
./gradlew :desktopApp:packageMsi        # Windows
./gradlew :desktopApp:packageDmg        # macOS
./gradlew :desktopApp:packageAppImage   # Linux
```

> En Windows, usá `gradlew.bat` en vez de `./gradlew`.

> **Los releases oficiales** (firmados, con auto-update) los genera
> `.github/workflows/release.yml` usando Hydraulic Conveyor (`conveyor make
> site`), disparado al pushear un tag `vX.Y.Z`. Ver ese workflow para el
> pipeline completo — los comandos de arriba son solo para desarrollo local.

## Rendimiento

Optimizaciones reales, verificadas en el código, no promesas:

- **Buffer del reproductor reducido** — el buffer objetivo de ExoPlayer se redujo a la mitad tras detectar que hasta 4 instancias de reproductor simultáneas (crossfade + precarga) podían bufferear en paralelo hasta ~800 segundos de audio.
- **Tipografía cacheada** — `Typography` se calcula una sola vez a través de un `CompositionLocal` en lugar de recrearse en cada punto donde se la usa.
- **Caché de imágenes acotada** — el `MemoryCache` de Coil se limita explícitamente al 10% del heap disponible en lugar del valor por defecto de la plataforma.
- **Construcción diferida de servicios** — los clientes HTTP de Spotify, IA y letras se construyen recién en el primer uso real, en vez de al arrancar la app (`createdAtStart` auditado y removido donde no era necesario).
- **Acceso a la base de datos fuera del hilo principal** — todas las operaciones de los repositorios de Room corren en `Dispatchers.IO`.
- **Menos recomposiciones innecesarias** — el adaptador compartido `PlayerSession` aplica filtrado dirigido con `distinctUntilChanged()` para que cambios de `ControlState` no relacionados (por ejemplo, arrastrar el volumen) no fuercen un recálculo de shuffle/repeat, y los campos de `TimeLine` que casi no cambian se aíslan del tick de posición (10 veces por segundo) con `derivedStateOf` en las pantallas de reproducción.
- **Fuga de ViewModels singleton de Koin corregida** — causaba una condición acumulativa de falta de memoria tras ciclos repetidos de apertura/cierre de la app en producción, resuelta con un hook de ciclo de vida explícito `forceClear()`.
- **Integraciones en segundo plano limitadas** — las actualizaciones de Discord Rich Presence tienen un límite de frecuencia en vez de dispararse en cada tick de estado.
- **Scrobbling movido fuera del hilo de reproducción** — en Android, `maybeScrobble()` corría sobre el mismo scope `Dispatchers.Main` que usa el playback looper de ExoPlayer; en Escritorio corría sobre el scope de un único hilo dedicado a VLC. En ambos casos ahora la llamada de red a Last.fm/ListenBrainz se fuerza a `Dispatchers.IO`, así que un scrobble lento ya no puede competir con el hilo que efectivamente maneja la reproducción.
- **Batching de breadcrumbs de Sentry** — los eventos internos de mayor frecuencia del log de auditoría de crossfade (progreso de buffering y heartbeats periódicos de posición, que podían dispararse cientos de veces por canción) ya no se mandan como breadcrumb a Sentry, para que los eventos que sí importan para diagnosticar un crossfade roto no queden desplazados del trail.
- **Corrección de paridad del Mix Local en Android** — la función de "cola infinita" (radio automática) no distinguía qué tipo de cola estaba extendiendo, así que un Mix Local o una playlist local que se quedaba sin canciones en Android podía terminar reemplazada, sin pedirlo, por una radio de YouTube sin relación. Android ahora comparte el mismo resguardo que ya tenía Escritorio: la cola infinita solo actúa sobre colas realmente provenientes de YouTube, nunca sobre locales.

**Nuevo en v2.3 (Escritorio / PCs modestas):**
- **Aceleración por hardware en Windows** — las versiones anteriores forzaban el dibujado por CPU (software) en todas las PCs con Windows para evitar un bug de ventana en blanco en algunas placas de video. Ahora Wavora lee la placa de video desde el registro de Windows antes de abrir la ventana (< 5 ms, sin procesos externos) y usa Direct3D cuando es seguro (GPU real con driver de 2018 o más nuevo, sin escritorio remoto ni máquina virtual). Al abrir, busca el punto de la marca en la barra de título para confirmar que la ventana se ve de verdad y bien ubicada (ignora los puntos tapados por otra ventana y pide tres lecturas fallidas seguidas); si no, muestra un aviso nativo y el próximo arranque vuelve a modo compatible. Si un arranque con aceleración se cuelga o crashea antes de confirmarse, el siguiente también vuelve solo; cerrar Wavora de forma normal no cuenta como falla. El modo compatible no es permanente: la aceleración se vuelve a probar tras una actualización de Wavora o un cambio de placa de video o de driver. En Ajustes › Rendimiento (PC) se elige Automático / Activada / Desactivada.
- **Logs de diagnóstico solo cuando hacen falta** — antes el log de sesión recibía todas las líneas Debug, escritas y vaciadas a disco una por una desde el hilo que logueaba (incluidos el de la UI y el de VLC), más un muestreo de CPU por hilo cada 5 s y un censo de todos los procesos cada 5 s durante los primeros 2 minutos. Ahora, por defecto, solo se guardan Warn/Error, los escribe un único hilo de fondo con buffer (los errores se vacían al instante para que un crash conserve su stack trace), se borran los logs viejos (últimos 10 archivos, máximo 14 días) y los muestreos solo corren en **Modo diagnóstico**. En Android el log de sesión también se escribe en segundo plano.
- **Sin `runBlocking` en el hilo de VLC al cambiar de canción** — los ajustes de cola infinita y contenido explícito se leen de una copia en memoria que se carga al arrancar y se mantiene sincronizada, en vez de bloquear el hilo del reproductor esperando a DataStore.
- **Splash más liviano** — los halos del splash no usan `blur()` cuando se dibuja por CPU y todas sus animaciones se leen en la fase de dibujo (sin recomposición por frame).
- **Flags de memoria de la JVM** — `G1PeriodicGCInterval` devuelve al sistema la memoria que no se usa mientras la app está quieta, `Min/MaxHeapFreeRatio` evita que el heap quede inflado después de un pico, y `UseStringDeduplication` comparte textos repetidos. Sin tope duro de `-Xmx` (para no arriesgar errores de falta de memoria).

## Accesibilidad

- Se definieron etiquetas `contentDescription` en elementos interactivos y de solo imagen a lo largo de la interfaz compartida (botones, portadas, controles de reproducción) para que los lectores de pantalla (TalkBack en Android, VoiceOver en macOS) puedan anunciarlos correctamente.
- La app está traducida a **más de 25 idiomas** (ver `composeApp/src/commonMain/composeResources/values-*`), con los recursos de texto por idioma mantenidos al día como parte del mantenimiento continuo, para que las herramientas de accesibilidad y el contenido traducido avancen juntos.
- El theming respeta la preferencia de modo claro/oscuro del sistema operativo.
- El feedback háptico ofrece un canal de confirmación no visual para cada control de reproducción en Android.

## Privacidad

- **La app en sí no recolecta analíticas ni telemetría.**
- El reporte de errores funciona con [Sentry](https://sentry.io) y es **opcional a nivel de build**: el módulo `crashlytics-empty` es un reemplazo directo, sin operación, del módulo `crashlytics` respaldado por Sentry, para quien quiera una build sin ningún tráfico de diagnóstico saliente.
- El inicio de sesión en YouTube, Discord o Spotify es completamente **basado en cookies/tokens y local** — Wavora no corre su propio backend OAuth ni hace pasar tus credenciales por un servidor de terceros.
- Hay **soporte de proxy** HTTP/SOCKS5 (con autenticación) disponible para usuarios en redes restringidas o monitoreadas.
- Se puede configurar una **instancia de Piped** opcional como fuente alternativa de datos de streaming, para quienes prefieren no golpear directamente los endpoints de YouTube.
- La contribución a la base de datos comunitaria de letras es **estrictamente opcional** y está desactivada por defecto.
- El backend autoalojado de letras (Cloudflare Workers) solo recibe solicitudes relacionadas con letras (buscar/votar/contribuir) — es un proyecto separado de la app en sí y no hace de proxy del tráfico general de YouTube Music.

## Hoja de ruta

Extraída directamente de los marcadores `// TODO` presentes hoy en el código, más funciones ya planeadas para próximas versiones — nada de esto está inventado:

- **Persistencia del orden de aleatorio** — la lógica de orden aleatorio (`core/media/media3/.../BetterShuffleOrder.kt`) tiene bordes ásperos conocidos: el orden de "reproducir a continuación" actualmente no sobrevive a una operación de desactivar el aleatorio, y el algoritmo subyacente está marcado internamente para una reescritura más prolija.
- **Estrategia de espera de conexión al Gateway de Discord** — el cliente WebSocket de Discord Rich Presence (`core/service/kizzy`) usa actualmente una solución provisoria mientras espera a que el socket confirme estar conectado a la cuenta del usuario; se planea una estrategia de espera más robusta.
- **Loudness enhancer en JVM (Escritorio)** — la normalización de reproducción en escritorio actualmente replica el comportamiento de Android a nivel de aplicación; un loudness enhancer nativo del lado de VLC es una brecha conocida, señalada directamente en `JvmMediaPlayerHandlerImpl.kt`.
- **Punto de extensión de UI de Escritorio** — un punto de extensión de UI específico de la plataforma en el target JVM (`UIExt.jvm.kt`) es actualmente un stub, reservado para una futura mejora específica de escritorio.
- **Panel multimedia de Windows (SMTC)** — mostrar la canción actual con su portada en el panel de medios de Windows (volumen / pantalla de bloqueo) requiere la API WinRT `SystemMediaTransportControls`; la v2.3 trae las teclas multimedia del teclado, el panel completo queda planeado.
- **Archivos de música locales** — reproducir archivos de tus propias carpetas (MP3/FLAC/…) está planeado; necesita un camino de reproducción propio y cambios en la base de datos, así que no se apuró para la v2.3.

## Créditos

Wavora está construido sobre [**SimpMusic**](https://github.com/maxrave-dev/SimpMusic) de **maxrave-dev**, licenciado bajo GPL-3.0 — el cliente original de YouTube Music para Android del que este proyecto hereda su pipeline de reproducción, capa de datos, y arquitectura general.

Wavora no sería posible sin los siguientes proyectos de código abierto: **Jetpack Compose** y **Compose Multiplatform**, **Media3/ExoPlayer**, **VLC** y **vlcj**, **Koin**, **Ktor**, **Room**, **Coil**, **NewPipeExtractor**, **BravePipeExtractor**, **PipePipeExtractor**, **Kizzy**, **Sentry**, **Kermit**, **Haze**, **Compottie**, **KCEF** y **compose-webview-multiplatform** (navegador Chromium embebido para el login de YouTube en Windows), y todas las demás librerías listadas en **Ajustes → Librerías de terceros** dentro de la propia app, impulsado por AboutLibraries.

## Licencia

Wavora está licenciado bajo la **GNU General Public License v3.0**. Ver [LICENSE](LICENSE) para el texto completo.
