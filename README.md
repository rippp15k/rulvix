<p align="center">
  <img src="App%20logo/banner.png" alt="Rulvix- Superapp" width="100%">
</p>

<p align="center">
  <a href="https://github.com/rippp15k/rulvix/releases/latest/download/Rulvix.apk">
    <img src="App%20logo/download.png" alt="Download APK" width="100%">
  </a>
</p>

<p align="center">
  <a href="https://github.com/rippp15k/rulvix/releases/latest"><img src="https://img.shields.io/github/v/release/rippp15k/rulvix?style=for-the-badge&label=version&color=E50914" alt="Latest version"></a>
  <a href="https://github.com/rippp15k/rulvix/releases"><img src="https://img.shields.io/github/downloads/rippp15k/rulvix/total?style=for-the-badge&label=downloads&color=E50914" alt="Total downloads"></a>
  <a href="https://github.com/rippp15k/rulvix/actions/workflows/build-apk.yml"><img src="https://img.shields.io/github/actions/workflow/status/rippp15k/rulvix/build-apk.yml?style=for-the-badge&label=build" alt="Build status"></a>
  <a href="https://github.com/rippp15k/rulvix/stargazers"><img src="https://img.shields.io/github/stars/rippp15k/rulvix?style=for-the-badge&color=E50914" alt="Stars"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/rippp15k/rulvix?style=for-the-badge&color=E50914" alt="License"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-2.5-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Media3-ExoPlayer-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Media3">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/github/languages/top/rippp15k/rulvix?style=for-the-badge&label=top%20language" alt="Top language">
  <img src="https://img.shields.io/github/repo-size/rippp15k/rulvix?style=for-the-badge&label=repo%20size" alt="Repo size">
</p>

# Rulvix-

Rulvix- is a lightweight, Netflix-inspired media app for Android, built with Kotlin, Jetpack Compose and Media3 ExoPlayer.
It is tuned for low-end phones (3 GB RAM and up): no analytics, no ads, no haptic feedback, no heavy blur and minimal animation overhead.

> **Disclaimer.** Rulvix- does not host, upload or distribute any media. Metadata comes from public APIs
> (such as TMDB), and playback sources come from optional third-party plugins that you choose to install.
> You are responsible for how you use the app and for complying with the laws of your country.
> This project is not affiliated with, endorsed by or sponsored by Netflix or any streaming service.

## Table of contents

