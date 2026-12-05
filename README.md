<div align="center">
  <img src="app/src/main/res/drawable-nodpi/app_logo.png" alt="EchoWave" width="96" />
  <h1>EchoWave</h1>
  <p><strong>Your music, your rhythm, your space.</strong></p>
  <p>A thoughtful Android music player for discovery, uninterrupted listening, and a library that stays yours.</p>
  <p>
    <a href="https://github.com/AyushDevHub/EchoWave/actions/workflows/android.yml"><img src="https://github.com/AyushDevHub/EchoWave/actions/workflows/android.yml/badge.svg" alt="Android CI" /></a>
    <a href="https://github.com/AyushDevHub/EchoWave/releases/latest"><img src="https://img.shields.io/github/v/release/AyushDevHub/EchoWave?label=latest%20release" alt="Latest release" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-5b7cfa.svg" alt="GPL-3.0 license" /></a>
    <img src="https://img.shields.io/badge/platform-Android%208%2B-3b9b75.svg" alt="Android 8.0 and newer" />
    <img src="https://img.shields.io/badge/built%20with-Kotlin%20%7C%20Compose-7f52ff.svg" alt="Built with Kotlin and Compose" />
  </p>
</div>

---

EchoWave brings music search, discovery, queues, lyrics, and personal listening insights into one native Android app. It is built with Kotlin, Jetpack Compose, and AndroidX Media3, and is released under the GNU General Public License v3.0.

> EchoWave is an independent project. It is not affiliated with or endorsed by YouTube, Google, Spotify, or any music provider.

## See EchoWave

| Home | Search |
|:---:|:---:|
| ![EchoWave home screen](docs/screenshots/home.png) | ![EchoWave search screen](docs/screenshots/search.png) |

## Made for the way you listen

### Find something worth hearing

- Search songs, artists, albums, playlists, videos, and episodes. Refine results with available filters and revisit recent searches.
- Browse charts, moods, genres, and album track lists. Start a radio-style session from a song you choose.
- Explore multilingual queries with Unicode-aware matching and Romanized title support where the catalog provides useful metadata.
- See synchronized lyrics when timing data is available from a lyrics service.

### Keep your listening personal

- Save favorites, create playlists, and keep listening history on your device.
- Build an optional Music DNA profile from local listening activity. Use it for personalized discovery, review listening summaries, or turn collection off and reset the profile in Settings.
- Import audio you own or are authorized to store using Android's system file picker. Imported files are copied to EchoWave's app-specific storage for offline playback; this does not download catalog music.
- Choose from 12 color themes, two fonts, and an optional greeting.

### Playback that stays with you

- Continue listening in the background with Android Media3.
- Control playback from the notification, lock screen, and system media controls.
- Manage the upcoming queue, refresh radio recommendations, reorder tracks, shuffle, repeat, seek, and skip.

## Get the app

**[Download the latest EchoWave APK](https://echowave-website.vercel.app/)** · [Browse GitHub releases](https://github.com/AyushDevHub/EchoWave/releases)

EchoWave supports Android 8.0 (API 26) and newer. Download the APK, open it on your device, and follow Android's install prompt. To update an existing installation, install the new APK over the current one. Keep the existing installation in place so Android can preserve its app data and verify the signing identity.

The app checks for public GitHub release metadata while it is open and links to the download page when an update is available. It does not silently download or install updates and does not use remote push notifications.

## Build from source

### Requirements

- Android Studio and Android SDK Platform 37
- JDK 17
- Git and network access for Gradle dependency downloads

### Clone and build

```bash
git clone https://github.com/AyushDevHub/EchoWave.git
cd EchoWave
```

Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint
```

macOS or Linux:

```sh
./gradlew assembleDebug
./gradlew test
./gradlew lint
```

The debug APK is written to `app/build/outputs/apk/debug/`. For Android Studio setup, release signing, and device validation, see the [developer setup guide](docs/SETUP.md), [test plan](docs/TEST_PLAN.md), and [release process](docs/RELEASE_PROCESS.md).

## How the app is organized

```text
Compose screens ──> ViewModels ──> domain use cases and repository contracts
                                      │
                                      ├──> local data (Room and DataStore)
                                      └──> catalog sources and stream resolvers

Playback UI ──> PlaybackController <──> Media3 session and playback service
```

The UI observes `PlaybackController` and does not access ExoPlayer directly. `AppContainer` is the composition root for repositories, music sources, resolvers, and playback. The codebase is a single Android application module with explicit `ui`, `domain`, `data`, `playback`, and `features` packages.

See [ARCHITECTURE.md](ARCHITECTURE.md) for layer boundaries and change guidance.

## Privacy and provider status

Favorites, playlists, recent searches, listening history, imported audio, and Music DNA are stored on the device. EchoWave has no account service or project analytics backend. Search terms and selected track identifiers are sent to the providers needed for those features; network providers receive the normal request metadata, including the device IP address. Read the full [privacy and data inventory](docs/PRIVACY.md) before using or redistributing the app.

**Catalog integration status:** search, discovery, metadata, radio candidates, and playback currently use undocumented YouTube/YouTube Music InnerTube endpoints. No written authorization for this integration is documented. Provider behavior can change or stop working, and the project does not claim that this access is approved. Review the [provider notes](docs/INNER_TUBE_NOTES.md) and [risk register](docs/RISK_REGISTER.md). A disclaimer or open-source license does not grant permission.

EchoWave does not host music. Artwork, lyrics, metadata, and streams come from independent services and rights holders. Users are responsible for using third-party services appropriately and importing only audio they own or are authorized to store.

## Project documentation

| Guide | What it covers |
| --- | --- |
| [Documentation index](docs/INDEX.md) | All project and operations guides |
| [Architecture](ARCHITECTURE.md) | Runtime flow, package boundaries, and engineering priorities |
| [Developer setup](docs/SETUP.md) | Toolchain, local builds, and signing configuration |
| [Test plan](docs/TEST_PLAN.md) | Automated checks and physical-device regression cases |
| [Search evaluation](docs/search-evaluation/README.md) | Dataset format, relevance judgments, and metric status |
| [Privacy inventory](docs/PRIVACY.md) | Data stored locally and requests sent to services |
| [Provider notes](docs/INNER_TUBE_NOTES.md) | Current integration behavior and unresolved policy questions |
| [Release process](docs/RELEASE_PROCESS.md) | Artifact signing, verification, and publication |
| [Credits](CREDITS.md) · [Third-party notices](THIRD_PARTY_NOTICES.md) | Code, services, fonts, and dependency attribution |
| [Changelog](docs/CHANGELOG.md) · [Release notes](docs/releases/) | User-facing changes by version |

## Contribute

Bug reports, careful improvements, and documentation fixes are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md), check the [Code of Conduct](CODE_OF_CONDUCT.md), and use the [issue forms](https://github.com/AyushDevHub/EchoWave/issues/new/choose). Please remove credentials, cookies, private URLs, and personal listening information from reports.

EchoWave is distributed under the [GNU General Public License v3.0](LICENSE), without warranty. See [SECURITY.md](SECURITY.md) for private vulnerability reporting and [SUPPORT.md](SUPPORT.md) for help with the app.
