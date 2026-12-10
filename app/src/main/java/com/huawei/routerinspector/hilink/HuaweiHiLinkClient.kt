package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.HttpHeaderEntry
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.WebUiAuthProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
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
    val contentLength: Long? = null,
    val truncated: Boolean = false,
    val bytesRead: Int = 0,
    val readError: String? = null,
    val timedOut: Boolean = false,
    val endpointUnsupported: Boolean = false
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
        val metaCsrf = extractMetaCsrfToken(htmlBody)
        if (!metaCsrf.isNullOrBlank()) {
            sessionManager.pushCsrfToken(metaCsrf)
            notes.add("В HTML обнаружен <meta name=\"csrf_token\">")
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

    fun encryptWithVerifiedRsa(plainText: String): String? {
        val pubKey = sessionManager.getVerifiedRsaPublicKey() ?: return null
        return HuaweiRsaVerifier.encryptPkcs1Hex(pubKey, plainText)
    }

    suspend fun authorizedGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): HiLinkHttpResponse = authorizedGetInternal(
        baseUrl = baseUrl,
        path = path,
        reloginProvider = reloginProvider,
        timeoutMs = null,
        maxBytes = DEFAULT_MAX_BODY_BYTES
    )

    suspend fun authorizedGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)? = null,
        readTimeoutSeconds: Long
    ): HiLinkHttpResponse = authorizedGetInternal(
        baseUrl = baseUrl,
        path = path,
        reloginProvider = reloginProvider,
        timeoutMs = TimeUnit.SECONDS.toMillis(readTimeoutSeconds),
        maxBytes = DEFAULT_MAX_BODY_BYTES
    )

    suspend fun authorizedGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)? = null,
        timeoutMs: Long?,
        maxBytes: Int = DEFAULT_MAX_BODY_BYTES
    ): HiLinkHttpResponse = authorizedGetInternal(
        baseUrl = baseUrl,
        path = path,
        reloginProvider = reloginProvider,
        timeoutMs = timeoutMs,
        maxBytes = maxBytes
    )

    suspend fun authorizedGet(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)? = null,
        maxBytes: Int
    ): HiLinkHttpResponse = authorizedGetInternal(
        baseUrl = baseUrl,
        path = path,
        reloginProvider = reloginProvider,
        timeoutMs = null,
        maxBytes = maxBytes
    )

    private suspend fun authorizedGetInternal(
        baseUrl: String,
        path: String,
        reloginProvider: (suspend () -> Boolean)?,
        timeoutMs: Long?,
        maxBytes: Int
    ): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val url = resolvePathUrl(cleanBase, path)
        val firstResp = sessionManager.withSessionLock {
            executeGet(
                url = url,
                includeSession = true,
                maxBytes = maxBytes,
                timeoutMs = timeoutMs
            )
        }

        // On Huawei E5576-322, 100003 with an active session means the endpoint is not
        // published on this firmware (equivalent to 404), whereas 100003 with an expired
        // session still indicates authentication is required.
        if (firstResp.apiError?.code == "100003") {
            val loginState = sessionManager.withSessionLock {
                getLoginStateInternal(cleanBase)
            }
            if (loginState.reachable && loginState.isLoggedIn) {
                return@withContext firstResp.copy(endpointUnsupported = true)
            }
            if (reloginProvider != null) {
                val relogged = reloginProvider.invoke()
                if (relogged) {
                    val retryResp = sessionManager.withSessionLock {
                        executeGet(
                            url = url,
                            includeSession = true,
                            maxBytes = maxBytes,
                            timeoutMs = timeoutMs
                        )
                    }
                    return@withContext if (retryResp.apiError?.code == "100003") {
                        retryResp.copy(endpointUnsupported = true)
                    } else {
                        retryResp
                    }
                }
            }
            return@withContext firstResp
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
                    executeGet(
                        url = url,
                        includeSession = true,
                        maxBytes = maxBytes,
                        timeoutMs = timeoutMs
                    )
                }
            }
        }
        firstResp
    }

    suspend fun authorizedPostXml(
        baseUrl: String,
        path: String,
        xmlBody: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): HiLinkHttpResponse = authorizedPostXmlInternal(baseUrl, path, xmlBody, reloginProvider, null)

    suspend fun authorizedPostXml(
        baseUrl: String,
        path: String,
        xmlBody: String,
        reloginProvider: (suspend () -> Boolean)? = null,
        readTimeoutSeconds: Long
    ): HiLinkHttpResponse = authorizedPostXmlInternal(baseUrl, path, xmlBody, reloginProvider, readTimeoutSeconds)

    /**
     * POST for endpoints that require the `;enp` content type.
     *
     * The XML body is encrypted with the router key from `/api/webserver/publickey`.
     * If the key is empty or invalid, the request falls back to a plain XML POST and the
     * reason is written to logcat with the `HiLink` tag.
     */
    suspend fun authorizedPostEncryptedXml(
        baseUrl: String,
        path: String,
        xmlBody: String,
        reloginProvider: (suspend () -> Boolean)? = null
    ): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val publicKey = sessionManager.withSessionLock {
            fetchEnpPublicKey(cleanBase)
        }
        val encryptedBody = publicKey?.let { HuaweiEnpCipher.encryptBlocksHex(it, xmlBody) }
        if (encryptedBody == null) {
            logWarning("publickey пустой или не разобран: $path отправлен обычным XML (без ;enp)")
            return@withContext authorizedPostXmlInternal(
                cleanBase, path, xmlBody, reloginProvider, readTimeoutSeconds = null
            )
        }
        authorizedPostXmlInternal(
            baseUrl = cleanBase,
            path = path,
            xmlBody = encryptedBody,
            reloginProvider = reloginProvider,
            readTimeoutSeconds = null,
            enp = true
        )
    }

    private fun fetchEnpPublicKey(baseUrl: String): java.security.interfaces.RSAPublicKey? {
        val resp = executeGet("$baseUrl/api/webserver/publickey", includeSession = true)
        if (!resp.isSuccessfulPayload) {
            logWarning("GET /api/webserver/publickey -> HTTP ${resp.statusCode ?: "—"} ${resp.errorMessage ?: ""}")
            return null
        }
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        val n = fields["encpubkeyn"]?.trim().orEmpty()
        val e = fields["encpubkeye"]?.trim().orEmpty()
        if (n.isEmpty() || e.isEmpty()) {
            logWarning("publickey ответ без encpubkeyn/encpubkeye")
            return null
        }
        return HuaweiRsaVerifier.buildRsaPublicKey(n, e)
    }

    private fun logWarning(message: String) {
        try {
            android.util.Log.w(LOG_TAG, message)
        } catch (_: Throwable) {
            // android.util.Log is stubbed in JVM unit tests.
        }
    }

    private suspend fun authorizedPostXmlInternal(
        baseUrl: String,
        path: String,
        xmlBody: String,
        reloginProvider: (suspend () -> Boolean)?,
        readTimeoutSeconds: Long?,
        enp: Boolean = false
    ): HiLinkHttpResponse = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val url = resolvePathUrl(cleanBase, path)

        var resp = sessionManager.withSessionLock {
            ensureMbbTokenBeforePost(cleanBase, sessionManager.sessionInfo.value.authProfile)
            val csrf = sessionManager.popOrPeekCsrfToken()
            executePostXml(url, xmlBody, csrf, readTimeoutSeconds, enp)
        }

        if (resp.apiError?.isCsrfError == true) {
            resp = sessionManager.withSessionLock {
                if (refreshTokensInternal(cleanBase, sessionManager.sessionInfo.value.authProfile)) {
                    val freshCsrf = sessionManager.popOrPeekCsrfToken()
                    executePostXml(url, xmlBody, freshCsrf, readTimeoutSeconds, enp)
                } else {
                    resp
                }
            }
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
                    ensureMbbTokenBeforePost(cleanBase, sessionManager.sessionInfo.value.authProfile)
                    val csrf = sessionManager.popOrPeekCsrfToken()
                    executePostXml(url, xmlBody, csrf, readTimeoutSeconds, enp)
                }
            }
        }
        resp
    }

    private fun ensureMbbTokenBeforePost(baseUrl: String, profile: WebUiAuthProfile) {
        if (!sessionManager.tokenManager.hasToken() || !sessionManager.hasActiveSessionMaterial()) {
            refreshTokensInternal(baseUrl, profile)
        }
    }

    private fun performMbbScramLogin(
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
            val csrf2 = sessionManager.popOrPeekCsrfToken() ?: csrf1
            val authXml = HuaweiXmlCodec.buildRequestXml(
                linkedMapOf(
                    "clientproof" to proofResult.clientProofHex,
                    "finalnonce" to serverNonce
                )
            )
            val authResp = executePostXml("$baseUrl/api/user/authentication_login", authXml, csrf2)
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

    private fun performMbbLegacyLogin(
        baseUrl: String,
        username: String,
        password: String,
        passwordType: Int,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        val csrfToken = sessionManager.popOrPeekCsrfToken().orEmpty()
        if (csrfToken.isEmpty() && profile.tokenEndpoint != null) {
            return HiLinkAuthOutcome.Failure(
                reason = "Ошибка CSRF: не удалось получить токен из /api/webserver/SesTokInfo",
                errorCode = "125003"
            )
        }

        val normalizedType = if (passwordType == 4) 4 else 3
        val encodedPassword = if (normalizedType == 4) {
            HuaweiCryptoUtils.encodePasswordType4(username, password, csrfToken)
        } else {
            HuaweiCryptoUtils.encodePasswordType3(password)
        }

        val requestXml = HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "Username" to username,
                "password_type" to normalizedType.toString(),
                "Password" to encodedPassword
            )
        )

        val resp = executePostXml("$baseUrl/api/user/login", requestXml, csrfToken.ifEmpty { null })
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

    private fun performHomeScramLogin(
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
        // Match the web client: a previously queued CSRF token is still usable if refresh endpoints fail.
        return sessionManager.peekCsrfToken() != null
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
            // Preserve both field spellings accepted by the archived web client.
            firstLogin = (fields["firstLogin"] ?: fields["FirstLogin"])?.toIntOrNull(),
            rsaPaddingType = (fields["rsapadingtype"] ?: fields["rsaPaddingType"])?.toIntOrNull(),
            wifiPwdSameWithWebPwd = fields["wifipwdsamewithwebpwd"]?.toIntOrNull(),
            rawBody = resp.body
        )
    }

    private fun executeGet(
        url: String,
        includeSession: Boolean,
        maxBytes: Int = DEFAULT_MAX_BODY_BYTES,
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
            // HiLink WebUI sends SessionID Cookie on GET, never __RequestVerificationToken.
            sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
        }
        return executeRequest(builder.build(), maxBytes, updateSession, timeoutMs)
    }

    private fun executePostXml(
        url: String,
        xmlBody: String,
        csrfToken: String?,
        readTimeoutSeconds: Long? = null,
        enp: Boolean = false
    ): HiLinkHttpResponse {
        // The XML body can hold the router password, so the target must be a local address.
        if (!LocalHostPolicy.mayReceiveCredentials(url)) return blockedNonLocalTarget(url)
        // Content-Type confirmed in DEX (lib.d.a): text/plain;charset=UTF-8
        // Encrypted endpoints expect `;enp` and a hex body of RSA blocks. OkHttp rejects
        // `;enp` as a media-type parameter, so the header is set explicitly.
        // OkHttp overwrites Content-Type from the body media type, and it rejects `;enp`
        // as a media type. For `;enp` the body has no media type and the header is set below.
        val mediaType = "text/plain; charset=UTF-8".toMediaType()
        val builder = Request.Builder()
            .url(url)
            .post(xmlBody.toRequestBody(if (enp) null else mediaType))
            .header("User-Agent", USER_AGENT)
            .header("Connection", "close")
            .header("Accept", "application/xml, text/xml, */*")
            .header("X-Requested-With", "XMLHttpRequest")

        if (enp) {
            builder.header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8;enp")
        }
        sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
        if (!csrfToken.isNullOrBlank()) {
            builder.header("__RequestVerificationToken", csrfToken)
        }
        return executeRequest(
            request = builder.build(),
            maxBytes = DEFAULT_MAX_BODY_BYTES,
            updateSession = true,
            timeoutMs = readTimeoutSeconds?.let { TimeUnit.SECONDS.toMillis(it) }
        )
    }

    private fun executePostJson(
        url: String,
        jsonBody: String
    ): HiLinkHttpResponse {
        // The JSON body can hold the router password, so the target must be a local address.
        if (!LocalHostPolicy.mayReceiveCredentials(url)) return blockedNonLocalTarget(url)
        val mediaType = "application/json; charset=UTF-8".toMediaType()
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(mediaType))
            .header("User-Agent", USER_AGENT)
            .header("Connection", "close")
            .header("Accept", "application/json, */*")
            .header("X-Requested-With", "XMLHttpRequest")

        sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
        sessionManager.peekCsrfToken()?.let { builder.header("__RequestVerificationToken", it) }
        return executeRequest(builder.build(), DEFAULT_MAX_BODY_BYTES, updateSession = true)
    }

    private fun executeRequest(
        request: Request,
        maxBytes: Int,
        updateSession: Boolean,
        timeoutMs: Long? = null
    ): HiLinkHttpResponse {
        // The session cookie and the CSRF token are credentials. They never leave the local
        // network, even when a caller passes an absolute URL from research data.
        val carriesSession = !request.header("Cookie").isNullOrBlank() ||
            !request.header("__RequestVerificationToken").isNullOrBlank()
        if (carriesSession && !LocalHostPolicy.mayReceiveCredentials(request.url.toString())) {
            return blockedNonLocalTarget(request.url.toString())
        }
        val startNs = System.nanoTime()
        val hadCookieBefore = !request.header("Cookie").isNullOrBlank()
        val hadCsrfBefore = !request.header("__RequestVerificationToken").isNullOrBlank() ||
            (updateSession && sessionManager.peekCsrfToken() != null)
        val clientToUse = if (timeoutMs != null) {
            val clampedTimeoutMs = timeoutMs.coerceAtLeast(100L)
            val callTimeoutMs = if (clampedTimeoutMs < 5_000L) {
                clampedTimeoutMs + 1_000L
            } else {
                clampedTimeoutMs + 5_000L
            }
            httpClient.newBuilder()
                .connectTimeout(clampedTimeoutMs.coerceAtMost(10_000L), TimeUnit.MILLISECONDS)
                .readTimeout(clampedTimeoutMs, TimeUnit.MILLISECONDS)
                .callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS)
                .build()
        } else {
            httpClient
        }
        return try {
            clientToUse.newCall(request).execute().use { response ->
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                val setCookies = response.headers("Set-Cookie")
                val tokenHeaders = buildList {
                    addAll(response.headers("__RequestVerificationTokenone"))
                    addAll(response.headers("__RequestVerificationTokenTwo"))
                    addAll(response.headers("__RequestVerificationToken"))
                }.map { it.trim() }.filter { it.isNotEmpty() }

                if (updateSession) {
                    if (setCookies.isNotEmpty()) {
                        sessionManager.updateFromSetCookieHeaders(setCookies)
                    }
                    if (tokenHeaders.isNotEmpty()) {
                        sessionManager.acceptResponseCsrfTokens(tokenHeaders)
                    }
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
                        receivedTokenHeader = tokenHeaders.isNotEmpty()
                    )
                } else null

                val declaredContentLength = response.body?.contentLength()?.takeIf { it >= 0L }
                    ?: response.header("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it >= 0L }
                val readResult = readLimitedBody(
                    stream = response.body?.byteStream(),
                    maxBytes = maxBytes,
                    declaredContentLength = declaredContentLength
                )
                val apiErr = HuaweiPayloadParser.extractApiError(readResult.body)

                HiLinkHttpResponse(
                    url = request.url.toString(),
                    reachable = true,
                    statusCode = response.code,
                    body = readResult.body,
                    headers = headers,
                    finalUrl = resolvedFinal,
                    redirectLocation = location,
                    redirectDiagnosis = redirectDiag,
                    cookiesPreserved = if (response.code in 300..399) {
                        hadCookieBefore || setCookies.isNotEmpty()
                    } else null,
                    csrfPreserved = if (response.code in 300..399) {
                        hadCsrfBefore || tokenHeaders.isNotEmpty()
                    } else null,
                    latencyMs = latencyMs,
                    apiError = apiErr,
                    contentLength = declaredContentLength,
                    truncated = readResult.truncated,
                    bytesRead = readResult.bytesRead,
                    readError = readResult.readError,
                    timedOut = false,
                    endpointUnsupported = response.code == 404 || apiErr?.isUnsupportedApi == true
                )
            }
        } catch (e: Exception) {
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
            val timedOut = isTimeoutException(e)
            val (errType, errMsg) = HuaweiErrorMapper.classifyException(e)
            HiLinkHttpResponse(
                url = request.url.toString(),
                reachable = false,
                latencyMs = latencyMs,
                errorType = errType,
                errorMessage = errMsg,
                timedOut = timedOut
            )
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

    private data class BodyReadResult(
        val body: String?,
        val bytesRead: Int,
        val truncated: Boolean,
        val readError: String?
    )

    private fun readLimitedBody(
        stream: java.io.InputStream?,
        maxBytes: Int,
        declaredContentLength: Long?
    ): BodyReadResult {
        if (stream == null) {
            return BodyReadResult(body = null, bytesRead = 0, truncated = false, readError = null)
        }
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        var truncated = false
        var readError: String? = null
        try {
            stream.use { input ->
                val buffer = ByteArray(4096)
                while (total < maxBytes) {
                    val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    total += read
                }
                if (total >= maxBytes) {
                    val extra = input.read()
                    if (extra != -1 || (declaredContentLength != null && declaredContentLength > maxBytes)) {
                        truncated = true
                    }
                }
            }
        } catch (e: IOException) {
            readError = e.localizedMessage ?: e.javaClass.simpleName
        }
        val text = if (total > 0 || readError == null) out.toString(Charsets.UTF_8.name()) else null
        return BodyReadResult(
            body = text,
            bytesRead = total,
            truncated = truncated,
            readError = readError
        )
    }

    /**
     * Answer for a request that the local-network policy refused. No connection is opened and
     * no credential is written to the socket.
     */
    private fun blockedNonLocalTarget(url: String): HiLinkHttpResponse = HiLinkHttpResponse(
        url = url,
        reachable = false,
        errorType = ERROR_NONLOCAL_TARGET,
        errorMessage = "Запрос отменён: адрес ${LocalHostPolicy.hostOf(url) ?: url} не входит в " +
            "локальную сеть. Пароль и сессия не отправлены."
    )

    private fun isTimeoutException(e: Throwable): Boolean {
        var cur: Throwable? = e
        while (cur != null) {
            if (cur is java.net.SocketTimeoutException) return true
            if (cur is java.io.InterruptedIOException &&
                cur.message?.contains("timeout", ignoreCase = true) == true
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    companion object {
        // Confirmed in DEX (lib.d.a)
        private const val USER_AGENT = "MobileControl"
        private const val DEFAULT_MAX_BODY_BYTES = 131_072
        private const val LOG_TAG = "HiLink"

        /** `HiLinkHttpResponse.errorType` for a target outside the local network. */
        const val ERROR_NONLOCAL_TARGET = "nonlocal_target"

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
