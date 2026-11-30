# IPTV Unlocked

An Android / Android TV player for **your own, legal M3U IPTV playlists**, with Chromecast support.
It is only a player: it ships no channels and no provider list.

| Home | Live TV |
|---|---|
| ![](docs/screenshots/1_home.png) | ![](docs/screenshots/2_live_tv.png) |
| **Movies** | **TV Shows** |
| ![](docs/screenshots/3_movies.png) | ![](docs/screenshots/4_series.png) |

*(Screenshots use generated sample artwork.)*

## Test builds on your phone / TV over Wi-Fi (same as MiGi / VinoFlow)

On the PC (Windows, Android Studio installed), from `iptv-player`:

1. `.\build-apk.ps1` — pulls the latest code of the branch and builds `%USERPROFILE%\IPTVUnlocked-apk\iptv-unlocked-vN.apk`.
2. `bash install-apk.sh` — finds the phone paired for wireless debugging (mDNS) and installs over the current
   version, data kept. Android TV: `TV=192.168.1.50 bash install-apk.sh` (Network debugging on the TV).
   First time with an APK built elsewhere (other signing key): save a backup, then `bash install-apk.sh --replace`.

## Features

**New in 1.6.0**: Stalker portals (MAC), provider lock with a code, one channel list for all providers with automatic
failover, guide matching (by name automatically, or by hand), search in the TV guide, multiview (2 or 4 channels),
night mode, maximum quality, sorting (A–Z, year, rating, recently added), backup & restore, diagnostics with a local
crash log, daily viewing limit per profile (parent PIN adds 30 min), viewing report, follow series with new-episode
alerts, trailers. Settings → Features: recommended features on, optional ones off (see `docs/FEATURE_GAP.md`).

- **Profiles** ("Qui regarde ?" at start-up, glassmorphism cards from the UI/UX Pro Max skill): up to 6 profiles plus
  a guest. Favorites, history, resume positions, language filter and the home switch are stored per profile, so the
  home rows reload instantly when switching. One-click switch from the profile pill in the header (floating menu).
  Gradient avatars (colour + initial or icon), optional 4-digit PIN (stored hashed), kids profiles that hide adult
  content (optionally only kids / family categories) and can't open the settings. The guest starts empty each time.
  Data saved before profiles existed belongs to the first profile.
  **Avatar library**: 93 illustrated characters in 11 categories (fun, cartoon, corporate, quirky, geek, sci-fi,
  fantasy, heroes, animation, detectives & comedy, horror & western), cut from the project's two avatar sheets into
  256 px circular WebP (`res/drawable-nodpi/av*.webp`, `tools/crop_avatars.py`), chosen in the profile editor.

- **Home page**: three big tiles side by side (Live TV, TV shows, Movies). Under each, 5 items: favorites completed by
  the last watched (live channels, distinct shows, films), or recent first. An iPhone-style switch at the bottom
  ("Favoris en priorité / Récents en priorité") chooses the order and is remembered. Radio, favorites, recordings and
  settings are in the header. TV shows can be added to favorites from their page.

- **M3U / M3U8 playlists** from a URL (e.g. `get.php?…&type=m3u_plus`) or a local file, or "Open with" on an `.m3u` file.
  Supports `tvg-id`, `tvg-name`, `tvg-logo`, `group-title`, `#EXTGRP`, and `#EXTVLCOPT` user-agent / referrer.
  Playlists are cached on the device and work offline; "Update all" re-downloads them.
- **Xtream Codes providers**: `get.php?username=…&password=…` links are downloaded with common player user-agents
  (many panels return an empty page to unknown apps). If the M3U export is empty or disabled, the app logs in through
  `player_api.php` instead (like most IPTV apps): live channels, radio, movies and series (episodes load when you
  open a show), with the TV guide from `xmltv.php`. Error messages never show your username / password.
