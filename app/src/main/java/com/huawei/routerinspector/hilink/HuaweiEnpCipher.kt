package com.huawei.routerinspector.hilink

import java.security.interfaces.RSAPublicKey
import javax.crypto.Cipher

/**
 * Body encryption for HiLink endpoints that need the `;enp` content type
 * (`/api/wlan/multi-basic-settings`, `/api/user/pwd`).
 *
 * The router publishes `encpubkeyn` / `encpubkeye` at `/api/webserver/publickey`.
 * The XML body is split into blocks of `keyBytes - 11` bytes, each block is encrypted
 * with RSA PKCS#1 v1.5, and the concatenated ciphertext is sent as lowercase hex.
 */
object HuaweiEnpCipher {

    private const val PKCS1_OVERHEAD_BYTES = 11

    fun encryptBlocks(publicKey: RSAPublicKey, plaintext: ByteArray): ByteArray? {
        return try {
            val keyBytes = (publicKey.modulus.bitLength() + 7) / 8
            val blockSize = keyBytes - PKCS1_OVERHEAD_BYTES
            if (blockSize <= 0) return null
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, publicKey)
            val out = java.io.ByteArrayOutputStream()
            var offset = 0
            while (offset < plaintext.size) {
                val end = minOf(offset + blockSize, plaintext.size)
                out.write(cipher.doFinal(plaintext, offset, end - offset))
                offset = end
            }
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    fun encryptBlocksHex(publicKey: RSAPublicKey, plaintext: String): String? {
        if (plaintext.isEmpty()) return null
        val encrypted = encryptBlocks(publicKey, plaintext.toByteArray(Charsets.UTF_8)) ?: return null
        return HuaweiScramSha256.bytesToHex(encrypted)
    }
}
