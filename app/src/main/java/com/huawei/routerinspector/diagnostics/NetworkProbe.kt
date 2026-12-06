package com.huawei.routerinspector.diagnostics

import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.models.ProtocolProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

class NetworkProbe {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun probeUrl(scheme: String, host: String, path: String = "/"): ProtocolProbeResult =
        withContext(Dispatchers.IO) {
            val normalizedPath = if (path.startsWith("/")) path else "/$path"
            val initialUrl = "$scheme://$host$normalizedPath"
            val redirectChain = mutableListOf(initialUrl)
            val hopCookies = linkedMapOf<String, String>()
            var currentUrl = initialUrl
            var firstRedirectCode: Int? = null
            var firstRedirectLocation: String? = null
            var sawSetCookieOnRedirect = false
            val totalStartNs = System.nanoTime()

            try {
                var hops = 0
                while (hops <= 5) {
                    val reqBuilder = Request.Builder()
                        .url(currentUrl)
                        .get()
                        .header("User-Agent", "HuaweiRouterInspector/0.1.0 (Android Read-Only Diagnostics)")
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    if (hopCookies.isNotEmpty()) {
                        reqBuilder.header(
                            "Cookie",
                            hopCookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
                        )
                    }
                    val request = reqBuilder.build()

                    client.newCall(request).execute().use { response ->
                        val code = response.code
                        val setCookies = response.headers("Set-Cookie")
                        if (setCookies.isNotEmpty()) {
                            parseSetCookiesInto(setCookies, hopCookies)
                            if (code in 300..399 || hops > 0) {
                                sawSetCookieOnRedirect = true
                            }
                        }

                        val location = response.header("Location")
                        if (code in 300..399 && !location.isNullOrBlank()) {
                            if (firstRedirectCode == null) {
                                firstRedirectCode = code
                                firstRedirectLocation = location
                            }
                            if (hops < 5) {
                                val nextHttpUrl = response.request.url.resolve(location)
                                if (nextHttpUrl != null) {
                                    currentUrl = nextHttpUrl.toString()
                                    redirectChain.add(currentUrl)
                                    hops++
                                    return@use
                                }
                            }
                        }

                        val latencyMs = (System.nanoTime() - totalStartNs) / 1_000_000L
                        val headers = response.headers.names().flatMap { headerName ->
                            response.headers.values(headerName).map { headerValue ->
                                HttpHeaderEntry(name = headerName, value = headerValue)
                            }
                        }

                        val contentType = response.header("Content-Type")
                        val contentLength = response.header("Content-Length")?.toLongOrNull()
                        val bodyText = readLimitedBody(response.body?.byteStream(), maxBytes = 131_072)
                        val isWebUi = code in 200..299 &&
                            (contentType?.contains("html", ignoreCase = true) == true ||
                                bodyText?.contains("<html", ignoreCase = true) == true)

                        val redirectDiagnosis = buildRedirectDiagnosis(
                            initialUrl = initialUrl,
                            finalUrl = currentUrl,
                            redirectCode = firstRedirectCode ?: code.takeIf { it in 300..399 },
                            location = firstRedirectLocation ?: location,
                            cookiesPreserved = if (firstRedirectCode != null || code in 300..399) {
                                sawSetCookieOnRedirect || hopCookies.isNotEmpty()
                            } else null
                        )

                        return@withContext ProtocolProbeResult(
                            scheme = scheme,
                            requestUrl = initialUrl,
                            reachable = true,
                            statusCode = code,
                            statusMessage = response.message.ifBlank { null },
                            finalUrl = currentUrl,
                            redirectLocation = firstRedirectLocation ?: location.takeIf { code in 300..399 },
                            redirectChain = redirectChain,
                            cookiesPreservedOnRedirect = if (firstRedirectCode != null || code in 300..399) {
                                sawSetCookieOnRedirect || hopCookies.isNotEmpty()
                            } else null,
                            redirectDiagnosis = redirectDiagnosis,
                            contentType = contentType,
                            contentLength = contentLength,
                            latencyMs = latencyMs,
                            headers = headers,
                            webUiAccessible = isWebUi,
                            bodySnippet = bodyText
                        )
                    }
                }

                val latencyMs = (System.nanoTime() - totalStartNs) / 1_000_000L
                ProtocolProbeResult(
                    scheme = scheme,
                    requestUrl = initialUrl,
                    reachable = false,
                    finalUrl = currentUrl,
                    redirectLocation = firstRedirectLocation,
                    redirectChain = redirectChain,
                    cookiesPreservedOnRedirect = sawSetCookieOnRedirect || hopCookies.isNotEmpty(),
                    redirectDiagnosis = "Цикл перенаправлений (> 5 шагов), первый Location: ${firstRedirectLocation ?: "—"}",
                    latencyMs = latencyMs,
                    errorType = "RedirectLimit",
                    errorMessage = "Превышено число перенаправлений (> 5)"
                )
            } catch (e: Exception) {
                val latencyMs = (System.nanoTime() - totalStartNs) / 1_000_000L
                val (errType, errMsg) = classifyException(e)
                ProtocolProbeResult(
                    scheme = scheme,
                    requestUrl = initialUrl,
                    reachable = false,
                    finalUrl = currentUrl.takeIf { it != initialUrl },
                    redirectLocation = firstRedirectLocation,
                    redirectChain = redirectChain,
                    latencyMs = latencyMs,
                    errorType = errType,
                    errorMessage = errMsg
                )
            }
        }

