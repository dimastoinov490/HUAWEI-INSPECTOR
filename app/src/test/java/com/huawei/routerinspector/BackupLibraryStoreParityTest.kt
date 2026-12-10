package com.huawei.routerinspector

import com.huawei.routerinspector.backup.BackupLibraryStore
import java.io.ByteArrayInputStream
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupLibraryStoreParityTest {
    @Test
    fun native_library_keeps_only_the_newest_thirty_entries_like_web() {
        val root = Files.createTempDirectory("backup-library-parity").toFile()
        try {
            val store = BackupLibraryStore(root)
            val imported = (1L..31L).map { timestamp ->
                store.import(
                    fileName = "backup-$timestamp.bin",
                    input = ByteArrayInputStream("backup-$timestamp".toByteArray()),
                    nowMillis = timestamp
                )
            }
            assertTrue(imported.all { it != null })
            val entries = store.entries()
            assertEquals(30, entries.size)
            assertEquals(31L, entries.first().importedAtMillis)
            assertEquals(2L, entries.last().importedAtMillis)
            assertNull(store.fileOf(imported.first()!!.id))
            assertNotNull(store.fileOf(imported.last()!!.id))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun delete_removes_both_backup_and_metadata() {
        val root = Files.createTempDirectory("backup-library-delete").toFile()
        try {
            val store = BackupLibraryStore(root)
            val entry = store.import("config.bin", ByteArrayInputStream(byteArrayOf(1, 2, 3)), 1L)!!
            assertTrue(store.delete(entry.id))
            assertNull(store.fileOf(entry.id))
            assertFalse(store.entries().any { it.id == entry.id })
        } finally {
            root.deleteRecursively()
        }
    }
}