- **Automatic sorting** into Live TV, Movies, TV Shows (grouped into show → season → episode from `S01E02` / `1x02` names) and Radio.
- **Channel logos that always show**:
  1. the playlist's `tvg-logo`;
  2. if it's missing or broken, a logo looked up by `tvg-id` or channel name in the open
     [iptv-org](https://github.com/iptv-org/api) channel database. A snapshot of the index (60k names, 590 KB)
     ships inside the APK and is refreshed online every week;
  3. the channel initials as the last fallback.

  After a playlist loads, every channel logo is downloaded in the background into a 512 MB disk cache
  (cache headers ignored), so lists render instantly and work offline. Progress shows in *Settings → Channel logos*.
- **TV guide (EPG)**: XMLTV (`.xml` or `.xml.gz`) auto-detected from the playlist header `url-tvg` / `x-tvg-url`,
  or entered manually. Shows the current programme with progress and "Up Next" in the preview panel and player.
- **Player** (Media3 / ExoPlayer): HLS, MPEG-TS, MP4, MKV, MP3/AAC radio. Retries extension-less URLs as HLS.
  Remote: OK = controls, ▲/▼ or CH+/CH− = zap, ◀/▶ = seek 10 s (movies). Live preview in the channel list.
- **Playback buffer 0–60 s** (*Settings → Playback buffer*, slider + presets): video loaded before a stream starts
  and after a stall; at least 15 s is kept loaded ahead while playing. A **buffer gauge** (seconds loaded ahead)
  shows in the player controls, while buffering and in the live preview; it turns red below 2 s.
- **Cache gauges** in Settings: logos & posters (512 MB image cache) and saved playlists / TV guides, with a button
  to clear the image cache (logos are downloaded again automatically).
- **Resume**: movies and episodes remember their position; "Continue Watching" on Home, "Resume S2 E4" on shows.
- **Language filter** (All / FR / EN / ES / IT / DE / PT…) in Live TV, Radio, Movies and TV Shows, detected from the
  provider's categories and names (`FR| SPORTS`, `[IT] …`, `UK: …`, `VOSTFR`, `ESPAÑA`…). Multi-select, remembered.
- **Duplicate films merged**: entries of the same film in other languages / qualities ("FR| Havoc (2025) 4K",
  "EN - Havoc 2025 FHD", "Havoc (2025) MULTI x265") show as one film; its versions are listed as buttons
  (`FR · 4K`, `VOSTFR · FHD`, `MULTI · FHD · HEVC`). The default version follows the language filter (or the device
  language), then quality, preferring non-HEVC. Same title with different years (remakes) stays separate.
- **Movie & series details from the provider**: when a playlist is added or updated, the app asks the Xtream panel
  for the details of a few movies / series (`get_vod_info`, `get_series_info`). If the provider fills them, the
  Movies and TV Shows screens show the plot, genre, rating, duration, director, cast and backdrop (cached on the
  device for 30 days); if it doesn't, nothing extra is shown. Settings shows "Movie & series info" on such playlists.
- **Recently watched**: the last 100 movies / episodes are remembered (survives restarts and playlist updates).
  Movies opens on "Recently watched", TV Shows shows a "Recently watched" row and opens on your last show.
- **Search per section**: the search field (and voice search) only searches the section you are in: Live TV,
  Radio, Movies or TV Shows.
- **Favorites / Watchlist**, side navigation rail, D-pad focus glow.
- **Chromecast**: the Cast button sends the current stream to a Chromecast / Google TV using Google's Default Media
  Receiver. Xtream-style `/live/…/123.ts` links are sent as `.m3u8`, because Chromecast can't play raw MPEG-TS.
  Streams that need a custom user-agent / referrer, or that only exist as TS, may not cast.
- **Chromecast compatibility check** (on by default): before casting a movie / episode the app reads the video
  format (file header, or the local player if it was already playing). If the Chromecast can't decode it
  (H.265/HEVC on a non-Ultra Chromecast, H.264 10-bit, 4K on a 1080p model, DivX/Xvid, MPEG-2, AV1, audio-only
  speaker), which gives **sound with a black screen**, it offers: *Play on this device*, *Try HLS version*,
  *Cast anyway*, *Cancel*, *Mirror the screen*, and **the other versions of the film** (another language / quality
  often uses a codec the Chromecast can read). *Mirror the screen* (also in the player's top bar) stops casting, plays
  full screen on the device and opens Android's "Cast screen" settings. Settings → Chromecast: check on/off, "my Chromecast plays HEVC/4K" (Auto/Yes/No),
  movies as HLS (experimental, needs a provider that converts), live channels as HLS.
- **DNS for the app** (Settings → Network): Automatic, Cloudflare, Google, Quad9, OpenDNS or a custom
  DNS-over-HTTPS URL, applied to every request of the app (playlists, API, guide, logos and video streams, through a
  single OkHttp client). Falls back to the network DNS if the chosen one is unreachable. "Test DNS speed" compares them
  on your own provider (resolution time, time to first data, Mbit/s). A DNS doesn't raise the connection speed; it helps
  when the ISP's DNS is slow or doesn't resolve the provider. A Chromecast keeps its own DNS.
- **Replay (catch-up)** on channels that offer it (Xtream `tv_archive` / timeshift, M3U `catchup`, `catchup-days`,
  `catchup-source` with `default`, `append`, `shift`, `flussonic`): pick a day and a past programme from the TV guide,
  **Start over** the programme on air, or go back 15 min … 6 h when there is no guide. The guide keeps 7 days of past
  programmes for these channels.
- **Recordings**: record now (until the end of the programme, 30 min, 1 h, 2 h, or until stopped, 6 h max) from the
  player or the channel panel, or schedule an upcoming programme from "Up Next" (1 min early, 5 min after). Runs as a
  foreground service with a notification and a Stop button, reconnects after network drops, records MPEG-TS directly
  and HLS segment by segment, survives reboots. Files go to the app's Movies folder; the Recordings screen plays,
  stops, cancels and deletes them. Allow "Alarms & reminders" so scheduled recordings start on time.
- **Features panel** (Settings → Features): every optional feature (sections, recordings, replay, TV guide, live
  preview, logo lookup / pre-download, movie details, merged films, recently watched, language filter, Chromecast,
  voice search, gauges) can be switched off; a disabled feature is hidden and does no background work.
- **Loading gauges** on every screen: playlist download (MB and %), provider API steps, TV guide download / reading,
  logo caching (count and %).
- Runs on phones, tablets and Android TV (leanback launcher + banner), Android 7.0+.

## Release status

v1.2.0 is the reference version for the ports: Android 16 (API 36), store signing + AAB, MediaSession (media keys,
Assistant, background radio), French / English UI from `i18n/catalog.json`, About & privacy screen.
See `docs/STORE_READINESS.md` (store checklist) and `docs/PORTING.md` (iOS, tvOS, Samsung, LG, Fire TV).

## Install

Download `app-release.apk` (from the GitHub Actions artifact **nova-iptv-apk**, or build it) and sideload it:

- **Android TV / Google TV**: enable *Settings → Device preferences → Security → Unknown sources* for your file
  manager or the "Downloader" app, then open the APK. Or from a PC: `adb connect <tv-ip>` then `adb install app-release.apk`.
- **Phone**: open the APK and allow "Install unknown apps" for your browser / file manager.

The release APK is signed with the Android debug key so it installs directly. Use your own keystore before
publishing it anywhere.

## Build

Requires JDK 17+ and the Android SDK (platform 35).

```bash
cd iptv-player
./gradlew assembleRelease          # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # parser tests + screenshot tests (app/build/outputs/roborazzi/)
python3 tools/build_logo_index.py <iptv-org api checkout>   # refresh the bundled logo index
```

## Design

**IPTV Design System v1.0** (tokens in `ui/theme/Theme.kt`, `Nova` and `Radius`), applied by the shared components:

| Token / component | Value |
|---|---|
| Main background (OLED) | `#07090D`, subtle radial `#0E1622` in the centre (`Nova.backgroundBrush`) |
| Glass surface | white 6 % + 1 px border white 12 % (`Nova.Glass`, `Nova.GlassBorder`, `Modifier.glass`) — Android can't blur what is behind, so the frost is suggested by translucency and a top sheen |
| Focus accent (10-foot UI) | `#2FE0D0`, 2 px border + 24 px glow at 35 % + scale 1.03 (`Modifier.focusGlow`, `FocusSurface`) |
| Typography | Inter; titles 700 `#FFFFFF`, subtitles 400 `#94A3B8` |
| Radii | main cards 20, profile cards 18, CTA buttons 12, pills & toggle fully rounded |
| Toggle | iOS-style 56 × 32 (`NovaSwitch`), active track `#2FE0D0` with glow; home sort mode saved per profile |
| Profiles | Alex, Léa, Léo, Emma (kids, badge `#F59E0B`), Invité — each with its own favorites, history, resume positions and home sort mode |

Built with the [UI/UX Pro Max](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) skill (dark OLED + glassmorphism
styles, UX rules: visible focus, 4.5:1 contrast, no focus traps). `ScreenshotTest.designKit` renders the component board
from the real components.

Not implemented yet: weather in the header (needs a weather API key), photo avatars from the device.

## Code map

```
data/      M3uParser, PlaylistRepository (DataStore + cache), LogoDirectory (iptv-org), EpgRepository (XMLTV),
           SeriesGrouper / Titles, Http
playback/  PlaybackManager (ExoPlayer <-> CastPlayer hand-off), CastOptionsProvider
ui/        AppViewModel (typed routes), theme/, components/, screens/ (Home, Channels, Movies, Series, Player, Settings)
```

## Credits

- Inter font (SIL Open Font License) by Rasmus Andersson.
- Channel logo index built from the [iptv-org](https://github.com/iptv-org/database) open database. Logos themselves
  are not bundled; they are downloaded from their original URLs and remain the property of their owners.
