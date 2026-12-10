package com.huawei.routerinspector

import com.huawei.routerinspector.models.MobileNetworkInfo
import com.huawei.routerinspector.models.RadioSignalInfo
import com.huawei.routerinspector.monitor.InMemorySignalHistoryStore
import com.huawei.routerinspector.monitor.MetricStatistics
import com.huawei.routerinspector.monitor.MonitorPeriod
import com.huawei.routerinspector.monitor.SignalEventType
import com.huawei.routerinspector.monitor.SignalHistoryCodec
import com.huawei.routerinspector.monitor.SignalHistoryRecorder
import com.huawei.routerinspector.monitor.SignalHistoryTools
import com.huawei.routerinspector.monitor.SignalMetric
import com.huawei.routerinspector.monitor.SignalSample
import com.huawei.routerinspector.monitor.SignalSampleFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 2: signal monitor logic. No router is contacted and no Android class is used.
 */
class Wave2SignalMonitorUnitTest {

    private fun sample(
        timestamp: Long,
        rsrp: Int? = null,
        rsrq: Double? = null,
        sinr: Double? = null,
        rssi: Int? = null,
        bars: Int? = null,
        networkType: String? = null,
        cellId: String? = null,
        band: String? = null,
        operator: String? = null,
        connected: Boolean? = null
    ) = SignalSample(
        timestampMillis = timestamp,
        rsrpDbm = rsrp,
        rsrqDb = rsrq,
        sinrDb = sinr,
        rssiDbm = rssi,
        bars = bars,
        networkType = networkType,
        cellId = cellId,
        band = band,
        operator = operator,
        connected = connected
    )

    // ---- parsing of the snapshot values -----------------------------------------------------

    @Test
    fun `factory keeps missing radio values absent and never fills zero`() {
        val radio = RadioSignalInfo(available = true, rsrpDbm = -95, rsrqRaw = null)
        val mobile = MobileNetworkInfo(signalBars = 3, maxSignalBars = 5, networkType = "4G / LTE")

        val sample = SignalSampleFactory.from(radio, mobile, 1_000L)

        assertEquals(-95, sample.rsrpDbm)
        assertNull(sample.rsrqDb)
        assertNull(sample.sinrDb)
        assertEquals(3, sample.bars)
        assertTrue(sample.hasMeasurement)
    }

    @Test
    fun `factory does not use values when radio data is unavailable`() {
        val radio = RadioSignalInfo(available = false, rsrpDbm = -80)
        val sample = SignalSampleFactory.from(radio, MobileNetworkInfo(), 5L)
        assertNull(sample.rsrpDbm)
        assertFalse(sample.hasMeasurement)
    }

    @Test
    fun `a real zero stays zero and is not treated as missing`() {
        val radio = RadioSignalInfo(available = true, rsrqDb = 0.0, rsrpDbm = 0)
        val sample = SignalSampleFactory.from(radio, MobileNetworkInfo(), 1L)
        assertEquals(0, sample.rsrpDbm)
        assertEquals(0.0, sample.rsrqDb!!, 0.0)
        val stats = SignalHistoryTools.statistics(listOf(sample), SignalMetric.RSRP)
        assertEquals(0.0, stats.min!!, 0.0)
        assertEquals(1, stats.count)
    }

    // ---- statistics -------------------------------------------------------------------------

    @Test
    fun `statistics ignore missing values and compute min max average`() {
        val samples = listOf(
            sample(1, rsrp = -100),
            sample(2, rsrp = null),
            sample(3, rsrp = -80),
            sample(4, rsrp = -90)
        )
        val stats = SignalHistoryTools.statistics(samples, SignalMetric.RSRP)
        assertEquals(3, stats.count)
        assertEquals(-100.0, stats.min!!, 0.0)
        assertEquals(-80.0, stats.max!!, 0.0)
        assertEquals(-90.0, stats.average!!, 0.0)
    }

    @Test
    fun `statistics of an empty period are unavailable`() {
        val stats: MetricStatistics = SignalHistoryTools.statistics(emptyList(), SignalMetric.SINR)
        assertFalse(stats.available)
        assertEquals(0, stats.count)
        assertNull(stats.average)
    }

    @Test
    fun `period filter drops old samples`() {
        val now = 10_000_000L
        val samples = listOf(
            sample(now - MonitorPeriod.HOUR_1.millis - 1, rsrp = -90),
            sample(now - 1000, rsrp = -80)
        )
        val filtered = SignalHistoryTools.within(samples, MonitorPeriod.HOUR_1, now)
        assertEquals(1, filtered.size)
        assertEquals(-80, filtered.first().rsrpDbm)
    }

    // ---- events -----------------------------------------------------------------------------

