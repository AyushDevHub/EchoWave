# Test Plan

This plan separates automated checks from device verification. A green build does not establish provider permission, content rights, app-store compliance, or complete playback reliability.

## v1.0.7 release verification (2026-12-14)

`test lint assembleRelease bundleRelease` succeeded. Unit tests passed: 216 tests, 0 failures, 0 errors. Lint completed with 60 warnings and 2 hints. Reviewed warning categories include dependency and Android Gradle Plugin updates, unused resources, Compose/API suggestions, SDK guards, and the existing WebView JavaScript setting; these were not suppressed as part of this release. Build output included Kotlin's JDK 25 to JVM 24 fallback, DataStore protobuf's `Unsafe` deprecation, and two native libraries that could not be stripped and were packaged unchanged.

The v1.0.7 APK verifies with the same signer certificate as v1.0.6 (`061e9eb3485983cfdd3bb916900754d789841f2ab20a42eaea9e461eb8c72aa2`). APK SHA-256: `98590d3ba82c383cbd4ee6bb703a1b6cbaed631336b73cf75f34aa30e501e190`. The release APK upgraded the installed v1.0.6 app on the connected Motorola Moto G96 5G (Android 16 / API 36); the package reported v1.0.7 and its main activity came to the foreground. Device network connectivity was unavailable during the check, so a live GitHub update check and tapping the update chip were not verified on-device. Source inspection confirms the available-update callback opens the EchoWave download website.

The release notes and website identify v1.0.7 and provide the matching APK checksum. Provider authorization and content-rights risks remain unresolved and are disclosed in the release notes.

## v1.0.3 update destination (2026-10-20)

`test lint assembleRelease bundleRelease` succeeded. Unit tests passed: 171 tests across 34 suites, 0 failures, 0 errors. Lint reported 0 errors, 50 warnings, and 4 hints; existing warning categories were reviewed and remain documented in the previous release check. Build output included the JDK 25 to JVM 24 target fallback and the DataStore protobuf `Unsafe` deprecation warning.

The signed v1.0.3 APK verifies with the same release certificate as v1.0.0 (`08584910f251a6edab224f11f765868e3a4eb92ffb03a3b47894fcb10dd35374`). APK SHA-256: `155641de908d416be6f9b63e245035c92082fbf5c1b89f06d4e7821bd0173cc4`.

On the connected Motorola Moto G96 5G (Android 16 / API 36), `adb install -r` upgraded the signed v1.0.2 app to v1.0.3 and preserved the app installation. The app launched to its main activity; the captured log scan found no EchoWave fatal exception. The UI tap to open the website was not automated on-device. After pushing commit `eca3061`, the Vercel site returned HTTP 200 with the new beginner install steps and no old GitHub browsing instructions. The page fallback links now point to v1.0.3, matching the public latest-release APK asset.

## v1.0.2 release check (2026-10-20)

`test lint assembleRelease bundleRelease` succeeded. Unit tests passed: 171 tests, 0 failures, 0 errors. Lint completed with 50 warnings and 4 hints. Warning categories reviewed: dependency update recommendations, unused resources, Compose state boxing/KTX suggestions, SDK guards already required by app compatibility, a WebView JavaScript warning in the existing BotGuard token flow, a densityless album drawable, and resource-shrinking/configuration suggestions. No lint errors were reported. Build output also included Kotlin/JDK target compatibility fallback warnings (JDK 25 falls back to JVM target 24) and a deprecated `Unsafe` call warning from the DataStore protobuf dependency.

The signed APK verifies with the same release certificate as v1.0.0 (`08584910f251a6edab224f11f765868e3a4eb92ffb03a3b47894fcb10dd35374`) and contains none of the three removed MP3 files. APK SHA-256: `55dc0b95d9dfbcd9a08da1253b8b45df0d79c09b70191c4ef9df12307d5894b8`.

