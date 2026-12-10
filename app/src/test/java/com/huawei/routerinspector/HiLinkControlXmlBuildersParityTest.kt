package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HiLinkControlXmlBuilders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exact request-body regression tests against web/src/core/repository/HiLinkControlXmlBuilders.ts. */
class HiLinkControlXmlBuildersParityTest {
    private val prefix = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><request>"
    private val suffix = "</request>"

    @Test
    fun connect_mode_preserves_the_router_field_names_selected_by_web() {
        val xml = HiLinkControlXmlBuilders.buildConnectModeXml(
            autoConnect = true,
            idleTimeoutMinutes = 12,
            existingFields = linkedMapOf("ConnectMode" to "0", "IdleTimeout" to "5")
        )
        assertEquals(prefix + "<ConnectMode>1</ConnectMode><IdleTimeout>12</IdleTimeout>" + suffix, xml)
    }

    @Test
    fun security_switch_builders_keep_existing_alias_names() {
        assertEquals(
            prefix + "<firewall_enable>1</firewall_enable>" + suffix,
            HiLinkControlXmlBuilders.buildFirewallSwitchXml(true, mapOf("firewall_enable" to "0"))
        )
        assertEquals(
            prefix + "<WPSEnable>0</WPSEnable>" + suffix,
            HiLinkControlXmlBuilders.buildWpsSwitchXml(false, mapOf("WPSEnable" to "1"))
        )
        assertEquals(
            prefix + "<NATType>2</NATType>" + suffix,
            HiLinkControlXmlBuilders.buildNatXml("2", mapOf("NATType" to "1"))
        )
        assertEquals(
            prefix + "<SipAlg>0</SipAlg>" + suffix,
            HiLinkControlXmlBuilders.buildSipXml(false, mapOf("SipAlg" to "1"))
        )
        assertEquals(
            prefix + "<RemoteHttps>1</RemoteHttps>" + suffix,
            HiLinkControlXmlBuilders.buildHttpsRemoteXml(true, mapOf("RemoteHttps" to "0"))
        )
        assertEquals(
            prefix + "<LedStatus>0</LedStatus>" + suffix,
            HiLinkControlXmlBuilders.buildLedXml(false, mapOf("LedStatus" to "1"))
        )
    }

    @Test
    fun network_mode_builder_uses_the_same_default_lte_mask_as_web() {
        assertEquals(
            prefix + "<NetworkMode>03</NetworkMode><NetworkBand>3FFFFFFF</NetworkBand><LTEBand>7fffffffffffffff</LTEBand>" + suffix,
            HiLinkControlXmlBuilders.buildNetModeXml("03", null)
        )
    }

    @Test
    fun network_and_handover_builders_trim_values_like_web() {
        assertEquals(
            prefix + "<NetworkMode>03</NetworkMode><NetworkBand>7</NetworkBand><LTEBand>800</LTEBand>" + suffix,
            HiLinkControlXmlBuilders.buildNetModeXml("03", " 7 ", "800")
        )
        assertEquals(
            prefix + "<HandoverEnable>1</HandoverEnable><Priority>LTE</Priority>" + suffix,
            HiLinkControlXmlBuilders.buildHandoverSettingXml(true, " LTE ")
        )
    }

    @Test
    fun repeater_connect_trims_optional_router_fields_like_web() {
        val xml = HiLinkControlXmlBuilders.buildRepeaterConnectXml(
            ssid = " Guest ",
            mac = " AA:BB:CC:DD:EE:FF ",
            securityMode = " WPA2PSK ",
            password = " "
        )
        assertTrue(xml.contains("<WifiSsid> Guest </WifiSsid>"))
        assertTrue(xml.contains("<WifiMac>AA:BB:CC:DD:EE:FF</WifiMac>"))
        assertTrue(xml.contains("<WifiAuthmode>WPA2PSK</WifiAuthmode>"))
        assertTrue(xml.contains("<WifiWpapsk> </WifiWpapsk>"))
    }

    @Test
    fun multi_basic_settings_sanitizes_dynamic_xml_tag_names() {
        val xml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(
            listOf(linkedMapOf("WifiИмя&Name" to "A&B"))
        )
        assertTrue(xml.contains("<WifiName>A&amp;B</WifiName>"))
        assertTrue(!xml.contains("WifiИмя&Name"))
    }
}
