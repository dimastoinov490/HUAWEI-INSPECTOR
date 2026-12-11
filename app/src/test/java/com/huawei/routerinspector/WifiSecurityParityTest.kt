package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression coverage for behavior shared with web/src/core/repository/WifiSecurity.ts. */
class WifiSecurityParityTest {
    @Test fun canonical_auth_aliases_match_web() {
        assertEquals(WifiSecurity.WEP, WifiSecurity.canonicalAuth(" wep "))
        assertEquals(WifiSecurity.WPA2_PSK, WifiSecurity.canonicalAuth("WPA2PSK"))
        assertEquals(WifiSecurity.WPA_WPA2_PSK, WifiSecurity.canonicalAuth("WPA-WPA2-PSK"))
        assertNull(WifiSecurity.canonicalAuth("WPA3"))
        assertNull(WifiSecurity.canonicalAuth("OPEN"))
    }

    @Test fun canonical_encryption_aliases_match_web() {
        assertEquals(WifiSecurity.AES, WifiSecurity.canonicalEncryption(" aes "))
        assertEquals(WifiSecurity.TKIP, WifiSecurity.canonicalEncryption("tkip"))
        assertEquals(WifiSecurity.MIX, WifiSecurity.canonicalEncryption("TKIP+AES"))
        assertEquals(WifiSecurity.MIX, WifiSecurity.canonicalEncryption("TKIPANDAES"))
        assertNull(WifiSecurity.canonicalEncryption("GCMP"))
    }

    @Test fun unknown_values_are_trimmed_for_write_and_kept_in_picker() {
        // Match the web implementation: unknown values are preserved semantically, but trimmed.
        assertEquals("vendor-mode", WifiSecurity.normalizeAuthForWrite(" vendor-mode "))
        assertEquals("vendor-cipher", WifiSecurity.normalizeEncryptionForWrite(" vendor-cipher "))
        assertTrue(WifiSecurity.authChoices("vendor-mode").contains("vendor-mode"))
        assertTrue(WifiSecurity.encryptionChoices("vendor-cipher").contains("vendor-cipher"))
        assertTrue(WifiSecurity.wifiModeChoices("802.11ax").contains("802.11ax"))
    }

    @Test fun eight_space_password_is_non_empty_and_valid_like_web() {
        assertNull(WifiSecurity.passwordError(WifiSecurity.WPA2_PSK, "        "))
    }

    @Test fun password_validation_matches_web() {
        assertNull(WifiSecurity.passwordError(WifiSecurity.WEP, "abcde"))
        assertNull(WifiSecurity.passwordError(WifiSecurity.WEP, "0123456789"))
        assertEquals("Ключ WEP: 5 или 13 символов либо 10 или 26 hex-символов",
            WifiSecurity.passwordError(WifiSecurity.WEP, "short1"))
        assertNull(WifiSecurity.passwordError(WifiSecurity.WPA2_PSK, null))
        assertNull(WifiSecurity.passwordError(WifiSecurity.WPA2_PSK, "12345678"))
        assertEquals("Минимум 8 символов", WifiSecurity.passwordError(WifiSecurity.WPA2_PSK, "1234567"))
        assertEquals("Максимум 63 символа", WifiSecurity.passwordError(WifiSecurity.WPA2_PSK, "x".repeat(64)))
    }

    @Test fun choices_keep_unknown_current_channel_and_mode() {
        assertEquals("0" to "Авто", WifiSecurity.channelChoices("0").first())
        assertTrue(WifiSecurity.channelChoices("14").contains("14" to "14 (текущий)"))
        assertTrue(WifiSecurity.wifiModeChoices("802.11ax").contains("802.11ax"))
        assertFalse(WifiSecurity.supportsCipher(WifiSecurity.WEP))
        assertTrue(WifiSecurity.supportsCipher(WifiSecurity.WPA2_PSK))
    }
}
