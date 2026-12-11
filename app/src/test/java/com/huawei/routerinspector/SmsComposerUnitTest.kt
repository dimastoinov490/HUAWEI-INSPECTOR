package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.SmsComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SMS composition rules.
 *
 * These are standard SMS limits (GSM 03.38 / UCS-2), checked on test data only. No E5576-322 was
 * contacted, so the tests do not prove how this firmware splits a long message.
 */
class SmsComposerUnitTest {

    @Test
    fun `latin text uses gsm7 and fits one message`() {
        val c = SmsComposer.compose("a".repeat(160))
        assertEquals(SmsComposer.GSM7, c.encoding)
        assertEquals(160, c.units)
        assertEquals(1, c.segments)
        assertEquals(0, c.remainingInLastSegment)
    }

    @Test
    fun `161 latin characters become two messages of 153`() {
        val c = SmsComposer.compose("a".repeat(161))
        assertEquals(2, c.segments)
        assertEquals(153, c.segmentSize)
        assertEquals(145, c.remainingInLastSegment)
    }

    @Test
    fun `cyrillic switches to ucs2 with 70 characters`() {
        val c = SmsComposer.compose("я".repeat(70))
        assertEquals(SmsComposer.UCS2, c.encoding)
        assertEquals(1, c.segments)

        val longer = SmsComposer.compose("я".repeat(71))
        assertEquals(2, longer.segments)
        assertEquals(67, longer.segmentSize)
    }

    @Test
    fun `mixed text with one cyrillic letter is ucs2`() {
        val c = SmsComposer.compose("Privet, mir! Privet")
        assertEquals(SmsComposer.GSM7, c.encoding)
        val mixed = SmsComposer.compose("Privet, mir! Привет")
        assertEquals(SmsComposer.UCS2, mixed.encoding)
    }

    @Test
    fun `gsm7 extension character costs two units`() {
        assertEquals(1, SmsComposer.unitCount("a"))
        assertEquals(2, SmsComposer.unitCount("€"))
        assertEquals(2, SmsComposer.unitCount("{"))
        assertEquals(3, SmsComposer.unitCount("a€"))
    }

    @Test
    fun `emoji needs ucs2 and two units`() {
        val c = SmsComposer.compose("\uD83D\uDE00")
        assertEquals(SmsComposer.UCS2, c.encoding)
        assertEquals(2, c.units)
        assertEquals(1, c.segments)
    }

    @Test
    fun `empty text has no segments`() {
        val c = SmsComposer.compose("")
        assertEquals(0, c.segments)
        assertEquals(0, c.units)
    }

    @Test
    fun `too long message is rejected`() {
        assertNotNull(SmsComposer.messageError(""))
        assertNotNull(SmsComposer.messageError("   "))
        assertNull(SmsComposer.messageError("Hello"))
        // 11 parts of UCS-2: over the local cap of 10.
        val huge = "я".repeat(67 * 10 + 1)
        assertTrue(SmsComposer.compose(huge).tooLong)
        assertNotNull(SmsComposer.messageError(huge))
    }

    @Test
    fun `summary shows encoding and counter`() {
        val text = SmsComposer.summary("Привет")
        assertTrue(text.contains(SmsComposer.UCS2))
        assertTrue(text.contains("1 SMS"))
        val long = SmsComposer.summary("a".repeat(161))
        assertTrue(long.contains(SmsComposer.GSM7))
        assertTrue(long.contains("2 SMS"))
    }

    @Test
    fun `phone validation accepts common formats`() {
        assertNull(SmsComposer.phoneError("+7 999 000-11-22"))
        assertNull(SmsComposer.phoneError("(999) 000 11 22"))
        assertNull(SmsComposer.phoneError("999"))
    }

    @Test
    fun `phone validation rejects broken input`() {
        assertNotNull(SmsComposer.phoneError(null))
        assertNotNull(SmsComposer.phoneError(""))
        assertNotNull(SmsComposer.phoneError("12"))
        assertNotNull(SmsComposer.phoneError("+7abc0001122"))
        assertNotNull(SmsComposer.phoneError("+7+9990001122"))
        assertNotNull(SmsComposer.phoneError("+7 999 000 11 22 33 44 55 66 77"))
        assertNotNull(SmsComposer.phoneError("7999#0001122"))
    }

    @Test
    fun `normalize phone keeps digits only`() {
        assertEquals("79990001122", SmsComposer.normalizePhone("+7 (999) 000-11-22"))
    }

    @Test
    fun `a normal message is not flagged`() {
        assertFalse(SmsComposer.compose("Тест").tooLong)
        assertNull(SmsComposer.messageError("Тест"))
    }
}
