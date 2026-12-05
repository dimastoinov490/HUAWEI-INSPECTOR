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
            var currentUrl = initialUrl
            val totalStartNs = System.nanoTime()

            try {
                var hops = 0
                while (hops <= 5) {
                    val request = Request.Builder()
                        .url(currentUrl)
                        .get()
                        .header("User-Agent", "HuaweiRouterInspector/0.1.0 (Android Read-Only Diagnostics)")
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        .build()

                    client.newCall(request).execute().use { response ->
                        val code = response.code
                        val location = response.header("Location")
                        if (code in 300..399 && !location.isNullOrBlank() && hops < 5) {
                            val nextHttpUrl = response.request.url.resolve(location)
                            if (nextHttpUrl != null) {
                                currentUrl = nextHttpUrl.toString()
                                redirectChain.add(currentUrl)
                                hops++
                                return@use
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

                        return@withContext ProtocolProbeResult(
                            scheme = scheme,
                            requestUrl = initialUrl,
                            reachable = true,
                            statusCode = code,
                            statusMessage = response.message.ifBlank { null },
                            finalUrl = currentUrl,
                            redirectChain = redirectChain,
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
                    redirectChain = redirectChain,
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
                    redirectChain = redirectChain,
                    latencyMs = latencyMs,
                    errorType = errType,
                    errorMessage = errMsg
                )
            }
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
