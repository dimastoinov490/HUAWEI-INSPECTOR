package com.huawei.routerinspector.monitor

import java.io.File
import kotlin.math.floor

/**
 * Local traffic history.
 *
 * The router gives cumulative byte counters. This module derives a rate from two counters only
 * when the math is safe:
 *  - two counters of the same series,
 *  - a positive time gap below [TrafficHistoryAccumulator.maxGapMillis],
 *  - no counter decrease (that would be a reboot or an overflow),
 *  - an active connection.
 *
 * In every other case the rate stays `null`. A local rate is never shown as router statistics:
 * the UI labels it "локальный расчёт".
 */
data class TrafficSample(
    val timestampMillis: Long,
    val totalDownloadBytes: Long? = null,
    val totalUploadBytes: Long? = null,
    val derivedDownloadRate: Long? = null,
    val derivedUploadRate: Long? = null,
    val routerDownloadRate: Long? = null,
    val routerUploadRate: Long? = null,
    val connected: Boolean? = null,
    val counterReset: Boolean = false
) {
    val hasCounters: Boolean get() = totalDownloadBytes != null || totalUploadBytes != null
}

data class TrafficCounters(
    val downloadBytes: Long? = null,
    val uploadBytes: Long? = null,
    val routerDownloadRate: Long? = null,
    val routerUploadRate: Long? = null,
    val connected: Boolean? = null
)

sealed class TrafficStep {
    /** A sample is ready for the history. */
    data class Stored(val sample: TrafficSample) : TrafficStep()

    /** Nothing to store, with a short reason for the log. */
    data class Skipped(val reason: String) : TrafficStep()
}

class TrafficHistoryAccumulator(
    private val maxGapMillis: Long = DEFAULT_MAX_GAP_MILLIS,
    private val maxRateBytesPerSec: Long = DEFAULT_MAX_RATE_BYTES_PER_SEC
) {

    fun next(
        previous: TrafficSample?,
        nowMillis: Long,
        counters: TrafficCounters
    ): TrafficStep {
        if (counters.downloadBytes == null && counters.uploadBytes == null) {
            return TrafficStep.Skipped("Счётчики трафика не пришли")
        }
        if (previous != null && nowMillis <= previous.timestampMillis) {
            return TrafficStep.Skipped("Время измерения не растёт")
        }

        var reset = false
        val elapsed = previous?.let { nowMillis - it.timestampMillis }

        fun rate(current: Long?, before: Long?): Long? {
            if (current == null || before == null) return null
            if (current < before) {
                reset = true
                return null
            }
            if (elapsed == null || elapsed <= 0L || elapsed > maxGapMillis) return null
            if (counters.connected == false) return null
            // Match JavaScript's floating-point rate calculation without Long multiplication overflow.
            val value = floor((current.toDouble() - before.toDouble()) * 1000.0 / elapsed.toDouble())
            return if (value >= 0.0 && value <= maxRateBytesPerSec.toDouble()) value.toLong() else null
        }

        val derivedDown = rate(counters.downloadBytes, previous?.totalDownloadBytes)
        val derivedUp = rate(counters.uploadBytes, previous?.totalUploadBytes)

        return TrafficStep.Stored(
            TrafficSample(
                timestampMillis = nowMillis,
                totalDownloadBytes = counters.downloadBytes,
                totalUploadBytes = counters.uploadBytes,
                derivedDownloadRate = derivedDown,
                derivedUploadRate = derivedUp,
                routerDownloadRate = counters.routerDownloadRate,
                routerUploadRate = counters.routerUploadRate,
                connected = counters.connected,
                counterReset = reset
            )
        )
    }

    companion object {
        /** 10 minutes: a longer gap can hide a reboot, so no rate is claimed. */
        const val DEFAULT_MAX_GAP_MILLIS = 10L * 60L * 1000L

        /** 50 MiB/s: above this a counter jump is more likely an error than real traffic. */
        const val DEFAULT_MAX_RATE_BYTES_PER_SEC = 50L * 1024L * 1024L
    }
}

