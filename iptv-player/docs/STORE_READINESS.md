# Store readiness and multi-platform plan

Status of IPTV Unlocked v1.2.0 against what the stores and platforms require (checked November 2026).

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
- [x] **Target API 36 (Android 16)** — done (AGP 8.11, compile/target SDK 36).
- [x] **Upload-key signing + Android App Bundle (.aab)** — build ready (`keystore.properties` or CI secrets `NOVA_KEYSTORE_*`); **you must create the key** (`keystore.properties.example`).
- [~] **Privacy policy** written (`docs/PRIVACY.md`, summary in Settings) — **publish it at a public URL** and add the contact e-mail; then fill the **Data safety form** (data stored: playlists, history, profiles — all on device; network: provider, iptv-org, guide).
- [ ] **Content rating questionnaire** (IARC).
- [ ] **Restricted permissions**:
  - `SCHEDULE_EXACT_ALARM`: Play only allows it for apps whose core function needs exact alarms; scheduled recordings may be refused → declare and justify, or switch to inexact alarms + "start 2 min early".
  - Foreground service `dataSync` (recordings): Play asks for a declaration with a video of the feature.
- [~] **Store listing**: name **IPTV Unlocked** (app id `com.iptvunlocked.app`; check the trademark and see the naming note below), 512×512 icon and 1024×500 feature graphic **done** (`design/brand/store/`), phone + TV screenshots (without real channel logos or copyrighted content), TV banner 320×180 (present), descriptions FR/EN.
- [ ] **IP / piracy policy**: the app must stay a pure player (no channels supplied, no links to providers, disclaimer — present in Settings). Store screenshots must not show real TV brands or films.

Strongly recommended (TV quality review):
- [x] **MediaSession** — done (media keys, Assistant, now playing, radio keeps playing in background).
- [x] Start-up `runBlocking` removed.
- [x] **UI in 14 languages** (fr en es pt de it nl pl tr ru ar zh hi ja, Arabic right-to-left) — `i18n/`, device language or Settings → Language; tests check every text and placeholder.
- [ ] Rights for the 93 avatars and the Inter font (OFL ok); a few avatars look like famous characters — keep them out of the store screenshots or replace them.
- [ ] Crash reporting and a test on 2–3 real devices (TV box, Chromecast with Google TV, phone).

**Naming note**: Google Play and Apple review IPTV players for piracy. Words like "unlocked" next to "IPTV" and a
padlock can be read as "unlocked channels". Keep the listing clearly about a *player* (e.g. subtitle "Player for your
own playlists"), never mention free channels, and use screenshots with legal demo streams only.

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

## 6. Still to do by you (needs your accounts / decisions)

- Create the upload key (`keytool …`, see `keystore.properties.example`) and keep it safe (losing it blocks updates).
- Google Play developer account, Samsung Galaxy Store seller account, Amazon developer account.
- Final app name + publisher e-mail, privacy policy at a public URL (e.g. GitHub Pages).
- Store graphics (icon 512, feature graphic 1024×500, phone + TV screenshots without real brands).
- Content rating questionnaire, Data safety form, foreground-service and exact-alarm declarations.
- Test on 2–3 real devices (TV box, Chromecast with Google TV, phone).

See `PORTING.md` for the iOS / tvOS / Tizen / webOS plan.