On the Motorola Moto G96 5G (Android 16 / API 36), `adb install -r` upgraded the existing signed install to version 1.0.2 and preserved local app data. The app opened, a catalog track (“Soni De Nakhre”) started, and Android's EchoWave media session reported `PLAYING` with the expected title and artist; the captured log scan had no EchoWave fatal exception. This was an upgrade/playback smoke check, not a clean-device run or completion of the full regression matrix above. The release notes disclose the unresolved provider-authorization and content-rights risks; publication does not resolve them.

## Automated checks

Run from the repository root on Windows:

```powershell
.\gradlew.bat test lint assembleDebug
```

Listening Summary unit coverage includes calendar period boundaries, the 30-second play rule, completion counts, repeat ranking, script-based language hints, opt-in day-part display, empty history, and the 12-month retained-history limit. Clearing the summary uses the same local history reset that clears Music DNA events/profile; favorites and playlists are unaffected by the implementation path.

Local audio routing unit coverage verifies that app-owned local IDs resolve without invoking the network stream resolver, missing local files fail without network fallback, and remote tracks retain the existing resolver behavior. Device verification should import a user-owned sample through the Android picker, play it with network disabled, seek, remove the imported copy, and verify that ordinary remote playback remains unchanged.

Recommendation unit coverage verifies that one listening event has less Music DNA influence than repeated evidence. Echo This uses the existing candidate pipeline, handles loading/error/empty results, and appends only explicitly selected results. Device verification should confirm candidate review leaves current playback and queue intact until Add is tapped; no provider result is guaranteed when the current catalog source is unavailable.

Recommendation explanation coverage checks that matching style, local Music DNA artist evidence, and favorite status appear as reasons when those signals participate in scoring. Listening Summary now displays the aggregate Music DNA profile, distinguishes an empty/early profile from an established one, respects the day-part display opt-in, and omits unavailable genre claims.

Unknown-metadata ranking coverage verifies candidates do not receive the freshness boost without a positive style, language, or era match, and that the explanation reports limited metadata instead of inventing a reason.

The completed Music DNA transparency increment passed `test` (171 tests across 34 suites; 0 failures/errors), `lint` (0 errors, 46 warnings, 3 hints), `assembleDebug`, and `assembleRelease`. On the Moto G96 5G (Android 16), the signed release displayed the artist/language profile and did not display the time-derived "Late-night listener" pattern with the time-of-day switch off. Echo This displayed specific DNA reasons where present and disclosed limited matching metadata for other candidates. No EchoWave fatal exception appeared in the captured log scan. The playback session was paused after checking. APK SHA-256: `AE55FFE895BFB7939D65ED2031801D1555CD9690173275BBE1BBB2295F88700E`.

## Music DNA and Echo This check (2026-10-20)

`test lint assembleDebug assembleRelease` completed successfully for this increment. The unit suite passed 169 tests across 34 suites with no failures/errors. Lint reported 0 errors, 46 warnings, and 3 hints. The Moto G96 5G running Android 16 installed the signed release in place with the existing certificate. Echo This opened for the playing "Beedi" seed and displayed ranked candidate tracks. Tapping Add changed that row to Added while the Now Playing mini-player continued to show "Beedi"; the active track was not replaced. Playback was returned to Beedi and paused after the check. The UI showed real candidates from the existing catalog source; this does not establish provider authorization or verify personalized ranking quality across listening histories. No EchoWave fatal exception appeared in the captured log scan. Release APK SHA-256: `83773334450C5A420EAE64937CA11E4DA57E90C80580E72AABA3E2473268A9F1`.

For a release candidate, also run:

```powershell
.\gradlew.bat assembleRelease bundleRelease
```

The v1.0.0 build was produced with release signing configured locally. The unit suite reported 72 tests with no failures/errors. Lint completed without errors and reported 49 warnings and 1 hint at that time; those findings still need review. The signed APK and AAB signatures were verified. These checks did not exercise playback on a clean device.

