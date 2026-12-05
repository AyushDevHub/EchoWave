package com.howdy.echowave

import com.howdy.echowave.domain.usecase.ProviderStatus
import com.howdy.echowave.domain.usecase.SearchEvaluation
import com.howdy.echowave.domain.usecase.SearchEvaluationCase
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchEvaluationTest {
    @Test fun `ranking metrics use graded judgments and exclude provider failures`() {
        val success = SearchEvaluationCase(
            id = "exact", query = "song", expectedIds = setOf("right"),
            gradesById = mapOf("right" to 3, "cover" to 2, "related" to 1, "wrong" to 0),
            actualIds = listOf("right", "cover", "related", "wrong"), latencyMs = 120,
            providerStatus = ProviderStatus.SUCCESS, suggestionsAppeared = true,
        )
        val failure = success.copy(id = "failed", providerStatus = ProviderStatus.FAILURE)
        val metrics = SearchEvaluation.metrics(listOf(success, failure))
        assertEquals(1.0, metrics.precisionAt1, 0.0)
        assertEquals(0.6, metrics.precisionAt5, 0.0)
        assertEquals(1, metrics.evaluatedCases)
        assertEquals(0.5, metrics.providerFailureRate, 0.0)
        assertEquals(120.0, metrics.averageLatencyMs!!, 0.0)
    }
}
