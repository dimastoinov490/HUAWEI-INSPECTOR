package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.LteBandMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests ported from the archived web LteBandMask behavior. */
class LteBandMaskParityTest {

    @Test
    fun `known bands map to the web hexadecimal bits`() {
        assertEquals("1", LteBandMask.calculate("B1"))
        assertEquals("4", LteBandMask.calculate("3"))
        assertEquals("40", LteBandMask.calculate("B7"))
        assertEquals("80000", LteBandMask.calculate("B20"))
        assertEquals("2000000000", LteBandMask.calculate("B38"))
        assertEquals("8000000000", LteBandMask.calculate("B40"))
    }

    @Test
    fun `empty and unknown selections use all bands mask like web version`() {
        assertEquals(LteBandMask.ALL_BANDS_HEX, LteBandMask.calculate(emptyList()))
        assertEquals(LteBandMask.ALL_BANDS_HEX, LteBandMask.calculate("unknown"))
        assertEquals(LteBandMask.ALL_BANDS_HEX, LteBandMask.calculate("ALL"))
    }

    @Test
    fun `multiple selections are combined without losing bits`() {
        assertEquals("80005", LteBandMask.calculate(listOf("B1", "B3", "B20")))
    }

    @Test
    fun `decode selected bands accepts optional hex prefix and rejects malformed input`() {
        assertEquals(listOf("B1", "B3", "B20"), LteBandMask.decodeSelectedBands("0x80005"))
        assertEquals(emptyList<String>(), LteBandMask.decodeSelectedBands(null))
        assertEquals(emptyList<String>(), LteBandMask.decodeSelectedBands("not-hex"))
        assertEquals(emptyList<String>(), LteBandMask.decodeSelectedBands(""))
    }

    @Test
    fun `all mask and summaries match web labels`() {
        assertEquals(listOf("ALL"), LteBandMask.decodeSelectedBands(LteBandMask.ALL_BANDS_HEX))
        assertEquals("Все диапазоны (Авто)", LteBandMask.formatBandMaskSummary(LteBandMask.ALL_BANDS_HEX))
        assertEquals("B1, B3", LteBandMask.formatBandMaskSummary("5"))
        assertEquals("Авто", LteBandMask.formatBandMaskSummary(null))
        assertEquals("xyz", LteBandMask.formatBandMaskSummary("xyz"))
    }

    @Test
    fun `unknown band identifiers remain unsupported`() {
        assertNull(LteBandMask.valueForBand("B999"))
        assertTrue(LteBandMask.supportedBands.any { it.id == "B40" })
    }
}
