package com.huawei.routerinspector.firmware

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Read-only access to a firmware file.
 *
 * A BIN can be larger than the heap of a small phone, so the SHA-256 is computed by streaming and
 * only a bounded head is kept for the header screen. The source is never modified.
 */
interface FirmwareByteSource {
    val name: String
    val knownSizeBytes: Long?
    fun openStream(): InputStream
}

class FileFirmwareSource(private val file: File) : FirmwareByteSource {
    override val name: String get() = file.name
    override val knownSizeBytes: Long? get() = file.length().takeIf { it > 0 }
    override fun openStream(): InputStream = file.inputStream()
}

object FirmwareHashCalculator {

    private const val BUFFER_SIZE = 64 * 1024

    fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }

    /** Streaming SHA-256. Memory use stays at one 64 KiB buffer. */
    fun sha256Hex(stream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Reads up to [limitBytes] from the start of the file. */
    fun readHead(stream: InputStream, limitBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (total < limitBytes) {
            val want = minOf(buffer.size.toLong(), limitBytes - total).toInt()
            val read = stream.read(buffer, 0, want)
            if (read <= 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return output.toByteArray()
    }
}

/**
 * Safe hex view of a file head.
 *
 * The dump is what the file contains. Nothing in it is called a signature, a key or a checksum:
 * those words are only used when the parser finds the bytes at a documented offset.
 */
object FirmwareHexDump {

    const val DEFAULT_LIMIT = 512

    fun format(bytes: ByteArray, limit: Int = DEFAULT_LIMIT): String {
        val shown = minOf(bytes.size, limit)
        if (shown == 0) return "Файл пуст."
        val builder = StringBuilder()
        var offset = 0
        while (offset < shown) {
            val end = minOf(offset + 16, shown)
            builder.append(String.format(java.util.Locale.US, "%08X  ", offset))
            for (i in offset until end) {
                builder.append(String.format(java.util.Locale.US, "%02X ", bytes[i].toInt() and 0xFF))
            }
            for (i in end until offset + 16) builder.append("   ")
            builder.append(' ')
            for (i in offset until end) {
                val value = bytes[i].toInt() and 0xFF
                builder.append(if (value in 32..126) value.toChar() else '.')
            }
            builder.append('\n')
            offset = end
        }
        if (bytes.size > shown) {
            builder.append("… показано $shown из ${bytes.size} байт\n")
        }
        return builder.toString().trimEnd()
    }

    /** First 16 bytes as hex text, for a compact "magic" row. */
    fun magicText(bytes: ByteArray): String =
        bytes.take(16).joinToString(" ") { "%02X".format(it) }
}
