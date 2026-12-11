package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HiLinkControlParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alias and empty-value behavior mirrored from web/src/core/repository/HiLinkControlParsers.ts. */
class HiLinkControlParsersParityTest {
    @Test
    fun wifi_parser_falls_through_empty_primary_fields_to_legacy_aliases() {
        val xml = """
            <response><AP>
              <WifiSsid></WifiSsid><Ssid>Guest WiFi</Ssid>
              <WifiMac></WifiMac><Mac>AA:BB:CC:DD:EE:FF</Mac>
              <WifiAuthmode></WifiAuthmode><SecurityMode>WPA2PSK</SecurityMode>
              <SignalStrength></SignalStrength><Rssi>-61 dBm</Rssi>
              <WifiChannel></WifiChannel><Channel>11</Channel>
              <WifiStatus></WifiStatus><Status>1</Status>
            </AP></response>
        """.trimIndent()

        val network = HiLinkControlParsers.parseWifiNetworks(xml).single()
        assertEquals("Guest WiFi", network.ssid)
        assertEquals("AA:BB:CC:DD:EE:FF", network.mac)
        assertEquals("WPA2PSK", network.securityMode)
        assertEquals("-61 dBm", network.signalStrength)
        assertEquals("11", network.channel)
        assertTrue(network.isConnected)
    }

    @Test
    fun empty_sms_box_type_is_numeric_zero_like_javascript_number_conversion() {
        val xml = "<response><Message><Index>7</Index><BoxType></BoxType></Message></response>"
        val message = HiLinkControlParsers.parseSmsMessages(xml, boxType = 1).single()
        assertEquals(0, message.boxType)
    }

    @Test
    fun empty_plmn_index_becomes_null() {
        val xml = "<response><Network><Index></Index><Numeric>25001</Numeric><FullName>Operator</FullName></Network></response>"
        val entry = HiLinkControlParsers.parsePlmnList(xml).single()
        assertNull(entry.index)
    }
}