    private fun parseSetCookiesInto(setCookieHeaders: List<String>, target: MutableMap<String, String>) {
        setCookieHeaders.forEach { raw ->
            val firstPair = raw.substringBefore(";").trim()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx > 0) {
                val name = firstPair.substring(0, eqIdx).trim()
                val value = firstPair.substring(eqIdx + 1).trim()
                if (value.isNotEmpty() && !value.equals("deleted", ignoreCase = true)) {
                    target[name] = value
                }
            }
        }
    }

    private fun buildRedirectDiagnosis(
        initialUrl: String,
        finalUrl: String,
        redirectCode: Int?,
        location: String?,
        cookiesPreserved: Boolean?
    ): String? {
        if (redirectCode == null && initialUrl == finalUrl) return null
        val parts = mutableListOf<String>()
        parts.add("HTTP ${redirectCode ?: 307} -> ${location ?: finalUrl}")
        val targetLower = (location ?: finalUrl).lowercase()
        when {
            targetLower.contains("index.html") || targetLower.contains("home.html") ->
                parts.add("перенаправление на стартовую страницу WebUI (часто при отсутствии SessionID cookie или первом обращении)")
            targetLower.contains("quicksetup") || targetLower.contains("guide") ->
                parts.add("перенаправление на мастер настройки роутера")
            initialUrl.startsWith("http://") && finalUrl.startsWith("https://") ->
                parts.add("принудительный переход на HTTPS")
            else ->
                parts.add("перенаправление маршрута WebUI")
        }
        if (cookiesPreserved != null) {
            parts.add(if (cookiesPreserved) "SessionID/Cookie переданы" else "Cookie на редиректе не выданы")
        }
        return parts.joinToString(" • ")
    }

    private fun readLimitedBody(stream: java.io.InputStream?, maxBytes: Int): String? {
        if (stream == null) return null
        return try {
            stream.use { input ->
                val buffer = ByteArray(4096)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (total < maxBytes) {
                    val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    total += read
                }
                out.toString(Charsets.UTF_8.name())
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun classifyException(e: Exception): Pair<String, String> {
        return when (e) {
            is SocketTimeoutException ->
                "SocketTimeoutException" to "Превышен тайм-аут ожидания ответа от узла"
            is ConnectException ->
                "ConnectException" to "Соединение отклонено или порт недоступен"
            is UnknownHostException ->
                "UnknownHostException" to "Не удалось разрешить адрес хоста"
            is SSLHandshakeException ->
                "SSLHandshakeException" to "Ошибка TLS/SSL-рукопожатия (возможно, самоподписанный сертификат или HTTPS отключён)"
            is SSLException ->
                "SSLException" to (e.localizedMessage ?: "Ошибка защищённого соединения TLS/SSL")
            else ->
                e.javaClass.simpleName to (e.localizedMessage ?: "Сетевая ошибка при выполнении HTTP GET")
        }
    }
}
