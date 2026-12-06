package com.huawei.routerinspector.hilink

import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec

sealed class ScramServerVerificationResult {
    data class Verified(
        val rsaPublicKey: RSAPublicKey?,
        val serverNonceMatchesPrefix: Boolean
    ) : ScramServerVerificationResult()

    data class Failed(
        val reason: String,
        val errorCode: String? = null
    ) : ScramServerVerificationResult()
}

/**
 * Verifies SCRAM server authentication response per HiLink 9.0.1.323 DEX (c.b$4.onResponse & lib.utils.v.a):
 * 1. errorCode == 0 (if present)
 * 2. Case-sensitive equality: serversignature == expectedServerSignature
 * 3. Case-sensitive equality: rsapubkeysignature == hex(HMAC-SHA256(key = hexDecode(rsan), data = ServerKey))
 * 4. Constructs RSAPublicKey from hex rsan (modulus) and rsae (exponent).
 *
 * Defensive enhancement (NOT confirmed in original APK): checks `serverNonce.startsWith(firstNonce)`.
 */
object HuaweiRsaVerifier {

    fun verifyServerAuthResponse(
        errorCode: Int?,
        serverSignature: String?,
        expectedServerSignature: String,
        rsaPubKeySignature: String?,
        rsaNHex: String?,
        rsaEHex: String?,
        serverKeyBytes: ByteArray,
        firstNonce: String? = null,
        serverNonce: String? = null
    ): ScramServerVerificationResult {
        if (errorCode != null && errorCode != 0) {
            return ScramServerVerificationResult.Failed(
                reason = HuaweiErrorMapper.fromCode(errorCode.toString()).userMessage,
                errorCode = errorCode.toString()
            )
        }

        val actualServerSig = serverSignature?.trim()
        if (actualServerSig.isNullOrEmpty() || actualServerSig != expectedServerSignature) {
            return ScramServerVerificationResult.Failed(
                reason = "Проверка подписи сервера (serversignature) не пройдена"
            )
        }

        val cleanRsaN = rsaNHex?.trim()
        val cleanRsaE = rsaEHex?.trim()
        val cleanRsaSig = rsaPubKeySignature?.trim()

        if (cleanRsaN.isNullOrEmpty() || cleanRsaE.isNullOrEmpty() || cleanRsaSig.isNullOrEmpty()) {
            return ScramServerVerificationResult.Failed(
                reason = "В ответе сервера отсутствуют RSA-параметры или подпись rsapubkeysignature"
            )
        }

        val rsaNBytes = try {
            HuaweiScramSha256.hexToBytes(cleanRsaN)
        } catch (_: Exception) {
            return ScramServerVerificationResult.Failed(
                reason = "Некорректный hex-формат rsan в ответе роутера"
            )
        }

        val computedRsaHmacHex = HuaweiScramSha256.bytesToHex(
            HuaweiScramSha256.hmacSha256(key = rsaNBytes, data = serverKeyBytes)
        )
        if (cleanRsaSig != computedRsaHmacHex) {
            return ScramServerVerificationResult.Failed(
                reason = "Проверка подписи RSA-ключа (rsapubkeysignature) не пройдена"
            )
        }

        val publicKey = buildRsaPublicKey(cleanRsaN, cleanRsaE)
            ?: return ScramServerVerificationResult.Failed(
                reason = "Не удалось собрать открытый RSA-ключ из rsan/rsae"
            )

        val prefixMatches = if (!firstNonce.isNullOrEmpty() && !serverNonce.isNullOrEmpty()) {
            serverNonce.startsWith(firstNonce)
        } else {
            true
        }

        return ScramServerVerificationResult.Verified(
            rsaPublicKey = publicKey,
            serverNonceMatchesPrefix = prefixMatches
        )
    }

    fun buildRsaPublicKey(nHex: String, eHex: String): RSAPublicKey? {
        return try {
            val modulus = BigInteger(nHex.trim(), 16)
            val exponent = BigInteger(eHex.trim(), 16)
            if (modulus.signum() <= 0 || exponent.signum() <= 0) return null
            val spec = RSAPublicKeySpec(modulus, exponent)
            KeyFactory.getInstance("RSA").generatePublic(spec) as? RSAPublicKey
        } catch (_: Exception) {
            null
        }
    }
}
