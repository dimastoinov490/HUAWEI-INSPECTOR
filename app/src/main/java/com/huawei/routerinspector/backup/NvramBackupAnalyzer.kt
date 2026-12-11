package com.huawei.routerinspector.backup

import com.huawei.routerinspector.hilink.EvidenceLevel
import com.huawei.routerinspector.scanner.SecretRedactor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.CRC32
import kotlin.math.log2

/**
 * Streaming reader of a local backup file (for example `nvram.bak`).
 *
 * The reader measures only what is in the bytes:
 *  - size, SHA-256 and CRC32,
 *  - a header probe and a printable string catalogue,
 *  - Shannon entropy of the whole file and of small blocks,
 *  - a CRC32 trailer test.
 *
 * It does not decrypt anything, does not guess a key and does not write to the file. The word
 * "encrypted" is used only as a hypothesis that follows from high entropy and no readable text.
 */
object NvramBackupAnalyzer {

    /** The head is kept for the hex probe and the string scan. */
    const val HEAD_BYTES = 64 * 1024

    /** Strings and probes come from this prefix only; the rest is measured by stream. */
    const val TEXT_SCAN_BYTES = 1024 * 1024

    const val ENTROPY_BLOCK_BYTES = 1024
    const val MAX_ENTROPY_BLOCKS = 48
    const val MAX_STRINGS = 400
    const val MAX_STRING_LENGTH = 120

    private val MODEL_PATTERN = Regex("(?i)E\\d{4}-\\d{3}(?!\\d)")
    private val KNOWN_HINTS = listOf(
        "E5576", "H695SP3C983", "CL3E5576M", "W11SP1C7201", "C965", "192.168.8.1",
        "HUAWEI", "nvram", "NVRAM", "backup", "cipher", "encrypt", "WPA", "SSID", "APN", "IMSI", "IMEI"
    )

    fun analyzeBytes(name: String, bytes: ByteArray, truncated: Boolean = false): NvramAnalysis =
        analyze(name, ByteArrayInputStream(bytes), bytes.size.toLong(), truncated)

    /**
     * Reads [input] once and, when the whole file is base64 text, reads the decoded bytes once
     * more. Memory stays at the head buffer plus small counters.
     */
    fun analyze(
        name: String,
        input: InputStream,
        knownSizeBytes: Long? = null,
        knownTruncated: Boolean = false
    ): NvramAnalysis {
        val reading = readStream(name, input, knownSizeBytes, knownTruncated)
        val analysis = reading.analysis
        if (analysis.error != null) return analysis
        if (analysis.truncated) return analysis
        if (analysis.container != BackupContainer.PLAIN_TEXT) return analysis
        return unwrapBase64(analysis, reading.textPrefix) ?: analysis
    }

    private class StreamReading(val analysis: NvramAnalysis, val textPrefix: ByteArray)

