package com.huawei.routerinspector.firmware

import java.io.File

/**
 * Persistent analysis history.
 *
 * Only the report data is stored: name, size, SHA-256, versions and the verdict. File bytes are
 * never written to the history file.
 */
interface FirmwareHistoryStore {
    fun load(): List<FirmwareHistoryEntry>
    fun save(entries: List<FirmwareHistoryEntry>)
    fun clear()
}

class InMemoryFirmwareHistoryStore(
    private var entries: List<FirmwareHistoryEntry> = emptyList()
) : FirmwareHistoryStore {
    override fun load(): List<FirmwareHistoryEntry> = entries
    override fun save(entries: List<FirmwareHistoryEntry>) {
        this.entries = entries
    }
    override fun clear() {
        entries = emptyList()
    }
}

class FileFirmwareHistoryStore(private val file: File) : FirmwareHistoryStore {

    override fun load(): List<FirmwareHistoryEntry> = runCatching {
        if (!file.exists()) return emptyList()
        FirmwareHistoryCodec.decode(file.readText())
    }.getOrDefault(emptyList())

    override fun save(entries: List<FirmwareHistoryEntry>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(FirmwareHistoryCodec.encode(entries))
        }
    }

    override fun clear() {
        runCatching { file.delete() }
    }
}

object FirmwareHistoryCodec {

    private const val SEPARATOR = '|'
    private const val FIELD_COUNT = 9

    fun encode(entries: List<FirmwareHistoryEntry>): String = entries.joinToString("\n") { entry ->
        listOf(
            entry.id.toString(),
            entry.fileName.replace(SEPARATOR, '/'),
            entry.sizeBytes.toString(),
            entry.sha256,
            entry.firmwareVersion.orEmpty(),
            entry.platform.orEmpty(),
            entry.verdict.name,
            entry.checkedAtMillis.toString(),
            entry.status.name
        ).joinToString(SEPARATOR.toString())
    }

    fun decode(text: String): List<FirmwareHistoryEntry> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(SEPARATOR)
        if (parts.size != FIELD_COUNT) return@mapNotNull null
        val id = parts[0].toLongOrNull() ?: return@mapNotNull null
        val size = parts[2].toLongOrNull() ?: return@mapNotNull null
        val checkedAt = parts[7].toLongOrNull() ?: return@mapNotNull null
        val verdict = FirmwareVerdict.entries.firstOrNull { it.name == parts[6] }
            ?: FirmwareVerdict.UNKNOWN
        FirmwareHistoryEntry(
            id = id,
            fileName = parts[1],
            sizeBytes = size,
            sha256 = parts[3],
            firmwareVersion = parts[4].ifBlank { null },
            platform = parts[5].ifBlank { null },
            verdict = verdict,
            checkedAtMillis = checkedAt,
            status = FirmwareCompatibilityStatus.entries.firstOrNull { it.name == parts[8] }
                ?: FirmwareCompatibilityStatus.INSUFFICIENT_DATA
        )
    }.toList()
}

/** File-backed history. Used by the app; the in-memory repository stays for tests and previews. */
class FileFirmwareRepository(
    private val store: FirmwareHistoryStore = InMemoryFirmwareHistoryStore()
) : FirmwareRepository {

    private val entries = mutableListOf<FirmwareHistoryEntry>()

    init {
        entries.addAll(store.load().sortedByDescending { it.checkedAtMillis })
    }

    override fun record(result: FirmwareAnalysisResult, checkedAtMillis: Long): FirmwareHistoryEntry {
        val entry = FirmwareHistoryEntry(
            id = (entries.maxOfOrNull { it.id } ?: 0L) + 1L,
            fileName = result.file.fileName,
            sizeBytes = result.file.sizeBytes,
            sha256 = result.file.sha256,
            firmwareVersion = result.packageInfo?.firmwareVersion,
            platform = result.packageInfo?.platform,
            verdict = result.verdict,
            checkedAtMillis = checkedAtMillis,
            status = result.status
        )
        entries.add(0, entry)
        if (entries.size > InMemoryFirmwareRepository.MAX_ENTRIES) {
            entries.subList(InMemoryFirmwareRepository.MAX_ENTRIES, entries.size).clear()
        }
        store.save(entries)
        return entry
    }

    override fun history(): List<FirmwareHistoryEntry> = entries.toList()

    override fun clear() {
        entries.clear()
        store.clear()
    }
}
