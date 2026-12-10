package com.huawei.routerinspector

import com.huawei.routerinspector.data.repository.HiLinkControlXmlBuilders
import com.huawei.routerinspector.data.repository.RouterControlRepository
import com.huawei.routerinspector.hilink.HuaweiEnpCipher
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher

class HuaweiEnpEncryptionUnitTest {

    private fun generateKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        return generator.generateKeyPair()
    }

    private fun hexUnsigned(value: BigInteger): String {
        val hex = value.toString(16)
        return if (hex.length % 2 == 0) hex else "0$hex"
    }

    private fun decryptBlocks(privateKey: RSAPrivateKey, cipherText: ByteArray): ByteArray {
        val keyBytes = (privateKey.modulus.bitLength() + 7) / 8
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, privateKey)
        val out = java.io.ByteArrayOutputStream()
        var offset = 0
        while (offset < cipherText.size) {
            val end = minOf(offset + keyBytes, cipherText.size)
            out.write(cipher.doFinal(cipherText, offset, end - offset))
            offset = end
        }
        return out.toByteArray()
    }

    private fun hexToBytes(hex: String): ByteArray =
        hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun `enp cipher encrypts long payload in RSA blocks that decrypt back`() {
        val keyPair = generateKeyPair()
        val publicKey = keyPair.public as java.security.interfaces.RSAPublicKey
        val plaintext = "<request><WifiSsid>Очень длинное имя сети для проверки блоков</WifiSsid></request>".repeat(6)

        val hex = HuaweiEnpCipher.encryptBlocksHex(publicKey, plaintext)
        requireNotNull(hex)
        assertTrue(hex.matches(Regex("[0-9a-f]+")))

        val keyBytes = (publicKey.modulus.bitLength() + 7) / 8
        assertEquals(0, hex.length % (keyBytes * 2))

        val decrypted = decryptBlocks(keyPair.private as RSAPrivateKey, hexToBytes(hex))
        assertEquals(plaintext, String(decrypted, Charsets.UTF_8))
    }

    @Test
    fun `encrypted post fetches publickey and sends decrypted xml with enp content type`() = runTest {
        val keyPair = generateKeyPair()
        val publicKey = keyPair.public as java.security.interfaces.RSAPublicKey
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        val receivedBody = AtomicReference("")
        val receivedContentType = AtomicReference("")
        val receivedPath = AtomicReference("")

        server.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, "<response><SesInfo>SessionID=ENP_SID</SesInfo><TokInfo>ENP_TOK</TokInfo></response>")
        }
        server.createContext("/api/webserver/publickey") { ex ->
            respond(
                ex,
                "<response><encpubkeyn>${hexUnsigned(publicKey.modulus)}</encpubkeyn>" +
                    "<encpubkeye>${hexUnsigned(publicKey.publicExponent)}</encpubkeye></response>"
            )
        }
        server.createContext("/api/wlan/multi-basic-settings") { ex ->
            receivedPath.set(ex.requestURI.path)
            receivedContentType.set(ex.requestHeaders.getFirst("Content-Type").orEmpty())
            receivedBody.set(ex.requestBody.bufferedReader().readText())
            respond(ex, "<response>OK</response>")
        }
        server.start()
        try {
            val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
            sessionManager.updateSesInfo("SessionID=ENP_SID")
            sessionManager.replaceCsrfToken("ENP_TOK")
            val client = HuaweiHiLinkClient(sessionManager)

            val xml = "<request><Ssids><Ssid><Index>0</Index><WifiSsid>Home</WifiSsid>" +
                "<WifiBroadcast>1</WifiBroadcast></Ssid></Ssids><WifiRestart>1</WifiRestart></request>"
            val response = client.authorizedPostEncryptedXml(baseUrl, "/api/wlan/multi-basic-settings", xml)

            assertTrue(response.reachable)
            assertEquals(200, response.statusCode)
            assertEquals("/api/wlan/multi-basic-settings", receivedPath.get())
            assertTrue(receivedContentType.get().contains(";enp"))

            val decrypted = decryptBlocks(keyPair.private as RSAPrivateKey, hexToBytes(receivedBody.get()))
            assertEquals(xml, String(decrypted, Charsets.UTF_8))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `encrypted post falls back to plain xml when publickey is empty`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        val receivedBody = AtomicReference("")
        val receivedContentType = AtomicReference("")

        server.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, "<response><SesInfo>SessionID=FALLBACK_SID</SesInfo><TokInfo>FB_TOK</TokInfo></response>")
        }
        server.createContext("/api/webserver/publickey") { ex ->
            respond(ex, "<response><encpubkeyn></encpubkeyn><encpubkeye></encpubkeye></response>")
        }
        server.createContext("/api/user/pwd") { ex ->
            receivedContentType.set(ex.requestHeaders.getFirst("Content-Type").orEmpty())
            receivedBody.set(ex.requestBody.bufferedReader().readText())
            respond(ex, "<response>OK</response>")
        }
        server.start()
        try {
            val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
            sessionManager.updateSesInfo("SessionID=FALLBACK_SID")
            sessionManager.replaceCsrfToken("FB_TOK")
            val client = HuaweiHiLinkClient(sessionManager)

            val xml = "<request><CurrentPassword>old</CurrentPassword><NewPassword>new</NewPassword></request>"
            val response = client.authorizedPostEncryptedXml(baseUrl, "/api/user/pwd", xml)

            assertTrue(response.reachable)
            assertEquals(200, response.statusCode)
            assertEquals(xml, receivedBody.get())
            assertTrue(receivedContentType.get().startsWith("text/plain"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `wifi settings write uses encrypted endpoint and new xml builders include all fields`() = runTest {
        val keyPair = generateKeyPair()
        val publicKey = keyPair.public as java.security.interfaces.RSAPublicKey
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        val lastWifiBody = AtomicReference("")

        server.createContext("/api/webserver/SesTokInfo") { ex ->
            respond(ex, "<response><SesInfo>SessionID=WIFI_SID</SesInfo><TokInfo>WIFI_TOK</TokInfo></response>")
        }
        server.createContext("/api/webserver/publickey") { ex ->
            respond(
                ex,
                "<response><encpubkeyn>${hexUnsigned(publicKey.modulus)}</encpubkeyn>" +
                    "<encpubkeye>${hexUnsigned(publicKey.publicExponent)}</encpubkeye></response>"
            )
        }
        server.createContext("/api/wlan/multi-basic-settings") { ex ->
            if (ex.requestMethod == "GET") {
                respond(
                    ex,
                    "<response><Ssids><Ssid><Index>0</Index><WifiSsid>Old</WifiSsid>" +
                        "<WifiEnable>1</WifiEnable></Ssid></Ssids></response>"
                )
            } else {
                lastWifiBody.set(ex.requestBody.bufferedReader().readText())
                respond(ex, "<response>OK</response>")
            }
        }
        server.start()
        try {
            val sessionManager = HuaweiSessionManager(InMemoryCredentialVault())
            sessionManager.updateSesInfo("SessionID=WIFI_SID")
            sessionManager.replaceCsrfToken("WIFI_TOK")
            val repo = RouterControlRepository(HuaweiHiLinkClient(sessionManager))

            val result = repo.updatePrimaryWifiSettings(
                baseUrl = baseUrl,
                ssid = "HomeNet",
                password = "Secret12345",
                hiddenBroadcast = true,
                authMode = "WPA2-PSK",
                encryption = "AES"
            )
            assertTrue(result.success)

            val decrypted = decryptBlocks(keyPair.private as RSAPrivateKey, hexToBytes(lastWifiBody.get()))
            val xml = String(decrypted, Charsets.UTF_8)
            assertTrue(xml.contains("<WifiSsid>HomeNet</WifiSsid>"))
            assertTrue(xml.contains("<WifiWpapsk>Secret12345</WifiWpapsk>"))
            assertTrue(xml.contains("<WifiAuthmode>WPA2-PSK</WifiAuthmode>"))
            assertTrue(xml.contains("<WifiWpaencryptionmodes>AES</WifiWpaencryptionmodes>"))
            assertTrue(xml.contains("<WifiBroadcast>1</WifiBroadcast>"))
            assertTrue(xml.contains("<WifiRestart>1</WifiRestart>"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `new xml builders produce expected payloads`() {
        val securityXml = HiLinkControlXmlBuilders.buildWifiSecuritySettingsXml(
            channel = "6",
            wifiMode = "802.11b/g/n",
            existingFields = mapOf("WifiChannel" to "0")
        )
        assertTrue(securityXml.contains("<WifiChannel>6</WifiChannel>"))
        assertTrue(securityXml.contains("<WifiMode>802.11b/g/n</WifiMode>"))

        val wpsOn = HiLinkControlXmlBuilders.buildWpsSwitchXml(true)
        assertTrue(wpsOn.contains("<WpsEnable>1</WpsEnable>"))
        val wpsOff = HiLinkControlXmlBuilders.buildWpsSwitchXml(false, mapOf("WpsEnable" to "1"))
        assertTrue(wpsOff.contains("<WpsEnable>0</WpsEnable>"))

        val passwordXml = HiLinkControlXmlBuilders.buildAdminPasswordXml("old<&>", "new\"pass")
        assertTrue(passwordXml.contains("<CurrentPassword>old&lt;&amp;&gt;</CurrentPassword>"))
        assertTrue(passwordXml.contains("<NewPassword>new&quot;pass</NewPassword>"))

        val pinXml = HiLinkControlXmlBuilders.buildPinOperateXml(4, null, newPin = "1234", puk = "1234567890123456")
        assertTrue(pinXml.contains("<OperateType>4</OperateType>"))
        assertTrue(pinXml.contains("<NewPin>1234</NewPin>"))
        assertTrue(pinXml.contains("<Puk>1234567890123456</Puk>"))
    }

    private fun respond(exchange: com.sun.net.httpserver.HttpExchange, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/xml; charset=utf-8")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
