package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.HttpHeaderEntry
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object HuaweiCryptoUtils {

    private val secureRandom = SecureRandom()

    fun sha256Bytes(input: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input)
    }

    fun sha256Hex(input: String): String {
        val digest = sha256Bytes(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun base64Encode(bytes: ByteArray): String {
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun base64EncodeString(input: String): String {
        return base64Encode(input.toByteArray(Charsets.UTF_8))
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Standard Huawei HiLink password_type=4 encoding:
     * base64(sha256_hex(username + base64(sha256_hex(password)) + csrfToken))
     */
    fun encodePasswordType4(username: String, password: String, csrfToken: String): String {
        val passwordHashB64 = base64EncodeString(sha256Hex(password))
        val combined = "$username$passwordHashB64$csrfToken"
        return base64EncodeString(sha256Hex(combined))
    }

    /**
     * Legacy Huawei HiLink password encoding (password_type=0 or omitted):
     * base64(password)
     */
    fun encodePasswordLegacyBase64(password: String): String {
        return base64EncodeString(password)
    }

    /**
     * Alternative HiLink password encoding (password_type=3):
     * base64(sha256_hex(password))
     */
    fun encodePasswordSha256Base64(password: String): String {
        return base64EncodeString(sha256Hex(password))
    }

    fun generateClientNonce(byteLength: Int = 16): String {
        val bytes = ByteArray(byteLength)
        secureRandom.nextBytes(bytes)
        return bytesToHex(bytes)
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    fun xorBytes(a: ByteArray, b: ByteArray): ByteArray {
        val len = minOf(a.size, b.size)
        return ByteArray(len) { i -> (a[i].toInt() xor b[i].toInt()).toByte() }
    }

    fun computeScramClientProof(
        password: String,
        saltHex: String,
        iterations: Int,
        clientNonce: String,
        serverNonce: String
    ): Pair<String, String> {
        val salt = hexToBytes(saltHex)
        val saltedPassword = pbkdf2HmacSha256(password, salt, iterations)
        val clientKey = hmacSha256(saltedPassword, "Client Key".toByteArray(Charsets.UTF_8))
        val storedKey = sha256Bytes(clientKey)
        val authMessage = "$clientNonce,$serverNonce,$serverNonce"
        val clientSignature = hmacSha256(storedKey, authMessage.toByteArray(Charsets.UTF_8))
        val clientProof = xorBytes(clientKey, clientSignature)
        val serverKey = hmacSha256(saltedPassword, "Server Key".toByteArray(Charsets.UTF_8))
        val expectedServerSignature = hmacSha256(serverKey, authMessage.toByteArray(Charsets.UTF_8))
        return bytesToHex(clientProof) to bytesToHex(expectedServerSignature)
    }

    private val sensitiveHeaderNames = setOf(
        "cookie",
        "set-cookie",
        "__requestverificationtoken",
        "__requestverificationtokenone",
        "__requestverificationtokentwo",
        "tokinfo",
        "sesinfo"
    )

    fun redactHeaders(headers: List<HttpHeaderEntry>): List<HttpHeaderEntry> {
        return headers.map { entry ->
            if (entry.name.lowercase() in sensitiveHeaderNames) {
                val redacted = when {
                    entry.name.equals("set-cookie", ignoreCase = true) ||
                        entry.name.equals("cookie", ignoreCase = true) -> {
                        val cookieNames = entry.value.split(";")
                            .mapNotNull { part ->
                                val key = part.substringBefore("=").trim()
                                if (key.isNotEmpty() && !key.lowercase().let {
                                        it in setOf("path", "httponly", "secure", "samesite", "expires", "max-age", "domain")
                                    }
                                ) "$key=[REDACTED]" else null
                            }
                        if (cookieNames.isNotEmpty()) cookieNames.joinToString("; ") else "[REDACTED]"
                    }
                    else -> "[REDACTED]"
                }
                entry.copy(value = redacted)
            } else {
                entry
            }
        }
    }

    fun redactSensitiveText(text: String): String {
        return text
            .replace(Regex("(SessionID=)[^;\\s\"'<>]+", RegexOption.IGNORE_CASE), "$1[REDACTED]")
            .replace(Regex("(<(?:SesInfo|TokInfo|Password|clientproof)>)(.*?)(</(?:SesInfo|TokInfo|Password|clientproof)>)", RegexOption.IGNORE_CASE), "$1[REDACTED]$3")
            .replace(Regex("(__RequestVerificationToken\\w*[:=]\\s*)([^\\r\\n;]+)", RegexOption.IGNORE_CASE), "$1[REDACTED]")
    }
}
