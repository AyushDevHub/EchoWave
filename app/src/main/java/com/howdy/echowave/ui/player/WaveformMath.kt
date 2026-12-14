package com.howdy.echowave.ui.player

import kotlin.math.PI
import kotlin.math.sin

/**
 * Speed of the shared wave phase, in cycles per second.
 *
 * Every layer multiplies this by an integer, so wrapping the phase at 1 is
 * invisible: `sin(2π·n·(φ+1)) == sin(2π·n·φ)` for integer `n`. Fractional
 * multipliers are what used to make the water "snap" every few seconds.
 */
internal const val WAVE_PHASE_PER_SECOND = 0.04f

/**
 * Height of one water layer at horizontal position [t] (0..1).
 *
 * [phase] is expected in 0..1 and may wrap; all multipliers applied to it are
 * integers so wrapping never produces a discontinuity. Kept free of Compose
 * types so the seam can be unit-tested.
 */
internal fun waveCrestY(
    t: Float,
    layer: Int,
    phase: Float,
    drift: Float,
    usableHeight: Float,
    waterBase: Float,
): Float {
    val twoPi = (2f * PI).toFloat()
    val layerPhase = drift * twoPi + layer * 2.1f
    // Back swells ride higher and larger; the front swell sits lowest.
    val base = waterBase + usableHeight * (layer * 0.11f)
    val amplitude = usableHeight * (0.10f - layer * 0.005f)
    val cycles = 0.9f + layer * 0.35f
    val primary = sin(t * twoPi * cycles + phase * twoPi * (4f + layer) + layerPhase)
    val detail = sin(t * twoPi * (cycles + 1.3f) - phase * twoPi * 5f + layerPhase * 1.7f)
    return base + amplitude * (0.82f * primary + 0.18f * detail)
}
