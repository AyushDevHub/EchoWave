# Search Test Report

## Status

The 500-case multilingual evaluation inventory and metric calculator are present. The live provider sweep has **not been run**, so this report does not claim successful language coverage or measured search quality. Six seed expectations are still marked unverified; 494 scenario templates need catalog-backed queries and independent expected judgments. `SEARCH_TEST_RESULTS.json` distinguishes not run from zero results.

## Inventory coverage

There are 500 scenarios for 39 requested language/category labels, with ten styles: exact, partial, title plus artist, artist only, transliteration, misspelling, mixed-language, album/movie, version-specific, and ambiguous. The six seed examples cover Hindi, Bengali, and English only. Template coverage is a test design slot, not evidence of results for that language.

## Metrics

Precision@1, Precision@5, Recall@5, MRR, NDCG@5, autocomplete success, exact artist-title match, mean/p95 latency, and provider failure rate are supported by the Kotlin evaluator. All values are currently **not measured** and remain null in `SEARCH_QUALITY_METRICS.json`. Ranking metrics only use successful provider responses; missing metadata, failed provider calls, and unavailable recordings are separate statuses.

## Existing regression coverage

`SearchResultRankerTest` includes Teri Meri Kahani / Arijit Singh / Gabbar Is Back ordering and wrong-artist cases. Existing search tests cover stale autocomplete responses. A new ViewModel regression ensures typed suggestions exclude history. Existing Unicode matching and suggestion parser tests cover normalization and response handling.

## Moto G96

The connected device is identified by ADB as `moto_g96_5G`. A debug install and interactive verification were not completed because Android Gradle compilation fails during JDK image transformation: the active VS Code JDK 25 path lacks `jlink.exe`. Kotlin compilation completed, but unit tests/APK assembly did not.

## Known limits

- Search currently relies on YouTube Music/YouTube provider flows; catalog presence and regional response vary.
- No live 500-query capture, diagnostic test screen, or cross-provider comparison runner is implemented yet.
- Romanization is not automatic translation. Original provider metadata remains the display value.
- A 500-query inventory is not proof of universal language coverage.
