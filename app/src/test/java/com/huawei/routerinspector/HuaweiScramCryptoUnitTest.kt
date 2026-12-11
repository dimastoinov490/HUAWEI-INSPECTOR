package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HuaweiCryptoUtils
import com.huawei.routerinspector.hilink.HuaweiErrorMapper
import com.huawei.routerinspector.hilink.HuaweiJsonCodec
import com.huawei.routerinspector.hilink.HuaweiRsaVerifier
import com.huawei.routerinspector.hilink.HuaweiScramSha256
import com.huawei.routerinspector.hilink.HuaweiTokenManager
import com.huawei.routerinspector.hilink.HuaweiXmlCodec
import com.huawei.routerinspector.hilink.JsonParseResult
import com.huawei.routerinspector.hilink.ScramServerVerificationResult
import com.huawei.routerinspector.hilink.ScramValidationResult
import com.huawei.routerinspector.hilink.XmlParseResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.util.Base64

class HuaweiScramCryptoUnitTest {

    @Test
    fun `synthetic scram sha256 test vector matches independently computed Huawei-order vector`() {
        val password = "TestPassw0rd"
        val saltHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
        val iterations = 100
        val firstNonce = "a".repeat(64)
        val serverNonce = "a".repeat(64) + "b".repeat(32)

        val saltedPassword = HuaweiScramSha256.pbkdf2HmacSha256(
            passwordBytes = password.toByteArray(Charsets.UTF_8),
            saltBytes = HuaweiScramSha256.hexToBytes(saltHex),
            iterations = iterations
        )
        assertEquals(
            "532d5b175093d22db1f90e7c5ed4df57501e6043677576bae011e144540c20ab",
            HuaweiScramSha256.bytesToHex(saltedPassword)
        )

        val proof = HuaweiScramSha256.computeProof(
            password = password,
            saltHex = saltHex,
            iterations = iterations,
            firstNonce = firstNonce,
            serverNonce = serverNonce
        )
        // Computed independently of this code base (Python: hashlib.pbkdf2_hmac + hmac.new with the
        // reversed argument order the router uses: hmac.new(key, msg), i.e. key = AuthMsg / labels).
        assertEquals(
            "1df552ccbad5d43b8665a0ee8d52c5a8be872c70f20a85d7099a2674e4085443",
            proof.clientProofHex
        )
        assertEquals(
            "e32f2cf8b2f4600625b6faddf92558d30a1f7399f8a74e913e30cc90f812a700",
            proof.expectedServerSignatureHex
        )
        // RFC 5802 order (the old implementation) must NOT be produced anymore.
        assertFalse(
            proof.clientProofHex == "c9ba73254d683fa94542c087f33d1e399afc2479ef2497535b2283487f7e0a71"
        )
    }

    @Test
    fun `sha256, hmac-sha256, pbkdf2, and hex primitives match standard vectors`() {
        // SHA-256("abc")
        val shaAbc = HuaweiScramSha256.bytesToHex(
            HuaweiScramSha256.sha256("abc".toByteArray(Charsets.UTF_8))
        )
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", shaAbc)

        // RFC 4231 Test Case 2: key = "Jefe", data = "what do ya want for nothing?"
        val hmac = HuaweiScramSha256.bytesToHex(
            HuaweiScramSha256.hmacSha256(
                "Jefe".toByteArray(Charsets.UTF_8),
                "what do ya want for nothing?".toByteArray(Charsets.UTF_8)
            )
        )
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", hmac)

        // Hex roundtrip
        val raw = byteArrayOf(0x00, 0x0F, 0x7F, 0x80.toByte(), 0xFF.toByte())
        val hex = HuaweiScramSha256.bytesToHex(raw)
        assertEquals("000f7f80ff", hex)
        assertArrayEquals(raw, HuaweiScramSha256.hexToBytes(hex))

        // Generated firstnonce must be 64 lowercase hex chars (32 bytes)
        val nonce = HuaweiScramSha256.generateFirstNonce()
        assertEquals(64, nonce.length)
        assertTrue(Regex("^[0-9a-f]{64}$").matches(nonce))
    }

    @Test
    fun `scram challenge validation rejects invalid salt size and out-of-bounds iterations`() {
        val validNonce = "a".repeat(64)
        val validSalt = "00112233445566778899aabbccddeeff"

        assertTrue(
            HuaweiScramSha256.validateChallengeParameters("0011", 100, validNonce, validNonce)
                is ScramValidationResult.Invalid
        )
        assertTrue(
            HuaweiScramSha256.validateChallengeParameters(validSalt, 0, validNonce, validNonce)
                is ScramValidationResult.Invalid
        )
        assertTrue(
            HuaweiScramSha256.validateChallengeParameters(validSalt, 200_000, validNonce, validNonce)
                is ScramValidationResult.Invalid
        )
        assertTrue(
            HuaweiScramSha256.validateChallengeParameters("zz", 100, validNonce, validNonce)
                is ScramValidationResult.Invalid
        )
        assertTrue(
            HuaweiScramSha256.validateChallengeParameters(validSalt, 100, validNonce, validNonce)
                is ScramValidationResult.Valid
        )
    }

