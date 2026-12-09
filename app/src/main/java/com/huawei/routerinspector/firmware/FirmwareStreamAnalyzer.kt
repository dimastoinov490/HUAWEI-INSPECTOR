package com.huawei.routerinspector.firmware

import java.io.InputStream
import java.security.MessageDigest

/**
 * Streaming analysis of a BIN file.
 *
 * Used when the size of the file is not known from the metadata, or when the file is too large
 * for one `ByteArray`. Memory use is bounded by the chunk size, the head buffer and the overlap,
 * so the app does not crash on a 100 MiB - 2 GiB file.
 *
 * The result keeps [sizeBytes] as null when the source could not report it: an unknown size is
 * not written down as zero.
 */
data class FirmwareStreamResult(
    val name: String,
    val sizeBytes: Long?,
    val sha256: String,
    val head: ByteArray,
    val headLimitBytes: Int,
    val signatures: List<FirmwareSignatureHit>,
    val scannedBytes: Long,
    /** True when the scan stopped at the limit and the hash covers only the scanned part. */
    val truncated: Boolean,
    val sizeFromMetadata: Boolean
) {
    val headHex: String? get() = if (head.isEmpty()) null else FirmwareHexDump.format(head)
}

class FirmwareStreamAnalyzer(
    private val headLimitBytes: Int = DEFAULT_HEAD_LIMIT_BYTES,
    private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
    private val maxScanBytes: Long = DEFAULT_MAX_SCAN_BYTES
) {

    fun analyze(source: FirmwareByteSource): FirmwareStreamResult {
        val digest = MessageDigest.getInstance("SHA-256")
        val head = java.io.ByteArrayOutputStream()
        val hits = mutableListOf<FirmwareSignatureHit>()
        val hitCounts = mutableMapOf<String, Int>()

        val overlap = FirmwareSignatures.maxMagicLength - 1
        val buffer = ByteArray(chunkBytes)
        var carry = ByteArray(0)
        var carryOffset = 0L
        var total = 0L
        var truncated = false

        source.openStream().use { stream: InputStream ->
            while (true) {
                if (total >= maxScanBytes) {
                    truncated = true
                    break
                }
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)

                if (head.size() < headLimitBytes) {
                    val room = headLimitBytes - head.size()
                    head.write(buffer, 0, minOf(room, read))
                }

                val window = ByteArray(carry.size + read)
                System.arraycopy(carry, 0, window, 0, carry.size)
                System.arraycopy(buffer, 0, window, carry.size, read)
                collect(window, carryOffset, hits, hitCounts)

                // Keep the tail of the window as the overlap for the next chunk.
                val keep = minOf(overlap, window.size)
                carry = window.copyOfRange(window.size - keep, window.size)
                carryOffset = carryOffset + (window.size - keep)
                total += read
            }
        }

        return FirmwareStreamResult(
            name = source.name,
            sizeBytes = source.knownSizeBytes,
            sha256 = digest.digest().joinToString("") { "%02x".format(it) },
            head = head.toByteArray(),
            headLimitBytes = headLimitBytes,
            signatures = hits.sortedBy { it.offset },
            scannedBytes = total,
            truncated = truncated,
            sizeFromMetadata = source.knownSizeBytes != null
        )
    }

    private fun collect(
        window: ByteArray,
        windowOffset: Long,
        hits: MutableList<FirmwareSignatureHit>,
        counts: MutableMap<String, Int>
    ) {
        for (signature in FirmwareSignatures.KNOWN) {
            var index = 0
            while (index <= window.size - signature.magic.size) {
                if (FirmwareSignatures.matches(window, index, signature)) {
                    val seen = counts.getOrDefault(signature.name, 0)
                    if (seen < MAX_HITS_PER_SIGNATURE) {
                        hits += FirmwareSignatureHit(signature.name, windowOffset + index, signature.note)
                        counts[signature.name] = seen + 1
                    }
                }
                index++
            }
        }
    }

    companion object {
        const val DEFAULT_HEAD_LIMIT_BYTES = 64 * 1024
        const val DEFAULT_CHUNK_BYTES = 256 * 1024

        /** 2 GiB: above this a file is not an E5576 update package. */
        const val DEFAULT_MAX_SCAN_BYTES = 2L * 1024L * 1024L * 1024L

        private const val MAX_HITS_PER_SIGNATURE = 4
    }
}