data class TrafficTotals(
    val downloadBytes: Long,
    val uploadBytes: Long,
    val sampleCount: Int
) {
    val totalBytes: Long get() = downloadBytes + uploadBytes
}

data class DailyTrafficTotal(
    val dayKey: String,
    val downloadBytes: Long,
    val uploadBytes: Long
) {
    val totalBytes: Long get() = downloadBytes + uploadBytes
}

object TrafficHistoryTools {

    fun within(samples: List<TrafficSample>, period: MonitorPeriod, nowMillis: Long): List<TrafficSample> =
        samples.filter { it.timestampMillis >= nowMillis - period.millis && it.timestampMillis <= nowMillis }

    /** Sum of positive counter deltas. A reset or a gap adds nothing. */
    fun totals(samples: List<TrafficSample>): TrafficTotals {
        val sorted = samples.sortedBy { it.timestampMillis }
        var down = 0L
        var up = 0L
        var counted = 0
        var previous: TrafficSample? = null
        for (sample in sorted) {
            val before = previous
            if (before != null && !sample.counterReset) {
                delta(before.totalDownloadBytes, sample.totalDownloadBytes)?.let { down += it }
                delta(before.totalUploadBytes, sample.totalUploadBytes)?.let { up += it }
            }
            previous = sample
            counted++
        }
        return TrafficTotals(downloadBytes = down, uploadBytes = up, sampleCount = counted)
    }

    fun dailyTotals(samples: List<TrafficSample>): List<DailyTrafficTotal> {
        val byDay = linkedMapOf<String, Pair<Long, Long>>()
        val sorted = samples.sortedBy { it.timestampMillis }
        var previous: TrafficSample? = null
        for (sample in sorted) {
            val key = dayKey(sample.timestampMillis)
            val before = previous
            val down = if (before != null && !sample.counterReset) {
                delta(before.totalDownloadBytes, sample.totalDownloadBytes) ?: 0L
            } else 0L
            val up = if (before != null && !sample.counterReset) {
                delta(before.totalUploadBytes, sample.totalUploadBytes) ?: 0L
            } else 0L
            val current = byDay[key] ?: (0L to 0L)
            byDay[key] = (current.first + down) to (current.second + up)
            previous = sample
        }
        return byDay.map { (key, value) -> DailyTrafficTotal(key, value.first, value.second) }
    }

    fun maxDerivedDownloadRate(samples: List<TrafficSample>): Long? =
        samples.mapNotNull { it.derivedDownloadRate }.maxOrNull()

    fun maxDerivedUploadRate(samples: List<TrafficSample>): Long? =
        samples.mapNotNull { it.derivedUploadRate }.maxOrNull()

    private fun delta(before: Long?, after: Long?): Long? {
        if (before == null || after == null) return null
        if (after < before) return null
        return after - before
    }

    private fun dayKey(millis: Long): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = millis
        return String.format(
            java.util.Locale.US,
            "%04d-%02d-%02d",
            calendar.get(java.util.Calendar.YEAR),
            calendar.get(java.util.Calendar.MONTH) + 1,
            calendar.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }
}

interface TrafficHistoryStore {
    fun load(): List<TrafficSample>
    fun save(samples: List<TrafficSample>)
    fun clear()
}

class InMemoryTrafficHistoryStore(
    private var samples: List<TrafficSample> = emptyList()
) : TrafficHistoryStore {
    override fun load(): List<TrafficSample> = samples
    override fun save(samples: List<TrafficSample>) {
        this.samples = samples
    }
    override fun clear() {
        samples = emptyList()
    }
}

class FileTrafficHistoryStore(private val file: File) : TrafficHistoryStore {

    override fun load(): List<TrafficSample> = runCatching {
        if (!file.exists()) return emptyList()
        TrafficHistoryCodec.decode(file.readText())
    }.getOrDefault(emptyList())