    @Test
    fun `legacy mbb password encoding type 3 and type 4 follow DEX specification`() {
        // Type 3 = base64(UTF8(password))
        val type3 = HuaweiCryptoUtils.encodePasswordType3("MySecret99")
        val expectedType3 = Base64.getEncoder().encodeToString("MySecret99".toByteArray(Charsets.UTF_8))
        assertEquals(expectedType3, type3)

        // Type 4 = base64(lowercaseHex(SHA256(UTF8(username + base64(lowercaseHex(SHA256(UTF8(password)))) + token))))
        val fPwd = HuaweiCryptoUtils.encodePasswordSha256Base64("MySecret99")
        val expectedType4 = HuaweiCryptoUtils.encodePasswordSha256Base64("admin" + fPwd + "TOK_123")
        assertEquals(expectedType4, HuaweiCryptoUtils.encodePasswordType4("admin", "MySecret99", "TOK_123"))
    }

    @Test
    fun `rsa verifier validates serversignature, rsapubkeysignature, and constructs RSAPublicKey`() {
        val firstNonce = "a".repeat(64)
        val serverNonce = firstNonce + "b".repeat(32)
        val proof = HuaweiScramSha256.computeProof(
            password = "TestPassw0rd",
            saltHex = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff",
            iterations = 100,
            firstNonce = firstNonce,
            serverNonce = serverNonce
        )
        val rsaN = "c1b2a3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f91".repeat(2)
        val rsaE = "010001"
        val validRsaSig = HuaweiScramSha256.bytesToHex(
            HuaweiScramSha256.hmacSha256(HuaweiScramSha256.hexToBytes(rsaN), proof.serverKeyBytes)
        )

        val ok = HuaweiRsaVerifier.verifyServerAuthResponse(
            errorCode = 0,
            serverSignature = proof.expectedServerSignatureHex,
            expectedServerSignature = proof.expectedServerSignatureHex,
            rsaPubKeySignature = validRsaSig,
            rsaNHex = rsaN,
            rsaEHex = rsaE,
            serverKeyBytes = proof.serverKeyBytes,
            firstNonce = firstNonce,
            serverNonce = serverNonce
        )
        assertTrue(ok is ScramServerVerificationResult.Verified)
        val verified = ok as ScramServerVerificationResult.Verified
        assertNotNull(verified.rsaPublicKey)
        assertEquals(BigInteger(rsaE, 16), verified.rsaPublicKey?.publicExponent)
        assertTrue(verified.serverNonceMatchesPrefix)
        assertTrue(verified.rsaPubKeySignatureVerified)

        // The router inverts HMAC arguments, so the RSA signature is accepted in this order too
        val huaweiOrderRsaSig = HuaweiScramSha256.bytesToHex(
            HuaweiScramSha256.hmacSha256(proof.serverKeyBytes, HuaweiScramSha256.hexToBytes(rsaN))
        )
        val huaweiOrder = HuaweiRsaVerifier.verifyServerAuthResponse(
            errorCode = 0,
            serverSignature = proof.expectedServerSignatureHex,
            expectedServerSignature = proof.expectedServerSignatureHex,
            rsaPubKeySignature = huaweiOrderRsaSig,
            rsaNHex = rsaN,
            rsaEHex = rsaE,
            serverKeyBytes = proof.serverKeyBytes
        )
        assertTrue(huaweiOrder is ScramServerVerificationResult.Verified)
        assertTrue((huaweiOrder as ScramServerVerificationResult.Verified).rsaPubKeySignatureVerified)

        // Case-sensitive serversignature failure
        val badSig = HuaweiRsaVerifier.verifyServerAuthResponse(
            errorCode = 0,
            serverSignature = proof.expectedServerSignatureHex.uppercase(),
            expectedServerSignature = proof.expectedServerSignatureHex,
            rsaPubKeySignature = validRsaSig,
            rsaNHex = rsaN,
            rsaEHex = rsaE,
            serverKeyBytes = proof.serverKeyBytes
        )
        assertTrue(badSig is ScramServerVerificationResult.Failed)

        // Tampered rsapubkeysignature is reported as a diagnostic flag, not as a login blocker
        val badRsa = HuaweiRsaVerifier.verifyServerAuthResponse(
            errorCode = 0,
            serverSignature = proof.expectedServerSignatureHex,
            expectedServerSignature = proof.expectedServerSignatureHex,
            rsaPubKeySignature = "00".repeat(32),
            rsaNHex = rsaN,
            rsaEHex = rsaE,
            serverKeyBytes = proof.serverKeyBytes
        )
        assertTrue(badRsa is ScramServerVerificationResult.Verified)
        assertFalse((badRsa as ScramServerVerificationResult.Verified).rsaPubKeySignatureVerified)
        assertNotNull(badRsa.rsaPublicKey)

        // Non-zero errorCode failure
        val badCode = HuaweiRsaVerifier.verifyServerAuthResponse(
            errorCode = 108006,
            serverSignature = proof.expectedServerSignatureHex,
            expectedServerSignature = proof.expectedServerSignatureHex,
            rsaPubKeySignature = validRsaSig,
            rsaNHex = rsaN,
            rsaEHex = rsaE,
            serverKeyBytes = proof.serverKeyBytes
        )
        assertTrue(badCode is ScramServerVerificationResult.Failed)
    }

