package com.auralis.ui.nowplaying.lyrics

import kotlin.math.abs

/** Timestamped player position consumed by [LyricClock]. */
data class LyricClockSample(
    val positionMs: Long,
    val sampledAtNanos: Long,
    val discontinuity: Long,
    val isPlaying: Boolean,
)

/**
 * Frame-steered lyric time. Player samples are evidence about the playback clock, not values to
 * assign directly to the UI clock; this keeps the word sweep moving smoothly between 2 Hz reports.
 */
class LyricClock(startMs: Long = 0L) {
    var displayedMs: Double = startMs.toDouble()
        private set

    private var previousFrame = Double.NaN
    private var previousPosition = Long.MIN_VALUE
    private var previousSample = Long.MIN_VALUE
    private var discontinuity: Long? = null
    private var anchorTime = Double.NaN
    private var anchorPosition = 0.0
    private var rate = 1.0
    private var settledRate = false
    private var heldAt = Double.NEGATIVE_INFINITY
    private var heldDiscontinuity: Long? = null
    private var pendingJump = false
    private var suspectTime = Double.NaN
    private var suspectPosition = 0L
    private var rejects = 0
    private var glideTime = Double.NaN
    private var glideOffset = 0.0
    private var correctionGlide = false
    private val historyTime = DoubleArray(HISTORY)
    private val historyPosition = DoubleArray(HISTORY)
    private var historyCount = 0

    /** Drop frame continuity after pause/background. The next sample starts a fresh run. */
    fun restart() {
        previousFrame = Double.NaN
        pendingJump = false
        glideTime = Double.NaN
        clearSuspect()
    }

    /** Record a stopped sample. An unchanged paused position preserves the displayed baseline. */
    fun hold(sample: LyricClockSample, nowNanos: Long, preserveDisplay: Boolean = false): Long {
        restart()
        if (!preserveDisplay || heldDiscontinuity != sample.discontinuity) {
            displayedMs = sample.positionMs.toDouble()
        }
        heldAt = toMs(nowNanos)
        heldDiscontinuity = sample.discontinuity
        discontinuity = sample.discontinuity
        previousPosition = sample.positionMs
        previousSample = sample.sampledAtNanos
        return displayedMs.toLong()
    }

    /**
     * Advance to a frame using a timestamped player sample. Only a changed discontinuity permits
     * a backward move; all ordinary corrections are rate-limited.
     */
    fun frame(frameNanos: Long, sample: LyricClockSample): Long {
        if (!sample.isPlaying) return hold(sample, frameNanos, preserveDisplay = true)

        val now = toMs(frameNanos)
        val sampleTime = if (sample.sampledAtNanos > 0L) toMs(sample.sampledAtNanos) else Double.NaN
        val firstFrame = previousFrame.isNaN()
        val announcedJump = discontinuity != null && discontinuity != sample.discontinuity
        if (announcedJump && !firstFrame) pendingJump = true
        discontinuity = sample.discontinuity

        val newSample = sample.positionMs != previousPosition ||
            (sample.sampledAtNanos > 0L && sample.sampledAtNanos != previousSample)
        previousPosition = sample.positionMs
        previousSample = sample.sampledAtNanos

        if (firstFrame) {
            previousFrame = now
            val pausedSample = sampleTime.isNaN() || sampleTime <= heldAt
            val takenAt = if (pausedSample) now else minOf(sampleTime, now)
            anchor(takenAt, sample.positionMs.toDouble())
            val target = targetAt(now)
            val resuming = heldDiscontinuity == sample.discontinuity
            heldDiscontinuity = null
            if (!resuming || target >= displayedMs) displayedMs = target
            return displayedMs.toLong()
        }

        val dt = (now - previousFrame).coerceAtLeast(0.0)
        previousFrame = now
        advance(now, dt)

        if (newSample) {
            val takenAt = if (sampleTime.isNaN()) now else minOf(sampleTime, now)
            val priorTarget = targetAt(now)
            if (takenAt >= anchorTime || pendingJump) accept(now, takenAt, sample.positionMs)
            if (correctionGlide && !glideTime.isNaN() && targetAt(now) < priorTarget) glideTime = Double.NaN
        }
        return displayedMs.toLong()
    }

