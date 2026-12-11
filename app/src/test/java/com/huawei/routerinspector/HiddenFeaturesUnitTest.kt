package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HiLinkControlXmlBuilders
import com.huawei.routerinspector.data.repository.LteBandMask
import org.junit.Assert.assertEquals
import org.junit.Test

class HiddenFeaturesUnitTest {

    @Test
    fun `lte band mask calculation matches examples`() {
        assertEquals("44", LteBandMask.calculate(listOf("B3", "B7")))
        assertEquals("80005", LteBandMask.calculate(listOf("B1", "B3", "B20")))
        assertEquals("7fffffffffffffff", LteBandMask.calculate(listOf("ALL")))
    }

    @Test
    fun `lte band mask helper aliases work`() {
        assertEquals("44", com.huawei.routerinspector.data.repository.calculateLteBandMask("B3", "B7"))
    }

    @Test
    fun `net mode xml preserves lte band mask`() {
        val xml = HiLinkControlXmlBuilders.buildNetModeXml("03", "3FFFFFFF", "80005")
        org.junit.Assert.assertTrue(xml.contains("<LTEBand>80005</LTEBand>"))
        org.junit.Assert.assertTrue(xml.contains("<NetworkMode>03</NetworkMode>"))
    }

    @Test
    fun `time reboot xml includes interval`() {
        val xml = HiLinkControlXmlBuilders.buildTimeRebootXml(true, "03:00", 2, emptyMap())
        org.junit.Assert.assertTrue(xml.contains("<Interval>2</Interval>"))
    }
}