    override fun save(samples: List<TrafficSample>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(TrafficHistoryCodec.encode(samples))
        }
    }

    override fun clear() {
        runCatching { file.delete() }
    }
}

object TrafficHistoryCodec {

    private const val SEPARATOR = '|'
    private const val FIELD_COUNT = 9

    fun encode(samples: List<TrafficSample>): String = samples.joinToString("\n") { sample ->
        listOf(
            sample.timestampMillis.toString(),
            sample.totalDownloadBytes?.toString() ?: "",
            sample.totalUploadBytes?.toString() ?: "",
            sample.derivedDownloadRate?.toString() ?: "",
            sample.derivedUploadRate?.toString() ?: "",
            sample.routerDownloadRate?.toString() ?: "",
            sample.routerUploadRate?.toString() ?: "",
            sample.connected?.let { if (it) "1" else "0" } ?: "",
            if (sample.counterReset) "1" else "0"
        ).joinToString(SEPARATOR.toString())
    }

    fun decode(text: String): List<TrafficSample> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(SEPARATOR)
        if (parts.size != FIELD_COUNT) return@mapNotNull null
        val timestamp = parts[0].toLongOrNull() ?: return@mapNotNull null
        TrafficSample(
            timestampMillis = timestamp,
            totalDownloadBytes = parts[1].toLongOrNull(),
            totalUploadBytes = parts[2].toLongOrNull(),
            derivedDownloadRate = parts[3].toLongOrNull(),
            derivedUploadRate = parts[4].toLongOrNull(),
            routerDownloadRate = parts[5].toLongOrNull(),
            routerUploadRate = parts[6].toLongOrNull(),
            connected = when (parts[7]) {
                "1" -> true
                "0" -> false
                else -> null
            },
            counterReset = parts.getOrNull(8) == "1"
        )
    }.toList()
}

/**
 * Bounded traffic history. The router counters are kept; the file holds no payload.
 */
class TrafficHistoryRecorder(
    private val store: TrafficHistoryStore = InMemoryTrafficHistoryStore(),
    private val accumulator: TrafficHistoryAccumulator = TrafficHistoryAccumulator(),
    private val retentionMillis: Long = DEFAULT_RETENTION_MILLIS,
    private val maxSamples: Int = DEFAULT_MAX_SAMPLES
) {

    private val samples = mutableListOf<TrafficSample>()
    private var loaded = false

    fun load(): List<TrafficSample> {
        if (!loaded) {
            samples.clear()
            samples.addAll(store.load().sortedBy { it.timestampMillis })
            loaded = true
        }
        return snapshot()
    }

    fun append(nowMillis: Long, counters: TrafficCounters, minIntervalMillis: Long = 0L): TrafficStep {
        load()
        val last = samples.lastOrNull()
        if (last != null && minIntervalMillis > 0L &&
            nowMillis - last.timestampMillis < minIntervalMillis
        ) {
            return TrafficStep.Skipped("Интервал опроса не истёк")
        }
        val step = accumulator.next(last, nowMillis, counters)
        if (step is TrafficStep.Stored) {
            samples += step.sample
            prune(nowMillis)
        }
        return step
    }

    fun snapshot(): List<TrafficSample> = samples.toList()

    fun persist() {
        store.save(samples)
    }

    fun clear() {
        samples.clear()
        loaded = true
        store.clear()
    }

    private fun prune(nowMillis: Long) {
        val oldest = nowMillis - retentionMillis
        samples.removeAll { it.timestampMillis < oldest }
        if (samples.size > maxSamples) {
            samples.subList(0, samples.size - maxSamples).clear()
        }
    }

    companion object {
        const val DEFAULT_RETENTION_MILLIS = 7L * 24L * 60L * 60L * 1000L
        const val DEFAULT_MAX_SAMPLES = 2000
    }
}