    private fun accept(now: Double, takenAt: Double, position: Long) {
        if (pendingJump) {
            pendingJump = false
            clearSuspect()
            anchor(takenAt, position.toDouble())
            val offset = displayedMs - targetAt(now)
            if (abs(offset) > GLIDE_MAX_MS) {
                displayedMs = targetAt(now)
                glideTime = Double.NaN
            } else {
                glideTime = now
                glideOffset = offset
                correctionGlide = false
            }
            return
        }

        val elapsed = takenAt - anchorTime
        val expected = anchorPosition + elapsed * rate
        if (abs(position - expected) <= tolerance(elapsed)) {
            clearSuspect()
            anchor(takenAt, position.toDouble(), continuing = true)
            return
        }

        val suspectElapsed = takenAt - suspectTime
        val confirmsSuspect = !suspectTime.isNaN() && suspectElapsed >= 0.0 &&
            abs(position - (suspectPosition + suspectElapsed * rate)) <= tolerance(suspectElapsed)
        rejects++
        when {
            confirmsSuspect -> {
                val oldTime = suspectTime
                val oldPosition = suspectPosition.toDouble()
                clearSuspect()
                anchor(oldTime, oldPosition)
                anchor(takenAt, position.toDouble(), continuing = true)
            }
            rejects > MAX_REJECTIONS -> {
                clearSuspect()
                anchor(takenAt, position.toDouble())
            }
            else -> {
                suspectTime = takenAt
                suspectPosition = position
            }
        }
    }

    private fun anchor(time: Double, position: Double, continuing: Boolean = false) {
        anchorTime = time
        anchorPosition = position
        if (!continuing) historyCount = 0
        if (historyCount == HISTORY) {
            historyTime.copyInto(historyTime, 0, 1, HISTORY)
            historyPosition.copyInto(historyPosition, 0, 1, HISTORY)
            historyCount--
        }
        historyTime[historyCount] = time
        historyPosition[historyCount] = position
        historyCount++
        learnRate()
    }

    private fun learnRate() {
        val newest = historyCount - 1
        if (newest < 1) return
        var oldest = 0
        while (oldest < newest && historyTime[newest] - historyTime[oldest] > RATE_WINDOW_MS) oldest++
        val span = historyTime[newest] - historyTime[oldest]
        if (span >= MIN_RATE_SPAN_MS) {
            rate = ((historyPosition[newest] - historyPosition[oldest]) / span).coerceIn(MIN_RATE, MAX_RATE)
            settledRate = true
        } else {
            val pairSpan = historyTime[newest] - historyTime[newest - 1]
            if (!settledRate && pairSpan >= MIN_PAIR_SPAN_MS) {
                val measured = ((historyPosition[newest] - historyPosition[newest - 1]) / pairSpan)
                    .coerceIn(MIN_RATE, MAX_RATE)
                rate += (measured - rate) * PAIR_LEARNING
            }
        }
    }

    private fun tolerance(elapsed: Double): Double =
        OUTLIER_MS + abs(elapsed) * if (settledRate) RATE_SLACK else UNSETTLED_RATE_SLACK

    private fun clearSuspect() {
        suspectTime = Double.NaN
        rejects = 0
    }

    private fun advance(now: Double, dt: Double) {
        val target = targetAt(now)
        val step = dt * rate
        val error = target - (displayedMs + step)
        when {
            !glideTime.isNaN() -> {
                val progress = (now - glideTime) / GLIDE_MS
                if (progress >= 1.0) {
                    displayedMs = target
                    glideTime = Double.NaN
                } else {
                    displayedMs = target + glideOffset * (1.0 - smoothstep(progress))
                }
            }
            error >= LOST_MS -> displayedMs = target
            error >= GLIDE_FROM_MS -> {
                glideTime = now - dt
                glideOffset = displayedMs - (target - step)
                correctionGlide = true
                displayedMs = target + glideOffset * (1.0 - smoothstep(dt / GLIDE_MS))
            }
            else -> {
                val correction = error * (dt / (dt + CORRECTION_MS))
                displayedMs += step + correction.coerceIn(-MAX_SLOW * step, MAX_SLEW * step)
            }
        }
    }

    private fun targetAt(time: Double): Double = anchorPosition + (time - anchorTime) * rate

    private fun toMs(nanos: Long): Double = nanos / 1_000_000.0

    private fun smoothstep(value: Double): Double {
        val t = value.coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    private companion object {
        const val OUTLIER_MS = 250.0
        const val RATE_SLACK = 0.2
        const val UNSETTLED_RATE_SLACK = 0.75
        const val MAX_REJECTIONS = 2
        const val MIN_RATE_SPAN_MS = 900.0
        const val RATE_WINDOW_MS = 4_000.0
        const val HISTORY = 16
        const val MIN_PAIR_SPAN_MS = 300.0
        const val PAIR_LEARNING = 0.5
        const val MIN_RATE = 0.25
        const val MAX_RATE = 4.0
        const val CORRECTION_MS = 600.0
        const val MAX_SLEW = 0.25
        const val MAX_SLOW = 0.5
        const val GLIDE_FROM_MS = 300.0
        const val GLIDE_MS = 260.0
        const val GLIDE_MAX_MS = 2_000.0
        const val LOST_MS = 3_000.0
    }
}
