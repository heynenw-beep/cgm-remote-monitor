# Porting guide — iOS, iPadOS, tvOS, Samsung Tizen, LG webOS, Fire TV

The Android app is the **reference version**. Everything that is not platform code is kept in neutral files so the
other platforms reuse it as is. Port only once the Android version is validated.

## 1. Shared resources (copy as is)

| What | File | Use on other platforms |
|---|---|---|
| UI texts (14 languages) | `i18n/catalog.json` (FR/EN) + `i18n/<lang>.json` (es pt de it nl pl tr ru ar zh hi ja; Arabic = RTL) — key = source text, `{0}`, `{1}` placeholders | iOS/tvOS: generate `Localizable.xcstrings`; web TVs: load the JSON directly |
| Brand (IPTV Unlocked) | `design/brand/logo_source.jpg` + `tools/build_brand.py` → symbol, wordmark, icons, TV banner, store icon / feature graphic (`design/brand/store/`) | iOS AppIcon set, tvOS layered icon + top shelf, Tizen/webOS icons from the same script |
| Design tokens | `design/tokens.json` | SwiftUI `Color`/`CGFloat` constants; CSS variables for Tizen / webOS |
| Avatars | `app/src/main/res/drawable-nodpi/av*.webp` (93, 256 px, transparent circles) + categories in `data/AvatarLibrary.kt` | Asset catalog (iOS 14+ reads WebP) / web `<img>` |
| Font | `app/src/main/res/font/inter_*.ttf` (SIL OFL) | Bundle the same files |
| Logo index | `app/src/main/assets/logo_index.tsv.gz` (+ `tools/build_logo_index.py`) | Same lookup rules (§3) |
| Test fixtures | `app/src/test/...` (M3U samples, fake Xtream panel, catch-up URLs) | Port the same cases as unit tests |
| Store texts | `docs/PRIVACY.md`, `docs/STORE_READINESS.md` | Same privacy policy on every store |

## 2. Recommended architecture

- **Shared core in Kotlin Multiplatform** (`shared/`): everything under `data/` + playback rules. Android-only pieces to
  replace: OkHttp → Ktor client, `org.json` / `android.util.JsonReader` → kotlinx.serialization, `android.util.Xml` →
  xmlutil (XMLTV), DataStore Preferences → DataStore KMP (same keys, §4), `java.text.Normalizer` → expect/actual.
- **iPhone / iPad UI**: Compose Multiplatform (stable on iOS) reusing `ui/` screens; tvOS: **SwiftUI** on the shared core
  (no official Compose tvOS).
- **Samsung Tizen / LG webOS**: one TypeScript web app (two packagings) re-implementing `data/` rules with the same
  fixtures, styled from `tokens.json`, texts from `catalog.json`.

## 3. Functional rules (identical on every platform)

- **M3U**: `#EXTM3U url-tvg|x-tvg-url`, `#EXTINF` attributes `tvg-id`, `tvg-name`, `tvg-logo`, `group-title`,
  `catchup`, `catchup-days`, `catchup-source`, `#EXTGRP`, `#EXTVLCOPT:http-user-agent|http-referrer`; commas inside
  quotes; BOM / CRLF. Classification: radio → series (`/series/`, group words) → movies (`/movie/`, group words, file
  extensions) → live (`data/M3uParser.kt`).
- **Xtream Codes**: try `get.php` with user agents in this order: VLC, okhttp, browser, app; if empty / not M3U, use
  `player_api.php` (`get_live_categories`, `get_live_streams`, `get_vod_*`, `get_series*`, `get_series_info`,
  `get_vod_info`, `xmltv.php`). Live `…/live/u/p/id.ts`, movie `…/movie/u/p/id.ext`, episode `…/series/u/p/id.ext`.
  Error messages never contain credentials (`redactCredentials`).
- **Replay**: Xtream `…/timeshift/u/p/{minutes}/{yyyy-MM-dd:HH-mm in provider time zone}/{id}.ts`; M3U templates
  `{utc} {lutc} {start} {end} {duration} {offset} {Y}{m}{d}{H}{M}{S} ${…} {utc:fmt}`, types `default`, `append`, `shift`,
  `flussonic` (`data/Catchup.kt`). Guide keeps 7 days back for replay channels.
- **Languages**: category / name prefixes (`FR|`, `[IT]`, `UK:`…), full words anywhere (`VOSTFR`, `ITALIA`…), 2–3
  letter codes only when written in capitals (`data/Languages.kt`).
- **Films**: same title + year = one film; versions labelled `language · quality · codec`; default version = preferred
  language, then quality, then non-HEVC (`data/Movies.kt`). Series grouped by `SxxEyy` / `NxNN` (`data/Series.kt`).
- **Profiles**: up to 6 + guest; per profile: `favorites`, `history` (100), `progress`, `last_played`, `languages`,
  `home_recent_first`; default profile keeps unprefixed keys, others `p_<id>_<name>`; guest wiped when selected; PIN =
  SHA-256(`nova:<id>:<pin>`); kids filter regexes (`data/Profiles.kt`).
- **Home**: 3 tiles; 5 items per tile = favorites + recent (or reverse), filled with suggestions.
- **Chromecast compatibility**: rules of `playback/CastCompat.kt` (HEVC needs Ultra / Google TV / TV, H.264 10-bit and
  DivX/MPEG-2 never, DTS → no sound, AC3 → TV dependent); live `.ts` sent as `.m3u8`.
- **Buffer**: start buffer 0–60 s, keep ≥ 15 s ahead.
- **Features**: same switch list (`data/Features.kt`) in one list; each feature is on or off by default (`onByDefault`);
  stored as `disabled_features` (default-on features switched off) + `enabled_extras` (default-off features switched on). A platform
  that can't do a feature hides it (§5).
