package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HuaweiPayloadParser
import com.huawei.routerinspector.hilink.HuaweiXmlCodec
import com.huawei.routerinspector.hilink.XmlParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HuaweiXmlCodecUnitTest {

    @Test
    fun `keeps every value of a repeated tag`() {
        val xml = """
            <response>
              <Ssid>Home</Ssid>
              <Ssid>Guest</Ssid>
              <Ssid>IoT</Ssid>
              <Ssid>Home</Ssid>
            </response>
        """.trimIndent()

        assertEquals(listOf("Home", "Guest", "IoT", "Home"), HuaweiXmlCodec.parseTagValues(xml, "Ssid"))

        val all = HuaweiXmlCodec.parseAllFields(xml)
        assertTrue(all is XmlParseResult.Success)
        val values = (all as XmlParseResult.Success).value
        assertEquals(listOf("Home", "Guest", "IoT", "Home"), values["Ssid"])
    }

    @Test
    fun `repeated blocks keep nested and repeated children`() {
        val xml = """
            <response>
              <Ssids>
                <Ssid>
                  <Index>0</Index>
                  <WifiEnable>1</WifiEnable>
                  <WifiSsid>Main</WifiSsid>
                </Ssid>
                <Ssid>
                  <Index>1</Index>
                  <WifiEnable>1</WifiEnable>
                  <WifiSsid>Guest</WifiSsid>
                  <Guest>1</Guest>
                </Ssid>
              </Ssids>
            </response>
        """.trimIndent()

        val blocks = HuaweiXmlCodec.parseRepeatedBlocksAll(xml, "Ssid")
        assertEquals(2, blocks.size)
        assertEquals(listOf("0"), blocks[0]["Index"])
        assertEquals(listOf("Main"), blocks[0]["WifiSsid"])
        assertEquals(listOf("Guest"), blocks[1]["WifiSsid"])
        assertEquals(listOf("1"), blocks[1]["Guest"])

        // The flat variant still exposes the first value for compatibility.
        val flat = HuaweiPayloadParser.parseXmlRepeatedBlocks(xml, "Ssid")
        assertEquals("0", flat[0]["Index"])
        assertEquals("Guest", flat[1]["WifiSsid"])
    }

    @Test
    fun `nested elements are flattened by leaf tag`() {
        val xml = """
            <response>
              <DeviceInformation>
                <DeviceName>E5576-322</DeviceName>
                <SerialNumber>ABC123</SerialNumber>
              </DeviceInformation>
              <Signal>
                <Rssi>-70</Rssi>
              </Signal>
            </response>
        """.trimIndent()

        val flat = HuaweiXmlCodec.parseFlatFields(xml)
        assertEquals("E5576-322", flat["DeviceName"])
        assertEquals("ABC123", flat["SerialNumber"])
        assertEquals("-70", flat["Rssi"])
    }

    @Test
    fun `empty values do not hide later values`() {
        val xml = "<response><Ssid></Ssid><Ssid>Guest</Ssid></response>"
        // parseTagValues documents "all non-empty values"; the full map keeps the empty leaf too.
        assertEquals(listOf("Guest"), HuaweiXmlCodec.parseTagValues(xml, "Ssid"))
        assertEquals(listOf("", "Guest"), HuaweiPayloadParser.parseXmlAllFields(xml)["Ssid"])
    }

    @Test
    fun `malformed XML is reported instead of returning partial data`() {
        val broken = "<response><Ssid>Home</response>"
        val parsed = HuaweiXmlCodec.parseAllFields(broken)
        assertTrue(parsed is XmlParseResult.Malformed)
        assertTrue(HuaweiXmlCodec.parseTagValues(broken, "Ssid").isEmpty())
        assertTrue(HuaweiXmlCodec.parseFlatFields(broken).isEmpty())
    }

    @Test
    fun `empty payload is malformed`() {
        assertTrue(HuaweiXmlCodec.parseAllFields("") is XmlParseResult.Malformed)
        assertTrue(HuaweiXmlCodec.parseAllFields(null) is XmlParseResult.Malformed)
    }
}
