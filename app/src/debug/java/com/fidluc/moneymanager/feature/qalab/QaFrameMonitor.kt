package com.fidluc.moneymanager.feature.qalab

import android.os.StrictMode
import android.view.Choreographer
import androidx.compose.runtime.Immutable

@Immutable
data class FrameMetricsSnapshot(
    val isMonitoring: Boolean = false,
    val totalFrames: Int = 0,
    val jankyFrames: Int = 0,
    val severeJankFrames: Int = 0,
    val p95Ms: Double = 0.0,
    val maxMs: Double = 0.0
)

/**
 * Lightweight zero-dependency Choreographer frame-timing sampler and StrictMode toggle
 * for debug-only QA Lab profiling.
 */
internal class QaFrameMonitor(
    private val windowSize: Int = 240,
    private val onSnapshot: (FrameMetricsSnapshot) -> Unit
) : Choreographer.FrameCallback {

    private var running = false
    private var lastFrameNs = 0L
    private var totalFrames = 0
    private var jankyFrames = 0
    private var severeJankFrames = 0
    private var maxMs = 0.0
    private val window = DoubleArray(windowSize)
    private var windowCount = 0
    private var windowIndex = 0
    private var emitCounter = 0

    fun start() {
        if (running) return
        running = true
        lastFrameNs = 0L
        totalFrames = 0
        jankyFrames = 0
        severeJankFrames = 0
        maxMs = 0.0
        windowCount = 0
        windowIndex = 0
        emitCounter = 0
        Choreographer.getInstance().postFrameCallback(this)
        onSnapshot(FrameMetricsSnapshot(isMonitoring = true))
    }

    fun stop() {
        if (!running) return
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        onSnapshot(buildSnapshot(monitoring = false))
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (lastFrameNs != 0L) {
            val deltaMs = (frameTimeNanos - lastFrameNs) / 1_000_000.0
            totalFrames++
            if (deltaMs > 16.67) jankyFrames++
            if (deltaMs > 33.33) severeJankFrames++
            if (deltaMs > maxMs) maxMs = deltaMs
            window[windowIndex] = deltaMs
            windowIndex = (windowIndex + 1) % windowSize
            if (windowCount < windowSize) windowCount++
            emitCounter++
            if (emitCounter >= 12) {
                emitCounter = 0
                onSnapshot(buildSnapshot(monitoring = true))
            }
        }
        lastFrameNs = frameTimeNanos
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun buildSnapshot(monitoring: Boolean): FrameMetricsSnapshot {
        val p95 = if (windowCount == 0) {
            0.0
        } else {
            val copy = window.copyOf(windowCount)
            copy.sort()
            val idx = ((windowCount - 1) * 0.95).toInt().coerceIn(0, windowCount - 1)
            copy[idx]
        }
        return FrameMetricsSnapshot(
            isMonitoring = monitoring,
            totalFrames = totalFrames,
            jankyFrames = jankyFrames,
            severeJankFrames = severeJankFrames,
            p95Ms = p95,
            maxMs = maxMs
        )
    }
}

internal object QaStrictModeController {
    private var enabled = false

    fun isEnabled(): Boolean = enabled

    fun setEnabled(enable: Boolean) {
        enabled = enable
        if (enable) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
        } else {
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.LAX)
        }
    }
}
