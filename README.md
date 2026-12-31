# Origin Media Island

Universal, no-root Android media bridge for **Vivo / iQOO OriginOS** that lets **any** unsupported music, audio, podcast, or video player appear natively and be controlled from **Origin Island** and lock screen **OriginPlayer**.

It works by reading active `MediaSession` updates via Android's standard `NotificationListenerService` API and mirroring metadata, album art, playback state, progress/seek, and transport controls under a user-selectable whitelisted package ID.

## Multi-Flavor APKs

All 6 APKs are built from a single Kotlin + Jetpack Compose codebase. Install **one** flavor whose package ID is whitelisted on your ROM and **not** already installed on your device:

| Flavor | Package ID | Notes |
| --- | --- | --- |
| `youtubeMusic` | `com.google.android.apps.youtube.music` | Global / India OriginOS 6 (`W30`) native list |
| `spotify` | `com.spotify.music` | Global / India OriginOS 6 (`W30`) native list |
| `appleMusic` | `com.apple.android.music` | Other Global OriginOS ROMs |
| `joox` | `com.tencent.ibg.joox` | Global fallback |
| `kugouLite` | `com.kugou.android.lite` | Global / China fallback |
| `luna` | `com.luna.music` | China OriginOS ROMs |

## Features

- **Universal compatibility:** Works with any media playing or audio streaming app that publishes a standard Android `MediaSession`.
- **Full playback mirroring:** Title, artist, album, album artwork (embedded or content URI, safely scaled), playback state, live progress/seek bar, and transport controls (`play`, `pause`, `next`, `previous`, `seek`).
- **Smart source filtering:** Choose **Any unsupported app** (with optional auto-skip for natively supported players and per-app exclusions) or **Selected apps** to bridge only specific apps.
- **Auto-hide in player app:** Optionally grant **Usage Access** to hide the Origin Island pill while the active source player is open on screen, and show it immediately when you switch away.
- **No loop mirroring:** Always ignores its own bridged `MediaSession`.
- **OriginOS 6 ready:** Built-in checklist for Notification Access, Post Notifications, Unrestricted Battery, and App Info background/autostart settings.

## Setup on OriginOS

1. Install the APK flavor for a whitelisted package ID you don't already have installed.
2. Open **Origin Media Island** and grant:
   - **Notification Access** (required to read active media sessions)
   - **Post Notifications** (required for the mirrored media card)
   - **Unrestricted Battery** & **High Background Power Usage / Autostart** in App Info (recommended so OriginOS doesn't stop the bridge)
3. Play audio or video in any app — it will automatically mirror into Origin Island and lock screen OriginPlayer.

## CI / Signing

APKs are built and signed via GitHub Actions using the runner's pre-installed Android `sdkmanager` and PKCS12 signing secrets:

- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Every artifact APK is verified with `apksigner` (SHA-256) and `aapt2 dump badging`.