    private fun readStream(
        name: String,
        input: InputStream,
        knownSizeBytes: Long? = null,
        knownTruncated: Boolean = false
    ): StreamReading {
        val digest = MessageDigest.getInstance("SHA-256")
        val crcAll = CRC32()
        val crcBody = CRC32()
        val counts = IntArray(256)
        val head = ByteArrayOutputStream()
        val textPrefix = ByteArrayOutputStream()
        val blockEntropies = mutableListOf<EntropyBlock>()
        val blockCounts = IntArray(256)
        var blockFilled = 0
        var blockOffset = 0L
        var totalBlocks = 0
        var printable = 0L
        var total = 0L
        var tail = ByteArray(0)

        val buffer = ByteArray(64 * 1024)
        try {
            input.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                    crcAll.update(buffer, 0, read)
                    total += read
                    if (head.size() < HEAD_BYTES) {
                        val room = minOf(read, HEAD_BYTES - head.size())
                        head.write(buffer, 0, room)
                    }
                    if (textPrefix.size() < TEXT_SCAN_BYTES) {
                        val room = minOf(read, TEXT_SCAN_BYTES - textPrefix.size())
                        textPrefix.write(buffer, 0, room)
                    }

                    // CRC32 of every byte except the last four of the file.
                    val combined = ByteArray(tail.size + read)
                    System.arraycopy(tail, 0, combined, 0, tail.size)
                    System.arraycopy(buffer, 0, combined, tail.size, read)
                    if (combined.size > 4) {
                        crcBody.update(combined, 0, combined.size - 4)
                        tail = combined.copyOfRange(combined.size - 4, combined.size)
                    } else {
                        tail = combined
                    }

                    for (i in 0 until read) {
                        val value = buffer[i].toInt() and 0xFF
                        counts[value]++
                        if (value in 32..126 || value == 9 || value == 10 || value == 13) printable++
                        blockCounts[value]++
                        blockFilled++
                        if (blockFilled == ENTROPY_BLOCK_BYTES) {
                            if (blockEntropies.size < MAX_ENTROPY_BLOCKS) {
                                blockEntropies += EntropyBlock(
                                    offset = blockOffset,
                                    sizeBytes = ENTROPY_BLOCK_BYTES,
                                    bits = shannon(blockCounts, ENTROPY_BLOCK_BYTES)
                                )
                            }
                            totalBlocks++
                            blockOffset += ENTROPY_BLOCK_BYTES
                            blockCounts.fill(0)
                            blockFilled = 0
                        }
                    }
                }
                if (blockFilled > 0) {
                    if (blockEntropies.size < MAX_ENTROPY_BLOCKS) {
                        blockEntropies += EntropyBlock(
                            offset = blockOffset,
                            sizeBytes = blockFilled,
                            bits = shannon(blockCounts, blockFilled)
                        )
                    }
                    totalBlocks++
                }
            }
        } catch (error: Exception) {
            return StreamReading(
                failed(name, knownSizeBytes ?: total, error.message ?: "ошибка чтения"),
                ByteArray(0)
            )
        }

        val headBytes = head.toByteArray()
        val textBytes = textPrefix.toByteArray()
        val truncated = knownTruncated || total > TEXT_SCAN_BYTES
        val realSize = knownSizeBytes?.takeIf { it > 0 } ?: total
        val entropy = if (total > 0) shannon(counts, total) else 0.0
        val printableRatio = if (total > 0) printable.toDouble() / total.toDouble() else 0.0
        val textLike = printableRatio >= 0.90 && total > 0

        val container = detectContainer(headBytes, textLike)
        val kind = classifyKind(container, headBytes, textLike, realSize)
        val integrity = checkCrc(headBytes, tail, realSize, crcBody.value, crcAll.value, total)
        val strings = extractStrings(textBytes)
        val deviceHints = deviceHints(textBytes, headBytes)
        val compressedLikely = container == BackupContainer.GZIP || container == BackupContainer.ZIP ||
            (container == BackupContainer.HUAWEI_BINARY_CANDIDATE && entropy >= 7.5 && !textLike)
        val encryptedLikely = container == BackupContainer.UNKNOWN && entropy >= 7.85 && !textLike

        val possibleTlvRecords = findPossibleTlvRecords(headBytes)
        val findings = buildFindings(
            sizeBytes = realSize,
            container = container,
            kind = kind,
            entropy = entropy,
            printableRatio = printableRatio,
            strings = strings,
            integrity = integrity,
            compressedLikely = compressedLikely,
            encryptedLikely = encryptedLikely,
            textLike = textLike,
            truncated = truncated
        ).toMutableList()
        if (possibleTlvRecords.isNotEmpty()) {
            findings += NvramFinding(
                title = "Возможная TLV-структура",
                detail = "Найдено ${possibleTlvRecords.size} записей: " +
                    possibleTlvRecords.take(8).joinToString(", ") { "тип ${it.type}, длина ${it.length}" } +
                    ". Структура не подтверждена.",
                level = EvidenceLevel.HYPOTHESIS
            )
        }
        val conclusion = conclusion(container, kind, entropy, strings.size, encryptedLikely, compressedLikely)

        return StreamReading(
            NvramAnalysis(
            fileName = name,
            sizeBytes = realSize,
            sha256 = hex(digest.digest()),
            container = container,
            kind = kind,
            entropyBits = entropy,
            entropyBlocks = blockEntropies.toList(),
            totalBlocks = totalBlocks,
            printableRatio = printableRatio,
            headHex = hexOnly(headBytes, 256),
            fields = probes(headBytes),
            strings = strings,
            stringsLimitedToHead = truncated,
            deviceHints = deviceHints,
            integrity = integrity,
            encryptedLikely = encryptedLikely,
            compressedLikely = compressedLikely,
            findings = findings,
            conclusion = conclusion,
            truncated = truncated,
            containerProfiles = BackupAcquisition.matchProfiles(headBytes, realSize),
            possibleTlvRecords = possibleTlvRecords
        ),
            textBytes
        )
    }

    /**
     * Decodes a base64 wrapper and analyses the decoded bytes. The outer size and SHA-256 stay
     * the facts of the file on disk. Returns null when the text is not valid base64.
     */
    private fun unwrapBase64(analysis: NvramAnalysis, textPrefix: ByteArray): NvramAnalysis? {
        if (textPrefix.size < 64) return null
        val cleaned = StringBuilder(textPrefix.size)
        for (byte in textPrefix) {
            val char = (byte.toInt() and 0xFF).toChar()
            if (char.isWhitespace()) continue
            cleaned.append(char)
        }
        val text = cleaned.toString()
        if (text.length < 64 || text.length % 4 != 0) return null
        if (!text.all { isBase64Char(it) }) return null
        val padding = text.takeLastWhile { it == '=' }
        if (padding.length > 2) return null
        if (text.dropLast(padding.length).any { it == '=' }) return null
        val decoded = runCatching { java.util.Base64.getDecoder().decode(text) }.getOrNull()
            ?: return null
        if (decoded.size < 8) return null

        val inner = readStream(
            analysis.fileName,
            ByteArrayInputStream(decoded),
            decoded.size.toLong(),
            false
        ).analysis
        val wrapper = NvramFinding(
            title = "Обёртка base64",
            detail = "Файл — текст base64. Локально декодировано ${decoded.size} байт. " +
                BackupResearchNotes.BASE64_NOTE,
            level = EvidenceLevel.PARTIALLY_CONFIRMED
        )
        return inner.copy(
            fileName = analysis.fileName,
            sizeBytes = analysis.sizeBytes,
            sha256 = analysis.sha256,
            base64Wrapped = true,
            decodedSizeBytes = decoded.size.toLong(),
            decodedSha256 = inner.sha256,
            truncated = analysis.truncated,
            findings = listOf(wrapper) + inner.findings,
            conclusion = "Файл — base64-обёртка (${decoded.size} байт после декодирования). " +
                inner.conclusion
        )
    }

    /**
     * Hex dump without the ASCII column.
     *
     * A backup can contain a Wi-Fi password, an admin password or an IMEI in clear text, so the
     * readable side bar of the firmware dump is not used here: only byte values are shown.
     */
    private fun hexOnly(bytes: ByteArray, limit: Int): String {
        val shown = minOf(bytes.size, limit)
        if (shown == 0) return "Файл пуст."
        val builder = StringBuilder()
        var offset = 0
        while (offset < shown) {
            val end = minOf(offset + 16, shown)
            builder.append(String.format(Locale.US, "%08X  ", offset))
            for (index in offset until end) {
                builder.append(String.format(Locale.US, "%02X ", bytes[index].toInt() and 0xFF))
            }
            builder.append('\n')
            offset = end
        }
        if (bytes.size > shown) builder.append("… показано $shown из ${bytes.size} байт\n")
        return builder.toString().trimEnd()
    }

    private fun isBase64Char(char: Char): Boolean =
        char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char == '+' || char == '/' || char == '='

    /**
     * Searches the head for a plausible sequence of big-endian (type, length) records.
     *
     * The search is a hypothesis tool. A sequence is accepted only when it has at least two
     * consecutive records and every length stays inside the buffer. Nothing here is a confirmed
     * field layout of nvram.bak.
     */
    fun findPossibleTlvRecords(bytes: ByteArray): List<BackupTlvRecord> {
        if (bytes.size < 16) return emptyList()
        val searchLimit = minOf(bytes.size, 256)
        var best = emptyList<BackupTlvRecord>()
        for (start in 0 until searchLimit) {
            val records = parsePossibleTlvAt(bytes, start)
            if (records.size > best.size) best = records
        }
        return if (best.size >= 2) best else emptyList()
    }

    private fun parsePossibleTlvAt(bytes: ByteArray, start: Int): List<BackupTlvRecord> {
        val records = mutableListOf<BackupTlvRecord>()
        var offset = start
        while (offset + 8 <= bytes.size && records.size < 64) {
            val type = beInt(bytes, offset)
            val length = beInt(bytes, offset + 4)
            if (type !in 1..16) break
            if (length < 0 || offset + 8 + length > bytes.size) break
            records += BackupTlvRecord(
                offset = offset.toLong(),
                type = type,
                length = length
            )
            offset += 8 + length
        }
        return records
    }

    private fun beInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun failed(name: String, size: Long, message: String) = NvramAnalysis(
        fileName = name,
        sizeBytes = size,
        sha256 = "",
        container = BackupContainer.UNKNOWN,
        kind = BackupKind.UNKNOWN,
        entropyBits = 0.0,
        entropyBlocks = emptyList(),
        totalBlocks = 0,
        printableRatio = 0.0,
        headHex = "",
        fields = emptyList(),
        strings = emptyList(),
        stringsLimitedToHead = false,
        deviceHints = emptyList(),
        integrity = IntegrityVerdict.NOT_EVALUATED,
        encryptedLikely = false,
        compressedLikely = false,
        findings = emptyList(),
        conclusion = "Файл не прочитан.",
        error = message
    )

    private fun shannon(counts: IntArray, total: Long): Double {
        if (total <= 0) return 0.0
        val n = total.toDouble()
        var entropy = 0.0
        for (count in counts) {
            if (count <= 0) continue
            val p = count / n
            entropy -= p * (log2(p))
        }
        return entropy
    }

    private fun shannon(counts: IntArray, total: Int): Double = shannon(counts, total.toLong())

    private fun detectContainer(head: ByteArray, textLike: Boolean): BackupContainer {
        if (head.size >= 2 && (head[0].toInt() and 0xFF) == 0x1F && (head[1].toInt() and 0xFF) == 0x8B) {
            return BackupContainer.GZIP
        }
        if (head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() &&
            head[2] == 3.toByte() && head[3] == 4.toByte()
        ) {
            return BackupContainer.ZIP
        }
        if (head.size >= 4 && (head[0].toInt() and 0xFF) == 0xA5 && (head[1].toInt() and 0xFF) == 0x5A &&
            (head[2].toInt() and 0xFF) == 0xAA && (head[3].toInt() and 0xFF) == 0x55
        ) {
            return BackupContainer.HUAWEI_BINARY_CANDIDATE
        }
        val prefix = asciiPrefix(head, 4096)
        if (prefix.trimStart().startsWith("<") &&
            (prefix.contains("<?xml", ignoreCase = true) || prefix.contains("<nvram", ignoreCase = true) ||
                prefix.contains("<config", ignoreCase = true))
        ) {
            return BackupContainer.HUAWEI_XML_CONFIG
        }
        if (prefix.trimStart().startsWith("<")) return BackupContainer.HUAWEI_XML_CONFIG
        if (textLike && prefix.contains("HUAWEI", ignoreCase = true)) return BackupContainer.PLAIN_TEXT
        if (textLike) return BackupContainer.PLAIN_TEXT
        if (prefix.contains("HUAWEI", ignoreCase = true)) return BackupContainer.HUAWEI_BINARY_CANDIDATE
        return BackupContainer.UNKNOWN
    }

    private fun classifyKind(
        container: BackupContainer,
        head: ByteArray,
        textLike: Boolean,
        sizeBytes: Long
    ): BackupKind {
        val text = asciiPrefix(head, 4096).lowercase(Locale.US)
        return when {
            container == BackupContainer.HUAWEI_XML_CONFIG -> BackupKind.CONFIGURATION_BACKUP
            container == BackupContainer.PLAIN_TEXT && text.contains("nvram") -> BackupKind.CONFIGURATION_BACKUP
            text.contains("firmware") || text.contains("balong") -> BackupKind.FIRMWARE_IMAGE
            !textLike && sizeBytes in 1 until (4L * 1024 * 1024) -> BackupKind.CONFIGURATION_BACKUP
            else -> BackupKind.UNKNOWN
        }
    }

    private fun checkCrc(
        head: ByteArray,
        tail: ByteArray,
        sizeBytes: Long,
        crcBody: Long,
        crcAll: Long,
        streamed: Long
    ): IntegrityVerdict {
        if (streamed < 8) return IntegrityVerdict.TOO_SMALL
        if (tail.size == 4) {
            val be = ((tail[0].toInt() and 0xFF) shl 24) or ((tail[1].toInt() and 0xFF) shl 16) or
                ((tail[2].toInt() and 0xFF) shl 8) or (tail[3].toInt() and 0xFF)
            val le = ((tail[3].toInt() and 0xFF) shl 24) or ((tail[2].toInt() and 0xFF) shl 16) or
                ((tail[1].toInt() and 0xFF) shl 8) or (tail[0].toInt() and 0xFF)
            val beValue = be.toLong() and 0xFFFFFFFFL
            val leValue = le.toLong() and 0xFFFFFFFFL
            if (beValue == crcBody || leValue == crcBody) {
                return IntegrityVerdict.CRC32_TRAILER_MATCH
            }
        }
        if (head.size >= 4) {
            val be = ((head[0].toInt() and 0xFF) shl 24) or ((head[1].toInt() and 0xFF) shl 16) or
                ((head[2].toInt() and 0xFF) shl 8) or (head[3].toInt() and 0xFF)
            val le = ((head[3].toInt() and 0xFF) shl 24) or ((head[2].toInt() and 0xFF) shl 16) or
                ((head[1].toInt() and 0xFF) shl 8) or (head[0].toInt() and 0xFF)
            val beValue = be.toLong() and 0xFFFFFFFFL
            val leValue = le.toLong() and 0xFFFFFFFFL
            if (beValue == crcAll || leValue == crcAll) {
                return IntegrityVerdict.CRC32_PREFIX_MATCH
            }
        }
        return IntegrityVerdict.NO_CHECKSUM_FOUND
    }

    private fun probes(head: ByteArray): List<NvramFieldProbe> {
        if (head.isEmpty()) return emptyList()
        val result = mutableListOf<NvramFieldProbe>()
        val offsets = listOf(0, 4, 8, 12, 16, 24, 32)
        for (offset in offsets) {
            if (offset + 4 > head.size) break
            val be = ((head[offset].toInt() and 0xFF) shl 24) or
                ((head[offset + 1].toInt() and 0xFF) shl 16) or
                ((head[offset + 2].toInt() and 0xFF) shl 8) or (head[offset + 3].toInt() and 0xFF)
            val le = Integer.reverseBytes(be)
            val raw = (offset until offset + 4).joinToString(" ") { "%02X".format(head[it]) }
            result += NvramFieldProbe(
                offset = offset.toLong(),
                rawHex = raw,
                interpretation = "BE=$be • LE=${le.toLong() and 0xFFFFFFFFL}"
            )
        }
        return result
    }

    private fun extractStrings(bytes: ByteArray): List<NvramString> {
        val result = mutableListOf<NvramString>()
        val seen = HashSet<String>()
        var index = 0
        while (index < bytes.size && result.size < MAX_STRINGS) {
            val value = bytes[index].toInt() and 0xFF
            if (value in 32..126) {
                val start = index
                while (index < bytes.size && (bytes[index].toInt() and 0xFF) in 32..126) index++
                val length = index - start
                if (length >= 6) {
                    val raw = String(bytes, start, minOf(length, MAX_STRING_LENGTH), Charsets.US_ASCII)
                    val redacted = SecretRedactor.redact(raw)
                    if (seen.add(redacted)) {
                        result += NvramString(
                            offset = start.toLong(),
                            encoding = "ASCII",
                            text = redacted,
                            redacted = redacted != raw
                        )
                    }
                }
            } else {
                index++
            }
        }
        // UTF-16LE text, the common encoding of Huawei configuration values.
        var position = 0
        while (position + 8 <= bytes.size && result.size < MAX_STRINGS) {
            if (bytes[position + 1].toInt() == 0 && (bytes[position].toInt() and 0xFF) in 32..126) {
                val start = position
                val builder = StringBuilder()
                while (position + 1 < bytes.size && bytes[position + 1].toInt() == 0 &&
                    (bytes[position].toInt() and 0xFF) in 32..126 && builder.length < MAX_STRING_LENGTH
                ) {
                    builder.append((bytes[position].toInt() and 0xFF).toChar())
                    position += 2
                }
                if (builder.length >= 4) {
                    val redacted = SecretRedactor.redact(builder.toString())
                    if (seen.add("utf16:$redacted")) {
                        result += NvramString(
                            offset = start.toLong(),
                            encoding = "UTF-16LE",
                            text = redacted,
                            redacted = redacted != builder.toString()
                        )
                    }
                }
            } else {
                position++
            }
        }
        return result
    }

    private fun deviceHints(textBytes: ByteArray, head: ByteArray): List<String> {
        val text = asciiPrefix(textBytes, 4096)
        val hints = LinkedHashSet<String>()
        MODEL_PATTERN.findAll(text).forEach { hints += it.value.uppercase(Locale.US) }
        for (known in KNOWN_HINTS) {
            if (text.contains(known, ignoreCase = true)) hints += known
        }
        if (head.isNotEmpty()) {
            val headText = asciiPrefix(head, 1024)
            MODEL_PATTERN.findAll(headText).forEach { hints += it.value.uppercase(Locale.US) }
        }
        return hints.take(24).toList()
    }

    private fun buildFindings(
        sizeBytes: Long,
        container: BackupContainer,
        kind: BackupKind,
        entropy: Double,
        printableRatio: Double,
        strings: List<NvramString>,
        integrity: IntegrityVerdict,
        compressedLikely: Boolean,
        encryptedLikely: Boolean,
        textLike: Boolean,
        truncated: Boolean
    ): List<NvramFinding> {
        val findings = mutableListOf<NvramFinding>()
        findings += NvramFinding(
            title = "Размер",
            detail = "$sizeBytes байт. Размер не равен размеру прошивки и не доказывает полноту копии.",
            level = EvidenceLevel.CONFIRMED_IN_SOURCE
        )
        findings += NvramFinding(
            title = "Контейнер",
            detail = "Заголовок прочитан как «${container.label}».",
            level = EvidenceLevel.CONFIRMED_IN_SOURCE
        )
        findings += NvramFinding(
            title = "Вид файла",
            detail = "Классификация: ${kind.label}. Это вывод по байтам, а не заявление WebUI.",
            level = if (kind == BackupKind.UNKNOWN) EvidenceLevel.HYPOTHESIS else EvidenceLevel.PARTIALLY_CONFIRMED
        )
        findings += NvramFinding(
            title = "Энтропия",
            detail = String.format(Locale.US, "%.2f бита на байт; печатных байт %.0f%%.", entropy, printableRatio * 100),
            level = EvidenceLevel.CONFIRMED_IN_SOURCE
        )
        if (compressedLikely) {
            findings += NvramFinding(
                title = "Признаки сжатия",
                detail = "Контейнер или высокая энтропия допускают сжатие. Распаковка не выполнялась.",
                level = EvidenceLevel.HYPOTHESIS
            )
        }
        if (encryptedLikely) {
            findings += NvramFinding(
                title = "Признаки шифрования",
                detail = "Нет читаемого текста, энтропия близка к максимуму. Это гипотеза, а не найденный алгоритм.",
                level = EvidenceLevel.HYPOTHESIS,
                passed = null
            )
        }
        if (textLike) {
            findings += NvramFinding(
                title = "Открытый текст",
                detail = "Файл в основном читаемый. Секретные значения замаскированы.",
                level = EvidenceLevel.CONFIRMED_IN_SOURCE
            )
        }
        findings += NvramFinding(
            title = "Строки",
            detail = "Найдено ${strings.size} строк в начале файла. " +
                (if (truncated) "Остаток файла читался только потоком." else "Прочитан весь файл."),
            level = EvidenceLevel.CONFIRMED_IN_SOURCE
        )
        findings += NvramFinding(
            title = "Целостность",
            detail = integrity.label,
            level = EvidenceLevel.CONFIRMED_IN_SOURCE,
            passed = when (integrity) {
                IntegrityVerdict.CRC32_TRAILER_MATCH, IntegrityVerdict.CRC32_PREFIX_MATCH -> true
                IntegrityVerdict.NO_CHECKSUM_FOUND, IntegrityVerdict.TOO_SMALL -> null
                else -> false
            }
        )
        findings += NvramFinding(
            title = "Алгоритм шифрования",
            detail = "По байтам не определяется. Нужен обработчик экспорта в JavaScript WebUI.",
            level = EvidenceLevel.NOT_ESTABLISHED
        )
        findings += NvramFinding(
            title = "Ключ и пароль",
            detail = "Не найдены и не проверялись. Перебор не выполняется.",
            level = EvidenceLevel.NOT_ESTABLISHED
        )
        findings += NvramFinding(
            title = "Соль и IV",
            detail = "Структура соли и вектора не подтверждена. Совпадение размера блока не является IV.",
            level = EvidenceLevel.NOT_ESTABLISHED
        )
        return findings
    }

    private fun conclusion(
        container: BackupContainer,
        kind: BackupKind,
        entropy: Double,
        stringCount: Int,
        encryptedLikely: Boolean,
        compressedLikely: Boolean
    ): String = buildString {
        append("Файл прочитан как «${container.label}», вид: ${kind.label}. ")
        append(String.format(Locale.US, "Энтропия %.2f бита, строк: %d. ", entropy, stringCount))
        when {
            encryptedLikely -> append("Данные выглядят зашифрованными или сжатыми. Алгоритм не подтверждён.")
            compressedLikely -> append("Данные выглядят сжатыми. Распаковка не выполнялась.")
            container == BackupContainer.HUAWEI_XML_CONFIG ->
                append("Файл текстовый: структуру можно показать, значения секретов скрыты.")
            else -> append("Формат не подтверждён. Расшифровка не выполнялась.")
        }
    }

    private fun asciiPrefix(bytes: ByteArray, limit: Int): String {
        val length = minOf(bytes.size, limit)
        val builder = StringBuilder(length)
        for (index in 0 until length) {
            val value = bytes[index].toInt() and 0xFF
            builder.append(if (value in 32..126) value.toChar() else ' ')
        }
        return builder.toString()
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
