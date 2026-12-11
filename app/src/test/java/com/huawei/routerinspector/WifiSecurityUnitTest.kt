package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HiLinkControlXmlBuilders
import com.huawei.routerinspector.data.repository.WifiConfigDetails
import com.huawei.routerinspector.data.repository.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mock unit tests. They check the values confirmed in the E5576-322 WebUI and the write rules.
 * No request goes to a real router.
 */
class WifiSecurityUnitTest {

    @Test
    fun `confirmed auth modes are exactly wep wpa2psk and wpa-wpa2psk`() {
        assertEquals(listOf("WEP", "WPA2-PSK", "WPA/WPA2-PSK"), WifiSecurity.authModes)
    }

    @Test
    fun `unconfirmed wpa-psk wpa3 and open are not offered`() {
        assertFalse(WifiSecurity.authModes.contains("WPA-PSK"))
        assertFalse(WifiSecurity.authModes.contains("WPA3"))
        assertFalse(WifiSecurity.authModes.contains("WPA3-SAE"))
        assertFalse(WifiSecurity.authModes.contains("OPEN"))
        assertFalse(WifiSecurity.isKnownAuth("WPA-PSK"))
        assertFalse(WifiSecurity.isKnownAuth("WPA3-SAE"))
        assertFalse(WifiSecurity.isKnownAuth("OPEN"))
    }

    @Test
    fun `confirmed encryption modes are exactly aes tkip and mix`() {
        assertEquals(listOf("AES", "TKIP", "MIX"), WifiSecurity.encryptionModes)
    }

    @Test
    fun `auth aliases map to confirmed spelling`() {
        assertEquals("WPA2-PSK", WifiSecurity.canonicalAuth("WPA2PSK"))
        assertEquals("WPA2-PSK", WifiSecurity.canonicalAuth(" wpa2-psk "))
        assertEquals("WPA/WPA2-PSK", WifiSecurity.canonicalAuth("WPA/WPA2PSK"))
        assertEquals("WPA/WPA2-PSK", WifiSecurity.canonicalAuth("WPA-WPA2-PSK"))
        assertEquals("WEP", WifiSecurity.canonicalAuth("wep"))
        assertNull(WifiSecurity.canonicalAuth("WPA3-SAE"))
    }

    @Test
    fun `encryption aliases map to mix`() {
        assertEquals("MIX", WifiSecurity.canonicalEncryption("TKIP/AES"))
        assertEquals("MIX", WifiSecurity.canonicalEncryption("MIXED"))
        assertEquals("MIX", WifiSecurity.canonicalEncryption("tkipandaes"))
        assertEquals("AES", WifiSecurity.canonicalEncryption("aes"))
        assertNull(WifiSecurity.canonicalEncryption("CCMP"))
    }

    @Test
    fun `unknown values are preserved for write`() {
        assertEquals("WPA3-SAE", WifiSecurity.normalizeAuthForWrite("WPA3-SAE"))
        assertEquals("WPA2-PSK", WifiSecurity.normalizeAuthForWrite("WPA2PSK"))
        assertEquals("CCMP", WifiSecurity.normalizeEncryptionForWrite("CCMP"))
        assertEquals("MIX", WifiSecurity.normalizeEncryptionForWrite("TKIP/AES"))
        assertNull(WifiSecurity.normalizeAuthForWrite("  "))
        assertNull(WifiSecurity.normalizeEncryptionForWrite(null))
    }

    @Test
    fun `wep password rules accept only 5 13 ascii or 10 26 hex`() {
        assertNull(WifiSecurity.passwordError("WEP", "abcde"))
        assertNull(WifiSecurity.passwordError("WEP", "abcdefghijklm"))
        assertNull(WifiSecurity.passwordError("WEP", "1234567890"))
        assertNull(WifiSecurity.passwordError("WEP", "1234567890abcdef1234567890"))
        assertTrue(WifiSecurity.passwordError("WEP", "abcdefgh") != null)
        assertTrue(WifiSecurity.passwordError("WEP", "123456789") != null)
    }

    @Test
    fun `wpa password rules require 8 to 63 characters`() {
        assertNull(WifiSecurity.passwordError("WPA2-PSK", "12345678"))
        assertNull(WifiSecurity.passwordError("WPA/WPA2-PSK", "x".repeat(63)))
        assertTrue(WifiSecurity.passwordError("WPA2-PSK", "1234567") != null)
        assertTrue(WifiSecurity.passwordError("WPA2-PSK", "x".repeat(64)) != null)
        assertNull(WifiSecurity.passwordError("WPA2-PSK", ""))
        assertNull(WifiSecurity.passwordError("WPA2-PSK", null))
    }

    @Test
    fun `cipher picker is hidden for wep only`() {
        assertFalse(WifiSecurity.supportsCipher("WEP"))
        assertTrue(WifiSecurity.supportsCipher("WPA2-PSK"))
        assertTrue(WifiSecurity.supportsCipher("WPA/WPA2-PSK"))
    }

    @Test
    fun `partial config response keeps earlier values`() {
        val previous = WifiConfigDetails(
            ssid = "Home",
            authMode = "WPA2-PSK",
            encryption = "AES",
            channel = "6",
            wifiMode = "802.11b/g/n",
            hidden = false,
            wpsEnabled = true
        )
        val partial = WifiConfigDetails(ssid = "Home-2")
        val merged = partial.merge(previous)
        assertEquals("Home-2", merged.ssid)
        assertEquals("WPA2-PSK", merged.authMode)
        assertEquals("AES", merged.encryption)
        assertEquals("6", merged.channel)
        assertEquals("802.11b/g/n", merged.wifiMode)
        assertEquals(false, merged.hidden)
        assertEquals(true, merged.wpsEnabled)
    }

    @Test
    fun `xml keeps auth mode encryption and unknown values separate`() {
        val xml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(
            listOf(
                linkedMapOf(
                    "Index" to "0",
                    "WifiSsid" to "Home",
                    "WifiAuthmode" to "WEP",
                    "WifiWpaencryptionmodes" to "MIX",
                    "WifiBroadcast" to "0"
                )
            )
        )
        assertTrue(xml.contains("<WifiAuthmode>WEP</WifiAuthmode>"))
        assertTrue(xml.contains("<WifiWpaencryptionmodes>MIX</WifiWpaencryptionmodes>"))
        assertTrue(xml.contains("<WifiBroadcast>0</WifiBroadcast>"))
        assertTrue(xml.contains("<WifiRestart>1</WifiRestart>"))
        assertFalse(xml.contains("<WifiAuthmode>AES</WifiAuthmode>"))

        val unknownXml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(
            listOf(linkedMapOf("WifiSsid" to "Home", "WifiAuthmode" to "WPA3-SAE"))
        )
        assertTrue(unknownXml.contains("<WifiAuthmode>WPA3-SAE</WifiAuthmode>"))
    }
}
