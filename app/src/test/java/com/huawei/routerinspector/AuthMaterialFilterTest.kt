package com.huawei.routerinspector

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.huawei.routerinspector.scanner.AuthMaterialFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AuthMaterialFilterTest {
    @Test fun preservesRouterTechnicalValuesAndRedactsAuthKeysOnly() {
        val original = """{"imei":"356789012345678","imsi":"2341501234567890123","iccid":"89445012345678901234","mac":"02:1A:2B:3C:4D:5E","phone":"+1 (202) 555-0184","smsBody":"synthetic SMS body","apn":"internet.synthetic","operator":"SyntheticTel","password":"admin-synthetic","Session-ID":"sid-synthetic","X-XSRF-TOKEN":"xsrf-synthetic"}"""
        val filtered = AuthMaterialFilter.redactAuthentication(original)
        listOf("356789012345678", "2341501234567890123", "89445012345678901234", "02:1A:2B:3C:4D:5E", "+1 (202) 555-0184", "synthetic SMS body", "internet.synthetic", "SyntheticTel").forEach { assertEquals(true, filtered.contains(it)) }
        listOf("admin-synthetic", "sid-synthetic", "xsrf-synthetic").forEach { assertFalse(filtered.contains(it)) }
    }

    @Test fun removesAuthInHeadersUrlsAndNestedMarkupWithoutTouchingOtherValues() {
        val original = """<r:root><r:session_id>nested-sid</r:session_id><r:Signal>technical-42</r:Signal><header name="X-CSRF-Token" value="nested-csrf"/></r:root> Authorization: Bearer synthetic-bearer https://admin:synthetic-password@router.invalid/api?sessionId=query-sid"""
        val filtered = AuthMaterialFilter.redactAuthentication(original)
        listOf("nested-sid", "nested-csrf", "synthetic-bearer", "synthetic-password", "query-sid").forEach { assertFalse(filtered.contains(it)) }
        assertEquals(true, filtered.contains("technical-42"))
    }
}
