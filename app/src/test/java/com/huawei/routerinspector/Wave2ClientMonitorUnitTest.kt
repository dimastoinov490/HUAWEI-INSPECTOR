package com.huawei.routerinspector

import com.huawei.routerinspector.models.ConnectedClientInfo
import com.huawei.routerinspector.monitor.ClientEventCodec
import com.huawei.routerinspector.monitor.ClientEventType
import com.huawei.routerinspector.monitor.ClientMonitor
import com.huawei.routerinspector.monitor.ClientRowMapper
import com.huawei.routerinspector.monitor.MacAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave 2: connected-client list and local appearance history.
 */
class Wave2ClientMonitorUnitTest {

    private fun row(
        mac: String?,
        name: String? = null,
        ip: String? = null,
        active: Boolean? = true
    ) = ClientMonitor.ClientRow(
        macAddress = mac,
        name = name,
        ipAddress = ip,
        connectionType = "Wi-Fi",
        statusText = when (active) {
            true -> "Подключено"
            false -> "Неактивно"
            null -> null
        },
        active = active
    )

    // ---- MAC handling -----------------------------------------------------------------------

    @Test
    fun `mac address is normalised and invalid text is rejected`() {
        assertEquals("aa:bb:cc:dd:ee:ff", MacAddress.normalize("AA-BB-CC-DD-EE-FF"))
        assertEquals("aa:bb:cc:dd:ee:ff", MacAddress.normalize("aabb.ccdd.eeff"))
        // Match the web codec: allowed A-Z characters outside A-F are discarded before length validation.
        assertEquals("aa:bb:cc:dd:ee:ff", MacAddress.normalize("AA:BB:CC:DD:EE:FFG"))
        assertNull(MacAddress.normalize("not a mac"))
        assertNull(MacAddress.normalize("aa:bb:cc:dd:ee"))
        assertNull(MacAddress.normalize("00:00:00:00:00:00"))
        assertNull(MacAddress.normalize(null))
    }

    @Test
    fun `rows with a broken mac are counted and not turned into devices`() {
        val monitor = ClientMonitor()
        val update = monitor.update(
            timestampMillis = 1_000L,
            rows = listOf(row("bad-mac", name = "X"), row("aa:bb:cc:dd:ee:ff", name = "Phone"))
        )
        assertEquals(1, update.invalidRows)
        assertEquals(1, update.activeClients.size)
        assertEquals(1, monitor.invalidRows())
    }

    // ---- names ------------------------------------------------------------------------------

    @Test
    fun `missing name gets a neutral label`() {
        val monitor = ClientMonitor()
        val update = monitor.update(1_000L, listOf(row("aa:bb:cc:dd:ee:01", name = null)))
        assertEquals("Устройство без имени", update.activeClients.single().label)
        assertEquals("Устройство без имени", update.activeClients.single().label)
    }

    @Test
    fun `duplicate rows are counted once`() {
        val monitor = ClientMonitor()
        val update = monitor.update(
            1_000L,
            listOf(
                row("aa:bb:cc:dd:ee:01", name = "A"),
                row("AA-BB-CC-DD-EE-01", name = "A")
            )
        )
        assertEquals(1, update.activeClients.size)
        assertEquals(1, update.events.size)
    }

    // ---- history ----------------------------------------------------------------------------

    @Test
    fun `appearance return and disappearance are recorded with time`() {
        val monitor = ClientMonitor()
        val mac = "aa:bb:cc:dd:ee:02"

        val other = row("aa:bb:cc:dd:ee:0b", name = "TV", active = false)
        val first = monitor.update(1_000L, listOf(row(mac, name = "Tablet"), other))
        assertEquals(ClientEventType.APPEARED, first.events.single().type)

        val second = monitor.update(2_000L, listOf(row(mac, name = "Tablet"), other))
        assertTrue(second.events.isEmpty())

        // A non-empty answer without the device is a real disappearance.
        val third = monitor.update(3_000L, listOf(other))
        assertEquals(ClientEventType.DISAPPEARED, third.events.single().type)
        assertTrue(third.activeClients.isEmpty())
        assertEquals(2, third.knownClients.size)

        val fourth = monitor.update(4_000L, listOf(row(mac, name = "Tablet"), other))
        assertEquals(ClientEventType.RETURNED, fourth.events.single().type)
        assertEquals(1, fourth.activeClients.size)

        assertEquals(3, monitor.events().size)
        assertEquals(1_000L, monitor.events().first().timestampMillis)
    }

    @Test
    fun `inactive rows are not active clients`() {
        val monitor = ClientMonitor()
        val update = monitor.update(1_000L, listOf(row("aa:bb:cc:dd:ee:03", active = false)))
        assertTrue(update.activeClients.isEmpty())
        assertEquals(1, update.knownClients.size)
        assertEquals(false, update.knownClients.single().active)
    }

    @Test
    fun `empty answer does not invent devices`() {
        val monitor = ClientMonitor()
        val update = monitor.update(1_000L, emptyList())
        assertTrue(update.activeClients.isEmpty())
        assertTrue(update.knownClients.isEmpty())
        assertTrue(update.events.isEmpty())
        assertEquals(false, update.answerUsable)
    }

    @Test
    fun `event history is limited by the time window`() {
        val monitor = ClientMonitor()
        monitor.update(1_000L, listOf(row("aa:bb:cc:dd:ee:04")))
        assertEquals(1, monitor.eventHistory(500L, 1_200L).size)
        assertTrue(monitor.eventHistory(100L, 1_200L).isEmpty())
    }

    // ---- mapper and codec -------------------------------------------------------------------

    @Test
    fun `mapper reads the router fields without guessing`() {
        val rows = ClientRowMapper.from(
            listOf(
                ConnectedClientInfo(
                    hostName = "Phone",
                    ipAddress = "192.168.8.100",
                    macAddress = "AA:BB:CC:DD:EE:05",
                    connectionType = "Wi-Fi",
                    status = "Подключено"
                ),
                ConnectedClientInfo(
                    hostName = null,
                    ipAddress = null,
                    macAddress = null,
                    connectionType = null,
                    status = null
                )
            )
        )
        assertEquals("AA:BB:CC:DD:EE:05", rows[0].macAddress)
        assertEquals(true, rows[0].active)
        assertNull(rows[1].name)
        assertNull(rows[1].active)
    }

    @Test
    fun `client event codec round trip`() {
        val monitor = ClientMonitor()
        monitor.update(1_000L, listOf(row("aa:bb:cc:dd:ee:06", name = "Laptop")))
        val encoded = ClientEventCodec.encode(monitor.events())
        val decoded = ClientEventCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(ClientEventType.APPEARED, decoded.single().type)
        assertEquals("aa:bb:cc:dd:ee:06", decoded.single().mac)
        assertEquals("Laptop", decoded.single().label)
    }
}
