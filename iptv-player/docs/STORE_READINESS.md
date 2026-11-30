# Store readiness and multi-platform plan

Status of Nova IPTV v1.1.x against what the stores and platforms require (checked November 2026).

## 1. Where the current app can go as is

| Platform / store | Technology needed | Current app |
|---|---|---|
| Android phones & tablets – Google Play | Android AAB | Yes, after the fixes below |
| Android TV / Google TV – Google Play (TV) | Same app (leanback) | Yes, after the fixes below |
| Samsung phones – Galaxy Store | Android APK/AAB | Yes, after the fixes below |
| Amazon Fire TV – Amazon Appstore | Android APK (no Google Play services) | Mostly: Chromecast button is already hidden without Play services |
| **Samsung TVs** – Samsung TV Seller Office | **Tizen web app** (HTML/JS) | **No** – Samsung TVs don't run Android apps; new app needed |
| **LG TVs** – LG Content Store | **webOS web app** (HTML/JS) | **No** – new app needed |
| **iPhone / iPad** – App Store | iOS app (Swift or Compose Multiplatform) | **No** – port needed |
| **Apple TV** – App Store (tvOS) | tvOS app (SwiftUI; Compose has no official tvOS support) | **No** – port needed |

## 2. Missing for Google Play / Galaxy Store / Fire TV (Android)

Blocking:
- [ ] **Target API 36 (Android 16)**: new apps and updates on Google Play must target API 36 since 31 Aug 2026 (app is at 35).
- [ ] **Release signing with your own upload key** + **Android App Bundle (.aab)** (APK is signed with the debug key today).
- [ ] **Privacy policy** (public URL) + **Data safety form** (data stored: playlists, history, profiles — all on device; network: provider, iptv-org, guide).
- [ ] **Content rating questionnaire** (IARC).
- [ ] **Restricted permissions**:
  - `SCHEDULE_EXACT_ALARM`: Play only allows it for apps whose core function needs exact alarms; scheduled recordings may be refused → declare and justify, or switch to inexact alarms + "start 2 min early".
  - Foreground service `dataSync` (recordings): Play asks for a declaration with a video of the feature.
- [ ] **Store listing**: final app name (check "Nova IPTV" trademark), 512×512 icon, 1024×500 feature graphic, phone + TV screenshots (without real channel logos or copyrighted content), TV banner 320×180 (present), descriptions FR/EN.
- [ ] **IP / piracy policy**: the app must stay a pure player (no channels supplied, no links to providers, disclaimer — present in Settings). Store screenshots must not show real TV brands or films.

Strongly recommended (TV quality review):
- [ ] **MediaSession** (play/pause from the remote, "Now playing" card, Google Assistant).
- [ ] Remove the start-up `runBlocking` (risk of ANR on slow boxes).
- [ ] **One language per locale**: the UI mixes French and English → move every text to `strings.xml` (FR + EN).
- [ ] Rights for the 93 avatars and the Inter font (OFL ok); a few avatars look like famous characters — keep them out of the store screenshots or replace them.
- [ ] Crash reporting and a test on 2–3 real devices (TV box, Chromecast with Google TV, phone).

## 3. Samsung & LG TVs

Separate **web app** (HTML/JS/TypeScript) packaged for Tizen (Samsung) and webOS (LG):
- player: AVPlay (Samsung) / HTML5 video + hls.js (LG); remote keys mapping; their own UX/QA checklists (all remote playback keys must work, 4 screenshots 1920×1080 JPEG < 500 kB for Samsung).
- Samsung and LG review the content; IPTV players do exist on both stores, but approval is not guaranteed — check with their developer support before investing.
- Can reuse: design system, screens, M3U / Xtream / EPG logic (rewritten in TypeScript).

## 4. iPhone, iPad and Apple TV (+ AirPlay and Chromecast)

Recommended architecture:
- **Kotlin Multiplatform shared core**: M3U parser, Xtream client, EPG, profiles, favorites/history, languages, film grouping → shared Android / iOS / tvOS. Needs replacing Android-only pieces (OkHttp → Ktor, org.json/Android XML → kotlinx.serialization/xmlutil, DataStore multiplatform).
- **iPhone / iPad UI**: Compose Multiplatform (stable on iOS since 1.8) — reuses most of the current screens.
- **Apple TV UI**: SwiftUI (Compose Multiplatform has no official tvOS support).
- **Playback**: AVPlayer → **AirPlay works natively** (AVRoutePickerView button). Limit: AVPlayer reads HLS and MP4 but **not MKV / raw MPEG-TS / AVI**; for those, VLCKit is needed, and VLCKit does not do AirPlay video (only screen mirroring). Xtream live channels can be requested as .m3u8 (already done for Chromecast).
- **Chromecast on iPhone**: Google Cast iOS SDK (same receiver as Android).
- Needs a **Mac with Xcode** and an **Apple Developer account (99 $/year)**; can't be built in this Linux environment.

App Store risk: guideline **5.2.3** ("unauthorized access to third-party audio or video streaming") is applied to stream players, including some that only play user-supplied links. Mitigation: no content, user's own playlist only, clear terms, a **legal demo playlist for the reviewer**, privacy policy.

## 5. Suggested order

1. Android store fixes (section 2) → Google Play (phones + Android TV), Galaxy Store, Amazon Fire TV.
2. Kotlin Multiplatform core + iPhone/iPad (Compose) with AirPlay + Chromecast.
3. Apple TV (SwiftUI on the shared core).
4. Samsung Tizen + LG webOS web app.