## Device regression matrix

Run on at least one clean physical device using the signed release APK. Record device, Android version, APK SHA-256, date, and outcome. Do not write private user data into the report.

| Area | Scenario | Expected outcome | v1.0.0 status |
| --- | --- | --- | --- |
| Install/upgrade | Clean install, open, upgrade over previous signed build | Launches; data migration and signing identity behave as intended | Not verified |
| Search | Empty input, no result, provider error, retry | Clear validation, empty/error states, recoverable retry | Not verified |
| Playback | Play, pause, next, previous, end of queue | UI, queue, notification, and lock-screen controls remain consistent | Not verified |
| Seeking | Repeated forward/back seek, including near start/end | Position remains accurate; no repeatable range/403 failure | Not verified |
| Network recovery | Offline, timeout, 403, 404, 500, expired URL | Bounded retries and understandable failure state | Not verified |
| Lifecycle | Background, lock, return to app, task removal, process recreation | Expected session and service behavior; no stale playback state | Not verified |
| Hardware controls | Headset, Bluetooth, notification, lock screen | Commands reach the current queue correctly | Not verified |
| Rapid selection | Tap several tracks quickly | Latest selection wins; no stale resolver result replaces it | Not verified |
| Library/settings | Favorites, playlists, history, name, palette, recent search | State persists and clear/remove actions work | Not verified |
| UI/accessibility | TalkBack, large font, smaller display, rotation if supported | Controls remain discoverable and layout usable | Not verified |
| R8/release | Exercise playback, lyrics, persistence in minified signed build | No missing-code or serialization failures | Not verified |

## v1.0.1 candidate device check (2026-10-10)

Device: Motorola Moto G96 5G (`cuscoi_g25`), Android 16 (API 36). Installed the current working-tree debug build over the existing app data before the version metadata was bumped to 1.0.1; the tested app code matches the candidate code.

