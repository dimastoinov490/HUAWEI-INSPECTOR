package com.huawei.routerinspector.hilink

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class ScramProofResult(
    val clientProofHex: String,
    val expectedServerSignatureHex: String,
    val serverKeyBytes: ByteArray
) {
    fun clearServerKey() {
        Arrays.fill(serverKeyBytes, 0.toByte())
    }
}

sealed class ScramValidationResult {
    data class Valid(
        val saltBytes: ByteArray,
        val iterations: Int,
        val firstNonce: String,
        val serverNonce: String
    ) : ScramValidationResult()

    data class Invalid(val reason: String) : ScramValidationResult()
}

/**
 * CONFIRMED IN DEX (HiLink 9.0.1.323: com.huawei.app.common.c.b & lib.utils.j).
 *
 * Implements Huawei HiLink SCRAM-SHA256.
 *
 * IMPORTANT: HiLink inverts the HMAC argument order relative to RFC 5802. The router calls its
 * `HmacSHA256(message, key)` helper, so every step RFC 5802 defines as HMAC(key = X, msg = Y)
 * is computed here as `hmacSha256(key = Y, data = X)`. Any other order is rejected by firmware
 * with error 108006.
 *
 * - firstnonce: 64 lowercase hex chars generated via SecureRandom (32 bytes)
 * - finalnonce: servernonce
 * - AuthMsg = firstnonce + "," + servernonce + "," + servernonce
 * - SaltedPassword = PBKDF2-HMAC-SHA256(UTF8(password), hexDecode(salt), iterations, 32) — NOT inverted
 * - ClientKey = HMAC(key = "Client Key", msg = SaltedPassword)
 * - ServerKey = HMAC(key = "Server Key", msg = SaltedPassword)
 * - StoredKey = SHA-256(ClientKey)
 * - ClientSignature = HMAC(key = AuthMsg, msg = StoredKey)
 * - ClientProof = hexLower(ClientKey XOR ClientSignature)
 * - ServerSignature = hexLower(HMAC(key = AuthMsg, msg = ServerKey))
 */
object HuaweiScramSha256 {

    const val FIRST_NONCE_HEX_LENGTH = 64
    const val FIRST_NONCE_BYTES = 32
    const val MIN_SALT_BYTES = 8
    const val MAX_SALT_BYTES = 128
    const val MIN_ITERATIONS = 1
    const val MAX_ITERATIONS = 100_000

    private val secureRandom = SecureRandom()
    private val hexRegex = Regex("^[0-9a-fA-F]+$")

    fun generateFirstNonce(): String {
        val bytes = ByteArray(FIRST_NONCE_BYTES)
        secureRandom.nextBytes(bytes)
        return bytesToHex(bytes)
    }

    fun sha256(data: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(data)
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /**
     * Standard single-block (dkLen = 32 bytes) PBKDF2-HMAC-SHA256.
     * Verified in DEX (lib.utils.j.a): for dkLen=32, matches RFC 2898 / RFC 8018 PBKDF2-HMAC-SHA256.
     */
    fun pbkdf2HmacSha256(passwordBytes: ByteArray, saltBytes: ByteArray, iterations: Int): ByteArray {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Количество итераций SCRAM вне допустимых пределов ($iterations)"
        }
        require(saltBytes.size in MIN_SALT_BYTES..MAX_SALT_BYTES) {
            "Размер salt SCRAM вне допустимых пределов (${saltBytes.size} байт)"
        }
        val block1 = ByteArray(saltBytes.size + 4)
        System.arraycopy(saltBytes, 0, block1, 0, saltBytes.size)
        block1[saltBytes.size] = 0
        block1[saltBytes.size + 1] = 0
        block1[saltBytes.size + 2] = 0
        block1[saltBytes.size + 3] = 1

        var u = hmacSha256(passwordBytes, block1)
        val t = u.copyOf()
        for (i in 1 until iterations) {
            val next = hmacSha256(passwordBytes, u)
            Arrays.fill(u, 0.toByte())
            u = next
            for (j in t.indices) {
                t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
            }
        }
        Arrays.fill(u, 0.toByte())
        Arrays.fill(block1, 0.toByte())
        return t
    }

