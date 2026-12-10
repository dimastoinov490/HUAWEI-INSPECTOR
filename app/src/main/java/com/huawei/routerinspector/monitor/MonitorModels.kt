package com.huawei.routerinspector.monitor

import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.RadioSignalInfo

/**
 * Local monitoring models.
 *
 * Rules that every model in this package follows:
 *  - A missing value is `null`, never `0`. A real zero stays `0`.
 *  - A sample without any measurement is not stored.
 *  - A rate is only computed from two counters of the same series with a sane time gap.
 *  - Nothing here talks to the router. The data comes from the snapshot that the app already read.
 */

/** One signal reading with a timestamp. Every field can be absent. */
data class SignalSample(
    val timestampMillis: Long,
    val rsrpDbm: Int? = null,
    val rsrqDb: Double? = null,
    val sinrDb: Double? = null,
    val rssiDbm: Int? = null,
    val bars: Int? = null,
    val maxBars: Int? = null,
    val networkType: String? = null,
    val band: String? = null,
    val cellId: String? = null,
    val pci: String? = null,
    val earfcn: String? = null,
    val tac: String? = null,
    val operator: String? = null,
    val connectionStatus: String? = null,
    val connected: Boolean? = null
) {
    /** True when the router gave at least one radio measurement. */
    val hasMeasurement: Boolean
        get() = rsrpDbm != null || rsrqDb != null || sinrDb != null ||
            rssiDbm != null || bars != null
}

/** Builds a sample from the values that the diagnostic snapshot already holds. */
object SignalSampleFactory {

    fun from(
        radio: RadioSignalInfo,
        mobile: MobileNetworkInfo,
        timestampMillis: Long
    ): SignalSample = SignalSample(
        timestampMillis = timestampMillis,
        rsrpDbm = radio.rsrpDbm.takeIf { radio.available },
        rsrqDb = radio.rsrqDb.takeIf { radio.available },
        sinrDb = radio.sinrDb.takeIf { radio.available },
        rssiDbm = radio.rssiDbm.takeIf { radio.available },
        bars = mobile.signalBars,
        maxBars = mobile.maxSignalBars,
        networkType = mobile.networkType ?: radio.mode,
        band = radio.lteBand,
        cellId = radio.cellId,
        pci = radio.pci,
        earfcn = radio.earfcn,
        tac = radio.tac ?: radio.lac,
        operator = mobile.operatorName,
        connectionStatus = mobile.connectionStatus,
        connected = mobile.internetConnected
    )
}

/** A numeric radio metric that the monitor can chart and summarise. */
enum class SignalMetric(val labelRu: String, val unit: String) {
    RSRP("RSRP", "дБм"),
    RSRQ("RSRQ", "дБ"),
    SINR("SINR", "дБ"),
    RSSI("RSSI", "дБм"),
    BARS("Уровень", "бар");

    fun valueOf(sample: SignalSample): Double? = when (this) {
        RSRP -> sample.rsrpDbm?.toDouble()
        RSRQ -> sample.rsrqDb
        SINR -> sample.sinrDb
        RSSI -> sample.rssiDbm?.toDouble()
        BARS -> sample.bars?.toDouble()
    }
}

/** Minimum, maximum and average over the samples that really have the value. */
data class MetricStatistics(
    val metric: SignalMetric,
    val count: Int,
    val min: Double? = null,
    val max: Double? = null,
    val average: Double? = null
) {
    val available: Boolean get() = count > 0

    fun format(value: Double?): String = when {
        value == null -> "—"
        metric == SignalMetric.RSRQ || metric == SignalMetric.SINR ->
            String.format(java.util.Locale.US, "%.1f %s", value, metric.unit)
        else -> String.format(java.util.Locale.US, "%.0f %s", value, metric.unit)
    }

    fun formatMin(): String = format(min)
    fun formatMax(): String = format(max)
    fun formatAverage(): String = format(average)
}

