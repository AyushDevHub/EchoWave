package com.howdy.echowave.domain.usecase

import kotlin.math.ln

/** Provider-independent evaluation records. Expected judgments live in JSON fixtures. */
data class SearchEvaluationCase(
    val id: String,
    val query: String,
    val expectedIds: Set<String>,
    val gradesById: Map<String, Int>,
    val actualIds: List<String>,
    val latencyMs: Long? = null,
    val providerStatus: ProviderStatus = ProviderStatus.NOT_RUN,
    val suggestionsAppeared: Boolean? = null,
    val selectedSuggestionCorrect: Boolean? = null,
)

enum class ProviderStatus { NOT_RUN, SUCCESS, ZERO_RESULTS, FAILURE, MISSING_DATA, UNAVAILABLE_RECORDING, BAD_METADATA }

data class SearchEvaluationMetrics(
    val precisionAt1: Double,
    val precisionAt5: Double,
    val recallAt5: Double,
    val meanReciprocalRank: Double,
    val ndcgAt5: Double,
    val autocompleteSuccessRate: Double?,
    val exactArtistTitleMatchRate: Double?,
    val averageLatencyMs: Double?,
    val p95LatencyMs: Long?,
    val providerFailureRate: Double,
    val evaluatedCases: Int,
)

object SearchEvaluation {
    /** Only provider-success cases contribute ranking metrics; missing catalog rows are diagnosed separately. */
    fun metrics(cases: List<SearchEvaluationCase>): SearchEvaluationMetrics {
        val evaluated = cases.filter { it.providerStatus == ProviderStatus.SUCCESS }
        fun avg(f: (SearchEvaluationCase) -> Double): Double? =
            evaluated.takeIf { it.isNotEmpty() }?.map(f)?.average()
        val latencies = evaluated.mapNotNull { it.latencyMs }.sorted()
        val suggestionCases = cases.filter { it.suggestionsAppeared != null }
        val exactCases = evaluated.filter { it.expectedIds.isNotEmpty() }
        return SearchEvaluationMetrics(
            precisionAt1 = avg { c -> if ((c.gradesById[c.actualIds.firstOrNull()] ?: 0) > 0) 1.0 else 0.0 } ?: 0.0,
            precisionAt5 = avg { c -> c.actualIds.take(5).count { (c.gradesById[it] ?: 0) > 0 } / 5.0 } ?: 0.0,
            recallAt5 = avg { c -> if (c.expectedIds.isEmpty()) 0.0 else c.actualIds.take(5).count(c.expectedIds::contains).toDouble() / c.expectedIds.size } ?: 0.0,
            meanReciprocalRank = avg { c ->
                val rank = c.actualIds.indexOfFirst { (c.gradesById[it] ?: 0) > 0 }
                if (rank < 0) 0.0 else 1.0 / (rank + 1)
            } ?: 0.0,
            ndcgAt5 = avg { c -> ndcg(c.actualIds.take(5).map { c.gradesById[it] ?: 0 }, c.gradesById.values.sortedDescending().take(5)) } ?: 0.0,
            autocompleteSuccessRate = suggestionCases.takeIf { it.isNotEmpty() }?.count {
                it.suggestionsAppeared == true && (it.selectedSuggestionCorrect != false)
            }?.toDouble()?.div(suggestionCases.size),
            exactArtistTitleMatchRate = exactCases.takeIf { it.isNotEmpty() }?.count { c -> c.actualIds.firstOrNull() in c.expectedIds }?.toDouble()?.div(exactCases.size),
            averageLatencyMs = latencies.takeIf { it.isNotEmpty() }?.average(),
            p95LatencyMs = latencies.takeIf { it.isNotEmpty() }?.let { it[((it.size * 0.95).toInt() - 1).coerceAtLeast(0)] },
            providerFailureRate = if (cases.isEmpty()) 0.0 else cases.count { it.providerStatus == ProviderStatus.FAILURE }.toDouble() / cases.size,
            evaluatedCases = evaluated.size,
        )
    }

    private fun ndcg(actual: List<Int>, ideal: List<Int>): Double {
        fun dcg(grades: List<Int>) = grades.mapIndexed { index, grade ->
            (Math.pow(2.0, grade.toDouble()) - 1.0) / (ln((index + 2).toDouble()) / ln(2.0))
        }.sum()
        val best = dcg(ideal)
        return if (best == 0.0) 0.0 else dcg(actual) / best
    }
}
