package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.ApiEvidenceBook
import com.huawei.routerinspector.hilink.EvidenceLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The evidence book must stay honest: a test can not promote an endpoint to a stronger level.
 * These checks lock the level that the research allows today.
 */
class ApiEvidenceUnitTest {

    @Test
    fun `wifi settings read is confirmed in source and write is not established`() {
        assertEquals(EvidenceLevel.CONFIRMED_IN_SOURCE, ApiEvidenceBook.multiBasicSettingsRead.level)
        assertEquals(EvidenceLevel.NOT_ESTABLISHED, ApiEvidenceBook.multiBasicSettingsWrite.level)
        assertTrue(ApiEvidenceBook.multiBasicSettingsWrite.display.contains(";enp"))
    }

    @Test
    fun `repeater scan and connect stay not established`() {
        listOf(
            ApiEvidenceBook.wifiScan,
            ApiEvidenceBook.wifiScanResult,
            ApiEvidenceBook.wifiAddProfile,
            ApiEvidenceBook.wifiDial
        ).forEach { entry ->
            assertEquals(entry.path, EvidenceLevel.NOT_ESTABLISHED, entry.level)
            assertTrue(entry.detail.isNotBlank())
        }
        assertEquals(EvidenceLevel.HYPOTHESIS, ApiEvidenceBook.wifiProfile.level)
    }

    @Test
    fun `online update status is a hypothesis`() {
        assertEquals(EvidenceLevel.HYPOTHESIS, ApiEvidenceBook.onlineUpdateStatus.level)
        assertNotNull(ApiEvidenceBook.find("/api/online-update/status", "GET"))
    }

    @Test
    fun `sim values are a hypothesis and have separate entries`() {
        assertEquals(EvidenceLevel.HYPOTHESIS, ApiEvidenceBook.simStatus.level)
        assertEquals(EvidenceLevel.HYPOTHESIS, ApiEvidenceBook.pinSimState.level)
        assertTrue(ApiEvidenceBook.simStatus.path.contains("SimStatus"))
        assertTrue(ApiEvidenceBook.pinSimState.path.contains("SimState"))
    }

    @Test
    fun `firmware update calls stay hypotheses and local upload stays unproven`() {
        listOf(
            ApiEvidenceBook.onlineUpdateCheck,
            ApiEvidenceBook.onlineUpdateUrlList,
            ApiEvidenceBook.onlineUpdateAckNewVersion,
            ApiEvidenceBook.onlineUpdateCancelDownload,
            ApiEvidenceBook.deviceUploadConfigFile
        ).forEach { entry ->
            assertEquals(entry.path, EvidenceLevel.HYPOTHESIS, entry.level)
        }
        val summary = ApiEvidenceBook.firmwareSummary()
        assertTrue(summary.contains("NOT ESTABLISHED"))
        assertTrue(summary.contains("Локальная загрузка BIN"))
    }

    @Test
    fun `summary names every repeater status`() {
        val summary = ApiEvidenceBook.repeaterSummary()
        assertTrue(summary.contains("NOT ESTABLISHED"))
        assertTrue(summary.contains("Сканирование"))
        assertTrue(summary.contains("Подключение"))
    }
}
