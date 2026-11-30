# Feature gap vs MyIPTV

Settings → Features is one list; the recommended features are on by default, the optional ones off (1.5.0).
On by default: sections, favorites, guide, replay, reminders, live preview, logos, details, merged films, history,
next episode, language filter, audio & subtitles, picture format, Chromecast, loading gauges.
Off by default: radio, recordings, sleep timer, "still watching?", speed, stream info, picture-in-picture, external
player, buffer gauge, voice search.
1.6.0 adds: Stalker portal, provider lock, one list for all providers with failover, guide matching (automatic by
name + by hand), guide search, multiview, night mode, maximum quality, sorting, backup & restore, diagnostics with a
local crash log, daily viewing limit, viewing report, series follow with alerts, trailers.
Not done (need outside accounts or servers, or not worth it yet): timeshift of non-catch-up channels, Stalker VOD,
Plex / Jellyfin / Emby, Trakt, TMDB pages (needs an API key), recommendations, skip intro, SMB / WebDAV, 30 languages.

# (my-iptv.app/fr/features, read 30 Nov 2026)

Legend: ✅ we have it · 🟡 partial · ❌ missing · — not relevant for a local app without accounts.
Priority: P1 = quick win / expected by users, P2 = valuable, P3 = later / port only.

## Watching
| Feature | Nova | Priority |
|---|---|---|
| Multiview (up to 9 channels on one screen) | ✅ 1.6.0 (2 or 4) | —
| Audio / subtitle track choice + subtitle style | ✅ 1.4.0 | **P1** |
| Picture-in-picture | ✅ 1.4.0 | **P1** (phones; Android TV supports PiP too) |
| "Are you still watching?" after 3 h | ✅ 1.4.0 | P1 |
| Sleep timer | ✅ 1.4.0 | **P1** |
| Quality preference / adaptive bitrate cap | ✅ 1.6.0 | —
| Playback speed 0.5–2× | ✅ 1.4.0 | P2 |
| Instant replay −10 s / +10 s | ✅ 1.4.0 | P1 |
| Aspect ratio (fit / fill / stretch / 4:3 / 16:9) | ✅ 1.4.0 | **P1** |
| Brightness / contrast / saturation | ❌ | P3 |
| Night mode (dynamic range compression) | ✅ 1.6.0 | —
| Audio only | 🟡 radio only | P2 |
| Chapters | ❌ | P3 |
| Stream info (codec, bitrate, resolution) | ✅ 1.4.0 | P1 |

## Live TV & guide
| Feature | Nova | Priority |
|---|---|---|
| EPG up to 8 days | ✅ | — |
| Catch-up / restart | ✅ | — |
| Timeshift (pause live, resume) | ❌ (replay "start over" covers catch-up channels) | —
| Programme reminders | ✅ 1.4.0 | **P1** |
| Zapping inside the player | ✅ | — |
| Search inside the guide | ✅ 1.6.0 | —
| Short zapping list | 🟡 favorites | — |
| Sports space (follow a club) | ❌ | P3 |
| Manual EPG matching per channel | ✅ 1.6.0 (+ automatic match by name) | —
| Custom EPG URL | ✅ | — |

## Movies & series
| Feature | Nova | Priority |
|---|---|---|
| Watch history, resume | ✅ | — |
| Rich pages (plot, cast, posters) | 🟡 provider only (TMDB would need an API key + attribution) | P2 |
| Person pages | ❌ | P3 |
| Watch later | ✅ watchlist | — |
| Auto next episode | ✅ 1.4.0 | P1 (countdown) |
| Skip intro | ❌ | P3 (needs detection data) |
| Trailers | ✅ 1.6.0 | —
| Series follow + new-episode alert | ✅ 1.6.0 | —
| Rate titles / recommendations / trending | ❌ | P3 |
| Play queue | ❌ | P3 |
| Sort by year / rating / date added | ✅ 1.6.0 | —

## Family & profiles
| Feature | Nova | Priority |
|---|---|---|
| 6 profiles, avatars, own lists | ✅ | — |
| Kids mode with PIN | ✅ | — |
| Daily viewing time limit per profile | ✅ 1.6.0 | —
| Household sharing between accounts | — | — |

## Providers
| Feature | Nova | Priority |
|---|---|---|
| M3U, Xtream | ✅ | — |
| **Stalker portal (MAC)** | ✅ 1.6.0 (live TV) | —
| Merged channel list across providers, deduplicated | ✅ 1.6.0 | —
| Automatic failover to another provider | ✅ 1.6.0 | —
| Plex / Jellyfin / Emby | ❌ | P3 |
| Hide channels / groups | ✅ | — |
| Language groups | ✅ language filter | — |
| Provider lock with a code | ✅ 1.6.0 | —
| Trakt scrobbling | ❌ | P3 |

## Search & discovery / settings
| Feature | Nova | Priority |
|---|---|---|
| Search across all providers | by design per section (user choice) | — |
| Favorite tags | ❌ | P3 |
| Viewing report | ✅ 1.6.0 | —
| Custom home (hide / reorder rows, own rows from categories) | 🟡 favorites/recent toggle | P2 |
| 30 UI languages | 🟡 14 | P3 |
| Diagnostics screen | ✅ 1.6.0 | —
| Backup & restore of settings | ✅ 1.6.0 | —
| Open in external player (VLC, MX…) | ✅ 1.4.0 | P1 |
| Network shares SMB / WebDAV | ❌ | P3 |

## Apple-only extras (keep for the iOS / tvOS port)
Continue on Apple TV (handoff), AVPlayer + VLCKit dual engine (already planned), Split View, live preview in the guide,
home-screen widgets and "Tonight" widget, AirPlay, external subtitle files, speed test, data usage, per-channel replay
offset, HDR badge, HomeKit lighting, iCloud sync, Live Activities / Dynamic Island, Siri shortcuts, Spotlight indexing,
spatial audio, mini player, gestures (seek / volume / brightness), control lock, iPad keyboard shortcuts, Face ID lock,
background refresh.

## Where Nova is ahead
Recordings (live + scheduled), Chromecast with a compatibility check and alternatives, app DNS-over-HTTPS with speed
test, start buffer 0–60 s with gauges, duplicate films merged into versions, no account and no relay server (MyIPTV's
web player proxies streams through its servers), everything free, every feature can be switched off.
