# Contributing to EchoWave

Thank you for taking the time to improve EchoWave. Useful contributions include reproducible bug reports, focused code changes, accessibility fixes, test coverage, and clearer documentation.

## Before you start

1. Search the [issue tracker](https://github.com/AyushDevHub/EchoWave/issues) and pull requests for related work.
2. Read the [Code of Conduct](CODE_OF_CONDUCT.md), [architecture guide](ARCHITECTURE.md), and [developer setup](docs/SETUP.md).
3. For changes involving a provider or third-party material, review the [provider notes](docs/INNER_TUBE_NOTES.md), [credits](CREDITS.md), and [third-party notices](THIRD_PARTY_NOTICES.md).
4. Keep credentials, cookies, PO tokens, request headers, signed URLs, private listening history, and copyrighted media out of issues and pull requests.

For a vulnerability, use the private process in [SECURITY.md](SECURITY.md), not a public issue.

## Report a bug

Use the [bug report form](https://github.com/AyushDevHub/EchoWave/issues/new?template=bug_report.yml). Include the EchoWave version, Android version, device model, the expected and actual behavior, and the shortest steps that reproduce the problem. Add a screenshot or redacted log only when it helps explain the issue.

## Propose a change

Open an issue using the [feature request form](https://github.com/AyushDevHub/EchoWave/issues/new?template=feature_request.yml) for substantial product changes. Explain the user need and intended behavior before building a large change around an assumption.

Keep pull requests focused. Describe the user-visible outcome, the implementation, and any trade-offs. Link the related issue when there is one. A submitted change may need revisions and is not guaranteed to be merged.

## Engineering guidelines

- Protect playback reliability and the existing queue before adding lower-priority features.
- Keep UI playback state and actions behind `PlaybackController`; UI code must not access ExoPlayer directly.
- Implement catalog sources through `domain/source/MusicSource.kt` and stream resolvers through `domain/source/StreamResolver.kt`. Bind them in `AppContainer.kt`.
- Keep AI integrations within `features/ai/`. Playback and persistence layers must not call AI services.
- Give each new user flow loading, empty, and recoverable error states.
- Keep provider terms, privacy, content rights, and reliability in scope when changing network integrations. Do not bypass provider restrictions or describe undocumented access as authorized.
- Preserve existing licenses. Update `CREDITS.md` and `THIRD_PARTY_NOTICES.md` when adding dependencies, assets, or reused code.
- Update user and developer documentation when behavior, setup, privacy, or release procedures change.

## Validate your change

Run the checks that apply to the change from the repository root:

```powershell
.\gradlew.bat test
.\gradlew.bat lint
.\gradlew.bat assembleDebug
```

On macOS or Linux, use `./gradlew test`, `./gradlew lint`, and `./gradlew assembleDebug`. Describe the checks you actually ran and their outcome. For changes to playback, sources, resolvers, or persistence, include relevant physical-device checks in the pull request. Do not report an unrun test or device scenario as passing.

Use the [pull request template](.github/PULL_REQUEST_TEMPLATE.md) to record validation, compatibility, privacy, and attribution impact.

## Review

Maintainers review contributions for correctness, scope, playback reliability, tests, accessibility, privacy, and licensing. Keep discussion constructive and follow the [Code of Conduct](CODE_OF_CONDUCT.md).