    fun validateChallengeParameters(
        saltHex: String?,
        iterations: Int?,
        firstNonce: String,
        serverNonce: String?
    ): ScramValidationResult {
        if (firstNonce.length != FIRST_NONCE_HEX_LENGTH || !hexRegex.matches(firstNonce)) {
            return ScramValidationResult.Invalid("Некорректный формат client firstnonce")
        }
        val cleanServerNonce = serverNonce?.trim().orEmpty()
        if (cleanServerNonce.isEmpty() || cleanServerNonce.length > 512) {
            return ScramValidationResult.Invalid("Некорректный servernonce в ответе роутера")
        }
        val cleanSalt = saltHex?.trim().orEmpty()
        if (cleanSalt.isEmpty() || cleanSalt.length % 2 != 0 || !hexRegex.matches(cleanSalt)) {
            return ScramValidationResult.Invalid("Некорректный hex-формат salt в ответе challenge")
        }
        val saltBytes = try {
            hexToBytes(cleanSalt)
        } catch (_: Exception) {
            return ScramValidationResult.Invalid("Ошибка декодирования salt")
        }
        if (saltBytes.size !in MIN_SALT_BYTES..MAX_SALT_BYTES) {
            return ScramValidationResult.Invalid("Небезопасный размер salt (${saltBytes.size} байт)")
        }
        val iter = iterations ?: return ScramValidationResult.Invalid("Отсутствует количество итераций PBKDF2")
        if (iter !in MIN_ITERATIONS..MAX_ITERATIONS) {
            return ScramValidationResult.Invalid("Недопустимое количество итераций PBKDF2: $iter")
        }
        return ScramValidationResult.Valid(
            saltBytes = saltBytes,
            iterations = iter,
            firstNonce = firstNonce,
            serverNonce = cleanServerNonce
        )
    }

    fun computeProof(
        password: CharArray,
        saltHex: String,
        iterations: Int,
        firstNonce: String,
        serverNonce: String
    ): ScramProofResult {
        val validation = validateChallengeParameters(saltHex, iterations, firstNonce, serverNonce)
        require(validation is ScramValidationResult.Valid) {
            (validation as ScramValidationResult.Invalid).reason
        }
        val pwBytes = charsToUtf8Bytes(password)
        val authMessageBytes = "$firstNonce,${validation.serverNonce},${validation.serverNonce}".toByteArray(Charsets.UTF_8)
        val saltedPassword = pbkdf2HmacSha256(pwBytes, validation.saltBytes, validation.iterations)
        Arrays.fill(pwBytes, 0.toByte())

        // Huawei order: HMAC(key = label, msg = SaltedPassword)
        val clientKey = hmacSha256("Client Key".toByteArray(Charsets.UTF_8), saltedPassword)
        val serverKey = hmacSha256("Server Key".toByteArray(Charsets.UTF_8), saltedPassword)
        Arrays.fill(saltedPassword, 0.toByte())

        val storedKey = sha256(clientKey)
        // Huawei order: HMAC(key = AuthMsg, msg = StoredKey)
        val clientSignature = hmacSha256(authMessageBytes, storedKey)
        val clientProof = ByteArray(32) { i ->
            (clientKey[i].toInt() xor clientSignature[i].toInt()).toByte()
        }
        // Huawei order: HMAC(key = AuthMsg, msg = ServerKey)
        val serverSignature = hmacSha256(authMessageBytes, serverKey)

        Arrays.fill(clientKey, 0.toByte())
        Arrays.fill(storedKey, 0.toByte())
        Arrays.fill(clientSignature, 0.toByte())

        return ScramProofResult(
            clientProofHex = bytesToHex(clientProof),
            expectedServerSignatureHex = bytesToHex(serverSignature),
            serverKeyBytes = serverKey
        )
    }

    fun computeProof(
        password: String,
        saltHex: String,
        iterations: Int,
        firstNonce: String,
        serverNonce: String
    ): ScramProofResult {
        val chars = password.toCharArray()
        return try {
            computeProof(chars, saltHex, iterations, firstNonce, serverNonce)
        } finally {
            Arrays.fill(chars, '\u0000')
        }
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.isNotEmpty() && clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val bb: ByteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val bytes = ByteArray(bb.remaining())
        bb.get(bytes)
        if (bb.hasArray()) {
            Arrays.fill(bb.array(), 0.toByte())
        }
        return bytes
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