- **Player options**: one "Options" button opens a panel (audio, subtitles + size, picture format; optional: speed, sleep
  timer, stream info, external player, PiP) instead of many buttons; ±10 s buttons replace channel skip for movies,
  episodes and replays; next episode after a 10 s countdown; "still watching?" after 3 h without input
  (`playback/PlayerExtras.kt`).
- **Stalker portal**: source `stalker:<portal>#<MAC>`; handshake → get_profile → itv get_genres / get_all_channels;
  channel URL `stalker://<portal>#<MAC>/<cmd>` resolved with create_link just before playing (`data/Stalker.kt`).
- **Merged providers**: same channel = same tvg-id, else same normalised name (`ProviderMerge.normName`); first
  provider shown, the others kept as backups tried in order on a playback error.
- **Guide matching**: user overrides `epg_overrides` {channelKey: guideId}; channels without tvg-id matched with the
  guide's display-name by normalised name.
- **Family**: `Profile.dailyLimit` (minutes), viewing log per profile `watch_log` {day: {title: seconds}} kept 30 days;
  a parent profile's PIN adds 30 min. Followed series `followed_shows` {name: episodes seen}, `followed_new` badges.
- **Backup**: one JSON file `{app, format: 1, prefs: {name: {t, v}}, shared: {reminders, i18n}}` — same format on
  every platform so a backup moves between devices.
- **Reminders**: stored as JSON `{channelKey, channelName, title, start}`; notification 1 min before; tap opens the
  channel; restored after reboot (`remind/Reminders.kt`).

## 4. Data compatibility

Same storage keys and JSON formats on every platform (playlists JSON, `profiles`, `history`, `progress`, `recordings.json`)
so a future backup / transfer between devices can use one format.

## 5. Per-platform work

| Feature | Android / Android TV / Fire TV | iPhone / iPad | Apple TV | Samsung Tizen / LG webOS |
|---|---|---|---|---|
| Player | Media3 ExoPlayer (done) | AVPlayer; **MKV / raw TS / AVI need VLCKit** | AVPlayer / TVVLCKit | Samsung AVPlay / LG HTML5 + hls.js (formats limited by the TV) |
| Cast | Google Cast (done) | **AirPlay** (AVRoutePickerView, native) + Google Cast iOS SDK | AirPlay receiver is the TV itself | — |
| Compatibility check before cast | done | port `CastCompat` for Cast; AirPlay to Apple TV accepts HEVC | — | — |
| Mirror screen | Android cast settings | Control Center (no API to open it: show a hint) | — | — |
| Background audio (radio) | MediaSession service (done) | `AVAudioSession` playback category + background mode | — | — |
| Media keys / now playing | MediaSession (done) | `MPNowPlayingInfoCenter`, `MPRemoteCommandCenter` | same | remote key events (`tizen.tvinputdevice`, webOS keycodes) |
| Recordings | foreground service (done) | **limited**: iOS stops background downloads; only while the app is open, or via a server | not possible (no user storage) | **not possible** (no file storage) → hide |
| Replay | done | same URLs | same | same |
| DNS-over-HTTPS | app-level OkHttp (done) | **not possible for AVPlayer** (system DNS); possible for playlist / API requests | same | not possible → hide |
| Voice search | RecognizerIntent | `SFSpeechRecognizer` | Siri dictation in text fields | TV voice (Samsung Bixby / LG ThinQ) or hide |
| Logos pre-download | Coil disk cache | `URLCache` / Nuke / Kingfisher | same | Cache API / IndexedDB (limited) |
| File picker for M3U | SAF (done) | `UIDocumentPicker` | not available (URL only) | URL only |
| Profiles, PIN, kids | done | same rules | same | same |
| Exact-time scheduling | exact alarms | not possible in background | — | — |
| Multiview | several ExoPlayers (done) | several AVPlayers (iPad: 4, iPhone: 2) | 2 AVPlayers | 1 video element on most TVs → hide |
| Night mode | DynamicsProcessing (done) | `AVAudioMix` / audio unit compressor | same | not available → hide |
| Programme reminders | AlarmManager + notification (done) | `UNUserNotificationCenter` local notification | local notification (tvOS 14+, top shelf) | hide (no background) |
| Picture-in-picture | done (phones/tablets) | `AVPictureInPictureController` | built in (tvOS 14+) | not available → hide |
| External player | Intent chooser (done) | `vlc-x-callback://`, `infuse://` URL schemes | `vlc://` if installed | not available → hide |
| Audio / subtitle tracks | Media3 track selection (done) | `AVMediaSelectionGroup` | same | AVPlay `getTotalTrackInfo` / HTML5 `audioTracks` |
| Remote navigation | D-pad focus (done) | touch + keyboard | Focus engine (`.focusable`, `.focusEffect`) | spatial navigation (arrow keys) |

## 6. Store-specific points

- **Apple**: guideline 5.2.3 — no content, user-supplied playlists only, demo playlist with legal streams for review,
  privacy nutrition labels ("Data not collected"), `NSLocalNetworkUsageDescription` for Cast discovery,
  `NSMicrophoneUsageDescription` + `NSSpeechRecognitionUsageDescription` for voice search.
- **Samsung / LG TV**: their QA checklists (all remote media keys work, back key behaviour, 1920×1080 screenshots);
  ask their developer support about IPTV players before submitting.
- **Amazon Fire TV**: no Google Play services → Cast hidden (already handled); Amazon remote keys; Amazon Appstore
  listing.
- **Google Play / Galaxy Store**: see `STORE_READINESS.md`.
