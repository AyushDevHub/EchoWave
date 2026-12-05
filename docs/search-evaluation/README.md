# Search Evaluation Framework

`MULTILINGUAL_TEST_DATASET.json` contains 500 query scenarios across the 39 requested language/category labels and ten query styles. Six entries anchor user supplied/known cases; the other templates require verified catalog targets before they become relevance judgments. This is intentional: no recording, artist credit, or availability is asserted without evidence.

`SEARCH_TEST_RESULTS.json` is the run ledger. Record provider status distinctly (`success`, `zero_results`, `failure`, `missing_data`, `bad_metadata`, `unavailable_recording`) and keep raw provider metadata separate from normalized/final results. Never encode an unattempted case as zero results.

The pure Kotlin `SearchEvaluation` calculator scores only `SUCCESS` cases. Graded relevance uses 3 exact recording, 2 alternate recording, 1 related entity, and 0 irrelevant. Latencies and suggestion observations are measured per case. Metric fields remain null in `SEARCH_QUALITY_METRICS.json` until an actual runner fills them.

Add catalog-backed entries by editing the JSON only; no application code change is needed. Keep expected IDs/judgments independent of `SearchResultRanker` output. The UI diagnostic runner/provider comparison is not yet implemented; the current report says so rather than implying it exists.
