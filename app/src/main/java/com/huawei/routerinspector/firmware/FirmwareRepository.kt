package com.huawei.routerinspector.firmware

/**
 * History of analysed files.
 *
 * The store keeps only local analysis results: name, size, SHA-256, parsed versions and the
 * verdict. It never stores file content and it never sends anything to the router.
 */
interface FirmwareRepository {
    fun record(result: FirmwareAnalysisResult, checkedAtMillis: Long): FirmwareHistoryEntry
    fun history(): List<FirmwareHistoryEntry>
    fun clear()
}

class InMemoryFirmwareRepository : FirmwareRepository {

    private val entries = mutableListOf<FirmwareHistoryEntry>()
    private var nextId = 1L

    override fun record(result: FirmwareAnalysisResult, checkedAtMillis: Long): FirmwareHistoryEntry {
        val entry = FirmwareHistoryEntry(
            id = nextId++,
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
        if (entries.size > MAX_ENTRIES) {
            entries.subList(MAX_ENTRIES, entries.size).clear()
        }
        return entry
    }

    override fun history(): List<FirmwareHistoryEntry> = entries.toList()

    override fun clear() {
        entries.clear()
    }

    companion object {
        const val MAX_ENTRIES = 20
    }
}

/**
 * Deterministic repository for previews and tests. It returns a fixed analysis result and never
 * reads a real file.
 */
class MockFirmwareRepository(
    private val fixedResult: FirmwareAnalysisResult? = null
) : FirmwareRepository {

    private val delegate = InMemoryFirmwareRepository()

    override fun record(result: FirmwareAnalysisResult, checkedAtMillis: Long): FirmwareHistoryEntry =
        delegate.record(fixedResult ?: result, checkedAtMillis)

    override fun history(): List<FirmwareHistoryEntry> = delegate.history()

    override fun clear() = delegate.clear()
}
