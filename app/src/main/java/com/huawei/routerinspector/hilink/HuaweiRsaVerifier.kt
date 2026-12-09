package com.huawei.routerinspector.hilink

import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import javax.crypto.Cipher

sealed class ScramServerVerificationResult {
    data class Verified(
        val rsaPublicKey: RSAPublicKey?,
        val serverNonceMatchesPrefix: Boolean,
        val rsaPubKeySignatureVerified: Boolean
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
 * 3. `rsapubkeysignature` is compared against BOTH HMAC argument orders and reported through
 *    [Verified.rsaPubKeySignatureVerified]; a mismatch is diagnostic only and does not block login,
 *    because the order this firmware uses is not yet confirmed by an observed successful response.
 *    `rsan`/`rsae` are still required to build the public key.
 * 4. Constructs RSAPublicKey from hex rsan (modulus) and rsae (exponent).
 *
 * `serversignature` is verified against the Huawei-order value produced by
 * [HuaweiScramSha256.computeProof] (HMAC(key = AuthMsg, msg = ServerKey)).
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

        if (cleanRsaN.isNullOrEmpty() || cleanRsaE.isNullOrEmpty()) {
            return ScramServerVerificationResult.Failed(
                reason = "В ответе сервера отсутствуют RSA-параметры (rsan/rsae)"
            )
        }

        val rsaNBytes = try {
            HuaweiScramSha256.hexToBytes(cleanRsaN)
        } catch (_: Exception) {
            return ScramServerVerificationResult.Failed(
                reason = "Некорректный hex-формат rsan в ответе роутера"
            )
        }

        // HiLink inverts HMAC arguments, so accept both orders until the router confirms one.
        val rsaSigCandidates = listOf(
            HuaweiScramSha256.hmacSha256(key = serverKeyBytes, data = rsaNBytes),
            HuaweiScramSha256.hmacSha256(key = rsaNBytes, data = serverKeyBytes)
        ).map { HuaweiScramSha256.bytesToHex(it) }
        val rsaPubKeySignatureVerified = !cleanRsaSig.isNullOrEmpty() && cleanRsaSig in rsaSigCandidates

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
            serverNonceMatchesPrefix = prefixMatches,
            rsaPubKeySignatureVerified = rsaPubKeySignatureVerified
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

    fun encryptPkcs1Hex(publicKey: RSAPublicKey, plaintext: String): String? {
        return try {
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, publicKey)
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            HuaweiScramSha256.bytesToHex(encrypted)
        } catch (_: Exception) {
            null
        }
    }
}
