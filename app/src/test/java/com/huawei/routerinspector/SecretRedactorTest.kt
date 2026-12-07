package com.huawei.routerinspector

import com.huawei.routerinspector.scanner.SecretRedactor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretRedactorTest {

    @Test
    fun `redacts xml tag values for secrets`() {
        val input = "<Password>secret123</Password><WifiWpapsk>key999</WifiWpapsk><Imei>860000000000000</Imei>"
        val out = SecretRedactor.redact(input)
        assertFalse(out.contains("secret123"))
        assertFalse(out.contains("key999"))
        assertFalse(out.contains("860000000000000"))
        assertTrue(out.contains("[REDACTED]") || out.contains("[IMEI_REDACTED]"))
    }

    @Test
    fun `redacts json key values`() {
        val input = "{\"password\": \"abc\", \"phone\": \"79160000000\", \"smsBody\": \"hello\"}"
        val out = SecretRedactor.redact(input)
        assertFalse(out.contains("abc"))
        assertFalse(out.contains("79160000000"))
        assertFalse(out.contains("hello"))
    }

    @Test
    fun `redacts cookie and long tokens`() {
        val input = "Cookie: SessionID=abc123def456ghi789jklmnopqrstuv; token=0123456789abcdef0123456789abcdef"
        val out = SecretRedactor.redact(input)
        assertFalse(out.contains("abc123def456ghi789jklmnopqrstuv"))
    }
}
