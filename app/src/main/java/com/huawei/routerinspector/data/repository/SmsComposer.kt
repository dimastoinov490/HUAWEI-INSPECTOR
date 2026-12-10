package com.huawei.routerinspector.data.repository

/**
 * SMS text rules for the Huawei HiLink SMS endpoint.
 *
 * The endpoint `/api/sms/send-sms` is confirmed in the source. The encoding decision is made by
 * the phone network, not by this app: a message of only GSM-7 characters fits 160 units, any other
 * character (Cyrillic, emoji, most symbols) forces UCS-2 and only 70 units fit.
 *
 * These limits are standard SMS limits. They are not a claim about the firmware of E5576-322.
 */
object SmsComposer {

    const val GSM7 = "GSM-7"
    const val UCS2 = "UCS-2"

    /** 10 parts is a safe local cap; the app never sends more than this. */
    const val MAX_SEGMENTS = 10

    private const val GSM7_SINGLE = 160
    private const val GSM7_MULTI = 153
    private const val UCS2_SINGLE = 70
    private const val UCS2_MULTI = 67

    /** GSM 03.38 basic table. A character outside this set needs UCS-2. */
    private val gsm7Basic: Set<Char> = buildSet {
        addAll("@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001BÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡".toList())
        addAll("ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà".toList())
    }

    /** GSM 03.38 extension table. Each of these characters costs two units. */
    private val gsm7Extension: Set<Char> = setOf('^', '{', '}', '\\', '[', '~', ']', '|', '€')

    data class SmsComposition(
        val encoding: String,
        val units: Int,
        val segments: Int,
        val segmentSize: Int,
        val remainingInLastSegment: Int
    ) {
        val tooLong: Boolean get() = segments > MAX_SEGMENTS
    }

    /** True when every character fits the GSM-7 basic or extension table. */
    fun isGsm7(text: String): Boolean = text.all { it in gsm7Basic || it in gsm7Extension }

    /**
     * Counts the units the network will use. An extension character counts as two units, because
     * the network sends it as an escape plus the character.
     */
    fun unitCount(text: String): Int = text.sumOf { ch ->
        when {
            ch in gsm7Extension -> 2
            ch in gsm7Basic -> 1
            else -> 1 // UCS-2: one UTF-16 unit per character in the BMP
        }
    }

    fun compose(text: String): SmsComposition {
        val gsm = isGsm7(text)
        val units = unitCount(text)
        val single = if (gsm) GSM7_SINGLE else UCS2_SINGLE
        val multi = if (gsm) GSM7_MULTI else UCS2_MULTI
        val segments = when {
            units == 0 -> 0
            units <= single -> 1
            else -> (units + multi - 1) / multi
        }
        val perSegment = if (segments <= 1) single else multi
        val usedInLast = if (segments == 0) 0 else units - (segments - 1) * perSegment
        return SmsComposition(
            encoding = if (gsm) GSM7 else UCS2,
            units = units,
            segments = segments,
            segmentSize = perSegment,
            remainingInLastSegment = (perSegment - usedInLast).coerceAtLeast(0)
        )
    }

    /** Short line for the send dialog, for example `UCS-2 · 42/70 · 1 SMS`. */
    fun summary(text: String): String {
        val c = compose(text)
        val total = c.segmentSize * c.segments.coerceAtLeast(1)
        return "${c.encoding} · ${c.units}/$total · ${c.segments} SMS"
    }

    /** Error text for a message, or `null` when the message can be sent. */
    fun messageError(text: String): String? {
        if (text.isBlank()) return "Введите текст сообщения"
        val c = compose(text)
        if (c.tooLong) {
            return "Слишком длинное сообщение: ${c.segments} частей, максимум $MAX_SEGMENTS"
        }
        return null
    }

    /**
     * Phone check before the request. The router is the final authority; this check only stops an
     * empty or clearly broken number. Digits, a leading `+`, spaces, dashes and parentheses are
     * accepted.
     */
    fun phoneError(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "Введите номер получателя"
        if (text.any { it.isLetter() }) return "Номер не должен содержать буквы"
        val plus = text.startsWith("+")
        val digits = text.count { it.isDigit() }
        if (digits < 3) return "В номере слишком мало цифр"
        if (digits > 20) return "В номере слишком много цифр"
        if (plus && text.drop(1).any { it == '+' }) return "Знак + допускается только в начале"
        val allowed = text.all { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' }
        if (!allowed) return "Номер содержит недопустимый символ"
        return null
    }

    /** Digits only, for the request body. */
    fun normalizePhone(raw: String): String = raw.filter { it.isDigit() }
}