    @Test
    fun `xml codec handles request ordering, malformed xml, and lockout fields`() {
        val xmlReq = HuaweiXmlCodec.buildRequestXml(
            linkedMapOf("username" to "admin", "firstnonce" to "abc&1", "mode" to "1")
        )
        assertTrue(xmlReq.contains("<username>admin</username><firstnonce>abc&amp;1</firstnonce><mode>1</mode>"))

        assertTrue(HuaweiXmlCodec.parseFlatFieldsStrict("<broken><tag>") is XmlParseResult.Malformed)
        assertTrue(HuaweiXmlCodec.parseFlatFieldsStrict("") is XmlParseResult.Malformed)

        val lockoutXml = """
            <error>
                <code>108007</code>
                <message>locked</message>
                <count>0</count>
                <waitTime>60</waitTime>
            </error>
        """.trimIndent()
        val errBlock = HuaweiXmlCodec.extractErrorBlock(lockoutXml)
        assertEquals("108007", errBlock?.code)
        assertEquals(0, errBlock?.count)
        assertEquals(60, errBlock?.waitTime)
    }

    @Test
    fun `json codec handles strict moshi parsing and malformed input`() {
        assertTrue(HuaweiJsonCodec.parseObjectStrict("{invalid json") is JsonParseResult.Malformed)
        val ok = HuaweiJsonCodec.parseObjectStrict("""{"state":0,"servernonce":"xyz"}""")
        assertTrue(ok is JsonParseResult.Success)
        assertNull(HuaweiJsonCodec.extractErrorBlock("""{"errorCode":0}"""))

        val err = HuaweiJsonCodec.extractErrorBlock("""{"errorCode":108006,"count":2,"waitTime":0}""")
        assertEquals("108006", err?.code)
        assertEquals(2, err?.count)
    }

    @Test
    fun `error mapper covers all DEX error codes and exceptions`() {
        val err108007 = HuaweiErrorMapper.fromCode("108007", remainingAttempts = 0, waitTimeSeconds = 45)
        assertTrue(err108007.isLockedOut)
        assertEquals(45, err108007.waitTimeSeconds)
        assertTrue(err108007.userMessage.contains("45"))

        assertTrue(HuaweiErrorMapper.fromCode("125001").isCsrfError)
        assertTrue(HuaweiErrorMapper.fromCode("125003").isCsrfError)
        assertFalse(HuaweiErrorMapper.fromCode("125003").isSessionExpired)
        assertTrue(HuaweiErrorMapper.fromCode("100002").isUnsupportedApi)
        assertTrue(HuaweiErrorMapper.fromCode("100003").isAuthRequired)
        assertFalse(HuaweiErrorMapper.fromCode("108006").isLockedOut)

        // `waitTime` next to 108006 is a throttle hint, not a lockout
        val throttled = HuaweiErrorMapper.fromCode("108006", remainingAttempts = 2, waitTimeSeconds = 1)
        assertFalse(throttled.isLockedOut)
        assertTrue(throttled.isWrongCredentials)
        assertTrue(throttled.userMessage.contains("108006"))
    }

    @Test
    fun `csrf token selection never replays a superseded token before a fresh one`() {
        val manager = HuaweiTokenManager()
        manager.pushTokenHeader("TOK_A#TOK_B#TOK_C")
        assertEquals("TOK_A", manager.peekToken())
        assertEquals("TOK_A", manager.consumeOrPeekToken())

        // Tokens issued in one response are consumed in issue order
        assertEquals("TOK_B", manager.consumeOrPeekToken())
        assertEquals("TOK_C", manager.consumeOrPeekToken())

        // Drain: the last sent token is only a fallback until the router rotates it
        assertEquals("TOK_C", manager.consumeOrPeekToken())

        // A token from a newer response supersedes every earlier token: TOK_C must not win
        manager.acceptResponseTokens(listOf("TOK_D"))
        assertEquals("TOK_D", manager.consumeOrPeekToken())
        assertEquals("TOK_D", manager.consumeOrPeekToken())

        // Two headers of one rotation stay ordered
        manager.acceptResponseTokens(listOf("TOK_E", "TOK_F"))
        assertEquals("TOK_E", manager.consumeOrPeekToken())
        assertEquals("TOK_F", manager.consumeOrPeekToken())

        // A new Set-Cookie means a new session: stale tokens are dropped
        manager.onSetCookieReceived()
        assertNull(manager.peekToken())
        assertFalse(manager.hasToken())
    }
}
