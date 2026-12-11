package com.huawei.routerinspector.backup

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Local library of backup files.
 *
 * A file is copied into the app private folder so the user can compare it later. The original
 * file on the phone is never changed. Files are kept with a sidecar text record; no index file and
 * no network access are used.
 */
class BackupLibraryStore(
    private val root: File,
    private val maxFileBytes: Long = 64L * 1024 * 1024,
    private val maxEntries: Int = 30
) {
    init {
        require(maxFileBytes > 0L) { "maxFileBytes must be positive" }
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    fun entries(): List<BackupEntry> {
        if (!root.isDirectory) return emptyList()
        return root.listFiles { file -> file.isFile && file.name.endsWith(META_SUFFIX) }
            ?.mapNotNull { parseMeta(it) }
            ?.sortedByDescending { it.importedAtMillis }
            .orEmpty()
    }

    /**
     * Copies [input] into the library. The read stops at [maxFileBytes], and a partial copy is
     * deleted. Returns null when the file is empty or too large.
     */
    fun import(
        fileName: String,
        input: InputStream,
        nowMillis: Long,
        note: String? = null
    ): BackupEntry? {
        root.mkdirs()
        val safeName = sanitize(fileName)
        val temp = File(root, "import_$nowMillis.tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var tooLarge = false
        try {
            temp.outputStream().use { output ->
                input.use { stream ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > maxFileBytes) {
                            tooLarge = true
                            break
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            }
        } finally {
            if (tooLarge || total <= 0L) temp.delete()
        }
        if (tooLarge || total <= 0L) return null

        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        val id = "${nowMillis}-${sha.take(8)}"
        val target = File(root, "$id.bin")
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        val entry = BackupEntry(
            id = id,
            fileName = safeName,
            sizeBytes = total,
            sha256 = sha,
            importedAtMillis = nowMillis,
            note = note
        )
        File(root, "$id$META_SUFFIX").writeText(
            buildString {
                appendLine("id=$id")
                appendLine("name=${safeName.replace('\n', ' ')}")
                appendLine("size=$total")
                appendLine("sha=$sha")
                appendLine("at=$nowMillis")
                appendLine("note=${note.orEmpty().replace('\n', ' ')}")
            }
        )
        // Keep the same bounded library size as the web implementation (newest 30 entries).
        entries().drop(maxEntries).forEach { oldEntry -> delete(oldEntry.id) }
        return entry
    }

    fun fileOf(id: String): File? {
        val file = File(root, "$id.bin")
        return file.takeIf { it.isFile }
    }

    fun delete(id: String): Boolean {
        val a = File(root, "$id.bin").delete()
        val b = File(root, "$id$META_SUFFIX").delete()
        return a || b
    }

    private fun parseMeta(file: File): BackupEntry? {
        val values = runCatching {
            file.readLines().mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
            }.toMap()
        }.getOrNull() ?: return null
        val id = values["id"] ?: return null
        return BackupEntry(
            id = id,
            fileName = values["name"] ?: "$id.bin",
            sizeBytes = values["size"]?.toLongOrNull() ?: 0L,
            sha256 = values["sha"].orEmpty(),
            importedAtMillis = values["at"]?.toLongOrNull() ?: file.lastModified(),
            note = values["note"]?.takeIf { it.isNotBlank() }
        )
    }

    private fun sanitize(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace("..", "_")
            .trim()
        return cleaned.take(80).ifBlank { "backup.bin" }
    }

    companion object {
        const val META_SUFFIX = ".meta"
    }
}