/** Period that the history screen shows. */
enum class MonitorPeriod(val millis: Long, val labelRu: String) {
    HOUR_1(60L * 60L * 1000L, "1 час"),
    HOURS_6(6L * 60L * 60L * 1000L, "6 часов"),
    DAY_1(24L * 60L * 60L * 1000L, "Сутки"),
    DAYS_7(7L * 24L * 60L * 60L * 1000L, "7 дней")
}

/**
 * Local polling interval for the monitor.
 *
 * The default is [MIN_1]: one reading per minute is enough for a chart and does not load the
 * router. [MANUAL] writes nothing automatically.
 */
enum class MonitorInterval(val seconds: Int, val labelRu: String) {
    SEC_30(30, "30 сек"),
    MIN_1(60, "1 мин"),
    MIN_5(300, "5 мин"),
    MIN_15(900, "15 мин"),
    MANUAL(0, "Вручную");

    val writesAutomatically: Boolean get() = seconds > 0
}

enum class SignalEventType(val labelRu: String) {
    NETWORK_TYPE_CHANGED("Смена типа сети"),
    CELL_CHANGED("Смена соты"),
    BAND_CHANGED("Смена диапазона"),
    OPERATOR_CHANGED("Смена оператора"),
    CONNECTION_LOST("Потеря соединения"),
    CONNECTION_RESTORED("Восстановление соединения")
}

data class SignalEvent(
    val timestampMillis: Long,
    val type: SignalEventType,
    val from: String? = null,
    val to: String? = null
) {
    val detail: String
        get() = when {
            from != null && to != null -> "$from → $to"
            to != null -> to
            else -> ""
        }
}

object SignalHistoryTools {

    fun within(samples: List<SignalSample>, period: MonitorPeriod, nowMillis: Long): List<SignalSample> =
        samples.filter { it.timestampMillis >= nowMillis - period.millis && it.timestampMillis <= nowMillis }

    fun statistics(samples: List<SignalSample>, metric: SignalMetric): MetricStatistics {
        val values = samples.mapNotNull { metric.valueOf(it) }
        if (values.isEmpty()) return MetricStatistics(metric = metric, count = 0)
        return MetricStatistics(
            metric = metric,
            count = values.size,
            min = values.min(),
            max = values.max(),
            average = values.average()
        )
    }

    /**
     * Compares consecutive samples and reports only real changes.
     * A missing value never counts as a change, so an empty answer does not create an event.
     */
    fun events(samples: List<SignalSample>): List<SignalEvent> {
        val events = mutableListOf<SignalEvent>()
        var previous: SignalSample? = null
        for (sample in samples.sortedBy { it.timestampMillis }) {
            val before = previous
            if (before != null) {
                addChange(events, sample.timestampMillis, SignalEventType.NETWORK_TYPE_CHANGED, before.networkType, sample.networkType)
                addChange(events, sample.timestampMillis, SignalEventType.CELL_CHANGED, before.cellId, sample.cellId)
                addChange(events, sample.timestampMillis, SignalEventType.BAND_CHANGED, before.band, sample.band)
                addChange(events, sample.timestampMillis, SignalEventType.OPERATOR_CHANGED, before.operator, sample.operator)
                if (before.connected == true && sample.connected == false) {
                    events += SignalEvent(sample.timestampMillis, SignalEventType.CONNECTION_LOST, before.connectionStatus, sample.connectionStatus)
                }
                if (before.connected == false && sample.connected == true) {
                    events += SignalEvent(sample.timestampMillis, SignalEventType.CONNECTION_RESTORED, before.connectionStatus, sample.connectionStatus)
                }
            }
            previous = sample
        }
        return events
    }

    private fun addChange(
        events: MutableList<SignalEvent>,
        timestamp: Long,
        type: SignalEventType,
        before: String?,
        after: String?
    ) {
        if (before.isNullOrBlank() || after.isNullOrBlank()) return
        if (before == after) return
        events += SignalEvent(timestamp, type, before, after)
    }
}
