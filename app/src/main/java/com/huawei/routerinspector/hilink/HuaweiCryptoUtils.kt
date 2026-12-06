package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.HttpHeaderEntry
import java.security.MessageDigest
import java.util.Base64

object HuaweiCryptoUtils {

    fun sha256Bytes(input: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(input)
    }

    fun sha256Hex(input: String): String {
        val digest = sha256Bytes(input.toByteArray(Charsets.UTF_8))
        return HuaweiScramSha256.bytesToHex(digest)
    }

    fun base64Encode(bytes: ByteArray): String {
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun base64EncodeString(input: String): String {
        return base64Encode(input.toByteArray(Charsets.UTF_8))
    }

    fun hexToBytes(hex: String): ByteArray = HuaweiScramSha256.hexToBytes(hex)

    fun bytesToHex(bytes: ByteArray): String = HuaweiScramSha256.bytesToHex(bytes)

    /**
     * MBB Legacy password_type=4 (CONFIRMED IN DEX, entity.b.b.t.d.a):
     * f(s) = base64(lowercaseHex(SHA256(UTF8(s))))
     * Password = f(username + f(password) + csrfToken)
     */
    fun encodePasswordType4(username: String, password: String, csrfToken: String): String {
        val innerHashB64 = base64EncodeString(sha256Hex(password))
        val combined = "$username$innerHashB64$csrfToken"
        return base64EncodeString(sha256Hex(combined))
    }

    /**
     * MBB Legacy password_type=3 (CONFIRMED IN DEX, entity.b.b.t.d.a):
     * Password = base64(UTF8(password))
     */
    fun encodePasswordType3(password: String): String {
        return base64EncodeString(password)
    }

    fun encodePasswordLegacyBase64(password: String): String = encodePasswordType3(password)

    fun encodePasswordSha256Base64(password: String): String {
        return base64EncodeString(sha256Hex(password))
    }

    /**
     * Generates 64 lowercase hex characters (32 random bytes) by default for SCRAM firstnonce.
     */
    fun generateClientNonce(byteLength: Int = HuaweiScramSha256.FIRST_NONCE_BYTES): String {
        return if (byteLength == HuaweiScramSha256.FIRST_NONCE_BYTES) {
            HuaweiScramSha256.generateFirstNonce()
        } else {
            val bytes = ByteArray(byteLength)
            java.security.SecureRandom().nextBytes(bytes)
            HuaweiScramSha256.bytesToHex(bytes)
        }
    }

    /**
     * Raw HMAC-SHA256 primitive in RFC order (key, message). Do not build a HiLink SCRAM proof with
     * it directly: [HuaweiScramSha256.computeProof] deliberately inverts the arguments.
     */
    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray =
        HuaweiScramSha256.hmacSha256(key, data)

    fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int): ByteArray =
        HuaweiScramSha256.pbkdf2HmacSha256(password.toByteArray(Charsets.UTF_8), salt, iterations)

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
        val res = HuaweiScramSha256.computeProof(
            password = password,
            saltHex = saltHex,
            iterations = iterations,
            firstNonce = clientNonce,
            serverNonce = serverNonce
        )
        res.clearServerKey()
        return res.clientProofHex to res.expectedServerSignatureHex
    }

    private val sensitiveHeaderNames = setOf(
        "cookie",
        "set-cookie",
        "__requestverificationtoken",
        "__requestverificationtokenone",
        "__requestverificationtokentwo",
        "tokinfo",
        "sesinfo",
        "authorization"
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
                                if (key.isNotEmpty() && key.lowercase() !in setOf(
                                        "path", "httponly", "secure", "samesite", "expires", "max-age", "domain"
                                    )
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
            .replace(
                Regex(
                    "(<(?:SesInfo|TokInfo|Password|clientproof|firstnonce|servernonce|finalnonce|serversignature|rsapubkeysignature|user_login_nonce|user_login_proof)>)(.*?)(</(?:SesInfo|TokInfo|Password|clientproof|firstnonce|servernonce|finalnonce|serversignature|rsapubkeysignature|user_login_nonce|user_login_proof)>)",
                    RegexOption.IGNORE_CASE
                ),
                "$1[REDACTED]$3"
            )
            .replace(Regex("(__RequestVerificationToken\\w*[:=]\\s*)([^\\r\\n;]+)", RegexOption.IGNORE_CASE), "$1[REDACTED]")
    }
}