| Area | Result |
| --- | --- |
| First track lyrics | “Saree Ke Fall Sa” displayed timed lyrics. The highlighted line changed as playback advanced. Tapping the lyric preview left the same track playing; it did not advance the queue. |
| Track change | Started “Lungi Dance (From \"Chennai Express\")”. The player changed title and artwork and did not show the previous track's lyric text while loading. |
| New track lyrics | LyricsPlus lookup returned no candidates and timed out; the UI ended at “Lyrics unavailable” with Retry. Playback continued on the new song. This confirms stale lyrics are cleared, but does not verify synced lyrics for this title. |
| Release behavior | Not verified. This was a debug build; a signed, minified release still needs device testing. |

The phone also reported an unrelated Bluetooth media session in `ERROR` state (“Bluetooth audio disconnected”); EchoWave's own media session reported `PLAYING` with the expected track during the checks above.

Automated checks for the 1.0.1 candidate source completed on 2026-10-10: `test lint assembleRelease bundleRelease` succeeded. Lint reported 49 warnings and 2 hints with no errors; review the generated `app/build/reports/lint-results-debug.html` before treating lint as clean. The signed release APK and AAB were signature-verified locally. Release-mode on-device behavior remains unverified.

The current source checkout was rechecked on 2026-10-10 with `test lint assembleDebug`. The forced `test --rerun-tasks` execution passed 159 tests across 31 test suites with no failures or errors. Lint completed with 0 errors, 49 warnings, and 2 hints; the warnings remain to be reviewed. The build emitted Kotlin/JDK target fallback warnings (the installed JDK target is newer than Kotlin's supported target); these are build-toolchain warnings, not proof that runtime behavior is correct. The debug APK installed on the connected Moto G96 5G and its launcher activity came to the foreground. This was a launch smoke check only; it does not replace the release-mode device regression matrix or verify network playback.

## Local audio import implementation check (2026-10-20)

On the Moto G96 5G running Android 16, installed the signed release APK over the previous installation after verifying the signer certificate matched; app data was preserved. The Library's On device tab and empty state opened. Imported a self-generated WAV test tone using the Android system picker. With Wi-Fi and mobile data disabled, the EchoWave Media3 session reported `PLAYING` for the local track. Removed the imported app-folder copy in EchoWave and removed the test source file from phone Downloads; the tab returned to its empty state. Restored Wi-Fi and mobile data to their originally enabled state. A captured log scan showed no EchoWave fatal exception. This verifies the basic picker/import/play-while-offline/delete path only; it does not verify large-file handling, process restart, seek behavior, or every supported codec. No personal or third-party audio was opened or copied.

## Listening Summary implementation check (2026-10-20)

`test` passed 165 unit tests across 33 test suites. `lint` completed with 0 errors, 46 warnings, and 2 hints; warnings remain for review. `assembleDebug` and `assembleRelease` both succeeded. The release APK signer certificate matched the installed app before `adb install -r`; the update preserved existing app data. On the Moto G96 5G running Android 16, the Listening Summary screen opened and displayed locally recorded listening time, play/completion totals, artist and track rankings, and empty states for repeat/new-artist sections. The singular count rendered as “1 play.” The optional time-of-day view remained off. Captured logs contained no EchoWave fatal exception. This was a screen smoke check: period changes, clearing data, time-of-day opt-in, playback accounting, and network/offline playback were not exercised. The final release APK SHA-256 was `3305B74F76D9C060F2C5CD63A4AA44314AE95857ED40CA0A821E499394BC2ACE`.

After removing the unused MP3 files, `test lint assembleRelease` was rerun on 2026-10-10 and succeeded. The fresh unit run again passed 159 tests in 31 suites. Lint reported 0 errors, 46 warnings, and 2 hints. `app-release.apk` verified with `apksigner`; its certificate SHA-256 matches the v1.0.0 APK certificate (`08584910f251a6edab224f11f765868e3a4eb92ffb03a3b47894fcb10dd35374`). The release APK archive contains none of the three removed MP3 resources. APK SHA-256: `F388B52ADA3E1D7DAEE0A49710BDCCD290509CB019846A5650D56A193FD27C20`. This release build has not been installed on a device or published; the provider authorization gate remains open.

After adding the GitHub release update chip, `test lint assembleDebug assembleRelease` succeeded on 2026-10-10. The fresh unit run passed 159 tests in 31 suites; lint reported 0 errors, 46 warnings, and 2 hints. The signed release APK verifies with the same certificate as v1.0.0, excludes the removed MP3 resources, and has SHA-256 `89DC8359D3B83DD048E57E29DD24D28C76FC3A6A57E128AB1E20DC5A27346075`. The debug build installed and launched on the Moto G96 5G without an EchoWave fatal exception in the captured logs. At test time GitHub's latest release was v1.0.0 while this candidate reports 1.0.1, so no update chip should be offered; an actual newer-release chip tap was not exercised on-device. Release-mode device regression remains unverified. The v1.0.1 APK was subsequently published with provider authorization and content-rights risks disclosed in its release notes; publication does not clear those risks.

## Evidence recorded for v1.0.0

- `test lint assembleRelease bundleRelease` succeeded in the local development environment.
- `apksigner` verified the release APK; `jarsigner` verified the release AAB.
- A debug build was installed/launched for a visual UI smoke check. Full stream playback and the device regression matrix above were not run.
- The GitHub `Publish EchoWave APK` workflow completed successfully and published the APK/checksum assets for tag `v1.0.0`.
- Lint warnings, provider-term questions, privacy/backup decisions, complete dependency inventory, and device playback checks remain follow-up work.

## Release evidence to retain

Keep the source commit and tag, test/lint reports, signed artifact checksums, signer certificate fingerprint, device test record, dependency/SBOM report, and release notes together. Never store the private signing key or its password in the repository or CI logs.
