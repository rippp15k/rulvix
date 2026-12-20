package com.rulvix.ui.player

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Finds the subtitle offset that best matches the dialogue: the voice probability from [SileroVad]
 * (one value per 32 ms) is cross-correlated with "a subtitle line is on screen" (ffsubsync idea).
 */
object SubtitleAutoSync {
    private const val FRAME_MS = SileroVad.FRAME_MS
    const val MIN_FRAMES = 625          // 20 s of audio
    private const val MAX_FRAMES = 3750 // analyze at most the latest 120 s

    /** @param accepted false means the best guess was not clear enough to apply automatically. */
    data class Result(val offsetMs: Long, val confidence: Float, val accepted: Boolean)

    /**
     * @param probs media-time frame index (ms / 32) -> voice probability 0..1
     * @return offset to add to the player position (same meaning as the player's subtitle offset)
     */
    fun solve(probs: Map<Long, Float>, cues: List<SubtitleCue>, maxShiftMs: Long = 30_000L): Result? {
        if (probs.size < MIN_FRAMES || cues.isEmpty()) return null
        val hi = probs.keys.max()
        val lo = max(probs.keys.min(), hi - MAX_FRAMES + 1)
        val n = (hi - lo + 1).toInt()
        if (n < MIN_FRAMES) return null

        var sum = 0.0
        var cnt = 0
        for (i in 0 until n) { val p = probs[lo + i] ?: continue; sum += p; cnt++ }
        if (cnt < MIN_FRAMES) return null
        val mean = sum / cnt
        val speech = DoubleArray(n) { i -> (probs[lo + i]?.toDouble() ?: mean) - mean }
        var energy = 0.0
        for (v in speech) energy += v * v
        if (energy / n < 1e-4) return null // no voice contrast at all (silence or only music)

        val shiftBins = (maxShiftMs / FRAME_MS).toInt()
        val gridSize = n + 2 * shiftBins + 1
        val gridStart = lo - shiftBins
        val active = DoubleArray(gridSize)
        for (cue in cues) {
            val a = (cue.startMs / FRAME_MS - gridStart).coerceAtLeast(0L)
            val b = (cue.endMs / FRAME_MS - gridStart).coerceAtMost((gridSize - 1).toLong())
            if (b < a) continue
            for (g in a.toInt()..b.toInt()) active[g] = 1.0
        }
        val activeMean = active.average()
        for (g in 0 until gridSize) active[g] -= activeMean

        val corr = DoubleArray(2 * shiftBins + 1)
        for (s in corr.indices) {
            var acc = 0.0
            for (i in 0 until n) acc += speech[i] * active[i + s]
            corr[s] = acc / n
        }

        var best = 0
        for (s in corr.indices) if (corr[s] > corr[best]) best = s
        val cMean = corr.average()
        var cVar = 0.0
        for (v in corr) cVar += (v - cMean) * (v - cMean)
        val cStd = sqrt(cVar / corr.size)
        if (cStd <= 1e-12) return null
        val score = (corr[best] - cMean) / cStd

        // The runner-up away from the winner (more than 1.5 s) must be clearly weaker.
        var second = Double.NEGATIVE_INFINITY
        for (s in corr.indices) if (abs(s - best) > 47 && corr[s] > second) second = corr[s]
        val clearWinner = corr[best] > 0 && second < corr[best] * 0.9

        return Result(
            offsetMs = (best - shiftBins) * FRAME_MS,
            confidence = score.toFloat(),
            accepted = score >= 2.8 && clearWinner
        )
    }
}
