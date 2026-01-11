package com.daylink.app.utils

import android.util.Log
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.system.measureTimeMillis

/**
 * PerformanceLogger - Central performance monitoring utility
 *
 * Features:
 * - Local timing measurements with thresholds
 * - Firebase Performance trace integration
 * - Automatic slow operation detection (>2s)
 * - Structured logging for analysis
 *
 * Part of Feature 020: Phase 9 - T132 (Performance Monitoring)
 *
 * Usage:
 * ```kotlin
 * performanceLogger.measureOperation("loadPage") {
 *     // ... expensive operation
 * }
 * ```
 */
@Singleton
class PerformanceLogger @Inject constructor() {

    companion object {
        const val TAG = "PerformanceLogger"
        const val SLOW_THRESHOLD_MS = 2000L // 2 seconds
        const val WARNING_THRESHOLD_MS = 1000L // 1 second
    }

    val firebasePerf = FirebasePerformance.getInstance()

    /**
     * Measure operation duration and log if exceeds thresholds
     *
     * @param operationName Descriptive name for the operation
     * @param attributes Optional Firebase Performance attributes
     * @param block Operation to measure
     * @return Result of the operation
     */
    inline fun <T> measureOperation(
        operationName: String,
        attributes: Map<String, String> = emptyMap(),
        block: () -> T
    ): T {
        var trace: Trace? = null
        var result: T

        try {
            // Start Firebase trace
            trace = firebasePerf.newTrace(operationName).apply {
                attributes.forEach { (key, value) ->
                    putAttribute(key, value)
                }
                start()
            }

            // Measure execution time
            val duration = measureTimeMillis {
                result = block()
            }

            // Log based on thresholds
            when {
                duration >= SLOW_THRESHOLD_MS -> {
                    Log.w(TAG, "SLOW: $operationName took ${duration}ms")
                    trace?.putMetric("slow_operation", 1L)
                }
                duration >= WARNING_THRESHOLD_MS -> {
                    Log.i(TAG, "WARN: $operationName took ${duration}ms")
                    trace?.putMetric("warning_operation", 1L)
                }
                else -> {
                    Log.d(TAG, "OK: $operationName took ${duration}ms")
                }
            }

            trace?.putMetric("duration_ms", duration)

        } finally {
            trace?.stop()
        }

        return result
    }

    /**
     * Log page load time
     * Performance target: <2s for 200 blocks
     */
    fun logPageLoad(pageId: String, blockCount: Int, durationMs: Long) {
        val status = when {
            durationMs < 2000 -> "PASS"
            durationMs < 3000 -> "WARN"
            else -> "FAIL"
        }

        Log.i(TAG, "PageLoad [$status]: pageId=$pageId, blocks=$blockCount, duration=${durationMs}ms")

        // Firebase Performance trace
        firebasePerf.newTrace("page_load").apply {
            putAttribute("page_id", pageId)
            putAttribute("block_count", blockCount.toString())
            putMetric("duration_ms", durationMs)
            putMetric("blocks", blockCount.toLong())
            start()
            stop()
        }
    }

    /**
     * Log search operation time
     * Performance target: <1s for 1000+ pages
     */
    fun logSearchOperation(query: String, resultCount: Int, durationMs: Long) {
        val status = if (durationMs < 1000) "PASS" else "FAIL"

        Log.i(TAG, "Search [$status]: query='$query', results=$resultCount, duration=${durationMs}ms")

        firebasePerf.newTrace("search_operation").apply {
            putAttribute("query_length", query.length.toString())
            putMetric("duration_ms", durationMs)
            putMetric("result_count", resultCount.toLong())
            start()
            stop()
        }
    }

    /**
     * Log app startup time
     * Performance target: <3s with 50+ cached pages
     */
    fun logAppStartup(cachedPageCount: Int, durationMs: Long) {
        val status = if (durationMs < 3000) "PASS" else "FAIL"

        Log.i(TAG, "AppStartup [$status]: cachedPages=$cachedPageCount, duration=${durationMs}ms")

        firebasePerf.newTrace("app_startup").apply {
            putAttribute("cached_pages", cachedPageCount.toString())
            putMetric("duration_ms", durationMs)
            start()
            stop()
        }
    }

    /**
     * Log scroll performance (FPS)
     * Performance target: 60fps (consistent)
     */
    fun logScrollPerformance(frameDrops: Int, avgFps: Float) {
        val status = when {
            avgFps >= 58.0f -> "PASS"
            avgFps >= 45.0f -> "WARN"
            else -> "FAIL"
        }

        Log.i(TAG, "Scroll [$status]: avgFps=${avgFps}fps, frameDrops=$frameDrops")

        firebasePerf.newTrace("scroll_performance").apply {
            putMetric("avg_fps", avgFps.toLong())
            putMetric("frame_drops", frameDrops.toLong())
            start()
            stop()
        }
    }

    /**
     * Create a manual trace for complex operations
     */
    fun startTrace(name: String): Trace {
        return firebasePerf.newTrace(name).apply { start() }
    }
}
