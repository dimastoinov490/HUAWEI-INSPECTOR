package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.models.WebUiAuthProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

data class HiLinkHttpResponse(
    val url: String,
    val reachable: Boolean,
    val statusCode: Int? = null,
    val body: String? = null,
    val headers: List<HttpHeaderEntry> = emptyList(),
    val latencyMs: Long = 0L,
    val errorType: String? = null,
    val errorMessage: String? = null,
    val apiError: HuaweiApiError? = null
) {
    val isSuccessfulPayload: Boolean
        get() = reachable && statusCode in 200..299 && apiError == null && !body.isNullOrBlank()
}

data class LoginStateInfo(
    val reachable: Boolean,
    val stateCode: Int? = null,
    val username: String? = null,
    val passwordType: Int? = null,
    val externPasswordType: Int? = null,
    val apiError: HuaweiApiError? = null,
    val rawBody: String? = null,
    val networkError: String? = null
) {
    val isLoggedIn: Boolean get() = stateCode == 0
}

sealed class HiLinkAuthOutcome {
    data class Success(
        val baseUrl: String,
        val profile: WebUiAuthProfile,
        val stateVerified: Boolean
    ) : HiLinkAuthOutcome()

    data class Failure(
        val reason: String,
        val errorCode: String? = null,
        val isWrongCredentials: Boolean = false,
        val isUnsupportedProtocol: Boolean = false,
        val isMissingApi: Boolean = false,
        val isNetworkError: Boolean = false
    ) : HiLinkAuthOutcome()
}

