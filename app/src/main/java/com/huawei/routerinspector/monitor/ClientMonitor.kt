package com.huawei.routerinspector.monitor

import java.io.File

/**
 * Connected clients, local view.
 *
 * The app reads the client list from the router (`host-list`, `station-information`, `lan/HostInfo`
 * and `ntwk/lan_host`). This module does not request anything: it normalises the rows, keeps track
 * of known devices and reports when a device appears or disappears.
 *
 * A name is only used when the router gave one. Otherwise the label is "Устройство без имени".
 * A DHCP lease is not the same as an active Wi-Fi association: [ClientEntry.active] follows the
 * `Active`/`Status` field of the router answer, and a missing field stays unknown.
 */
data class ClientEntry(
    val mac: String,
    val name: String?,
    val ipAddress: String?,
    val connectionType: String?,
    val statusText: String?,
    val active: Boolean?,
    val firstSeenMillis: Long,
    val lastSeenMillis: Long
) {
    val label: String get() = name ?: "Устройство без имени"
}

enum class ClientEventType(val labelRu: String) {
    APPEARED("Устройство появилось"),
    DISAPPEARED("Устройство пропало"),
    RETURNED("Устройство вернулось")
}

data class ClientEvent(
    val timestampMillis: Long,
    val type: ClientEventType,
    val mac: String,
    val label: String
)

data class ClientUpdate(
    val activeClients: List<ClientEntry>,
    val knownClients: List<ClientEntry>,
    val events: List<ClientEvent>,
    val invalidRows: Int,
    val sourceNote: String
)

object MacAddress {

    private val HEX = Regex("""[0-9A-Fa-f]{12}""")

    /**
     * Lowercase `aa:bb:cc:dd:ee:ff`, or null when the text is not a MAC address.
     * Colons, dashes and dots are accepted as group separators.
     */
    fun normalize(raw: String?): String? {
        val text = raw?.trim() ?: return null
        if (text.isEmpty()) return null
        if (!text.all { it.isLetterOrDigit() || it == ':' || it == '-' || it == '.' }) return null
        val hex = text.filter { it.isLetterOrDigit() }.lowercase()
        if (!HEX.matches(hex)) return null
        if (hex.all { it == '0' }) return null
        return hex.chunked(2).joinToString(":")
    }
}

/**
 * Keeps the list of clients between refreshes.
 *
 * [update] must be called with one router answer at a time. Rows with a broken MAC address are
 * counted in [ClientUpdate.invalidRows] and are not invented into a device.
 */
