package com.huawei.routerinspector.firmware

/**
 * Signatures that a firmware file of this family can contain.
 *
 * A hit means "these bytes are at this offset". It does not mean that the file is valid, that the
 * region is a working file system, or that the router accepts the file. The table lists only
 * formats that are documented by their own magic number, so every entry is reproducible.
 */
data class FirmwareSignatureHit(
    val name: String,
    val offset: Long,
    val note: String
) {
    val display: String get() = "$name @ 0x%X".format(offset)
}

object FirmwareSignatures {

    /** Magic bytes and the short fact that a hit supports. */
    data class Signature(
        val name: String,
        val magic: IntArray,
        val note: String
    )

    private fun magic(text: String): IntArray = text.map { it.code }.toIntArray()

    val KNOWN: List<Signature> = listOf(
        Signature("Balong раздел", intArrayOf(0x55, 0xAA, 0x5A, 0xA5), "Заголовок раздела Balong (0xA55AAA55, little-endian)."),
        Signature("ELF", intArrayOf(0x7F, 0x45, 0x4C, 0x46), "Исполняемый образ ELF."),
        Signature("Gzip", intArrayOf(0x1F, 0x8B), "Сжатие gzip."),
        Signature("Zlib", intArrayOf(0x78, 0xDA), "Сжатие zlib (лучшее сжатие)."),
        Signature("Zlib", intArrayOf(0x78, 0x9C), "Сжатие zlib (по умолчанию)."),
        Signature("LZMA", intArrayOf(0x5D, 0x00, 0x00), "Заголовок LZMA. Проверяется вместе с полем размера."),
        Signature("XZ", intArrayOf(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00), "Сжатие xz."),
        Signature("U-Boot uImage", intArrayOf(0x27, 0x05, 0x19, 0x56), "Заголовок uImage U-Boot."),
        Signature("Android boot", magic("ANDROID!"), "Заголовок Android boot image."),
        Signature("Squashfs", magic("hsqs"), "Файловая система SquashFS (little-endian)."),
        Signature("Squashfs", magic("sqsh"), "Файловая система SquashFS (big-endian)."),
        Signature("CramFS", intArrayOf(0x45, 0x3D, 0xCD, 0x28), "Файловая система CramFS."),
        Signature("JFFS2", intArrayOf(0x85, 0x19), "Файловая система JFFS2."),
        Signature("UBI", magic("UBI#"), "Образ UBI."),
        Signature("UBIFS", intArrayOf(0x31, 0x18, 0x10, 0x06), "Узел UBIFS."),
        Signature("ext2/3/4", intArrayOf(0x53, 0xEF), "Суперблок ext2/ext3/ext4."),
        Signature("FAT", magic("FAT"), "Загрузочный сектор FAT."),
        Signature("ZIP", intArrayOf(0x50, 0x4B, 0x03, 0x04), "Архив ZIP. Часто внутри лежит WebUI."),
        Signature("tar", magic("ustar"), "Заголовок tar."),
        Signature("Android sparse", intArrayOf(0x3A, 0xFF, 0x26, 0xED), "Разреженный образ Android."),
        Signature("Device tree", intArrayOf(0xD0, 0x0D, 0xFE, 0xED), "Блоб дерева устройств (DTB).")
    )

    private const val MAX_HITS_PER_SIGNATURE = 8
    private const val MAX_TOTAL_HITS = 60

    /** Longest magic, used to size the overlap of the streaming scan. */
    val maxMagicLength: Int = KNOWN.maxOf { it.magic.size }

    /**
     * Finds the known signatures in [bytes].
     * Only the first [MAX_HITS_PER_SIGNATURE] offsets of one kind are kept.
     */
    fun scan(bytes: ByteArray, fromOffset: Long = 0L, limit: Int = bytes.size): List<FirmwareSignatureHit> {
        val hits = mutableListOf<FirmwareSignatureHit>()
        val counts = mutableMapOf<String, Int>()
        val end = minOf(limit, bytes.size)
        for (signature in KNOWN) {
            var index = 0
            while (index <= end - signature.magic.size) {
                if (matches(bytes, index, signature)) {
                    val count = counts.getOrDefault(signature.name, 0)
                    if (count < MAX_HITS_PER_SIGNATURE) {
                        hits += FirmwareSignatureHit(
                            name = signature.name,
                            offset = fromOffset + index,
                            note = signature.note
                        )
                        counts[signature.name] = count + 1
                    }
                    if (hits.size >= MAX_TOTAL_HITS) return hits.sortedBy { it.offset }
                }
                index++
            }
        }
        return hits.sortedBy { it.offset }
    }

    fun matches(bytes: ByteArray, index: Int, signature: Signature): Boolean {
        if (index < 0 || index + signature.magic.size > bytes.size) return false
        for (i in signature.magic.indices) {
            if ((bytes[index + i].toInt() and 0xFF) != signature.magic[i]) return false
        }
        return true
    }
}
