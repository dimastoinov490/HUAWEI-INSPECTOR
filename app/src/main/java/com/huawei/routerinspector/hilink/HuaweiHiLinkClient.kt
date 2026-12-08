package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.WebUiAuthProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class HiLinkHttpResponse(
    val url: String,
    val reachable: Boolean,
    val statusCode: Int? = null,
    val body: String? = null,
    val headers: List<HttpHeaderEntry> = emptyList(),
    val finalUrl: String? = null,
    val redirectLocation: String? = null,
    val redirectDiagnosis: String? = null,
    val cookiesPreserved: Boolean? = null,
    val csrfPreserved: Boolean? = null,
    val latencyMs: Long = 0L,
    val errorType: String? = null,
    val errorMessage: String? = null,
    val apiError: HuaweiApiError? = null,
    /**
     * True when the router answered `100003` while the administrator session was verified as
     * still active. E5576-class firmware answers 100003 ("no permission") for paths it does not
     * expose instead of 404, so this is an unavailable endpoint, not an expired session.
     */
    val endpointUnsupported: Boolean = false,
    val timedOut: Boolean = false,
    /** Bytes actually read from the response stream (may be less than [contentLength]). */
    val bytesRead: Int = 0,
    /** Declared `Content-Length` / OkHttp body length, when the router sent one. */
    val contentLength: Long? = null,
    /** True when the body was cut at the read limit or the stream ended mid-length. */
    val truncated: Boolean = false,
    /** Charset used to decode [body] (from Content-Type, XML declaration or UTF-8). */
    val charsetName: String? = null,
    /** Non-null when reading the body failed; [body] then keeps whatever was read before the error. */
    val readError: String? = null
) {
    val isSuccessfulPayload: Boolean
        get() = reachable && statusCode in 200..299 && apiError == null && !body.isNullOrBlank()
}

data class LoginStateInfo(
    val reachable: Boolean,
    val statusCode: Int? = null,
    val stateCode: Int? = null,
    val username: String? = null,
    val passwordType: Int? = null,
    val externPasswordType: Int? = null,
    val firstLogin: Int? = null,
    val rsaPaddingType: Int? = null,
    val wifiPwdSameWithWebPwd: Int? = null,
    val redirectLocation: String? = null,
    val redirectDiagnosis: String? = null,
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
        val isLockedOut: Boolean = false,
        val remainingAttempts: Int? = null,
        val waitTimeSeconds: Int? = null,
        val isUnsupportedProtocol: Boolean = false,
        val isMissingApi: Boolean = false,
        val isNetworkError: Boolean = false,
        val isCsrfError: Boolean = false,
        val isSessionIdError: Boolean = false,
        val isHttp307: Boolean = false,
        val redirectLocation: String? = null,
        val isChallengeResponseError: Boolean = false,
        val isXmlParseError: Boolean = false
    ) : HiLinkAuthOutcome()
}

