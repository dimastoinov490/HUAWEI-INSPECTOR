package com.huawei.routerinspector.monitor

import java.io.File

/**
 * Local storage of signal samples.
 *
 * The file is a plain text table, one sample per line. It has no library dependency, so the codec
 * can be tested on the JVM. The file lives in the app private folder and is never sent anywhere.
 */
interface SignalHistoryStore {
    fun load(): List<SignalSample>
    fun save(samples: List<SignalSample>)
    fun clear()
}

class InMemorySignalHistoryStore(
    private var samples: List<SignalSample> = emptyList()
) : SignalHistoryStore {
    override fun load(): List<SignalSample> = samples
    override fun save(samples: List<SignalSample>) {
        this.samples = samples
    }
    override fun clear() {
        samples = emptyList()
    }
}

class FileSignalHistoryStore(private val file: File) : SignalHistoryStore {

    override fun load(): List<SignalSample> = runCatching {
        if (!file.exists()) return emptyList()
        SignalHistoryCodec.decode(file.readText())
    }.getOrDefault(emptyList())

    override fun save(samples: List<SignalSample>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(SignalHistoryCodec.encode(samples))
        }
    }

    override fun clear() {
        runCatching { file.delete() }
    }
}

object SignalHistoryCodec {

    private const val SEPARATOR = '|'
    private const val FIELD_COUNT = 16

    fun encode(samples: List<SignalSample>): String =
        samples.joinToString("\n") { sample ->
            listOf(
                sample.timestampMillis.toString(),
                sample.rsrpDbm?.toString() ?: "",
                sample.rsrqDb?.toString() ?: "",
                sample.sinrDb?.toString() ?: "",
                sample.rssiDbm?.toString() ?: "",
                sample.bars?.toString() ?: "",
                sample.maxBars?.toString() ?: "",
                clean(sample.networkType),
                clean(sample.band),
                clean(sample.cellId),
                clean(sample.pci),
                clean(sample.earfcn),
                clean(sample.tac),
                clean(sample.operator),
                clean(sample.connectionStatus),
                sample.connected?.let { if (it) "1" else "0" } ?: ""
            ).joinToString(SEPARATOR.toString())
        }

    fun decode(text: String): List<SignalSample> = text.lineSequence()
        .mapNotNull { line ->
            val parts = line.split(SEPARATOR)
            if (parts.size != FIELD_COUNT) return@mapNotNull null
            val timestamp = parts[0].toLongOrNull() ?: return@mapNotNull null
            SignalSample(
                timestampMillis = timestamp,
                rsrpDbm = parts[1].toIntOrNull(),
                rsrqDb = parts[2].toDoubleOrNull(),
                sinrDb = parts[3].toDoubleOrNull(),
                rssiDbm = parts[4].toIntOrNull(),
                bars = parts[5].toIntOrNull(),
                maxBars = parts[6].toIntOrNull(),
                networkType = unquote(parts[7]),
                band = unquote(parts[8]),
                cellId = unquote(parts[9]),
                pci = unquote(parts[10]),
                earfcn = unquote(parts[11]),
                tac = unquote(parts[12]),
                operator = unquote(parts[13]),
                connectionStatus = unquote(parts[14]),
                connected = when (parts[15]) {
                    "1" -> true
                    "0" -> false
                    else -> null
                }
            )
        }
        .toList()

    private fun clean(value: String?): String =
        value?.replace(SEPARATOR, '/')?.replace('\n', ' ')?.trim().orEmpty()

    private fun unquote(value: String): String? = value.trim().takeIf { it.isNotEmpty() }
}

/**
 * Bounded signal history with a minimum write interval.
 *
 * [append] returns false when the sample adds nothing: no measurement, a timestamp that is not
 * newer than the last one, or a time gap shorter than [minIntervalMillis]. This keeps the router
 * polling moderate and stops duplicate rows.
 */
class SignalHistoryRecorder(
    private val store: SignalHistoryStore = InMemorySignalHistoryStore(),
    private val retentionMillis: Long = DEFAULT_RETENTION_MILLIS,
    private val maxSamples: Int = DEFAULT_MAX_SAMPLES
) {

    private val samples = mutableListOf<SignalSample>()
    private var loaded = false

    fun load(): List<SignalSample> {
        if (!loaded) {
            samples.clear()
            samples.addAll(store.load().sortedBy { it.timestampMillis })
            loaded = true
        }
        return snapshot()
    }

    fun append(sample: SignalSample, minIntervalMillis: Long = 0L): Boolean {
        load()
        if (!sample.hasMeasurement && sample.connected == null) return false
        val last = samples.lastOrNull()
        if (last != null) {
            if (sample.timestampMillis <= last.timestampMillis) return false
            if (minIntervalMillis > 0L && sample.timestampMillis - last.timestampMillis < minIntervalMillis) {
                return false
            }
        }
        samples += sample
        prune(sample.timestampMillis)
        return true
    }

    fun snapshot(): List<SignalSample> = samples.toList()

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
