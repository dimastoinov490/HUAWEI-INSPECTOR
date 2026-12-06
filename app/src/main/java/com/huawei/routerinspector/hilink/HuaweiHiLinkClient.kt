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
    val firstLogin: Int? = null,
    val rsaPaddingType: Int? = null,
    val wifiPwdSameWithWebPwd: Int? = null,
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
        val isNetworkError: Boolean = false
    ) : HiLinkAuthOutcome()
}

class HuaweiHiLinkClient(
    private val sessionManager: HuaweiSessionManager,
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {

    private val detector by lazy { HuaweiRouterDetector(this) }

    suspend fun inspectWebUiAuthProfile(baseUrl: String): WebUiAuthProfile = withContext(Dispatchers.IO) {
        val cleanBase = normalizeBaseUrl(baseUrl)
        val detection = detector.detect(cleanBase)
        val notes = detection.provenanceNotes.toMutableList()
        val inspectedScripts = mutableListOf<String>()

        // Passive read-only HTML/JS metadata inspection for diagnostic transparency
        val htmlRes = executeGet("$cleanBase/html/home.html", includeSession = true)
            .takeIf { it.reachable && it.statusCode in 200..299 && !it.body.isNullOrBlank() }
            ?: executeGet("$cleanBase/", includeSession = true)
                .takeIf { it.reachable && it.statusCode in 200..299 && !it.body.isNullOrBlank() }

        val htmlBody = htmlRes?.body.orEmpty()
        val metaCsrf = extractMetaCsrfToken(htmlBody)
        if (!metaCsrf.isNullOrBlank()) {
            sessionManager.pushCsrfToken(metaCsrf)
            notes.add("В HTML обнаружен <meta name=\"csrf_token\">")
        }

        val candidateScripts = (extractScriptSrcs(htmlBody).filter {
            it.contains("login", ignoreCase = true) ||
                it.contains("main", ignoreCase = true) ||
                it.contains("scram", ignoreCase = true)
        } + listOf("/js/login.js", "/js/main.js")).distinct().take(3)

        candidateScripts.forEach { scriptPath ->
            val jsRes = executeGet(resolvePathUrl(cleanBase, scriptPath), includeSession = false, maxBytes = 131_072)
            if (jsRes.reachable && jsRes.statusCode in 200..299 && !jsRes.body.isNullOrBlank()) {
                inspectedScripts.add(scriptPath)
            }
        }

        val sesTokRes = executeGet("$cleanBase/api/webserver/SesTokInfo", includeSession = true)
        if (sesTokRes.isSuccessfulPayload) {
            applyTokenPayload(sesTokRes.body)
        }

        val finalProfile = detection.profile.copy(
            inspectedScripts = inspectedScripts,
            notes = notes.distinct(),
            cookieBasedSession = sessionManager.hasActiveSessionMaterial() ||
                sesTokRes.headers.any { it.name.equals("Set-Cookie", ignoreCase = true) }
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
            if (firstResp.apiError?.isSessionExpired == true) {
                sessionManager.withSessionLock {
                    sessionManager.tokenManager.clear()
                }
            }
            val relogged = reloginProvider.invoke()
            if (relogged) {
                return@withContext sessionManager.withSessionLock {
                    executeGet(url, includeSession = true)
                }
            }
        }
        firstResp
    }

    private fun ensureMbbTokenBeforePost(baseUrl: String, profile: WebUiAuthProfile) {
        if (!sessionManager.tokenManager.hasToken()) {
            refreshTokensInternal(baseUrl, profile)
        }
    }

    private fun performMbbScramLogin(
        baseUrl: String,
        username: String,
        password: String,
        profile: WebUiAuthProfile
    ): HiLinkAuthOutcome {
        val csrf1 = sessionManager.popOrPeekCsrfToken()
        val firstNonce = HuaweiScramSha256.generateFirstNonce()
        val challengeXml = HuaweiXmlCodec.buildRequestXml(
            linkedMapOf(
                "username" to username,
                "firstnonce" to firstNonce,
                "mode" to "1"
            )
        )

        val challengeResp = executePostXml("$baseUrl/api/user/challenge_login", challengeXml, csrf1)
        if (!challengeResp.reachable) {
            return HiLinkAuthOutcome.Failure(
                reason = challengeResp.errorMessage ?: "Ошибка соединения при challenge_login",
                isNetworkError = true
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
                    isUnsupportedProtocol = true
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
                isUnsupportedProtocol = true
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
                        isUnsupportedProtocol = true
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
        isUnsupportedProtocol = isUnsupportedApi
    )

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
            return LoginStateInfo(reachable = true, apiError = HuaweiErrorMapper.fromCode("100002", "HTTP 404"))
        }
        if (resp.apiError != null) {
            return LoginStateInfo(reachable = true, apiError = resp.apiError, rawBody = resp.body)
        }
        val fields = HuaweiPayloadParser.parseFlatFields(resp.body)
        return LoginStateInfo(
            reachable = true,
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

    private fun executeGet(
        url: String,
        includeSession: Boolean,
        maxBytes: Int = 131_072
    ): HiLinkHttpResponse {
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Connection", "close")
            .header("Accept", "application/xml, text/xml, application/json, text/html, */*")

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
        // Content-Type confirmed in DEX (lib.d.a): text/plain;charset=UTF-8
        val mediaType = "text/plain; charset=UTF-8".toMediaType()
        val builder = Request.Builder()
            .url(url)
            .post(xmlBody.toRequestBody(mediaType))
            .header("User-Agent", USER_AGENT)
            .header("Connection", "close")
            .header("Accept", "application/xml, text/xml, */*")

        sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
        if (!csrfToken.isNullOrBlank()) {
            builder.header("__RequestVerificationToken", csrfToken)
        }
        return executeRequest(builder.build(), 131_072)
    }

    private fun executePostJson(
        url: String,
        jsonBody: String
    ): HiLinkHttpResponse {
        val mediaType = "application/json; charset=UTF-8".toMediaType()
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(mediaType))
            .header("User-Agent", USER_AGENT)
            .header("Connection", "close")
            .header("Accept", "application/json, */*")

        sessionManager.buildCookieHeader()?.let { builder.header("Cookie", it) }
        sessionManager.peekCsrfToken()?.let { builder.header("__RequestVerificationToken", it) }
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
                val tokenHeader = response.header("__RequestVerificationTokenone")
                    ?: response.header("__RequestVerificationToken")
                if (!tokenHeader.isNullOrBlank()) {
                    sessionManager.pushCsrfToken(tokenHeader)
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
            val (errType, errMsg) = HuaweiErrorMapper.classifyException(e)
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

    companion object {
        // Confirmed in DEX (lib.d.a)
        private const val USER_AGENT = "MobileControl"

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
