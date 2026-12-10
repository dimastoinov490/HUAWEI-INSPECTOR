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
 * A DHCP lease is not the same as an active Wi-Fi association.
 */

/**
 * Connection state of one device.
 *
 * [ACTIVE] and [INACTIVE] need evidence. A row with no readable status field stays [UNKNOWN] and
 * is never counted as connected: an unknown state is not a connection.
 */
enum class ClientState(val labelRu: String) {
    ACTIVE("Подключено"),
    INACTIVE("Отключено"),
    UNKNOWN("Состояние неизвестно");

    val active: Boolean? get() = when (this) {
        ACTIVE -> true
        INACTIVE -> false
        UNKNOWN -> null
    }
}

/** Where the state of a device comes from. Keeps router data apart from app guesses. */
enum class ClientStateSource(val labelRu: String) {
    /** The router gave an explicit status field. */
    ROUTER_FIELD("Поле статуса роутера"),

    /** The device was in the previous answer and is gone from a complete new answer. */
    ROUTER_PRESENCE("Отсутствует в полном ответе роутера"),

    /** No usable field and no usable presence evidence. */
    UNKNOWN("Доказательств нет")
}

data class ClientEntry(
    val mac: String,
    val name: String?,
    val ipAddress: String?,
    val connectionType: String?,
    val statusText: String?,
    val state: ClientState,
    val stateSource: ClientStateSource,
    val firstSeenMillis: Long,
    val lastSeenMillis: Long
) {
    val label: String get() = name ?: "Устройство без имени"

    /** True or false only when the state is proven. Null for [ClientState.UNKNOWN]. */
    val active: Boolean? get() = state.active

    val stateLabel: String
        get() = when (stateSource) {
            ClientStateSource.UNKNOWN -> state.labelRu
            else -> "${state.labelRu} (${stateSource.labelRu})"
        }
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

/**
 * Result of one client refresh.
 *
 * [answerUsable] is false when the router gave no client list at all. In that case no device
 * changes state and no event is created: a missing answer is not a disconnect.
 */
data class ClientUpdate(
    val activeClients: List<ClientEntry>,
    val knownClients: List<ClientEntry>,
    val events: List<ClientEvent>,
    val invalidRows: Int,
    val sourceNote: String,
    val unknownClients: List<ClientEntry> = emptyList(),
    val answerUsable: Boolean = true,
    val absentFromAnswer: Int = 0,
    val stateNote: String = "",
    val lastUpdateMillis: Long? = null
) {
    val confirmedActiveCount: Int get() = activeClients.size
    val unknownCount: Int get() = unknownClients.size
}

object MacAddress {

    private val HEX = Regex("""[0-9A-Fa-f]{12}""")

    /**
     * Lowercase `aa:bb:cc:dd:ee:ff`, or null when the text is not a MAC address.
     * Colons, dashes and dots are accepted as group separators.
     */
    fun normalize(raw: String?): String? {
        val text = raw?.trim() ?: return null
        if (text.isEmpty()) return null
        if (!text.all {
                it in '0'..'9' || it in 'A'..'Z' || it in 'a'..'z' ||
                    it == ':' || it == '-' || it == '.'
            }) return null
        // The web codec removes every allowed non-hex letter before validating the 12 digits.
        val hex = text.filter {
            it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f'
        }.lowercase()
        if (!HEX.matches(hex)) return null
        if (hex.all { it == '0' }) return null
        return hex.chunked(2).joinToString(":")
    }
}

/**
 * Turns the router status text into a state.
 *
 * The router of this family reports the state in different words and in different languages:
 * `1`/`0`, `Active`/`Inactive`, `Connected`/`Disconnected`, `已连接`/`未连接`. A text that is not in
 * this table returns null, and null is treated as unknown — never as active.
 */
object ClientStatusResolver {

    private val ACTIVE_TEXTS = setOf(
        "connected", "active", "online", "associated", "up",
        "подключено", "активно", "в сети", "подключён", "подключен",
        "已连接", "连接"
    )

    private val INACTIVE_TEXTS = setOf(
        "disconnected", "inactive", "offline", "down", "idle", "not connected",
        "неактивно", "отключено", "отключён", "отключен", "не подключено", "не в сети",
        "未连接", "断开"
    )

    /** True/false from an `Active` style field. Null when the value is not a known flag. */
    fun fromFlag(raw: String?): Boolean? {
        val text = raw?.trim()?.lowercase() ?: return null
        return when (text) {
            "1", "true", "yes", "on" -> true
            "0", "false", "no", "off" -> false
            else -> null
        }
    }

    /** State from a status text. Null when the text is not in the table. */
    fun fromText(raw: String?): ClientState? {
        val text = raw?.trim()?.lowercase() ?: return null
        if (text.isEmpty()) return null
        fromFlag(text)?.let { return if (it) ClientState.ACTIVE else ClientState.INACTIVE }
        if (text in ACTIVE_TEXTS) return ClientState.ACTIVE
        if (text in INACTIVE_TEXTS) return ClientState.INACTIVE
        // Long sentences, for example "Подключено к Wi-Fi 2.4 ГГц".
        if (ACTIVE_TEXTS.any { text.startsWith(it) }) return ClientState.ACTIVE
        if (INACTIVE_TEXTS.any { text.startsWith(it) }) return ClientState.INACTIVE
        return null
    }

    /** Best known state of one row: explicit flag first, then the text, then unknown. */
    fun resolve(activeFlag: Boolean?, statusText: String?): ClientState =
        when {
            activeFlag != null -> if (activeFlag) ClientState.ACTIVE else ClientState.INACTIVE
            else -> fromText(statusText) ?: ClientState.UNKNOWN
        }
}

/**
 * Keeps the list of clients between refreshes.
 *
 * Rules:
 *  - [update] takes one router answer at a time.
 *  - Rows with a broken MAC address are counted in [ClientUpdate.invalidRows] and are not invented.
 *  - An empty answer is not a list of zero devices: [noteEmptyAnswer] keeps every state as it is.
 *  - A device that is gone from a non-empty answer becomes [ClientState.INACTIVE] with
 *    [ClientStateSource.ROUTER_PRESENCE]. The first answer after a restart has nothing to compare,
 *    so it marks no device inactive.
 */
class ClientMonitor(
    private val missingLabel: String = "Устройство без имени"
) {

    private val known = linkedMapOf<String, ClientEntry>()
    private val events = mutableListOf<ClientEvent>()
    private var lastUpdateMillis: Long? = null
    private var lastInvalidRows = 0
    private var lastAbsent = 0

    fun lastUpdate(): Long? = lastUpdateMillis

    fun events(): List<ClientEvent> = events.toList()

    fun knownClients(): List<ClientEntry> = known.values.sortedByDescending { it.lastSeenMillis }

    fun eventHistory(windowMillis: Long, nowMillis: Long): List<ClientEvent> =
        events.filter { it.timestampMillis >= nowMillis - windowMillis }

    /** Accepts the loaded event history so a restart does not drop it. */
    fun restoreEvents(saved: List<ClientEvent>) {
        events.clear()
        events.addAll(saved.sortedBy { it.timestampMillis }.takeLast(MAX_EVENTS))
    }

    /**
     * One router answer that contains at least one client row.
     *
     * @param rows normalised rows of the answer.
     * @param sourceNote short text for the UI that names the router call.
     */
    fun update(
        timestampMillis: Long,
        rows: List<ClientRow>,
        sourceNote: String = DEFAULT_SOURCE
    ): ClientUpdate {
        if (rows.isEmpty()) return noteEmptyAnswer(timestampMillis, sourceNote)

        var invalid = 0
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
            val state = ClientStatusResolver.resolve(row.active, row.statusText)
            val entry = ClientEntry(
                mac = mac,
                name = row.name?.trim()?.takeIf { it.isNotEmpty() },
                ipAddress = row.ipAddress?.trim()?.takeIf { it.isNotEmpty() },
                connectionType = row.connectionType?.trim()?.takeIf { it.isNotEmpty() },
                statusText = row.statusText?.trim()?.takeIf { it.isNotEmpty() },
                state = state,
                stateSource = if (state == ClientState.UNKNOWN) {
                    ClientStateSource.UNKNOWN
                } else {
                    ClientStateSource.ROUTER_FIELD
                },
                firstSeenMillis = previous?.firstSeenMillis ?: timestampMillis,
                lastSeenMillis = timestampMillis
            )
            known[mac] = entry
            newEvents += transitionEvents(previous, entry, timestampMillis)
        }

        var absent = 0
        for ((mac, entry) in known.toList()) {
            if (mac in seenMacs) continue
            if (entry.state == ClientState.INACTIVE) continue
            absent++
            val updated = entry.copy(
                state = ClientState.INACTIVE,
                stateSource = ClientStateSource.ROUTER_PRESENCE,
                lastSeenMillis = timestampMillis
            )
            known[mac] = updated
            if (entry.state == ClientState.ACTIVE) {
                newEvents += ClientEvent(timestampMillis, ClientEventType.DISAPPEARED, mac, updated.label)
            }
        }

        return finish(timestampMillis, newEvents, invalid, absent, sourceNote, answerUsable = true)
    }

    /**
     * The router gave no client list (unsupported call, login required, empty document).
     * Every state stays as it was and no event is created.
     */
    fun noteEmptyAnswer(
        timestampMillis: Long,
        sourceNote: String = "Роутер не вернул список клиентов"
    ): ClientUpdate = finish(timestampMillis, emptyList(), 0, 0, sourceNote, answerUsable = false)

    private fun transitionEvents(
        previous: ClientEntry?,
        entry: ClientEntry,
        timestampMillis: Long
    ): List<ClientEvent> {
        val events = mutableListOf<ClientEvent>()
        if (previous == null) {
            if (entry.state == ClientState.ACTIVE) {
                events += ClientEvent(timestampMillis, ClientEventType.APPEARED, entry.mac, entry.label)
            }
            return events
        }
        when {
            previous.state == ClientState.ACTIVE && entry.state == ClientState.INACTIVE ->
                events += ClientEvent(timestampMillis, ClientEventType.DISAPPEARED, entry.mac, entry.label)
            // An unknown row never was a confirmed connection, so its first connection is APPEARED.
            previous.state == ClientState.UNKNOWN && entry.state == ClientState.ACTIVE ->
                events += ClientEvent(timestampMillis, ClientEventType.APPEARED, entry.mac, entry.label)
            previous.state == ClientState.INACTIVE && entry.state == ClientState.ACTIVE ->
                events += ClientEvent(timestampMillis, ClientEventType.RETURNED, entry.mac, entry.label)
        }
        return events
    }

    private fun finish(
        timestampMillis: Long,
        newEvents: List<ClientEvent>,
        invalid: Int,
        absent: Int,
        sourceNote: String,
        answerUsable: Boolean
    ): ClientUpdate {
        events += newEvents
        if (events.size > MAX_EVENTS) {
            events.subList(0, events.size - MAX_EVENTS).clear()
        }
        if (timestampMillis > (lastUpdateMillis ?: Long.MIN_VALUE)) {
            lastUpdateMillis = timestampMillis
        }
        if (answerUsable) {
            lastInvalidRows = invalid
            lastAbsent = absent
        }

        val all = knownClients()
        return ClientUpdate(
            activeClients = all.filter { it.state == ClientState.ACTIVE }.sortedBy { it.label.lowercase() },
            knownClients = all,
            events = newEvents,
            invalidRows = invalid,
            sourceNote = sourceNote,
            unknownClients = all.filter { it.state == ClientState.UNKNOWN },
            answerUsable = answerUsable,
            absentFromAnswer = absent,
            lastUpdateMillis = lastUpdateMillis,
            stateNote = if (answerUsable) {
                "Активных: ${all.count { it.state == ClientState.ACTIVE }}, " +
                    "отключено: ${all.count { it.state == ClientState.INACTIVE }}, " +
                    "неизвестно: ${all.count { it.state == ClientState.UNKNOWN }}."
            } else {
                "Список клиентов не пришёл. Состояния не изменены, события не созданы."
            }
        )
    }

    fun invalidRows(): Int = lastInvalidRows

    fun absentFromLastAnswer(): Int = lastAbsent

    fun clear() {
        known.clear()
        events.clear()
        lastUpdateMillis = null
        lastInvalidRows = 0
        lastAbsent = 0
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
                active = ClientStatusResolver.fromFlag(client.status)
                    ?: ClientStatusResolver.fromText(client.status)?.active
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
