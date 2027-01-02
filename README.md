# Origin Media Island

Universal, no-root Android media bridge for **Vivo / iQOO OriginOS** (**verified on OriginOS 6, compatible with OriginOS 7+**) that lets **any** unsupported music, audio, podcast, or video player appear natively and be controlled from **Origin Island** and lock screen **OriginPlayer**.

> **Note:** Some newer **OriginOS 7** builds already support third-party music apps natively on Origin Island. This app is mainly aimed at **OriginOS 6** users (especially **budget / Z-series devices** still on OriginOS 6 or waiting on updates), as well as any **browsers or older players** that still get skipped. If your ROM already shows all your apps natively, you don't need this.

It works by reading active `MediaSession` updates via Android's standard `NotificationListenerService` API and mirroring metadata, album art, playback state, progress/seek, and transport controls under a user-selectable whitelisted package ID.

## Screenshots

<p align="center">
  <img src="docs/screenshots/island-pill.jpg" width="240" alt="Origin Island Pill Active" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/island-expanded.jpg" width="240" alt="Expanded Origin Island Card" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/now-mirroring.jpg" width="240" alt="Now Mirroring Live Controls" />
</p>
<p align="center">
  <img src="docs/screenshots/app-picker.jpg" width="240" alt="App Picker with Real Icons" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/settings.jpg" width="240" alt="Appearance, Audio Mode & Permissions" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/privacy.jpg" width="240" alt="100% On-Device Privacy" />
</p>

## Multi-Flavor APKs

All 7 APKs are built from a single Kotlin + Jetpack Compose codebase. Install **one** flavor whose package ID is whitelisted on your ROM and **not** already installed on your device:

| Flavor | Package ID | Notes |
| --- | --- | --- |
| `youtubeMusic` | `com.google.android.apps.youtube.music` | Global / India OriginOS 6 (`W30`) native list |
| `spotify` | `com.spotify.music` | Global / India OriginOS 6 (`W30`) native list |
| `appleMusic` | `com.apple.android.music` | Other Global OriginOS ROMs |
| `joox` | `com.tencent.ibg.joox` | Global fallback |
| `kugouLite` | `com.kugou.android.lite` | Global / China fallback |
| `luna` | `com.luna.music` | China OriginOS ROMs |
| `kuwo` | `cn.kuwo.player` | China OriginOS fallback |

> **Install conflict ("A newer version is installed by another user")?** That means the matching app or another spoof/clone is already installed in your main profile, App Clone, Work Profile, or Private Space. Uninstall it for all users, or pick a different flavor APK above.

## Features

- **Instant bound-listener architecture:** Runs directly inside the bound `NotificationListenerService` — no background foreground-service cold-starts, no manual re-announcing, and automatic self-healing via `requestRebind()`.
- **Universal compatibility:** Works with any media playing or audio streaming app that publishes a standard Android `MediaSession` (including direct `EXTRA_MEDIA_SESSION` token pickup and fallback polling for browsers).
- **Full playback mirroring:** Title, artist, album, album artwork (embedded or content URI, safely scaled), playback state, live progress/seek bar, and transport controls (`play`, `pause`, `next`, `previous`, `seek`).
- **Tap-to-open real player:** Tapping the Origin Island / OriginPlayer card jumps straight back to the actual playing app.
- **Smart source filtering & quick actions:** Choose **Any unsupported app** (with optional auto-skip for natively supported players and per-app exclusions) or **Selected apps**. Pin or exclude sessions with one tap right from the live session list.
- **Zero-lag app picker:** Off-main-thread cached app catalog with real app icons and **Media apps / All apps** filter chips.
- **Auto-hide in player app:** Optionally grant **Usage Access** to hide the Origin Island pill strictly while the active source player is open on screen (never while Origin Media Island is open), and show it immediately when you switch away.
- **Audio mode & theme:** Choose **Continuous** or **Pulse (Saver)** silent audio keep-alive and **System / Dark / Light** theme.
- **Test card & diagnostics:** One-tap 6-second **Send Test Island** preview plus an expandable in-memory-only event log.
- **No loop mirroring:** Always ignores its own bridged `MediaSession`.

## Privacy & On-Device Guarantee

Your privacy is fully respected — **Origin Media Island requests NO `INTERNET` permission** and **no foreground-service permissions**, so it is technically impossible for this app to send, upload, or sync any data off your phone.

- **100% on-device:** Media metadata, album artwork, playback state, and the diagnostic event log stay strictly in memory. Nothing is saved to disk, logged remotely, or shared.
- **Zero tracking:** No analytics, no telemetry, no ads, no accounts, and no background network activity.
- **Open source & verifiable:** All code is public in this repository and builds are signed via transparent GitHub Actions runs.

| Permission | Why it is needed | What it never does |
| --- | --- | --- |
| **Notification Access** *(required)* | Reads active Android `MediaSession` updates and routes play/pause/skip/seek controls back to your player. | Never reads, saves, or forwards message/notification content. |
| **Post Notifications** *(required)* | Displays the mirrored `MediaStyle` card so Origin Island and OriginPlayer can show playback. | Never posts promotional or unrelated alerts. |
| **Usage Access** *(optional)* | Checks only whether the active media player is currently open on screen so Origin Island can auto-hide. | Never records or stores your app usage history. |
| **Unrestricted Battery** *(optional)* | Prevents OriginOS from pausing or killing the listener in the background. | Never uses network or wake-locks outside active playback. |
| **App list (`QUERY_ALL_PACKAGES`)** | Populates the local source filter picker so you can choose or exclude any installed media app. | Never exports or shares your list of installed apps. |

## Setup on OriginOS

1. Install the APK flavor for a whitelisted package ID you don't already have installed.
2. Open **Origin Media Island** and grant:
   - **Notification Access** (required to read active media sessions)
   - **Post Notifications** (required for the mirrored media card)
   - **Unrestricted Battery** & **High Background Power Usage / Autostart** in App Info (recommended so OriginOS doesn't stop the bridge)
3. Play audio or video in any app — it will automatically mirror into Origin Island and lock screen OriginPlayer.

## OriginOS 7+ Notes

Some **OriginOS 7** builds already allow third-party music apps on Origin Island out of the box — if your phone already handles all your apps natively, you can skip this tool. Origin Media Island stays useful for **OriginOS 6 / budget / Z-series devices** and any **browsers or players** that are still skipped.

Under the hood, it relies on **standard Android APIs** (`NotificationListenerService`, `MediaSession`, `MediaBrowserService`, `Notification.MediaStyle`, `AudioTrack`, and optional `UsageStatsManager`). The single ROM-specific reflection call (`OriginSceneRegistrar`) degrades gracefully inside a `try/catch`, and if any ROM changes its supported package list, adding a new flavor takes only a few lines in `app/build.gradle.kts`.

## CI / Signing & Verification

APKs are built and signed via GitHub Actions using the runner's pre-installed Android `sdkmanager` and PKCS12 signing secrets:

- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Every release APK is verified with `apksigner` (APK Signature Scheme v2 & v3) and `aapt2 dump badging`, and ships with `SHA256SUMS.txt`.

Expected release signer SHA-256 certificate digest:

```text
aba3b5213395b43f713af5423a2c0089f04ed50b2ea821f283b0066f89390dfe
```

*(Install only APKs matching this fingerprint and `SHA256SUMS.txt`.)*