class HuaweiHiLinkClient(
    private val sessionManager: HuaweiSessionManager,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {

    suspend fun inspectWebUiAuthProfile(baseUrl: String): WebUiAuthProfile = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val notes = mutableListOf<String>()
        val inspectedScripts = mutableListOf<String>()

        // 1. Inspect main WebUI HTML pages
        val homeRes = executeGet("$cleanBase/html/home.html", includeSession = true)
        val indexRes = if (!homeRes.reachable || homeRes.statusCode !in 200..299) {
            executeGet("$cleanBase/html/index.html", includeSession = true)
        } else null
        val rootRes = if ((!homeRes.reachable || homeRes.statusCode !in 200..299) &&
            (indexRes == null || !indexRes.reachable || indexRes.statusCode !in 200..299)
        ) {
            executeGet("$cleanBase/", includeSession = true)
        } else null

        val htmlResp = listOfNotNull(homeRes, indexRes, rootRes).firstOrNull {
            it.reachable && it.statusCode in 200..299 && !it.body.isNullOrBlank()
        }
        val htmlBody = htmlResp?.body.orEmpty()

        // Extract csrf_token meta tag if present
        val metaCsrf = extractMetaCsrfToken(htmlBody)
        if (!metaCsrf.isNullOrBlank()) {
            sessionManager.pushCsrfToken(metaCsrf)
            notes.add("Обнаружен meta-тег csrf_token в HTML")
        }

        // Collect script URLs from HTML and standard Huawei JS paths
        val htmlScripts = extractScriptSrcs(htmlBody)
        val candidateScriptPaths = (htmlScripts.filter {
            it.contains("login", ignoreCase = true) ||
                it.contains("main", ignoreCase = true) ||
                it.contains("scram", ignoreCase = true) ||
                it.contains("sha", ignoreCase = true) ||
                it.contains("common", ignoreCase = true)
        } + listOf("/js/main.js", "/js/login.js", "/js/common.js")).distinct().take(4)

        val jsCorpus = StringBuilder()
        candidateScriptPaths.forEach { scriptPath ->
            val resolvedUrl = resolvePathUrl(cleanBase, scriptPath)
            val jsRes = executeGet(resolvedUrl, includeSession = false, maxBytes = 262_144)
            if (jsRes.reachable && jsRes.statusCode in 200..299 && !jsRes.body.isNullOrBlank()) {
                inspectedScripts.add(scriptPath)
                jsCorpus.append('\n').append(jsRes.body)
            }
        }
        val combinedWebUi = htmlBody + "\n" + jsCorpus.toString()

        // 2. Inspect actual endpoints: SesTokInfo / token / state-login
        val sesTokRes = executeGet("$cleanBase/api/webserver/SesTokInfo", includeSession = true)
        val tokenEndpoint = when {
            sesTokRes.reachable && sesTokRes.statusCode == 200 && sesTokRes.apiError == null ->
                "/api/webserver/SesTokInfo"
            else -> {
                val altTokenRes = executeGet("$cleanBase/api/webserver/token", includeSession = true)
                if (altTokenRes.reachable && altTokenRes.statusCode == 200 && altTokenRes.apiError == null) {
                    "/api/webserver/token"
                } else if (!metaCsrf.isNullOrBlank()) {
                    "HTML <meta name=\"csrf_token\">"
                } else {
                    null
                }
            }
        }
        if (sesTokRes.isSuccessfulPayload) {
            applyTokenPayload(sesTokRes.body)
        }

        val stateRes = getLoginState(cleanBase)
        val loginStateEndpoint = if (stateRes.reachable && stateRes.apiError?.isUnsupportedApi != true && stateRes.rawBody != null) {
            "/api/user/state-login"
        } else null

        val lowerWebUi = combinedWebUi.lowercase()
        val hasScramHints = lowerWebUi.contains("challenge_login") ||
            lowerWebUi.contains("authentication_login") ||
            lowerWebUi.contains("firstnonce")
        val hasSha256Hints = lowerWebUi.contains("sha256") ||
            lowerWebUi.contains("b64_sha256") ||
            lowerWebUi.contains("password_type")
        val hasBase64Hints = lowerWebUi.contains("base64")
        val hasRequestVerificationHeader = lowerWebUi.contains("__requestverificationtoken")

        if (tokenEndpoint != null) notes.add("CSRF-источник: $tokenEndpoint")
        if (loginStateEndpoint != null) notes.add("Состояние сессии: $loginStateEndpoint")
        stateRes.passwordType?.let { notes.add("Серверный password_type: $it") }
        if (hasRequestVerificationHeader) notes.add("Обнаружен заголовок __RequestVerificationToken в WebUI JS")
        if (hasScramHints) notes.add("Обнаружен SCRAM-механизм (challenge_login) в WebUI JS")

        val protocolKind = when {
            hasScramHints -> AuthProtocolKind.HILINK_SCRAM_SHA256
            stateRes.passwordType == 4 -> AuthProtocolKind.HILINK_SHA256_B64
            stateRes.passwordType in listOf(0, 1, 2, 3) -> AuthProtocolKind.HILINK_LEGACY_B64
            hasSha256Hints -> AuthProtocolKind.HILINK_SHA256_B64
            hasBase64Hints && tokenEndpoint != null -> AuthProtocolKind.HILINK_LEGACY_B64
            tokenEndpoint != null && loginStateEndpoint != null -> AuthProtocolKind.HILINK_SHA256_B64
            stateRes.stateCode == 0 && tokenEndpoint == null -> AuthProtocolKind.NO_AUTH_REQUIRED
            else -> AuthProtocolKind.UNKNOWN
        }

        val loginEndpoint = when (protocolKind) {
            AuthProtocolKind.HILINK_SCRAM_SHA256 -> "/api/user/challenge_login + /api/user/authentication_login"
            AuthProtocolKind.NO_AUTH_REQUIRED -> null
            else -> "/api/user/login"
        }

        val profile = WebUiAuthProfile(
            protocolKind = protocolKind,
            tokenEndpoint = tokenEndpoint,
            loginStateEndpoint = loginStateEndpoint,
            loginEndpoint = loginEndpoint,
            logoutEndpoint = "/api/user/logout",
            detectedPasswordType = stateRes.passwordType,
            csrfTokenSource = tokenEndpoint,
            cookieBasedSession = sessionManager.hasActiveSessionMaterial() ||
                sesTokRes.headers.any { it.name.equals("Set-Cookie", ignoreCase = true) },
            usernameRequired = true,
            inspectedScripts = inspectedScripts,
            notes = notes
        )
        sessionManager.setAuthProfile(profile, cleanBase)
        profile
    }

    suspend fun getLoginState(baseUrl: String): LoginStateInfo = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val resp = executeGet("$cleanBase/api/user/state-login", includeSession = true)
        if (!resp.reachable) {
            return@withContext LoginStateInfo(
                reachable = false,
                networkError = resp.errorMessage
            )
        }
        if (resp.statusCode == 404) {
            return@withContext LoginStateInfo(
                reachable = true,
                apiError = HuaweiPayloadParser.buildError("100002", "HTTP 404")
            )
        }
        if (resp.apiError != null) {
            return@withContext LoginStateInfo(
                reachable = true,
                apiError = resp.apiError,
                rawBody = resp.body
            )
        }
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        LoginStateInfo(
            reachable = true,
            stateCode = fields["State"]?.toIntOrNull(),
            username = fields["Username"],
            passwordType = fields["password_type"]?.toIntOrNull(),
            externPasswordType = fields["extern_password_type"]?.toIntOrNull(),
            rawBody = resp.body
        )
    }

    suspend fun refreshTokens(baseUrl: String, profile: WebUiAuthProfile? = null): Boolean =
        withContext(Dispatchers.IO) {
            val cleanBase = normalizeBaseUrl(baseUrl)
            // 1. Prefer /api/webserver/SesTokInfo
            val sesTok = executeGet("$cleanBase/api/webserver/SesTokInfo", includeSession = true)
            if (sesTok.isSuccessfulPayload) {
                applyTokenPayload(sesTok.body)
                if (sessionManager.peekCsrfToken() != null) return@withContext true
            }
            // 2. Fallback /api/webserver/token
            val tok = executeGet("$cleanBase/api/webserver/token", includeSession = true)
            if (tok.isSuccessfulPayload) {
                applyTokenPayload(tok.body)
                if (sessionManager.peekCsrfToken() != null) return@withContext true
            }
            // 3. Fallback HTML meta csrf_token
            val html = executeGet("$cleanBase/html/home.html", includeSession = true)
            if (html.reachable && !html.body.isNullOrBlank()) {
                val meta = extractMetaCsrfToken(html.body)
                if (!meta.isNullOrBlank()) {
                    sessionManager.pushCsrfToken(meta)
                    return@withContext true
                }
            }
            profile?.csrfTokenSource != null && sessionManager.peekCsrfToken() != null
        }

    suspend fun login(
        baseUrl: String,
        username: String,
        password: String,
        existingProfile: WebUiAuthProfile? = null
    ): HiLinkAuthOutcome = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        sessionManager.withSessionLock {
            val cleanUser = username.trim().ifEmpty { "admin" }
            val profile = existingProfile?.takeIf { it.protocolKind != AuthProtocolKind.UNKNOWN }
                ?: inspectWebUiAuthProfileInternal(cleanBase)

            if (!refreshTokensInternal(cleanBase, profile)) {
                // Still check if state-login is reachable
                val probeState = getLoginStateInternal(cleanBase)
                if (!probeState.reachable) {
                    return@withSessionLock HiLinkAuthOutcome.Failure(
                        reason = probeState.networkError ?: "Роутер недоступен по адресу $cleanBase",
                        isNetworkError = true
                    )
                }
                if (profile.protocolKind == AuthProtocolKind.NO_AUTH_REQUIRED) {
                    return@withSessionLock HiLinkAuthOutcome.Success(
                        baseUrl = cleanBase,
                        profile = profile,
                        stateVerified = true
                    )
                }
                if (probeState.apiError?.isUnsupportedApi == true && profile.loginEndpoint == null) {
                    return@withSessionLock HiLinkAuthOutcome.Failure(
                        reason = "Прошивка не предоставляет стандартные API авторизации HiLink",
                        errorCode = "100002",
                        isMissingApi = true
                    )
                }
            }

            return@withSessionLock when (profile.protocolKind) {
                AuthProtocolKind.HILINK_SCRAM_SHA256 -> performScramLogin(cleanBase, cleanUser, password, profile)
                AuthProtocolKind.HILINK_LEGACY_B64 -> performStandardLogin(
                    baseUrl = cleanBase,
                    username = cleanUser,
                    password = password,
                    passwordType = profile.detectedPasswordType ?: 0,
                    profile = profile
                )
                AuthProtocolKind.HILINK_SHA256_B64,
                AuthProtocolKind.UNKNOWN -> performStandardLogin(
                    baseUrl = cleanBase,
                    username = cleanUser,
                    password = password,
                    passwordType = profile.detectedPasswordType ?: 4,
                    profile = profile
                )
                AuthProtocolKind.NO_AUTH_REQUIRED -> HiLinkAuthOutcome.Success(
                    baseUrl = cleanBase,
                    profile = profile,
                    stateVerified = true
                )
                AuthProtocolKind.UNSUPPORTED -> HiLinkAuthOutcome.Failure(
                    reason = "Обнаруженный протокол авторизации не поддерживается",
                    isUnsupportedProtocol = true
                )
            }
        }
    }

    suspend fun logout(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        sessionManager.withSessionLock {
            refreshTokensInternal(cleanBase, null)
            val token = sessionManager.popOrPeekCsrfToken()
            val body = """<?xml version="1.0" encoding="UTF-8"?><request><Logout>1</Logout></request>"""
            val resp = executePostXml("$cleanBase/api/user/logout", body, token)
            sessionManager.markLoggedOut(clearSavedVault = false)
            resp.reachable && resp.statusCode in 200..299 && resp.apiError == null
        }
    }

    suspend fun authorizedGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val url = resolvePathUrl(cleanBase, path)
        val firstResp = sessionManager.withSessionLock {
            executeGet(url, includeSession = true)
        }

        val needsRelogin = firstResp.statusCode in listOf(401, 403) ||
            firstResp.apiError?.isSessionExpired == true ||
            firstResp.apiError?.isAuthRequired == true

        if (needsRelogin && reloginProvider != null) {
            val relogged = reloginProvider.invoke()
            if (relogged) {
                return@withContext sessionManager.withSessionLock {
                    executeGet(url, includeSession = true)
                }
            }
        }
        firstResp
    }

    private fun performStandardLogin(
        baseUrl: String,
        username: String,
        password: String,
        passwordType: Int,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        val csrfToken = sessionManager.popOrPeekCsrfToken().orEmpty()
        if (csrfToken.isEmpty() && profile.tokenEndpoint != null) {
            return HiLinkAuthOutcome.Failure(
                reason = "Не удалось получить CSRF-токен для входа",
                errorCode = "125003"
            )
        }

        val encodedPassword = when (passwordType) {
            4 -> HuaweiCryptoUtils.encodePasswordType4(username, password, csrfToken)
            3 -> HuaweiCryptoUtils.encodePasswordSha256Base64(password)
            else -> HuaweiCryptoUtils.encodePasswordLegacyBase64(password)
        }

        val includeTypeTag = passwordType == 4 || profile.detectedPasswordType != null
        val passwordTypeXml = if (includeTypeTag) "<password_type>$passwordType</password_type>" else ""
        val requestXml = """<?xml version="1.0" encoding="UTF-8"?><request><Username>${escapeXml(username)}</Username><Password>$encodedPassword</Password>$passwordTypeXml</request>"""

        val resp = executePostXml("$baseUrl/api/user/login", requestXml, csrfToken.ifEmpty { null })
        if (!resp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = resp.errorMessage ?: "Сетевая ошибка при попытке входа",
                isNetworkError = true
            )
        }
        if (resp.statusCode == 404) {
            return HiLinkAuthOutcome.Failure(
                reason = "Точка входа /api/user/login отсутствует на устройстве (HTTP 404)",
                errorCode = "404",
                isMissingApi = true
            )
        }
        if (resp.apiError != null) {
            return HiLinkAuthOutcome.Failure(
                reason = resp.apiError.userMessage,
                errorCode = resp.apiError.code,
                isWrongCredentials = resp.apiError.isWrongCredentials,
                isUnsupportedProtocol = resp.apiError.isUnsupportedApi
            )
        }
        if (resp.statusCode !in 200..299) {
            return HiLinkAuthOutcome.Failure(
                reason = "Роутер отклонил запрос входа (HTTP ${resp.statusCode})",
                errorCode = resp.statusCode?.toString()
            )
        }

        // Verify login state if state-login is supported
        val verifyState = getLoginStateInternal(baseUrl)
        val verified = when {
            !verifyState.reachable -> false
            verifyState.apiError?.isUnsupportedApi == true -> true // firmware accepted login without state-login
            verifyState.stateCode == null -> true
            verifyState.isLoggedIn -> true
            else -> {
                return HiLinkAuthOutcome.Failure(
                    reason = "Роутер принял HTTP-запрос, но состояние сессии осталось неавторизованным (State=${verifyState.stateCode})"
                )
            }
        }

        return HiLinkAuthOutcome.Success(
            baseUrl = baseUrl,
            profile = profile,
            stateVerified = verified
        )
    }

    private fun performScramLogin(
        baseUrl: String,
        username: String,
        password: String,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        val csrf1 = sessionManager.popOrPeekCsrfToken()
        val clientNonce = HuaweiCryptoUtils.generateClientNonce(16)
        val challengeXml = """<?xml version="1.0" encoding="UTF-8"?><request><username>${escapeXml(username)}</username><firstnonce>$clientNonce</firstnonce><mode>1</mode></request>"""
        val challengeResp = executePostXml("$baseUrl/api/user/challenge_login", challengeXml, csrf1)
        if (!challengeResp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = challengeResp.errorMessage ?: "Сетевая ошибка SCRAM challenge_login",
                isNetworkError = true
            )
        }
        if (challengeResp.statusCode == 404) {
            // Firmware didn't actually support SCRAM; fallback to standard type=4 once
            return performStandardLogin(baseUrl, username, password, profile.detectedPasswordType ?: 4, profile.copy(protocolKind = AuthProtocolKind.HILINK_SHA256_B64))
        }
        if (challengeResp.apiError != null) {
            return HiLinkAuthOutcome.Failure(
                reason = challengeResp.apiError.userMessage,
                errorCode = challengeResp.apiError.code,
                isWrongCredentials = challengeResp.apiError.isWrongCredentials
            )
        }
        val fields = HuaweiPayloadParser.parseFlatFields(challengeResp.body)
        val serverNonce = fields["servernonce"]
        val salt = fields["salt"]
        val iterations = fields["iterations"]?.toIntOrNull() ?: 100
        if (serverNonce.isNullOrBlank() || salt.isNullOrBlank()) {
            return HiLinkAuthOutcome.Failure(
                reason = "Некорректный ответ SCRAM challenge_login от роутера",
                isUnsupportedProtocol = true
            )
        }
        val (clientProof, _) = HuaweiCryptoUtils.computeScramClientProof(
            password = password,
            saltHex = salt,
            iterations = iterations,
            clientNonce = clientNonce,
            serverNonce = serverNonce
        )
        val csrf2 = sessionManager.popOrPeekCsrfToken() ?: csrf1
        val authXml = """<?xml version="1.0" encoding="UTF-8"?><request><clientproof>$clientProof</clientproof><finalnonce>$serverNonce</finalnonce></request>"""
        val authResp = executePostXml("$baseUrl/api/user/authentication_login", authXml, csrf2)
        if (!authResp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = authResp.errorMessage ?: "Сетевая ошибка SCRAM authentication_login",
                isNetworkError = true
            )
        }
        if (authResp.apiError != null) {
            return HiLinkAuthOutcome.Failure(
                reason = authResp.apiError.userMessage,
                errorCode = authResp.apiError.code,
                isWrongCredentials = authResp.apiError.isWrongCredentials
            )
        }
        return HiLinkAuthOutcome.Success(
            baseUrl = baseUrl,
            profile = profile,
            stateVerified = true
        )
    }

    private suspend fun inspectWebUiAuthProfileInternal(baseUrl: String): WebUiAuthProfile {
        return inspectWebUiAuthProfile(baseUrl)
    }

    private fun refreshTokensInternal(baseUrl: String, profile: WebUiAuthProfile?): Boolean {
        val sesTok = executeGet("$baseUrl/api/webserver/SesTokInfo", includeSession = true)
        if (sesTok.isSuccessfulPayload) {
            applyTokenPayload(sesTok.body)
            if (sessionManager.peekCsrfToken() != null) return true
        }
        val tok = executeGet("$baseUrl/api/webserver/token", includeSession = true)
        if (tok.isSuccessfulPayload) {
            applyTokenPayload(tok.body)
            if (sessionManager.peekCsrfToken() != null) return true
        }
        val html = executeGet("$baseUrl/html/home.html", includeSession = true)
        if (html.reachable && !html.body.isNullOrBlank()) {
            val meta = extractMetaCsrfToken(html.body)
            if (!meta.isNullOrBlank()) {
                sessionManager.pushCsrfToken(meta)
                return true
            }
        }
        return profile?.csrfTokenSource != null && sessionManager.peekCsrfToken() != null
    }

    private fun getLoginStateInternal(baseUrl: String): LoginStateInfo {
        val resp = executeGet("$baseUrl/api/user/state-login", includeSession = true)
        if (!resp.reachable) {
            return LoginStateInfo(reachable = false, networkError = resp.errorMessage)
        }
        if (resp.statusCode == 404) {
            return LoginStateInfo(reachable = true, apiError = HuaweiPayloadParser.buildError("100002", "HTTP 404"))
        }
        if (resp.apiError != null) {
            return LoginStateInfo(reachable = true, apiError = resp.apiError, rawBody = resp.body)
        }
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return LoginStateInfo(
            reachable = true,
            stateCode = fields["State"]?.toIntOrNull(),
            username = fields["Username"],
            passwordType = fields["password_type"]?.toIntOrNull(),
            externPasswordType = fields["extern_password_type"]?.toIntOrNull(),
            rawBody = resp.body
        )
    }

    private fun executeGet(
        url: String,
        includeSession: Boolean,
        maxBytes: Int = 131_072
    ): HiLinkHttpResponse {
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/xml, text/xml, application/json, text/html, */*")
            .header("X-Requested-With", "XMLHttpRequest")

        if (includeSession) {
            sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
            sessionManager.peekCsrfToken()?.let { builder.header("__RequestVerificationToken", it) }
        }
        return executeRequest(builder.build(), maxBytes)
    }

    private fun executePostXml(
        url: String,
        xmlBody: String,
        csrfToken: String?
    ): HiLinkHttpResponse {
        val mediaType = "application/xml; charset=UTF-8".toMediaType()
        val builder = Request.Builder()
            .url(url)
            .post(xmlBody.toRequestBody(mediaType))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/xml, text/xml, application/json, */*")
            .header("X-Requested-With", "XMLHttpRequest")

        sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
        if (!csrfToken.isNullOrBlank()) {
            builder.header("__RequestVerificationToken", csrfToken)
        }
        return executeRequest(builder.build(), 131_072)
    }

    private fun executeRequest(request: Request, maxBytes: Int): HiLinkHttpResponse {
        val startNs = System.nanoTime()
        return try {
            httpClient.newCall(request).execute().use { response ->
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                val setCookies = response.headers("Set-Cookie")
                if (setCookies.isNotEmpty()) {
                    sessionManager.updateFromSetCookieHeaders(setCookies)
                }
                val rotatedToken = response.header("__RequestVerificationTokenone")
                    ?: response.header("__RequestVerificationToken")
                if (!rotatedToken.isNullOrBlank()) {
                    sessionManager.replaceCsrfToken(rotatedToken)
                }

                val headers = response.headers.names().flatMap { name ->
                    response.headers.values(name).map { value -> HttpHeaderEntry(name, value) }
                }
                val body = readLimitedBody(response.body?.byteStream(), maxBytes)
                val apiErr = HuaweiPayloadParser.extractApiError(body)

                HiLinkHttpResponse(
                    url = request.url.toString(),
                    reachable = true,
                    statusCode = response.code,
                    body = body,
                    headers = headers,
                    latencyMs = latencyMs,
                    apiError = apiErr
                )
            }
        } catch (e: Exception) {
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
            val (errType, errMsg) = classifyException(e)
            HiLinkHttpResponse(
                url = request.url.toString(),
                reachable = false,
                latencyMs = latencyMs,
                errorType = errType,
                errorMessage = errMsg
            )
        }
    }

    private fun applyTokenPayload(body: String?) {
        val fields = HuaweiPayloadParser.parseFlatFields(body)
        val sesInfo = fields["SesInfo"]
        val tokInfo = fields["TokInfo"] ?: fields["token"]
        if (!sesInfo.isNullOrBlank()) {
            sessionManager.updateSesInfo(sesInfo)
        }
        if (!tokInfo.isNullOrBlank()) {
            sessionManager.replaceCsrfToken(tokInfo)
        }
    }

    private fun extractMetaCsrfToken(html: String): String? {
        val regex1 = Regex("<meta[^>]+name=[\"']csrf_token[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val regex2 = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+name=[\"']csrf_token[\"']", RegexOption.IGNORE_CASE)
        return regex1.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?: regex2.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractScriptSrcs(html: String): List<String> {
        val regex = Regex("<script[^>]+src=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        return regex.findAll(html).mapNotNull { it.groupValues.getOrNull(1)?.trim() }.distinct().toList()
    }

    private fun resolvePathUrl(baseUrl: String, path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val cleanPath = when {
            path.startsWith("/") -> path
            path.startsWith("../") -> "/" + path.removePrefix("../")
            else -> "/$path"
        }
        return "$baseUrl$cleanPath"
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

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

    private fun classifyException(e: Exception): Pair<String, String> = when (e) {
        is SocketTimeoutException -> "SocketTimeoutException" to "Превышен тайм-аут ожидания ответа от роутера"
        is ConnectException -> "ConnectException" to "Не удалось подключиться к порту роутера"
        is UnknownHostException -> "UnknownHostException" to "Не удалось разрешить адрес роутера"
        is SSLHandshakeException -> "SSLHandshakeException" to "Ошибка SSL/TLS-рукопожатия (попробуйте HTTP)"
        is SSLException -> "SSLException" to (e.localizedMessage ?: "Ошибка защищённого соединения")
        else -> e.javaClass.simpleName to (e.localizedMessage ?: "Сетевая ошибка при обращении к роутеру")
    }

    companion object {
        private const val USER_AGENT = "HuaweiRouterInspector/1.0 (Android Diagnostics)"

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
