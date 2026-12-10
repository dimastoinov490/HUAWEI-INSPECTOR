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
    @Test
    fun apn_plmn_guest_time_and_reboot_builders_match_web_xml() {
        assertEquals(
            prefix + "<SetDefault>3</SetDefault><Delete>0</Delete><Modify>0</Modify><CurrentProfile>3</CurrentProfile>" + suffix,
            HiLinkControlXmlBuilders.buildSetActiveApnXml("3")
        )
        assertEquals(
            prefix + "<Mode>1</Mode><Plmn>25001</Plmn><Rat>7</Rat>" + suffix,
            HiLinkControlXmlBuilders.buildRegisterPlmnXml(true, " 25001 ", " ")
        )
        assertEquals(
            prefix + "<WifiGuestTime>8</WifiGuestTime>" + suffix,
            HiLinkControlXmlBuilders.buildGuestTimeSettingXml(8, mapOf("WifiGuestTime" to "2"))
        )
        assertEquals(
            prefix + "<Enable>1</Enable><Time>04:30</Time><Days>3</Days>" + suffix,
            HiLinkControlXmlBuilders.buildTimeRebootXml(
                enabled = true,
                time = "04:30",
                intervalDays = 3,
                existingFields = linkedMapOf("Enable" to "0", "Time" to "03:00", "Days" to "1")
            )
        )
    }

    @Test
    fun traffic_device_control_and_mac_filter_builders_match_web_xml() {
        assertEquals(
            prefix + "<StartDay>1</StartDay><DataLimit>1024</DataLimit><MonthThreshold>100</MonthThreshold><turnoffdataswitch>1</turnoffdataswitch>" + suffix,
            HiLinkControlXmlBuilders.buildTrafficStartDateXml(0, " 1024 ", 101, true)
        )
        assertEquals(
            prefix + "<Control>4</Control>" + suffix,
            HiLinkControlXmlBuilders.buildDeviceControlXml(4)
        )
        val macs = (1..17).map { " aa:bb:cc:dd:ee:${it.toString(16).padStart(2, '0')} " } + "AA:BB:CC:DD:EE:01"
        val macXml = HiLinkControlXmlBuilders.buildMacFilterExXml("2", macs)
        assertTrue(macXml.contains("<WifiMacFilterStatus>2</WifiMacFilterStatus>"))
        assertTrue(macXml.contains("<WifiMacFilterMac0>AA:BB:CC:DD:EE:01</WifiMacFilterMac0>"))
        assertTrue(macXml.contains("<WifiMacFilterMac15>AA:BB:CC:DD:EE:10</WifiMacFilterMac15>"))
        assertTrue(!macXml.contains("<WifiMacFilterMac16>"))
    }

    @Test
    fun sms_ping_and_traceroute_builders_match_web_xml() {
        assertEquals(
            prefix + "<PageIndex>2</PageIndex><ReadCount>30</ReadCount><BoxType>1</BoxType><SortType>0</SortType><Ascending>0</Ascending><UnreadPreferred>0</UnreadPreferred>" + suffix,
            HiLinkControlXmlBuilders.buildSmsListXml(1, 2, 30)
        )
        assertEquals(prefix + "<Index>7</Index>" + suffix, HiLinkControlXmlBuilders.buildMarkSmsReadXml(" 7 "))
        assertEquals(prefix + "<Index>7</Index>" + suffix, HiLinkControlXmlBuilders.buildDeleteSmsXml(" 7 "))
        assertEquals(
            prefix + "<Host>example.com</Host><Timeout>4000</Timeout><PacketSize>56</PacketSize><Count>4</Count>" + suffix,
            HiLinkControlXmlBuilders.buildPingXml(" example.com ")
        )
        assertEquals(
            prefix + "<Host>example.com</Host><MaxHopCount>30</MaxHopCount><Timeout>4000</Timeout>" + suffix,
            HiLinkControlXmlBuilders.buildTracerouteXml(" example.com ")
        )
        assertEquals(
            prefix + "<Index>-1</Index><Phones><Phone>+37360000000</Phone></Phones><Sca></Sca>" +
                "<Content>тест</Content><Length>4</Length><Reserved>1</Reserved><Date>2026-12-10 20:00</Date></request>",
            HiLinkControlXmlBuilders.buildSendSmsXml("+37360000000", "тест", "2026-12-10 20:00")
        )
    }

    @Test
    fun dhcp_dmz_upnp_wifi_admin_pin_and_wps_builders_match_web_xml() {
        assertEquals(
            prefix + "<DhcpStartIPAddress>192.168.8.2</DhcpStartIPAddress><DhcpStatus>0</DhcpStatus>" + suffix,
            HiLinkControlXmlBuilders.buildDhcpSettingsXml(false, mapOf("DhcpStartIPAddress" to "192.168.8.2"))
        )
        assertEquals(
            prefix + "<DmzStatus>1</DmzStatus><DmzIPAddress>192.168.8.10</DmzIPAddress>" + suffix,
            HiLinkControlXmlBuilders.buildDmzXml(true, " 192.168.8.10 ")
        )
        assertEquals(
            prefix + "<UpnpStatus>0</UpnpStatus>" + suffix,
            HiLinkControlXmlBuilders.buildUpnpXml(false)
        )
        assertEquals(
            prefix + "<WifiChannel>0</WifiChannel><WifiMode>802.11b/g/n</WifiMode>" + suffix,
            HiLinkControlXmlBuilders.buildWifiSecuritySettingsXml(" ", " ")
        )
        assertEquals(
            prefix + "<CurrentPassword>old</CurrentPassword><NewPassword>new</NewPassword>" + suffix,
            HiLinkControlXmlBuilders.buildAdminPasswordXml("old", "new")
        )
        assertEquals(
            prefix + "<OperateType>1</OperateType><CurrentPin>1234</CurrentPin><NewPin>5678</NewPin><Puk>87654321</Puk>" + suffix,
            HiLinkControlXmlBuilders.buildPinOperateXml(1, " 1234 ", " 5678 ", " 87654321 ")
        )
        assertEquals(
            prefix + "<WpsApPin>12345670</WpsApPin>" + suffix,
            HiLinkControlXmlBuilders.buildWpsApPinXml(" 12345670 ")
        )
    }

}
