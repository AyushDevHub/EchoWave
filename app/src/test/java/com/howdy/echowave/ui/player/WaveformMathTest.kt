package com.howdy.echowave.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WaveformMathTest {
    private val usableHeight = 900f
    private val waterBase = 400f

    @Test fun `wrapping the phase does not move the crest`() {
        for (layer in 0..2) {
            for (t in listOf(0f, 0.13f, 0.5f, 0.77f, 1f)) {
                // Phase 1 and phase 0 must be the same point of every sine.
                val atWrap = waveCrestY(t, layer, 1f, 0.37f, usableHeight, waterBase)
                val atZero = waveCrestY(t, layer, 0f, 0.37f, usableHeight, waterBase)
                assertEquals(atZero, atWrap, 0.01f)
            }
        }
    }

    @Test fun `approaching the wrap is continuous`() {
        val step = 0.0001f
        for (layer in 0..2) {
            for (t in listOf(0f, 0.31f, 0.62f, 1f)) {
                val before = waveCrestY(t, layer, 1f - step, 0.21f, usableHeight, waterBase)
                val after = waveCrestY(t, layer, 0f, 0.21f, usableHeight, waterBase)
                assertEquals(after, before, 1f)
            }
        }
    }

    @Test fun `phase advances the wave shape`() {
        // A single sample can land on a zero-crossing, so compare the whole
        // curve: a different phase must move the water somewhere.
        val steps = (0..9).map { it / 10f }
        val shifted = steps.map { t -> waveCrestY(t, 0, 0.1f, 0.2f, usableHeight, waterBase) }
        val later = steps.map { t -> waveCrestY(t, 0, 0.2f, 0.2f, usableHeight, waterBase) }
        val maxDelta = steps.indices.maxOf { kotlin.math.abs(shifted[it] - later[it]) }
        assertNotEquals(0f, maxDelta, 1f)
    }
}
