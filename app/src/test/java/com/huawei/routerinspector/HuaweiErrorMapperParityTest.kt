package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HuaweiErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Error classification fixtures mirrored from web/src/core/hilink/HuaweiErrorMapper.ts. */
class HuaweiErrorMapperParityTest {
    @Test
    fun csrf_errors_are_not_misclassified_as_expired_sessions() {
        val error = HuaweiErrorMapper.fromCode("125003")
        assertTrue(error.isCsrfError)
        assertFalse(error.isSessionExpired)
        assertFalse(error.isAuthRequired)

        val expired = HuaweiErrorMapper.fromCode("125002")
        assertTrue(expired.isSessionIdError)
        assertTrue(expired.isSessionExpired)
    }

    @Test
    fun already_logged_in_error_is_auth_required() {
        assertTrue(HuaweiErrorMapper.fromCode("108003").isAuthRequired)
    }

    @Test
    fun wait_time_is_reported_without_promoting_throttle_to_lockout() {
        val error = HuaweiErrorMapper.fromCode("108006", waitTimeSeconds = 1)
        assertFalse(error.isLockedOut)
        assertTrue(error.userMessage.contains("1 сек."))
    }

    @Test
    fun explicit_success_error_code_takes_precedence_over_lower_priority_fields_like_web() {
        val error = HuaweiErrorMapper.fromXmlOrJsonResponse(
            xmlError = null,
            fields = mapOf("errorCode" to "0", "errcode" to "100003")
        )
        assertEquals(null, error)
    }

    @Test
    fun generic_json_code_field_is_recognized() {
        val error = HuaweiErrorMapper.fromXmlOrJsonResponse(
            xmlError = null,
            fields = mapOf("code" to "100003")
        )
        assertNotNull(error)
        assertEquals("100003", error?.code)
        assertTrue(error?.isAuthRequired == true)
    }
}