class ClientMonitor(
    private val missingLabel: String = "Устройство без имени"
) {

    private val known = linkedMapOf<String, ClientEntry>()
    private val events = mutableListOf<ClientEvent>()
    private var lastUpdateMillis: Long? = null
    private var lastInvalidRows = 0

    fun lastUpdate(): Long? = lastUpdateMillis

    fun events(): List<ClientEvent> = events.toList()

    fun knownClients(): List<ClientEntry> = known.values.sortedByDescending { it.lastSeenMillis }

    fun eventHistory(windowMillis: Long, nowMillis: Long): List<ClientEvent> =
        events.filter { it.timestampMillis >= nowMillis - windowMillis }

    fun update(
        timestampMillis: Long,
        rows: List<ClientRow>,
        sourceNote: String = DEFAULT_SOURCE
    ): ClientUpdate {
        var invalid = 0
        val active = mutableListOf<ClientEntry>()
        val seenMacs = mutableSetOf<String>()
        val newEvents = mutableListOf<ClientEvent>()

        for (row in rows) {
            val mac = MacAddress.normalize(row.macAddress)
            if (mac == null) {
                invalid++
                continue
            }
            if (!seenMacs.add(mac)) continue
            val previous = known[mac]
            val activeFlag = row.active
            val entry = ClientEntry(
                mac = mac,
                name = row.name?.trim()?.takeIf { it.isNotEmpty() },
                ipAddress = row.ipAddress?.trim()?.takeIf { it.isNotEmpty() },
                connectionType = row.connectionType?.trim()?.takeIf { it.isNotEmpty() },
                statusText = row.statusText?.trim()?.takeIf { it.isNotEmpty() },
                active = activeFlag,
                firstSeenMillis = previous?.firstSeenMillis ?: timestampMillis,
                lastSeenMillis = timestampMillis
            )
            known[mac] = entry
            if (activeFlag != false) active += entry

            if (previous == null) {
                newEvents += ClientEvent(timestampMillis, ClientEventType.APPEARED, mac, entry.label)
            } else if (previous.active == false && activeFlag != false) {
                newEvents += ClientEvent(timestampMillis, ClientEventType.RETURNED, mac, entry.label)
            }
        }

        for ((mac, entry) in known.toList()) {
            if (mac in seenMacs) continue
            if (entry.active == false) continue
            val updated = entry.copy(active = false, lastSeenMillis = timestampMillis)
            known[mac] = updated
            newEvents += ClientEvent(timestampMillis, ClientEventType.DISAPPEARED, mac, updated.label)
        }

        events += newEvents
        if (events.size > MAX_EVENTS) {
            events.subList(0, events.size - MAX_EVENTS).clear()
        }
        lastUpdateMillis = timestampMillis
        lastInvalidRows = invalid

        return ClientUpdate(
            activeClients = active.distinctBy { it.mac }.sortedBy { it.label.lowercase() },
            knownClients = knownClients(),
            events = newEvents,
            invalidRows = invalid,
            sourceNote = sourceNote
        )
    }

    fun invalidRows(): Int = lastInvalidRows

    fun clear() {
        known.clear()
        events.clear()
        lastUpdateMillis = null
        lastInvalidRows = 0
    }

    /** One client row exactly as the router answer gives it. */
    data class ClientRow(
        val macAddress: String?,
        val name: String?,
        val ipAddress: String?,
        val connectionType: String?,
        val statusText: String?,
        val active: Boolean?
    )

    companion object {
        const val MAX_EVENTS = 200
        const val DEFAULT_SOURCE = "Ответ роутера: /api/wlan/host-list, station-information, lan/HostInfo"
    }
}

/** Turns the snapshot model into monitor rows. No value is added or guessed. */
object ClientRowMapper {

    fun from(clients: List<com.huawei.routerinspector.models.ConnectedClientInfo>): List<ClientMonitor.ClientRow> =
        clients.map { client ->
            ClientMonitor.ClientRow(
                macAddress = client.macAddress,
                name = client.hostName,
                ipAddress = client.ipAddress,
                connectionType = client.connectionType,
                statusText = client.status,
                active = when {
                    client.status == null -> null
                    client.status.contains("Подключено", ignoreCase = true) -> true
                    client.status.contains("Неактивно", ignoreCase = true) -> false
                    else -> null
                }
            )
        }
}

interface ClientEventStore {
    fun load(): List<ClientEvent>
    fun save(events: List<ClientEvent>)
    fun clear()
}

class InMemoryClientEventStore(
    private var events: List<ClientEvent> = emptyList()
) : ClientEventStore {
    override fun load(): List<ClientEvent> = events
    override fun save(events: List<ClientEvent>) {
        this.events = events
    }
    override fun clear() {
        events = emptyList()
    }
}

class FileClientEventStore(private val file: File) : ClientEventStore {

    override fun load(): List<ClientEvent> = runCatching {
        if (!file.exists()) return emptyList()
        ClientEventCodec.decode(file.readText())
    }.getOrDefault(emptyList())

    override fun save(events: List<ClientEvent>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(ClientEventCodec.encode(events))
        }
    }

    override fun clear() {
        runCatching { file.delete() }
    }
}

object ClientEventCodec {

    private const val SEPARATOR = '|'

    fun encode(events: List<ClientEvent>): String = events.joinToString("\n") { event ->
        listOf(
            event.timestampMillis.toString(),
            event.type.name,
            event.mac,
            event.label.replace(SEPARATOR, '/').replace('\n', ' ')
        ).joinToString(SEPARATOR.toString())
    }

    fun decode(text: String): List<ClientEvent> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(SEPARATOR)
        if (parts.size < 4) return@mapNotNull null
        val timestamp = parts[0].toLongOrNull() ?: return@mapNotNull null
        val type = ClientEventType.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNull null
        val mac = MacAddress.normalize(parts[2]) ?: return@mapNotNull null
        ClientEvent(
            timestampMillis = timestamp,
            type = type,
            mac = mac,
            label = parts.drop(3).joinToString(SEPARATOR.toString())
        )
    }.toList()
}
