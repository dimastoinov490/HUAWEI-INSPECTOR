package com.huawei.routerinspector

import com.huawei.routerinspector.monitor.InMemoryTrafficHistoryStore
import com.huawei.routerinspector.monitor.TrafficCounters
import com.huawei.routerinspector.monitor.TrafficHistoryAccumulator
import com.huawei.routerinspector.monitor.TrafficHistoryCodec
import com.huawei.routerinspector.monitor.TrafficHistoryRecorder
import com.huawei.routerinspector.monitor.TrafficHistoryTools
import com.huawei.routerinspector.monitor.TrafficSample
import com.huawei.routerinspector.monitor.TrafficStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 2: local traffic history. The accumulator is the only place where a speed is calculated.
 */
class Wave2TrafficMonitorUnitTest {

    private val accumulator = TrafficHistoryAccumulator()

    private fun stored(step: TrafficStep): TrafficSample = (step as TrafficStep.Stored).sample

    // ---- rate calculation -------------------------------------------------------------------

    @Test
    fun `first sample has counters but no rate`() {
        val sample = stored(
            accumulator.next(
                previous = null,
                nowMillis = 1_000L,
                counters = TrafficCounters(downloadBytes = 10_000, uploadBytes = 1_000, connected = true)
            )
        )
        assertEquals(10_000L, sample.totalDownloadBytes)
        assertNull(sample.derivedDownloadRate)
        assertNull(sample.derivedUploadRate)
    }

    @Test
    fun `rate is calculated from the counter delta and elapsed time`() {
        val first = stored(
            accumulator.next(null, 1_000L, TrafficCounters(downloadBytes = 1_000, uploadBytes = 500, connected = true))
        )
        val second = stored(
            accumulator.next(first, 3_000L, TrafficCounters(downloadBytes = 5_000, uploadBytes = 1_500, connected = true))
        )
        assertEquals(2_000L, second.derivedDownloadRate)
        assertEquals(500L, second.derivedUploadRate)
    }

    @Test
    fun `counter reset does not create a negative rate or a false peak`() {
        val first = stored(
            accumulator.next(null, 1_000L, TrafficCounters(downloadBytes = 900_000, uploadBytes = 500_000, connected = true))
        )
        val afterReboot = stored(
            accumulator.next(first, 61_000L, TrafficCounters(downloadBytes = 500, uploadBytes = 100, connected = true))
        )
        assertTrue(afterReboot.counterReset)
        assertNull(afterReboot.derivedDownloadRate)
        assertNull(afterReboot.derivedUploadRate)
    }

    @Test
    fun `long gap after reboot gives no rate`() {
        val first = stored(
            accumulator.next(null, 1_000L, TrafficCounters(downloadBytes = 1_000, uploadBytes = 0, connected = true))
        )
        val later = stored(
            accumulator.next(
                first,
                1_000L + TrafficHistoryAccumulator.DEFAULT_MAX_GAP_MILLIS + 1,
                TrafficCounters(downloadBytes = 500_000, uploadBytes = 0, connected = true)
            )
        )
        assertNull(later.derivedDownloadRate)
    }

    @Test
    fun `disconnected sample keeps counters but no rate`() {
        val first = stored(
            accumulator.next(null, 1_000L, TrafficCounters(downloadBytes = 1_000, uploadBytes = 0, connected = true))
        )
        val offline = stored(
            accumulator.next(first, 61_000L, TrafficCounters(downloadBytes = 50_000, uploadBytes = 0, connected = false))
        )
        assertEquals(50_000L, offline.totalDownloadBytes)
        assertNull(offline.derivedDownloadRate)
    }

    @Test
    fun `missing counters are skipped and not stored as zeros`() {
        val step = accumulator.next(null, 1_000L, TrafficCounters())
        assertTrue(step is TrafficStep.Skipped)
        assertTrue((step as TrafficStep.Skipped).reason.contains("Счётчики"))
    }

    @Test
    fun `timestamp that does not grow is skipped`() {
        val first = stored(accumulator.next(null, 5_000L, TrafficCounters(downloadBytes = 10, connected = true)))
        val step = accumulator.next(first, 5_000L, TrafficCounters(downloadBytes = 20, connected = true))
        assertTrue(step is TrafficStep.Skipped)
    }