- [Highlights](#highlights)
- [Download and install](#download-and-install)
- [Features](#features)
- [Feature status](#feature-status)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Build it yourself](#build-it-yourself)
- [Configuration and secrets](#configuration-and-secrets)
- [Updates](#updates)
- [Cloud sync (Supabase)](#cloud-sync-supabase)
- [Privacy](#privacy)
- [Troubleshooting](#troubleshooting)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [Third-party services](#third-party-services)
- [Credits](#credits)
- [License](#license)

## Highlights

- **Netflix-style experience:** floating bottom navigation, category chips, hero banner, profile chooser and a cinematic launch animation.
- **Built for modest hardware:** designed and tested around 3 GB RAM devices, ARM only (`arm64-v8a`, `armeabi-v7a`).
- **Plugin-based sources:** playback sources are JavaScript plugins running in a sandboxed QuickJS runtime. Nothing is hosted by the app.
- **Powerful player:** Media3 ExoPlayer with subtitles, quality selection, gestures, Picture-in-Picture, casting and a subtitle sync tool.
- **Private by default:** no analytics, no ads, no advertising ID, no location and no phone-state permission.
- **Self-updating:** the app checks this repository's GitHub Releases and installs new versions in-app.

## Download and install

1. Tap **[Download Now](https://github.com/rippp15k/rulvix/releases/latest/download/Rulvix.apk)** (the APK downloads directly) or open the **[latest release](https://github.com/rippp15k/rulvix/releases/latest)**.
2. Open `Rulvix.apk` on your phone.
3. If Android asks, allow *Install unknown apps* for your browser or file manager.

Requirements: Android 8.0 (API 26) or newer, about 3 GB RAM or more recommended, and an internet connection.

> **Note.** A release (and therefore the download link above) only exists after the repository owner has set up the signing secrets
> (see [Configuration and secrets](#configuration-and-secrets)). Builds made without a signing key are throwaway debug builds that
> are only available as CI artifacts.
>
> **Coming from an older install?** Versions built before the move to this repository point to the old update feed and cannot
> update themselves. Install the new APK manually (uninstall first if Android reports a signature conflict).

## Features

### Browse and discover
- Home with hero banner, rows, category chips and a global catalog (the catalog is always global, no region switch needed).
- Smart catalog quality filter: unreleased titles with no poster are hidden, titles without a poster move to the end, and the hero prefers modern titles that have a poster.
- Search with ranked results (modern titles with posters first).
- Title details with episodes, collections, trailers and long-press quick actions.
- Notifications and a "My Rulvix" tab with profile, history and settings.

### Playback
- Media3 ExoPlayer with HLS and DASH support, custom data sources and failover between sources.
- External and embedded subtitles, plus an in-player **Sync subtitle** page:
  - manual tools: *Tap line when spoken*, *2-Tap Measure* and fine offset buttons (`-0.05s` / `+0.05s`);
  - experimental **auto-sync** that listens to the audio with a Silero voice-activity model and aligns the captions automatically.
- Gesture controls, Picture-in-Picture, skip-intro overlay, next-episode countdown and quality preferences.
- Casting and a TV companion remote.
- Unreleased titles are locked: playback unlocks **2 days after** the release date.

### Library and offline
- Watchlist and library tabs.
- Downloads with a foreground download service and resumable jobs.
- Local backup and restore.

### Profiles and accounts
- Multiple local profiles with optional PIN lock and 24 original, code-drawn avatars.
- Welcome flow with **Continue with Email**, **Continue with Google** or **Continue as Guest**, and a **Sign Out** button in App Settings and on the profile chooser.
- PIN unlock with an animated verify sequence (boxes, progress ring, success burst).
- **Security** page in the profile menu: two-step sign-in with an authenticator app (TOTP) or an e-mail code. Passkeys are planned.
- **Forgot password**: reset with the same Google account or with a 6-digit e-mail code (same animated code entry as the PIN).
- Google Sign-In through Android Credential Manager, with an optional Supabase session for cloud sync.

### Plugins
- Playback sources are JavaScript plugins in a sandboxed QuickJS runtime.
- Plugins sync automatically once per app version, and manually any time from *Settings > Plugins & Scrapers*.

### Updates and diagnostics
- In-app updates with a **Download Now** button (bell icon badge on the Home header).
- A crash reporter stores the last uncaught crash and shows it once on the next launch with a **Copy** button, which makes bug reports easy.

## Feature status

| Area | Status | Notes |
| --- | --- | --- |
| Browsing, search, details, profiles | Stable | Core of the app |
| Playback, subtitles, downloads | Stable | Depends on the plugins you install |
| Manual subtitle sync | Stable | Always available as a fallback |
| Subtitle **auto-sync** | Experimental | Needs the Silero VAD model; see [Troubleshooting](#troubleshooting) |
| Google Sign-In | Working | Needs a Web client ID and an Android OAuth client matching the signing key |
| E-mail accounts, 2FA, password reset | Beta | Needs the Supabase and Brevo setup in [docs/EMAIL_SETUP.md](docs/EMAIL_SETUP.md) |
| Passkeys | Planned | Needs a web domain; Supabase passkeys are still experimental |
| Cloud sync (Supabase) | Beta | Implemented, still being validated end to end |
| Music tab | Planned | Currently a "Coming soon" screen |
| Smart Downloads | Planned | Not built yet |

## Tech stack

| Area | Technology |
| --- | --- |
| Language | Kotlin 2.5 |
| UI | Jetpack Compose (BOM 2024.11), Material 3 |
| Playback | AndroidX Media3 1.5 (ExoPlayer, HLS, DASH, Session) |
| Storage | Room 2.8, DataStore |
| Networking | OkHttp 4.12, Jsoup, kotlinx.serialization |
| Images | Coil 3 |
| Plugins | JavaScript in a sandboxed QuickJS runtime |
| Audio analysis | ONNX Runtime (Silero VAD) for subtitle auto-sync |
| Cloud sync | Supabase (optional) |
| Build | Gradle 9.8, Android Gradle Plugin 9.5, KSP, JDK 21 in CI |
| CI/CD | GitHub Actions (build, signed release, in-app update feed) |
| Min / compile SDK | 26 (Android 8.0) / 36 |
| ABIs | `arm64-v8a`, `armeabi-v7a` |

## Project structure

```
rulvix/
├── app/                      Android app module (UI, navigation, player, profiles, settings, updater)
│   └── src/main/java/com/rulvix/
│       ├── ui/               Compose screens: home, details, player, search, library, settings, auth ...
│       ├── data/             Repositories, local storage, sync, update logic
│       ├── download/         Download engine and services
│       └── app/plugin/       Plugin management
├── core/                     Models, repositories, TMDB bridge, plugin runtime, sync clients
│   └── libs/                 Closed-source engine binaries (AAR/JAR)
├── docs/                     Build, architecture, auto-update and Supabase schema docs
├── drop/                     Upload a zip here to apply it and trigger a build (see below)
├── .github/workflows/        build-apk.yml and apply-zip.yml
└── App logo/                 Logo, banner and download button used in this README
```

Package / applicationId: `com.rulvix`. Some internal class names still start with `Euthopiar`; they are legacy names and are intentionally kept.

## Build it yourself

You do **not** need Android Studio: GitHub Actions can build everything, including from a phone.

1. Fork this repository, or push it to your own GitHub account (private is recommended, see [SECURITY.md](SECURITY.md)).
2. Add the repository secret `TMDB_API_KEY` (free key from <https://www.themoviedb.org/settings/api>).
3. Add the four signing secrets to get a stable signature, GitHub Releases and in-app updates (see below).
4. Open **Actions > Build APK > Run workflow**, or push to `main`.
5. Download the APK from the workflow run (artifact) or from **Releases** when signing secrets exist.

The `core/libs/` folder must contain the closed-source libraries (`lib-nuvio-engine-android-0.1.6.aar`,
`quickjs-kt-android-1.0.5-nuvio.aar`, `quickjs-kt.jar`), otherwise the build fails.

Local build (optional): JDK 21, Android SDK 36, then `./gradlew :app:assembleRelease`, with a `local.properties` containing the values listed below.

Full walkthrough: [docs/BUILD.md](docs/BUILD.md).

### Updating from a phone with a zip

The workflow `apply-zip.yml` lets you ship changes without a PC:

1. Upload a `.zip` (files at the zip root, without `.github/` and `core/libs/`) into the `drop/` folder on github.com.
2. The workflow unzips it over the repository, commits the result and starts **Build APK**.

It only adds and overwrites files; it never deletes anything.

## Configuration and secrets

CI writes these values to `local.properties` and the build environment. Add them under **Settings > Secrets and variables > Actions**.

| Secret | Required | Purpose |
| --- | --- | --- |
| `TMDB_API_KEY` | Yes | Movie and series metadata |
| `KEYSTORE_BASE64` | For releases | Base64 of your release keystore |
| `KEYSTORE_PASSWORD` | For releases | Keystore password |
| `KEY_ALIAS` | For releases | Key alias |
| `KEY_PASSWORD` | For releases | Key password |
| `GOOGLE_WEB_CLIENT_ID` | For Google Sign-In | OAuth **Web** client ID |
| `SUPABASE_URL` | For cloud sync | Your Supabase project URL |
| `SUPABASE_ANON_KEY` | For cloud sync | Your Supabase anon key |

Notes:

- Without the keystore secrets the APK is signed with a throwaway debug key: no GitHub Release is published, in-app updates do not work and the SHA-1 changes on every run.
- Generate one keystore, keep an **offline backup** of it, and never commit it to the repository.
- The CI log prints the APK's SHA-1 in the **Print SHA-1** step. Add that SHA-1 to your Google Cloud **Android** OAuth client (package `com.rulvix`).
- Versioning is automatic: `versionName = 2.0.<run number>` and `versionCode = 100 + <run number>`.

## Updates

Rulvix- checks the GitHub Releases of the repository it was built from (and only that repository). The owner and repository name are written
at build time by CI, so a fork automatically follows its own releases. When a newer version exists, a badge appears on the bell icon in the Home
header. Tap it, then tap **Download Now** to download and install the update.

Plugins are synchronised automatically **once per app version** (first launch after an install or update).
You can still sync at any time manually from *Settings > Plugins & Scrapers*.

Details: [docs/AUTO_UPDATE.md](docs/AUTO_UPDATE.md).

## Cloud sync (Supabase)

Cloud sync is optional and disabled unless `SUPABASE_URL` and `SUPABASE_ANON_KEY` are provided.

1. Create a free Supabase project and run [docs/supabase_schema.sql](docs/supabase_schema.sql) in the SQL editor (tables, row-level security and the `merge_user_settings` function).
2. Enable the **Google** provider in Supabase, paste your Web client ID and turn **Skip nonce checks** on.
   For e-mail + password accounts, keep the **Email** provider enabled and turn **Confirm email** OFF (*Authentication > Providers > Email*), otherwise sign-up cannot return a session.
3. Add the two Supabase secrets to GitHub and rebuild.
4. Sign in with e-mail + password or Google in the app. Your profiles, PINs, watchlist and history are synced to your account.

Sign Out also ends the Supabase session. This feature is currently in beta.

## Privacy

- No analytics SDKs, no advertisements and no advertising ID.
- The location, phone-state and advertising-ID permissions are explicitly removed from the final manifest.
- Backups are disabled.
- Local accounts live only on the device. Guest mode has no e-mail and no password.
- Cloud sync is opt-in and only runs for users who sign in with Google on a build that has Supabase configured.
- A closed-source engine (`core/libs/*.aar`) is bundled. It opens peer-to-peer connections, so your IP address is visible to peers when you use torrent-based sources.

Security model and responsible disclosure: [SECURITY.md](SECURITY.md).

## Troubleshooting

| Problem | What to do |
| --- | --- |
| The app crashed | Reopen it: the last crash is shown once with a **Copy** button. Include that text in an issue. |
| Google Sign-In fails | Check that the Web client ID secret is set and that the Android OAuth client uses package `com.rulvix` and the SHA-1 printed by CI. |
| "App not installed" | Uninstall the old build first: it was probably signed with a different key. |
| No update appears | Updates need a build signed with a stable keystore and at least one GitHub Release in this repository. |
| Subtitle auto-sync does nothing | It needs the `silero_vad.onnx` model. If the automatic download is blocked, place the file at `app/src/main/assets/silero_vad.onnx` and rebuild. Use the manual sync tools in the meantime. |
| Build fails in CI | Open the failed run and read the first line that starts with `e:` or the **What went wrong** block. |

## Documentation

| Document | Purpose |
| --- | --- |
| [docs/BUILD.md](docs/BUILD.md) | Step-by-step build and release guide |
| [docs/EMAIL_SETUP.md](docs/EMAIL_SETUP.md) | Brevo SMTP, Supabase e-mail templates, 2FA and password reset |
| [docs/AUTO_UPDATE.md](docs/AUTO_UPDATE.md) | How versioning and in-app updates work |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Code layout and key design decisions |
| [docs/supabase_schema.sql](docs/supabase_schema.sql) | Database schema for cloud sync |
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to contribute |
| [SECURITY.md](SECURITY.md) | Security model and responsible disclosure |
| [CLAUDE.md](CLAUDE.md) | Guide for AI coding assistants working on this repo |

## Contributing

Issues and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first. Keep changes small, write repository content
(docs, comments, commit messages) in English, and do not add analytics, sensitive permissions or new third-party endpoints without discussion.

## Third-party services

The app talks to: TMDB, Cinemeta, AniList, Jikan, OpenSubtitles, SubDL, AniSkip, ani.zip, Cloudflare/Google DNS-over-HTTPS,
Supabase (only if configured), and the plugin repository you configure. The Silero VAD model may be downloaded from GitHub or
Hugging Face the first time subtitle auto-sync is used. A closed-source torrent engine (`core/libs/*.aar`) is bundled.

## Credits

Rulvix- stands on the work of many people and projects. Thank you to all of them.

| Project | Author | Used for |
|---------|--------|----------|
| Euthopiar | Euthopiar authors | The original app Rulvix- is built from |
| [Plugins repository](https://github.com/TheARCreactorGUY/Plugins) | TheARCreactorGUY | Plugin source the app syncs from |
| [SimpMusic](https://github.com/maxrave-dev/SimpMusic) | maxrave-dev | Music engine and music UI code (GPL-3.0) |
| [InnerTune](https://github.com/z-huang/InnerTune) | Zion Huang | YouTube Music client work used by SimpMusic |
| [SmartTube](https://github.com/yuliskov/SmartTube) | Yuriy L | YouTube client work used by SimpMusic |
| [Metrolist](https://github.com/MetrolistGroup) | MetrolistGroup | Listen-together protocol used by SimpMusic |
| [Silero VAD](https://github.com/snakers4/silero-vad) | Silero Team | Voice-activity model used for subtitle auto-sync (MIT) |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | Microsoft | On-device inference for Silero VAD (MIT) |
| Nuvio engine | Nuvio contributors | Closed-source torrent engine bundled as an AAR |
| [TMDB](https://www.themoviedb.org) | TMDB | Movie and series metadata (this product uses the TMDB API but is not endorsed or certified by TMDB) |
| Cinemeta, AniList, Jikan, OpenSubtitles, SubDL, AniSkip, ani.zip | their respective teams | Metadata, subtitles and skip times |
| [Supabase](https://supabase.com) | Supabase | Optional cloud sync backend |
| Jetpack Compose, Media3, Room, Coil, Haze, OkHttp | Google, JetBrains and open-source contributors | App framework and libraries |

Rulvix- is an independent, non-commercial personal project and is not affiliated with Netflix, Spotify, YouTube or any of the services above.

## License

Rulvix- includes code from SimpMusic, which is licensed under the **GNU General Public License v3.0**. As a result, Rulvix- is
distributed under the same license (see [LICENSE](LICENSE)). You may use, study, modify and share it, as long as derivative
works stay open source under GPL-3.0 and keep the credits above.