class HuaweiHiLinkClient(
    private val sessionManager: HuaweiSessionManager,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {

    private val detector by lazy { HuaweiRouterDetector(this) }
    private val timeoutClients = java.util.concurrent.ConcurrentHashMap<Long, OkHttpClient>()

    suspend fun inspectWebUiAuthProfile(baseUrl: String): WebUiAuthProfile = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val notes = mutableListOf<String>()
        val inspectedScripts = mutableListOf<String>()

        // 1. Passive read-only HTML/JS entry inspection (/html/home.html, /html/index.html, /)
        // Visiting /html/index.html or /html/home.html also seeds initial SessionID cookie if issued.
        var htmlRes = executeGet("$cleanBase/html/home.html", includeSession = true)
        if (htmlRes.statusCode in 300..399 && !htmlRes.redirectLocation.isNullOrBlank()) {
            notes.add("GET /html/home.html -> HTTP ${htmlRes.statusCode} Location: ${htmlRes.redirectLocation}")
            val resolvedRedirect = resolveRedirectOnSameHost(cleanBase, htmlRes.url, htmlRes.redirectLocation)
            if (resolvedRedirect != null) {
                htmlRes = executeGet(resolvedRedirect, includeSession = true)
            }
        }
        if (!(htmlRes.reachable && htmlRes.statusCode in 200..299 && !htmlRes.body.isNullOrBlank())) {
            val indexRes = executeGet("$cleanBase/html/index.html", includeSession = true)
            htmlRes = if (indexRes.reachable && indexRes.statusCode in 200..299 && !indexRes.body.isNullOrBlank()) {
                indexRes
            } else {
                executeGet("$cleanBase/", includeSession = true)
            }
        }

        val htmlBody = htmlRes.body.orEmpty()
        val metaCsrfTokens = extractMetaCsrfTokens(htmlBody)
        when {
            metaCsrfTokens.size == 1 -> {
                sessionManager.pushCsrfToken(metaCsrfTokens.single())
                notes.add("В HTML обнаружен <meta name=\"csrf_token\">")
            }
            metaCsrfTokens.size > 1 -> {
                // Two different meta csrf_token values appear because the WebUI ships a separate
                // token for the shell (index/home frames) and refreshes it after every document.
                // The newest document is authoritative; SesTokInfo (fetched below) still wins.
                sessionManager.pushCsrfToken(metaCsrfTokens.last())
                notes.add(
                    "В HTML найдено несколько разных csrf_token (${metaCsrfTokens.size}); " +
                        "используется токен последнего документа, авторитетный источник — SesTokInfo"
                )
            }
        }

        val candidateScripts = (extractScriptSrcs(htmlBody).filter {
            it.contains("login", ignoreCase = true) ||
                it.contains("main", ignoreCase = true) ||
                it.contains("public", ignoreCase = true) ||
                it.contains("redirect", ignoreCase = true) ||
                it.contains("index", ignoreCase = true) ||
                it.contains("guide", ignoreCase = true) ||
                it.contains("emui", ignoreCase = true) ||
                it.contains("scram", ignoreCase = true)
        } + listOf(
            "/js/login.js",
            "/js/main.js",
            "/js/public.js",
            "/js/redirect.js",
            "/js/index.js",
            "/js/guide.js",
            "/js/emui-jquery.js"
        )).distinct().take(6)

        candidateScripts.forEach { scriptPath ->
            val jsRes = executeGet(resolvePathUrl(cleanBase, scriptPath), includeSession = false, maxBytes = 131_072, updateSession = false)
            if (jsRes.reachable && jsRes.statusCode in 200..299 && !jsRes.body.isNullOrBlank()) {
                inspectedScripts.add(scriptPath)
            }
        }

        // 2. Fetch /api/webserver/SesTokInfo (canonical PascalCase confirmed in DEX & firmware)
        var sesTokRes = executeGet("$cleanBase/api/webserver/SesTokInfo", includeSession = true)
        if (sesTokRes.statusCode in 300..399 && !sesTokRes.redirectLocation.isNullOrBlank()) {
            notes.add("SesTokInfo вернул HTTP ${sesTokRes.statusCode} -> ${sesTokRes.redirectLocation}")
            val redirectTarget = resolveRedirectOnSameHost(cleanBase, sesTokRes.url, sesTokRes.redirectLocation)
            if (redirectTarget != null) {
                executeGet(redirectTarget, includeSession = true)
                sesTokRes = executeGet("$cleanBase/api/webserver/SesTokInfo", includeSession = true)
            }
        }
        if (sesTokRes.isSuccessfulPayload) {
            applyTokenPayload(sesTokRes.body)
        }

        // 3. Passive read-only case sensitivity check on /api/webserver/sestokinfo (does not mutate session)
        val lowerSesTok = executeGet("$cleanBase/api/webserver/sestokinfo", includeSession = false, updateSession = false)
        val lowercaseResult = when {
            !lowerSesTok.reachable -> "Недоступен (${lowerSesTok.errorType ?: "network"})"
            lowerSesTok.statusCode == 404 || lowerSesTok.apiError?.isUnsupportedApi == true ->
                "HTTP ${lowerSesTok.statusCode} (регистр обязателен: используйте SesTokInfo)"
            lowerSesTok.statusCode in 300..399 ->
                "HTTP ${lowerSesTok.statusCode} -> ${lowerSesTok.redirectLocation ?: "—"} (регистр SesTokInfo обязателен)"
            lowerSesTok.isSuccessfulPayload ->
                "HTTP ${lowerSesTok.statusCode} (роутер допускает оба регистра)"
            else -> "HTTP ${lowerSesTok.statusCode ?: "—"}"
        }

        // 4. Run auth family/protocol detection after SessionID/CSRF bootstrap
        val detection = detector.detect(cleanBase)
        notes.addAll(0, detection.provenanceNotes)
        notes.add("Проверка регистра SesTokInfo vs sestokinfo: $lowercaseResult")

        val finalProfile = detection.profile.copy(
            inspectedScripts = inspectedScripts,
            notes = notes.distinct(),
            cookieBasedSession = sessionManager.hasActiveSessionMaterial() ||
                sesTokRes.headers.any { it.name.equals("Set-Cookie", ignoreCase = true) } ||
                htmlRes.headers.any { it.name.equals("Set-Cookie", ignoreCase = true) },
            sesTokInfoStatusCode = sesTokRes.statusCode,
            sesTokInfoRedirectLocation = sesTokRes.redirectLocation,
            lowercaseSesTokInfoResult = lowercaseResult
        )
        sessionManager.setAuthProfile(finalProfile, cleanBase)
        finalProfile
    }

    suspend fun getLoginState(baseUrl: String): LoginStateInfo = withContext(Dispatchers.IO) {
        getLoginStateInternal(normalizeBaseUrl(baseUrl))
    }

    suspend fun rawGet(baseUrl: String, path: String): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        executeGet(resolvePathUrl(cleanBase, path), includeSession = true)
    }

    suspend fun refreshTokens(baseUrl: String, profile: WebUiAuthProfile? = null): Boolean =
        withContext(Dispatchers.IO) {
            refreshTokensInternal(normalizeBaseUrl(baseUrl), profile)
        }

    suspend fun login(
        baseUrl: String,
        username: String,
        password: String,
        existingProfile: WebUiAuthProfile? = null
    ): HiLinkAuthOutcome = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        sessionManager.withSessionLock {
            // Respect router lockout timer (`waitTime`) so we never spam locked routers
            val remainingLockoutSec = sessionManager.isCurrentlyLockedOut()
            if (remainingLockoutSec > 0L) {
                return@withSessionLock HiLinkAuthOutcome.Failure(
                    reason = "Вход временно заблокирован роутером. Подождите $remainingLockoutSec сек.",
                    errorCode = "108007",
                    isLockedOut = true,
                    waitTimeSeconds = remainingLockoutSec.toInt()
                )
            }

            // Always consult state-login / detector first unless caller supplied a confirmed state
            val detection = detector.detect(cleanBase)
            val state = detection.loginState
            if (state != null && !state.reachable) {
                return@withSessionLock HiLinkAuthOutcome.Failure(
                    reason = state.networkError ?: "Роутер недоступен по адресу $cleanBase",
                    isNetworkError = true
                )
            }

            val profile = detection.profile.let { detected ->
                if (existingProfile != null && existingProfile.inspectedScripts.isNotEmpty()) {
                    detected.copy(inspectedScripts = existingProfile.inspectedScripts)
                } else {
                    detected
                }
            }
            sessionManager.setAuthProfile(profile, cleanBase)

            // Prefer router-supplied userName if present, else fallback to user input / "admin"
            val effectiveUser = state?.username?.takeIf { it.isNotBlank() }
                ?: username.trim().ifEmpty { "admin" }

            when (detection.authMode) {
                AuthMode.ALREADY_LOGGED_IN_MBB -> {
                    HiLinkAuthOutcome.Success(
                        baseUrl = cleanBase,
                        profile = profile.copy(
                            protocolKind = if (profile.protocolKind == AuthProtocolKind.UNKNOWN) {
                                AuthProtocolKind.NO_AUTH_REQUIRED
                            } else profile.protocolKind
                        ),
                        stateVerified = true
                    )
                }
                AuthMode.SCRAM_MBB -> {
                    ensureMbbTokenBeforePost(cleanBase, profile)
                    performMbbScramLogin(cleanBase, effectiveUser, password, profile)
                }
                AuthMode.LEGACY_MBB_T4 -> {
                    ensureMbbTokenBeforePost(cleanBase, profile)
                    performMbbLegacyLogin(cleanBase, effectiveUser, password, passwordType = 4, profile = profile)
                }
                AuthMode.LEGACY_MBB_T3 -> {
                    ensureMbbTokenBeforePost(cleanBase, profile)
                    performMbbLegacyLogin(cleanBase, effectiveUser, password, passwordType = 3, profile = profile)
                }
                AuthMode.SCRAM_HOME -> {
                    performHomeScramLogin(cleanBase, effectiveUser, password, profile)
                }
                AuthMode.LEGACY_HOME -> {
                    // Per DEX report Section 3.4 & 6: HOME legacy `isNeedSalt()` logic is NOT ESTABLISHED.
                    // Do not invent unverified password hashing that could trigger lockout.
                    HiLinkAuthOutcome.Failure(
                        reason = "Режим HOME legacy (/api/system/user_login, isNeedSalt) не установлен в отчёте DEX. Автоматическая отправка пароля отключена во избежание блокировки.",
                        isUnsupportedProtocol = true
                    )
                }
                AuthMode.UNKNOWN -> {
                    HiLinkAuthOutcome.Failure(
                        reason = "Неизвестный режим авторизации роутера (семья MBB/HOME не подтверждена)",
                        errorCode = state?.apiError?.code,
                        isUnsupportedProtocol = true,
                        isMissingApi = state?.apiError?.isUnsupportedApi == true
                    )
                }
            }
        }
    }

    suspend fun logout(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        sessionManager.withSessionLock {
            val family = sessionManager.sessionInfo.value.authProfile.family
            val resp = if (family == AuthFamily.HOME) {
                val jsonBody = HuaweiJsonCodec.toJson(mapOf("logout" to 1))
                executePostJson("$cleanBase/api/system/user_logout", jsonBody)
            } else {
                refreshTokensInternal(cleanBase, null)
                val token = sessionManager.popOrPeekCsrfToken()
                val xmlBody = HuaweiXmlCodec.buildRequestXml(linkedMapOf("Logout" to "1"))
                executePostXml("$cleanBase/api/user/logout", xmlBody, token)
            }
            sessionManager.markLoggedOut(clearSavedVault = false)
            resp.reachable && resp.statusCode in 200..299 && resp.apiError == null
        }
    }

    suspend fun authorizedGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)? = null,
        timeoutMs: Long? = null,
        maxBytes: Int = DEFAULT_MAX_BYTES
    ): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val url = resolvePathUrl(cleanBase, path)
        val firstResp = sessionManager.withSessionLock {
            executeGet(url, includeSession = true, maxBytes = maxBytes, timeoutMs = timeoutMs)
        }

        val resp = if (firstResp.apiError?.isCsrfError == true) {
            csrfRetry(cleanBase, firstResp) { _ ->
                sessionManager.withSessionLock {
                    executeGet(url, includeSession = true, maxBytes = maxBytes, timeoutMs = timeoutMs)
                }
            }
        } else {
            firstResp
        }

        // 100003 after a successful login usually means "this firmware has no such endpoint":
        // HiLink answers 100003 instead of 404 for unknown /api paths. Confirm the session with
        // /api/user/state-login before spending a full re-login, and never mask 100003 as success.
        if (resp.apiError?.isAuthRequired == true && !resp.apiError.isSessionExpired &&
            resp.apiError.code == "100003" && isSessionActive(cleanBase)
        ) {
            return@withContext resp.copy(endpointUnsupported = true)
        }

        val needsRelogin = resp.statusCode in listOf(401, 403) ||
            resp.apiError?.isSessionExpired == true ||
            resp.apiError?.isAuthRequired == true

        if (needsRelogin && reloginProvider != null) {
            if (resp.apiError?.isSessionExpired == true) {
                sessionManager.withSessionLock {
                    sessionManager.tokenManager.clear()
                }
            }
            val relogged = reloginProvider.invoke()
            if (relogged) {
                return@withContext sessionManager.withSessionLock {
                    executeGet(url, includeSession = true, maxBytes = maxBytes, timeoutMs = timeoutMs)
                }
            }
        }
        resp
    }

    suspend fun authorizedPostXml(
        baseUrl: String,
        path: String,
        xmlBody: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val url = resolvePathUrl(cleanBase, path)
        val profile = sessionManager.sessionInfo.value.authProfile

        val firstResp = sessionManager.withSessionLock {
            ensureMbbTokenBeforePost(cleanBase, profile)
            val token = sessionManager.popOrPeekCsrfToken()
            executePostXml(url, xmlBody, token)
        }

        if (firstResp.apiError?.isAuthRequired == true && !firstResp.apiError.isSessionExpired &&
            firstResp.apiError.code == "100003" && isSessionActive(cleanBase)
        ) {
            return@withContext firstResp.copy(endpointUnsupported = true)
        }

        val needsRelogin = firstResp.statusCode in listOf(401, 403) ||
            firstResp.apiError?.isSessionExpired == true ||
            firstResp.apiError?.isAuthRequired == true

        if (needsRelogin && reloginProvider != null) {
            if (firstResp.apiError?.isSessionExpired == true) {
                sessionManager.withSessionLock {
                    sessionManager.tokenManager.clear()
                }
            }
            val relogged = reloginProvider.invoke()
            if (relogged) {
                return@withContext sessionManager.withSessionLock {
                    ensureMbbTokenBeforePost(cleanBase, profile)
                    val token = sessionManager.popOrPeekCsrfToken()
                    executePostXml(url, xmlBody, token)
                }
            }
        }
        firstResp
    }

    private fun ensureMbbTokenBeforePost(baseUrl: String, profile: WebUiAuthProfile) {
        if (!sessionManager.tokenManager.hasToken() || !sessionManager.hasActiveSessionMaterial()) {
            refreshTokensInternal(baseUrl, profile)
        }
    }

    private suspend fun performMbbScramLogin(
        baseUrl: String,
        username: String,
        password: String,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        var csrf1 = sessionManager.popOrPeekCsrfToken()
        val firstNonce = HuaweiScramSha256.generateFirstNonce()
        val challengeXml = HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "username" to username,
                "firstnonce" to firstNonce,
                "mode" to "1"
            )
        )

        var challengeResp = executePostXml("$baseUrl/api/user/challenge_login", challengeXml, csrf1)
        if (challengeResp.apiError?.isCsrfError == true) {
            if (refreshTokensInternal(baseUrl, profile)) {
                csrf1 = sessionManager.popOrPeekCsrfToken()
                challengeResp = executePostXml("$baseUrl/api/user/challenge_login", challengeXml, csrf1)
            }
        }
        if (!challengeResp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = challengeResp.errorMessage ?: "Ошибка соединения при challenge_login",
                isNetworkError = true
            )
        }
        if (challengeResp.statusCode in 300..399) {
            return HiLinkAuthOutcome.Failure(
                reason = challengeResp.redirectDiagnosis
                    ?: "HTTP ${challengeResp.statusCode} при challenge_login -> ${challengeResp.redirectLocation ?: "—"}",
                errorCode = challengeResp.statusCode?.toString(),
                isHttp307 = true,
                redirectLocation = challengeResp.redirectLocation
            )
        }
        if (challengeResp.statusCode == 404) {
            return HiLinkAuthOutcome.Failure(
                reason = "Эндпоинт /api/user/challenge_login не поддерживается (HTTP 404)",
                errorCode = "404",
                isMissingApi = true,
                isUnsupportedProtocol = true
            )
        }

        val challengeFields = when (val parsed = HuaweiXmlCodec.parseFlatFieldsStrict(challengeResp.body)) {
            is XmlParseResult.Success -> parsed.value
            is XmlParseResult.Malformed -> {
                return HiLinkAuthOutcome.Failure(
                    reason = "Некорректный XML в ответе challenge_login: ${parsed.reason}",
                    isXmlParseError = true,
                    isChallengeResponseError = true
                )
            }
        }

        val challengeErr = challengeResp.apiError
            ?: HuaweiErrorMapper.fromXmlOrJsonResponse(null, challengeFields)
        if (challengeErr != null) {
            return challengeErr.toAuthFailure()
        }

        val serverNonce = challengeFields["servernonce"]
        val saltHex = challengeFields["salt"]
        val iterations = challengeFields["iterations"]?.toIntOrNull()

        val validation = HuaweiScramSha256.validateChallengeParameters(
            saltHex = saltHex,
            iterations = iterations,
            firstNonce = firstNonce,
            serverNonce = serverNonce
        )
        if (validation is ScramValidationResult.Invalid) {
            return HiLinkAuthOutcome.Failure(
                reason = validation.reason,
                isChallengeResponseError = true
            )
        }

        val proofResult = try {
            HuaweiScramSha256.computeProof(
                password = password,
                saltHex = saltHex!!,
                iterations = iterations!!,
                firstNonce = firstNonce,
                serverNonce = serverNonce!!
            )
        } catch (e: Exception) {
            return HiLinkAuthOutcome.Failure(
                reason = e.localizedMessage ?: "Ошибка расчёта SCRAM proof",
                isUnsupportedProtocol = true
            )
        }

        return try {
            var csrf2 = sessionManager.popOrPeekCsrfToken()
            if (csrf2 == null && refreshTokensInternal(baseUrl, profile)) {
                csrf2 = sessionManager.popOrPeekCsrfToken()
            }
            val authXml = HuaweiXmlCodec.buildRequestXml(
                linkedMapOf(
                    "clientproof" to proofResult.clientProofHex,
                    "finalnonce" to serverNonce
                )
            )
            var authResp = executePostXml("$baseUrl/api/user/authentication_login", authXml, csrf2 ?: csrf1)
            // 125003 means the CSRF token was stale or absent: refresh the session once and
            // repeat the very same request once. A second 125003 is reported, not retried.
            if (authResp.apiError?.isCsrfError == true && refreshTokensInternal(baseUrl, profile)) {
                authResp = executePostXml(
                    "$baseUrl/api/user/authentication_login",
                    authXml,
                    sessionManager.popOrPeekCsrfToken()
                )
            }
            if (!authResp.reachable) {
                return HiLinkAuthOutcome.Failure(
                    reason = authResp.errorMessage ?: "Ошибка соединения при authentication_login",
                    isNetworkError = true
                )
            }
            if (authResp.statusCode in 300..399) {
                return HiLinkAuthOutcome.Failure(
                    reason = authResp.redirectDiagnosis
                        ?: "HTTP ${authResp.statusCode} при authentication_login -> ${authResp.redirectLocation ?: "—"}",
                    errorCode = authResp.statusCode?.toString(),
                    isHttp307 = true,
                    redirectLocation = authResp.redirectLocation
                )
            }
            if (authResp.statusCode !in 200..299) {
                return HiLinkAuthOutcome.Failure(
                    reason = "Роутер отклонил authentication_login (HTTP ${authResp.statusCode})",
                    errorCode = authResp.statusCode?.toString()
                )
            }

            val authFields = when (val parsed = HuaweiXmlCodec.parseFlatFieldsStrict(authResp.body)) {
                is XmlParseResult.Success -> parsed.value
                is XmlParseResult.Malformed -> {
                    return HiLinkAuthOutcome.Failure(
                        reason = "Некорректный XML в ответе authentication_login: ${parsed.reason}",
                        isXmlParseError = true,
                        isChallengeResponseError = true
                    )
                }
            }

            val authErr = authResp.apiError
                ?: HuaweiErrorMapper.fromXmlOrJsonResponse(null, authFields)
            if (authErr != null) {
                return authErr.toAuthFailure()
            }

            val errCodeInt = authFields["errorCode"]?.toIntOrNull()
            val verification = HuaweiRsaVerifier.verifyServerAuthResponse(
                errorCode = errCodeInt,
                serverSignature = authFields["serversignature"],
                expectedServerSignature = proofResult.expectedServerSignatureHex,
                rsaPubKeySignature = authFields["rsapubkeysignature"],
                rsaNHex = authFields["rsan"],
                rsaEHex = authFields["rsae"],
                serverKeyBytes = proofResult.serverKeyBytes,
                firstNonce = firstNonce,
                serverNonce = serverNonce
            )

            when (verification) {
                is ScramServerVerificationResult.Failed -> {
                    val code = verification.errorCode
                    val mapped = code?.let { HuaweiErrorMapper.fromCode(it) }
                    HiLinkAuthOutcome.Failure(
                        reason = verification.reason,
                        errorCode = code,
                        isWrongCredentials = mapped?.isWrongCredentials == true,
                        isLockedOut = mapped?.isLockedOut == true,
                        isCsrfError = mapped?.isCsrfError == true,
                        isSessionIdError = mapped?.isSessionIdError == true,
                        isChallengeResponseError = mapped == null,
                        remainingAttempts = authFields["count"]?.toIntOrNull(),
                        waitTimeSeconds = authFields["waitTime"]?.toIntOrNull()
                    )
                }
                is ScramServerVerificationResult.Verified -> {
                    sessionManager.setVerifiedRsaPublicKey(verification.rsaPublicKey)
                    val notes = profile.notes.toMutableList()
                    if (!verification.serverNonceMatchesPrefix) {
                        notes.add("Примечание безопасности: servernonce не начинается с firstnonce")
                    }
                    if (!verification.rsaPubKeySignatureVerified) {
                        notes.add("Диагностика: rsapubkeysignature не совпала ни с одним порядком HMAC (вход разрешён)")
                    }
                    HiLinkAuthOutcome.Success(
                        baseUrl = baseUrl,
                        profile = profile.copy(
                            provenance = ProvenanceTag.CONFIRMED_ON_ROUTER,
                            notes = notes.distinct()
                        ),
                        stateVerified = true
                    )
                }
            }
        } finally {
            proofResult.clearServerKey()
        }
    }

    private suspend fun performMbbLegacyLogin(
        baseUrl: String,
        username: String,
        password: String,
        passwordType: Int,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        var csrfToken = sessionManager.popOrPeekCsrfToken().orEmpty()
        if (csrfToken.isEmpty() && profile.tokenEndpoint != null) {
            return HiLinkAuthOutcome.Failure(
                reason = "Ошибка CSRF: не удалось получить токен из /api/webserver/SesTokInfo",
                errorCode = "125003"
            )
        }

        val normalizedType = if (passwordType == 4) 4 else 3
        // type 4 mixes the CSRF token into the hash, so the body must be rebuilt whenever the
        // token is refreshed.
        fun buildLoginXml(token: String): String {
            val encodedPassword = if (normalizedType == 4) {
                HuaweiCryptoUtils.encodePasswordType4(username, password, token)
            } else {
                HuaweiCryptoUtils.encodePasswordType3(password)
            }
            return HuaweiXmlCodec.buildRequestXml(
                linkedMapOf(
                    "Username" to username,
                    "password_type" to normalizedType.toString(),
                    "Password" to encodedPassword
                )
            )
        }

        var resp = executePostXml("$baseUrl/api/user/login", buildLoginXml(csrfToken), csrfToken.ifEmpty { null })
        if (resp.apiError?.isCsrfError == true && refreshTokensInternal(baseUrl, profile)) {
            val refreshedToken = sessionManager.popOrPeekCsrfToken().orEmpty()
            if (refreshedToken.isNotEmpty()) {
                csrfToken = refreshedToken
                resp = executePostXml("$baseUrl/api/user/login", buildLoginXml(csrfToken), csrfToken)
            }
        }
        if (!resp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = resp.errorMessage ?: "Ошибка соединения при попытке входа",
                isNetworkError = true
            )
        }
        if (resp.statusCode == 404) {
            return HiLinkAuthOutcome.Failure(
                reason = "Эндпоинт /api/user/login не поддерживается устройством (HTTP 404)",
                errorCode = "404",
                isMissingApi = true
            )
        }
        if (resp.apiError != null) {
            return resp.apiError.toAuthFailure()
        }
        if (resp.statusCode !in 200..299) {
            return HiLinkAuthOutcome.Failure(
                reason = "Роутер отклонил запрос входа (HTTP ${resp.statusCode})",
                errorCode = resp.statusCode?.toString()
            )
        }

        // Never assume HTTP 200 alone means success; verify XML payload or state-login
        val bodyTrimmed = resp.body?.trim().orEmpty()
        if (bodyTrimmed.isNotEmpty() && !bodyTrimmed.contains("OK", ignoreCase = true)) {
            val fields = HuaweiXmlCodec.parseFlatFields(bodyTrimmed)
            val err = HuaweiErrorMapper.fromXmlOrJsonResponse(null, fields)
            if (err != null) return err.toAuthFailure()
        }

        val verifyState = getLoginStateInternal(baseUrl)
        val verified = when {
            !verifyState.reachable -> false
            verifyState.apiError?.isUnsupportedApi == true -> true
            verifyState.stateCode == null -> true
            verifyState.isLoggedIn -> true
            else -> {
                return HiLinkAuthOutcome.Failure(
                    reason = "Роутер вернул HTTP ${resp.statusCode}, но state-login остался ${verifyState.stateCode} (вход не подтверждён)"
                )
            }
        }

        return HiLinkAuthOutcome.Success(
            baseUrl = baseUrl,
            profile = profile.copy(provenance = ProvenanceTag.CONFIRMED_ON_ROUTER),
            stateVerified = verified
        )
    }

    private suspend fun performHomeScramLogin(
        baseUrl: String,
        username: String,
        password: String,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        val firstNonce = HuaweiScramSha256.generateFirstNonce()
        val noncePayload = HuaweiJsonCodec.toJson(
            linkedMapOf(
                "username" to username,
                "firstnonce" to firstNonce
            )
        )
        val nonceResp = executePostJson("$baseUrl/api/system/user_login_nonce", noncePayload)
        if (!nonceResp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = nonceResp.errorMessage ?: "Ошибка соединения при user_login_nonce",
                isNetworkError = true
            )
        }
        if (nonceResp.statusCode == 404) {
            return HiLinkAuthOutcome.Failure(
                reason = "Эндпоинт /api/system/user_login_nonce отсутствует (HTTP 404)",
                errorCode = "404",
                isMissingApi = true
            )
        }
        if (nonceResp.apiError != null) return nonceResp.apiError.toAuthFailure()

        val nonceObj = when (val parsed = HuaweiJsonCodec.parseObjectStrict(nonceResp.body)) {
            is JsonParseResult.Success -> parsed.value
            is JsonParseResult.Malformed -> {
                return HiLinkAuthOutcome.Failure(
                    reason = "Некорректный JSON в ответе user_login_nonce: ${parsed.reason}",
                    isUnsupportedProtocol = true
                )
            }
        }
        val nonceFields = HuaweiJsonCodec.parseFlatFields(nonceResp.body)
        val serverNonce = nonceFields["servernonce"]
        val saltHex = nonceFields["salt"]
        val iterations = nonceFields["iterations"]?.toIntOrNull()
        val validation = HuaweiScramSha256.validateChallengeParameters(saltHex, iterations, firstNonce, serverNonce)
        if (validation is ScramValidationResult.Invalid) {
            return HiLinkAuthOutcome.Failure(reason = validation.reason, isUnsupportedProtocol = true)
        }

        val proofResult = HuaweiScramSha256.computeProof(
            password = password,
            saltHex = saltHex!!,
            iterations = iterations!!,
            firstNonce = firstNonce,
            serverNonce = serverNonce!!
        )

        return try {
            val proofPayload = HuaweiJsonCodec.toJson(
                linkedMapOf(
                    "clientproof" to proofResult.clientProofHex,
                    "finalnonce" to serverNonce
                )
            )
            val proofResp = executePostJson("$baseUrl/api/system/user_login_proof", proofPayload)
            if (!proofResp.reachable) {
                return HiLinkAuthOutcome.Failure(
                    reason = proofResp.errorMessage ?: "Ошибка соединения при user_login_proof",
                    isNetworkError = true
                )
            }
            if (proofResp.apiError != null) return proofResp.apiError.toAuthFailure()
            if (proofResp.statusCode !in 200..299) {
                return HiLinkAuthOutcome.Failure(
                    reason = "Роутер отклонил user_login_proof (HTTP ${proofResp.statusCode})",
                    errorCode = proofResp.statusCode?.toString()
                )
            }

            if (HuaweiJsonCodec.parseObjectStrict(proofResp.body) is JsonParseResult.Malformed) {
                return HiLinkAuthOutcome.Failure(
                    reason = "Некорректный JSON в ответе user_login_proof",
                    isUnsupportedProtocol = true
                )
            }
            val proofFields = HuaweiJsonCodec.parseFlatFields(proofResp.body)
            val err = HuaweiErrorMapper.fromXmlOrJsonResponse(null, proofFields)
            if (err != null) return err.toAuthFailure()

            val verification = HuaweiRsaVerifier.verifyServerAuthResponse(
                errorCode = (proofFields["errorCode"] ?: proofFields["errcode"])?.toIntOrNull(),
                serverSignature = proofFields["serversignature"],
                expectedServerSignature = proofResult.expectedServerSignatureHex,
                rsaPubKeySignature = proofFields["rsapubkeysignature"],
                rsaNHex = proofFields["rsan"],
                rsaEHex = proofFields["rsae"],
                serverKeyBytes = proofResult.serverKeyBytes,
                firstNonce = firstNonce,
                serverNonce = serverNonce
            )

            when (verification) {
                is ScramServerVerificationResult.Failed -> HiLinkAuthOutcome.Failure(
                    reason = verification.reason,
                    errorCode = verification.errorCode,
                    remainingAttempts = proofFields["count"]?.toIntOrNull(),
                    waitTimeSeconds = proofFields["waitTime"]?.toIntOrNull()
                )
                is ScramServerVerificationResult.Verified -> {
                    sessionManager.setVerifiedRsaPublicKey(verification.rsaPublicKey)
                    HiLinkAuthOutcome.Success(
                        baseUrl = baseUrl,
                        profile = profile.copy(provenance = ProvenanceTag.CONFIRMED_ON_ROUTER),
                        stateVerified = true
                    )
                }
            }
        } finally {
            proofResult.clearServerKey()
        }
    }

    private fun HuaweiApiError.toAuthFailure(): HiLinkAuthOutcome.Failure = HiLinkAuthOutcome.Failure(
        reason = userMessage,
        errorCode = code,
        isWrongCredentials = isWrongCredentials,
        isLockedOut = isLockedOut,
        remainingAttempts = remainingAttempts,
        waitTimeSeconds = waitTimeSeconds,
        isUnsupportedProtocol = isUnsupportedApi,
        isCsrfError = isCsrfError,
        isSessionIdError = isSessionIdError
    )

    private fun refreshTokensInternal(baseUrl: String, profile: WebUiAuthProfile?): Boolean {
        var sesTok = executeGet("$baseUrl/api/webserver/SesTokInfo", includeSession = true)
        if (sesTok.statusCode in 300..399) {
            val redirectTarget = resolveRedirectOnSameHost(baseUrl, sesTok.url, sesTok.redirectLocation)
                ?: "$baseUrl/html/index.html"
            executeGet(redirectTarget, includeSession = true)
            sesTok = executeGet("$baseUrl/api/webserver/SesTokInfo", includeSession = true)
        }
        if (sesTok.isSuccessfulPayload) {
            applyTokenPayload(sesTok.body)
            if (sessionManager.peekCsrfToken() != null) return true
        }
        val tok = executeGet("$baseUrl/api/webserver/token", includeSession = true)
        if (tok.isSuccessfulPayload) {
            applyTokenPayload(tok.body)
            if (sessionManager.peekCsrfToken() != null) return true
        }
        val indexHtml = executeGet("$baseUrl/html/index.html", includeSession = true)
        if (indexHtml.reachable && !indexHtml.body.isNullOrBlank()) {
            val meta = extractMetaCsrfToken(indexHtml.body)
            if (!meta.isNullOrBlank()) {
                sessionManager.pushCsrfToken(meta)
                return true
            }
        }
        val homeHtml = executeGet("$baseUrl/html/home.html", includeSession = true)
        if (homeHtml.reachable && !homeHtml.body.isNullOrBlank()) {
            val meta = extractMetaCsrfToken(homeHtml.body)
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
        if (resp.statusCode in 300..399) {
            return LoginStateInfo(
                reachable = true,
                statusCode = resp.statusCode,
                redirectLocation = resp.redirectLocation,
                redirectDiagnosis = resp.redirectDiagnosis
            )
        }
        if (resp.statusCode == 404) {
            return LoginStateInfo(
                reachable = true,
                statusCode = 404,
                apiError = HuaweiErrorMapper.fromCode("100002", "HTTP 404")
            )
        }
        if (resp.apiError != null) {
            return LoginStateInfo(
                reachable = true,
                statusCode = resp.statusCode,
                apiError = resp.apiError,
                rawBody = resp.body
            )
        }
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return LoginStateInfo(
            reachable = true,
            statusCode = resp.statusCode,
            stateCode = (fields["State"] ?: fields["state"])?.toIntOrNull(),
            username = fields["Username"] ?: fields["userName"] ?: fields["username"],
            passwordType = fields["password_type"]?.toIntOrNull(),
            externPasswordType = fields["extern_password_type"]?.toIntOrNull(),
            firstLogin = fields["firstLogin"]?.toIntOrNull(),
            rsaPaddingType = fields["rsapadingtype"]?.toIntOrNull(),
            wifiPwdSameWithWebPwd = fields["wifipwdsamewithwebpwd"]?.toIntOrNull(),
            rawBody = resp.body
        )
    }

    /**
     * Verifies the administrator session with the same endpoint the WebUI polls.
     * Returns `true` only when the router answered and still reported `State=0`.
     *
     * A network failure is **not** an active session: it is reported as `false`, so callers
     * distinguish "router unreachable" from "session expired" instead of pretending the
     * session survived. Re-login is still driven only by a real auth error, never by this probe.
     */
    fun isSessionActive(baseUrl: String): Boolean {
        val resp = executeGet(
            url = "${normalizeBaseUrl(baseUrl)}/api/user/state-login",
            includeSession = true,
            updateSession = false,
            timeoutMs = 4_000L
        )
        if (!resp.reachable) return false
        if (resp.statusCode !in 200..299) return false
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val state = (fields["State"] ?: fields["state"])?.trim()?.toIntOrNull()
        return state == 0
    }

    private fun executeGet(
        url: String,
        includeSession: Boolean,
        maxBytes: Int = DEFAULT_MAX_BYTES,
        updateSession: Boolean = true,
        timeoutMs: Long? = null
    ): HiLinkHttpResponse {
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Connection", "close")
            .header("Accept", "application/xml, text/xml, application/json, text/html, */*")

        if (url.contains("/api/", ignoreCase = true)) {
            builder.header("X-Requested-With", "XMLHttpRequest")
        }
        if (includeSession) {
            sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
            // WebUI public.js attaches __RequestVerificationToken only to POST requests; GETs are
            // authorised by the SessionID cookie alone. Replaying a rotated token on a GET made
            // E5576-class firmware answer 100003 for endpoints that work with the cookie only.
        }
        return executeRequest(builder.build(), maxBytes, updateSession, timeoutMs)
    }

    private suspend fun executePostXml(
        url: String,
        xmlBody: String,
        csrfToken: String?
    ): HiLinkHttpResponse {
        // Content-Type confirmed in DEX (lib.d.a): text/plain;charset=UTF-8
        val mediaType = "text/plain; charset=UTF-8".toMediaType()
        val baseUrl = Regex("^https?://[^/]+").find(url)?.value ?: url.substringBefore("/api").trimEnd('/')

        fun buildRequest(token: String?): Request {
            val builder = Request.Builder()
                .url(url)
                .post(xmlBody.toRequestBody(mediaType))
                .header("User-Agent", USER_AGENT)
                .header("Connection", "close")
                .header("Accept", "application/xml, text/xml, */*")
                .header("X-Requested-With", "XMLHttpRequest")
            sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
            if (!token.isNullOrBlank()) {
                builder.header("__RequestVerificationToken", token)
            }
            return builder.build()
        }

        val first = executeRequest(buildRequest(csrfToken), 131_072, updateSession = true)
        return csrfRetry(baseUrl, first) { token ->
            executeRequest(buildRequest(token ?: csrfToken), 131_072, updateSession = true)
        }
    }

    private suspend fun executePostJson(
        url: String,
        jsonBody: String
    ): HiLinkHttpResponse {
        val mediaType = "application/json; charset=UTF-8".toMediaType()
        val baseUrl = Regex("^https?://[^/]+").find(url)?.value ?: url.substringBefore("/api").trimEnd('/')

        fun buildRequest(token: String?): Request {
            val builder = Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody(mediaType))
                .header("User-Agent", USER_AGENT)
                .header("Connection", "close")
                .header("Accept", "application/json, */*")
                .header("X-Requested-With", "XMLHttpRequest")
            sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
            if (!token.isNullOrBlank()) {
                builder.header("__RequestVerificationToken", token)
            } else {
                sessionManager.peekCsrfToken()?.let { builder.header("__RequestVerificationToken", it) }
            }
            return builder.build()
        }

        val first = executeRequest(buildRequest(null), 131_072, updateSession = true)
        return csrfRetry(baseUrl, first) { token ->
            executeRequest(buildRequest(token), 131_072, updateSession = true)
        }
    }

    /**
     * Runs [retry] at most once when [first] is a CSRF error (125001/125003): refreshes
     * SesTokInfo tokens first and passes the refreshed token to [retry]. Returns [first]
     * unchanged when the error is not CSRF-related or the refresh fails, so callers never
     * loop. At most one retry is ever performed.
     */
    private suspend fun csrfRetry(
        baseUrl: String,
        first: HiLinkHttpResponse,
        retry: suspend (String?) -> HiLinkHttpResponse
    ): HiLinkHttpResponse {
        if (first.apiError?.isCsrfError != true) return first
        if (!refreshTokensInternal(baseUrl, sessionManager.sessionInfo.value.authProfile)) return first
        return retry(sessionManager.popOrPeekCsrfToken())
    }

    private fun executeRequest(
        request: Request,
        maxBytes: Int,
        updateSession: Boolean,
        timeoutMs: Long? = null
    ): HiLinkHttpResponse {
        val startNs = System.nanoTime()
        val hadCookieBefore = !request.header("Cookie").isNullOrBlank()
        val hadCsrfBefore = !request.header("__RequestVerificationToken").isNullOrBlank()
        return try {
            clientFor(timeoutMs).newCall(request).execute().use { response ->
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                val setCookies = response.headers("Set-Cookie")
                // HiLink rotates CSRF tokens in FIFO order through `…Tokenone` and `…TokenTwo`:
                // enqueue both in arrival order so the oldest token is used for the next request.
                val tokenHeaders = mutableListOf<String>()
                response.header("__RequestVerificationTokenone")?.let { tokenHeaders.add(it) }
                response.header("__RequestVerificationTokenTwo")?.let { tokenHeaders.add(it) }
                if (tokenHeaders.isEmpty()) {
                    response.header("__RequestVerificationToken")?.let { tokenHeaders.add(it) }
                }
                val tokenHeader = tokenHeaders.firstOrNull()

                if (updateSession) {
                    if (setCookies.isNotEmpty()) {
                        sessionManager.updateFromSetCookieHeaders(setCookies)
                    }
                    sessionManager.acceptResponseCsrfTokens(tokenHeaders)
                }

                val headers = response.headers.names().flatMap { name ->
                    response.headers.values(name).map { value -> HttpHeaderEntry(name, value) }
                }
                val location = response.header("Location")
                val resolvedFinal = if (response.code in 300..399 && !location.isNullOrBlank()) {
                    request.url.resolve(location)?.toString() ?: location
                } else {
                    response.request.url.toString()
                }
                val redirectDiag = if (response.code in 300..399) {
                    buildHttpRedirectDiagnosis(
                        originalUrl = request.url.toString(),
                        statusCode = response.code,
                        location = location,
                        resolvedUrl = resolvedFinal,
                        hadCookieBefore = hadCookieBefore,
                        hadCsrfBefore = hadCsrfBefore,
                        receivedSetCookie = setCookies.isNotEmpty(),
                        receivedTokenHeader = !tokenHeader.isNullOrBlank()
                    )
                } else null

                val limited = readLimitedBody(response, maxBytes)
                val body = limited.text
                val apiErr = HuaweiPayloadParser.extractApiError(body)

                HiLinkHttpResponse(
                    url = request.url.toString(),
                    reachable = true,
                    statusCode = response.code,
                    body = body,
                    headers = headers,
                    finalUrl = resolvedFinal,
                    redirectLocation = location,
                    redirectDiagnosis = redirectDiag,
                    cookiesPreserved = if (response.code in 300..399) {
                        hadCookieBefore || setCookies.isNotEmpty()
                    } else null,
                    csrfPreserved = if (response.code in 300..399) {
                        hadCsrfBefore || !tokenHeader.isNullOrBlank()
                    } else null,
                    latencyMs = latencyMs,
                    apiError = apiErr,
                    bytesRead = limited.bytesRead,
                    contentLength = limited.declaredLength,
                    truncated = limited.truncated,
                    charsetName = limited.charsetName,
                    readError = limited.readError
                )
            }
        } catch (e: Exception) {
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
            val (errType, errMsg) = HuaweiErrorMapper.classifyException(e)
            HiLinkHttpResponse(
                url = request.url.toString(),
                reachable = false,
                latencyMs = latencyMs,
                errorType = errType,
                errorMessage = errMsg,
                timedOut = e is java.net.SocketTimeoutException || e is java.io.InterruptedIOException
            )
        }
    }

    /** Cached per-timeout OkHttp clients so a short probe timeout never changes the global one. */
    private fun clientFor(timeoutMs: Long?): OkHttpClient {
        if (timeoutMs == null) return httpClient
        return timeoutClients.getOrPut(timeoutMs) {
            httpClient.newBuilder()
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .connectTimeout(minOf(timeoutMs, 4_000L), TimeUnit.MILLISECONDS)
                .build()
        }
    }

    private fun resolveRedirectOnSameHost(baseUrl: String, requestUrl: String, location: String?): String? {
        if (location.isNullOrBlank()) return null
        return try {
            val req = okhttp3.Request.Builder().url(requestUrl).build().url
            val resolved = req.resolve(location) ?: return null
            val base = okhttp3.Request.Builder().url(baseUrl).build().url
            if (resolved.host.equals(base.host, ignoreCase = true) && resolved.port == base.port) {
                resolved.toString()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildHttpRedirectDiagnosis(
        originalUrl: String,
        statusCode: Int,
        location: String?,
        resolvedUrl: String,
        hadCookieBefore: Boolean,
        hadCsrfBefore: Boolean,
        receivedSetCookie: Boolean,
        receivedTokenHeader: Boolean
    ): String {
        val reasons = mutableListOf<String>()
        val targetLower = (location ?: resolvedUrl).lowercase()
        when {
            targetLower.contains("index.html") || targetLower.contains("home.html") ->
                reasons.add("роутер перенаправляет на стартовую страницу WebUI (отсутствует/истекла SessionID cookie или требуется инициализация через /html/index.html)")
            targetLower.contains("quicksetup") || targetLower.contains("guide") ->
                reasons.add("роутер перенаправляет на мастер первоначальной настройки")
            originalUrl.startsWith("http://") && resolvedUrl.startsWith("https://") ->
                reasons.add("переключение схемы HTTP -> HTTPS")
            else ->
                reasons.add("перенаправление на другой маршрут (проверьте путь и IP роутера)")
        }
        val cookieNote = when {
            receivedSetCookie -> "Set-Cookie получен"
            hadCookieBefore -> "Cookie отправлялась (без нового Set-Cookie)"
            else -> "SessionID cookie не передавалась"
        }
        val csrfNote = when {
            receivedTokenHeader -> "CSRF обновлён"
            hadCsrfBefore -> "CSRF передавался"
            else -> "CSRF отсутствовал"
        }
        return "HTTP $statusCode ($originalUrl -> ${location ?: resolvedUrl}): ${reasons.joinToString("; ")} • $cookieNote • $csrfNote"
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

    /**
     * Collects every distinct `csrf_token` meta value. HiLink pages can contain more than one
     * meta tag and the first one is not necessarily the active token, so ambiguity is not
     * resolved by guessing: TokInfo from SesTokInfo stays authoritative.
     */
    private fun extractMetaCsrfTokens(html: String): List<String> {
        val regex1 = Regex("<meta[^>]+name=[\"']csrf_token[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        val regex2 = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+name=[\"']csrf_token[\"']", RegexOption.IGNORE_CASE)
        return (regex1.findAll(html).mapNotNull { it.groupValues.getOrNull(1) } +
            regex2.findAll(html).mapNotNull { it.groupValues.getOrNull(1) })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
    }

    /** Latest document token: the second meta tag is the one re-rendered after login. */
    private fun extractMetaCsrfToken(html: String): String? = extractMetaCsrfTokens(html).lastOrNull()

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

    private data class LimitedBody(
        val text: String?,
        val bytesRead: Int,
        val truncated: Boolean,
        val declaredLength: Long?,
        val charsetName: String,
        val readError: String? = null
    )

    /**
     * Reads at most [maxBytes] bytes, keeping partial data when a read fails, and reports the
     * declared length, the real byte count and whether the body was truncated. Text is decoded
     * with the charset from `Content-Type` (or the XML declaration) instead of assuming UTF-8.
     */
    private fun readLimitedBody(response: okhttp3.Response, maxBytes: Int): LimitedBody {
        val declared = response.header("Content-Length")?.trim()?.toLongOrNull()
            ?: response.body?.contentLength()?.takeIf { it >= 0 }
        val responseCharset = responseCharset(response.header("Content-Type"))
        val input = response.body?.byteStream()
        if (input == null) {
            return LimitedBody(null, 0, false, declared, responseCharset, "Пустой поток ответа")
        }
        val out = java.io.ByteArrayOutputStream()
        var truncated = false
        var readError: String? = null
        try {
            val buffer = ByteArray(8192)
            while (true) {
                val want = minOf(buffer.size, maxBytes - out.size())
                if (want <= 0) {
                    // Cap reached: probe one extra byte so truncation is never silently assumed.
                    truncated = input.read() != -1
                    break
                }
                val read = input.read(buffer, 0, want)
                if (read == -1) break
                out.write(buffer, 0, read)
            }
        } catch (e: IOException) {
            readError = "Ошибка чтения ответа: ${e.message ?: e::class.java.simpleName}"
        } finally {
            runCatching { input.close() }
        }
        val bytes = out.toByteArray()
        if (declared != null && declared > bytes.size && readError == null && !truncated) {
            // The stream ended before the declared length: keep the partial body and say so.
            readError = "Прочитано ${bytes.size} Б из заявленных $declared Б: ответ оборван"
            truncated = true
        }
        val charset = responseCharset.takeIf { it != "UTF-8" } ?: sniffXmlCharset(bytes)
        return LimitedBody(
            text = if (bytes.isEmpty() && readError != null && !truncated) null else decode(bytes, charset),
            bytesRead = bytes.size,
            truncated = truncated,
            declaredLength = declared,
            charsetName = charset,
            readError = readError
        )
    }

    private fun decode(bytes: ByteArray, charsetName: String): String =
        runCatching { String(bytes, java.nio.charset.Charset.forName(charsetName)) }
            .getOrElse { String(bytes, Charsets.UTF_8) }

    private fun responseCharset(contentType: String?): String {
        val parsed = contentType?.let { runCatching { it.toMediaTypeOrNull() }.getOrNull() }
        return (parsed?.charset() ?: Charsets.UTF_8).name()
    }

    /** Detects `encoding="…"` in an XML declaration when the header carries no charset. */
    private fun sniffXmlCharset(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "UTF-8"
        val head = String(bytes, 0, minOf(bytes.size, 200), Charsets.ISO_8859_1)
        val match = Regex("encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)\"'").find(head) ?: return "UTF-8"
        val candidate = match.groupValues[1]
        return runCatching { java.nio.charset.Charset.forName(candidate).name() }.getOrDefault("UTF-8")
    }

    companion object {
        // Confirmed in DEX (lib.d.a)
        private const val USER_AGENT = "MobileControl"

        /** Default read cap for ordinary screens; the research scanner passes up to 2 MB. */
        const val DEFAULT_MAX_BYTES = 131_072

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