    @Test
    fun `large counter delta cannot wrap into a falsely small rate`() {
        val first = stored(
            accumulator.next(null, 1_000L, TrafficCounters(downloadBytes = 0L, connected = true))
        )
        val second = stored(
            accumulator.next(
                first,
                2_000L,
                TrafficCounters(downloadBytes = 2_305_843_009_213_693_953L, connected = true)
            )
        )
        assertNull(second.derivedDownloadRate)
    }

    @Test
    fun `impossible rate above the cap is dropped`() {
        val small = TrafficHistoryAccumulator(maxRateBytesPerSec = 1_000L)
        val first = stored(small.next(null, 1_000L, TrafficCounters(downloadBytes = 0, connected = true)))
        val second = stored(small.next(first, 2_000L, TrafficCounters(downloadBytes = 900_000, connected = true)))
        assertNull(second.derivedDownloadRate)
    }

    // ---- totals -----------------------------------------------------------------------------

    @Test
    fun `totals sum only positive deltas`() {
        val samples = listOf(
            TrafficSample(1_000, totalDownloadBytes = 100, totalUploadBytes = 10),
            TrafficSample(61_000, totalDownloadBytes = 600, totalUploadBytes = 40),
            TrafficSample(121_000, totalDownloadBytes = 50, totalUploadBytes = 5, counterReset = true),
            TrafficSample(181_000, totalDownloadBytes = 150, totalUploadBytes = 25)
        )
        val totals = TrafficHistoryTools.totals(samples)
        assertEquals(600L, totals.downloadBytes)
        assertEquals(50L, totals.uploadBytes)
        assertEquals(4, totals.sampleCount)
    }

    @Test
    fun `daily totals group by day key`() {
        val day1 = 1_735_689_600_000L // 2025-01-01 00:00 UTC
        val day2 = day1 + 24 * 60 * 60 * 1000L
        val samples = listOf(
            TrafficSample(day1, totalDownloadBytes = 0, totalUploadBytes = 0),
            TrafficSample(day1 + 60_000, totalDownloadBytes = 1_000, totalUploadBytes = 100),
            TrafficSample(day2 + 60_000, totalDownloadBytes = 2_500, totalUploadBytes = 200)
        )
        val daily = TrafficHistoryTools.dailyTotals(samples)
        assertEquals(2, daily.size)
        assertEquals(1_000L, daily[0].downloadBytes)
        assertEquals(100L, daily[0].uploadBytes)
        assertEquals(1_500L, daily[1].downloadBytes)
        assertEquals(100L, daily[1].uploadBytes)
    }

    // ---- recorder and codec -----------------------------------------------------------------

    @Test
    fun `recorder respects the minimum interval`() {
        val recorder = TrafficHistoryRecorder()
        assertTrue(recorder.append(1_000L, TrafficCounters(downloadBytes = 100, connected = true), 60_000) is TrafficStep.Stored)
        assertTrue(recorder.append(31_000L, TrafficCounters(downloadBytes = 500, connected = true), 60_000) is TrafficStep.Skipped)
        assertTrue(recorder.append(61_000L, TrafficCounters(downloadBytes = 900, connected = true), 60_000) is TrafficStep.Stored)
        assertEquals(2, recorder.snapshot().size)
    }

    @Test
    fun `codec round trip keeps nulls and the reset flag`() {
        val original = listOf(
            TrafficSample(1_000, 100, 10, 500, 50, 400, 40, true, false),
            TrafficSample(2_000, 50, 5, null, null, null, null, false, true)
        )
        val decoded = TrafficHistoryCodec.decode(TrafficHistoryCodec.encode(original))
        assertEquals(2, decoded.size)
        assertEquals(500L, decoded[0].derivedDownloadRate)
        assertNull(decoded[1].derivedDownloadRate)
        assertTrue(decoded[1].counterReset)
        assertEquals(false, decoded[1].connected)
    }

    @Test
    fun `recorder clear removes persisted history`() {
        val store = InMemoryTrafficHistoryStore()
        val recorder = TrafficHistoryRecorder(store = store)
        recorder.append(1_000L, TrafficCounters(downloadBytes = 10, connected = true))
        recorder.persist()
        assertFalse(store.load().isEmpty())
        recorder.clear()
        assertTrue(recorder.snapshot().isEmpty())
        assertTrue(store.load().isEmpty())
    }
}