    @Test
    fun `events report real changes only`() {
        val samples = listOf(
            sample(1, networkType = "LTE", cellId = "100", band = "Band 3", operator = "A", connected = true),
            sample(2, networkType = "LTE", cellId = "100", band = "Band 3", operator = "A", connected = true),
            sample(3, networkType = "3G", cellId = "200", band = "Band 1", operator = "B", connected = true),
            sample(4, networkType = "3G", cellId = "200", band = "Band 1", operator = "B", connected = false),
            sample(5, networkType = "3G", cellId = "200", band = "Band 1", operator = "B", connected = true)
        )
        val events = SignalHistoryTools.events(samples)

        assertEquals(1, events.count { it.type == SignalEventType.NETWORK_TYPE_CHANGED })
        assertEquals(1, events.count { it.type == SignalEventType.CELL_CHANGED })
        assertEquals(1, events.count { it.type == SignalEventType.BAND_CHANGED })
        assertEquals(1, events.count { it.type == SignalEventType.OPERATOR_CHANGED })
        assertEquals(1, events.count { it.type == SignalEventType.CONNECTION_LOST })
        assertEquals(1, events.count { it.type == SignalEventType.CONNECTION_RESTORED })
    }

    @Test
    fun `missing values do not create change events`() {
        val samples = listOf(
            sample(1, networkType = "LTE", cellId = "100"),
            sample(2),
            sample(3, networkType = "LTE", cellId = "100")
        )
        assertTrue(SignalHistoryTools.events(samples).isEmpty())
    }

    // ---- recorder ---------------------------------------------------------------------------

    @Test
    fun `recorder rejects a sample without measurements`() {
        val recorder = SignalHistoryRecorder()
        assertFalse(recorder.append(sample(1)))
        assertTrue(recorder.snapshot().isEmpty())
    }

    @Test
    fun `recorder keeps one sample per interval and rejects old timestamps`() {
        val recorder = SignalHistoryRecorder()
        assertTrue(recorder.append(sample(0, rsrp = -90), minIntervalMillis = 60_000))
        assertFalse(recorder.append(sample(30_000, rsrp = -91), minIntervalMillis = 60_000))
        assertTrue(recorder.append(sample(60_000, rsrp = -92), minIntervalMillis = 60_000))
        assertFalse(recorder.append(sample(60_000, rsrp = -93), minIntervalMillis = 0))
        assertEquals(2, recorder.snapshot().size)
    }

    @Test
    fun `recorder prunes samples older than retention and persists`() {
        val store = InMemorySignalHistoryStore()
        val recorder = SignalHistoryRecorder(store = store, retentionMillis = 1000L)
        recorder.append(sample(0, rsrp = -90))
        recorder.append(sample(2000, rsrp = -80))
        recorder.persist()
        assertEquals(1, recorder.snapshot().size)
        assertEquals(-80, store.load().single().rsrpDbm)
        recorder.clear()
        assertTrue(recorder.snapshot().isEmpty())
        assertTrue(store.load().isEmpty())
    }

    // ---- codec ------------------------------------------------------------------------------

    @Test
    fun `codec round trip keeps absent fields absent`() {
        val original = listOf(
            sample(1000, rsrp = -95, rsrq = -8.5, connected = false, operator = "Оператор|Тест"),
            sample(2000, bars = 4)
        )
        val decoded = SignalHistoryCodec.decode(SignalHistoryCodec.encode(original))

        assertEquals(original.size, decoded.size)
        assertEquals(-95, decoded[0].rsrpDbm)
        assertEquals(-8.5, decoded[0].rsrqDb!!, 0.0)
        assertEquals(false, decoded[0].connected)
        assertNull(decoded[1].rsrpDbm)
        assertEquals(4, decoded[1].bars)
        assertNull(decoded[1].connected)
    }

    @Test
    fun `codec trims decoded text fields like web history codec`() {
        val line = listOf(
            "1000", "", "", "", "", "", "",
            "  LTE  ", " Band 3 ", "", "", "", "", "",
            " connected ", "1"
        ).joinToString("|")
        val decoded = SignalHistoryCodec.decode(line).single()
        assertEquals("LTE", decoded.networkType)
        assertEquals("Band 3", decoded.band)
        assertEquals("connected", decoded.connectionStatus)
    }

    @Test
    fun `codec skips broken lines`() {
        assertTrue(SignalHistoryCodec.decode("broken\n|\n").isEmpty())
    }

    @Test
    fun `formatted statistics name the unit`() {
        val stats = SignalHistoryTools.statistics(listOf(sample(1, rsrp = -95)), SignalMetric.RSRP)
        assertNotNull(stats.formatAverage())
        assertTrue(stats.formatAverage().contains("дБм"))
    }
}
