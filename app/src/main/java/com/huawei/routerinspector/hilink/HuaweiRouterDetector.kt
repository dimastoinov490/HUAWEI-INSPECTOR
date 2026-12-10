package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthProtocolKind
import com.huawei.routerinspector.models.ProvenanceTag
import com.huawei.routerinspector.models.WebUiAuthProfile

enum class AuthMode {
    SCRAM_MBB,
    LEGACY_MBB_T4,
    LEGACY_MBB_T3,
    ALREADY_LOGGED_IN_MBB,
    SCRAM_HOME,
    LEGACY_HOME,
    UNKNOWN
}

data class RouterAuthDetectionResult(
    val authMode: AuthMode,
    val family: AuthFamily,
    val loginState: LoginStateInfo? = null,
    val homeScramSupported: Boolean? = null,
    val profile: WebUiAuthProfile,
    val provenanceNotes: List<String> = emptyList()
)

/**
 * Determines authentication family (MBB vs HOME) and mode strictly starting from
 * `GET /api/user/state-login` (CONFIRMED IN DEX, `c.b.a` & `c.b$1.onResponse`).
 *
 * Never mixes MBB (XML) and HOME (JSON) families.
 */
class HuaweiRouterDetector(
    private val client: HuaweiHiLinkClient
) {
    suspend fun detect(baseUrl: String): RouterAuthDetectionResult {
        val state = client.getLoginState(baseUrl)
        val notes = mutableListOf<String>()

        if (!state.reachable) {
            notes.add("Роутер недоступен: ${state.networkError ?: "нет ответа"}")
            return RouterAuthDetectionResult(
                authMode = AuthMode.UNKNOWN,
                family = AuthFamily.UNKNOWN,
                loginState = state,
                profile = WebUiAuthProfile(
                    family = AuthFamily.UNKNOWN,
                    protocolKind = AuthProtocolKind.UNKNOWN,
                    notes = notes
                ),
                provenanceNotes = notes
            )
        }

        // MBB family branch: state-login returned valid payload (no 404 / 100002)
        if (state.apiError?.isUnsupportedApi != true && state.rawBody != null && state.apiError == null) {
            notes.add("[CONFIRMED IN DEX / CONFIRMED ON ROUTER] GET /api/user/state-login ответил (семья MBB, XML)")
            state.stateCode?.let { notes.add("state = $it") }
            state.externPasswordType?.let { notes.add("extern_password_type = $it") }
            state.passwordType?.let { notes.add("password_type = $it") }
            state.firstLogin?.let { notes.add("firstLogin = $it") }
            state.rsaPaddingType?.let { notes.add("rsapadingtype = $it") }
            state.username?.let { notes.add("userName = $it") }

            val mode = when {
                state.stateCode == 0 -> AuthMode.ALREADY_LOGGED_IN_MBB
                state.externPasswordType == 1 -> AuthMode.SCRAM_MBB
                state.passwordType == 4 -> AuthMode.LEGACY_MBB_T4
                else -> AuthMode.LEGACY_MBB_T3
            }

            val protocolKind = when (mode) {
                AuthMode.SCRAM_MBB -> AuthProtocolKind.HILINK_SCRAM_SHA256
                AuthMode.LEGACY_MBB_T4 -> AuthProtocolKind.HILINK_SHA256_B64
                AuthMode.LEGACY_MBB_T3 -> AuthProtocolKind.HILINK_LEGACY_B64
                AuthMode.ALREADY_LOGGED_IN_MBB -> when {
                    state.externPasswordType == 1 -> AuthProtocolKind.HILINK_SCRAM_SHA256
                    state.passwordType == 4 -> AuthProtocolKind.HILINK_SHA256_B64
                    else -> AuthProtocolKind.HILINK_LEGACY_B64
                }
                else -> AuthProtocolKind.UNKNOWN
            }

            val loginEndpoint = when (protocolKind) {
                AuthProtocolKind.HILINK_SCRAM_SHA256 -> "/api/user/challenge_login + /api/user/authentication_login"
                else -> "/api/user/login"
            }

            return RouterAuthDetectionResult(
                authMode = mode,
                family = AuthFamily.MBB,
                loginState = state,
                profile = WebUiAuthProfile(
                    family = AuthFamily.MBB,
                    protocolKind = protocolKind,
                    provenance = ProvenanceTag.CONFIRMED_ON_ROUTER,
                    tokenEndpoint = "/api/webserver/SesTokInfo",
                    loginStateEndpoint = "/api/user/state-login",
                    loginEndpoint = loginEndpoint,
                    logoutEndpoint = "/api/user/logout",
                    detectedPasswordType = state.passwordType,
                    externPasswordType = state.externPasswordType,
                    firstLogin = state.firstLogin,
                    rsaPaddingType = state.rsaPaddingType,
                    detectedUserName = state.username,
                    csrfTokenSource = "/api/webserver/SesTokInfo",
                    cookieBasedSession = true,
                    usernameRequired = false,
                    notes = notes
                ),
                provenanceNotes = notes
            )
        }

        // Only if MBB state-login is NOT supported (404 / 100002), check independent HOME (JSON) family
        val moduleSwitchResp = client.rawGet(baseUrl, "/api/global/module-switch")
        val deviceInfoResp = client.rawGet(baseUrl, "/api/system/deviceinfo")

        val isHomeJson = (moduleSwitchResp.isSuccessfulPayload && HuaweiPayloadParser.detectFormat(moduleSwitchResp.body) == PayloadFormat.JSON) ||
            (deviceInfoResp.isSuccessfulPayload && HuaweiPayloadParser.detectFormat(deviceInfoResp.body) == PayloadFormat.JSON)

        if (isHomeJson) {
            val switchFields = HuaweiPayloadParser.parseJsonFlatFields(moduleSwitchResp.body)
            val deviceFields = HuaweiPayloadParser.parseJsonFlatFields(deviceInfoResp.body)
            val merged = deviceFields + switchFields
            val scramFlagRaw = merged.entries.firstOrNull { (k, _) ->
                k.contains("supportscarmloginswitch", ignoreCase = true) ||
                    k.contains("supportscramloginswitch", ignoreCase = true) ||
                    k.contains("scram_login_switch", ignoreCase = true)
            }?.value

            val scramSupported = scramFlagRaw == "1" || scramFlagRaw.equals("true", ignoreCase = true)
            val mode = if (scramSupported) AuthMode.SCRAM_HOME else AuthMode.LEGACY_HOME
            val kind = if (scramSupported) AuthProtocolKind.HOME_SCRAM_JSON else AuthProtocolKind.HOME_LEGACY_JSON

            notes.add("[CONFIRMED IN DEX] Обнаружена независимая семья HOME (JSON)")
            notes.add("[NOT ESTABLISHED] Точный JSON-ключ для getSupportScarmLoginSwitch() в отчёте не подтверждён; проверен по эвристике")

            return RouterAuthDetectionResult(
                authMode = mode,
                family = AuthFamily.HOME,
                loginState = state,
                homeScramSupported = scramSupported,
                profile = WebUiAuthProfile(
                    family = AuthFamily.HOME,
                    protocolKind = kind,
                    provenance = ProvenanceTag.HYPOTHESIS,
                    loginStateEndpoint = null,
                    loginEndpoint = if (scramSupported) {
                        "/api/system/user_login_nonce + /api/system/user_login_proof"
                    } else {
                        "/api/system/user_login"
                    },
                    logoutEndpoint = "/api/system/user_logout",
                    cookieBasedSession = true,
                    usernameRequired = false,
                    notes = notes
                ),
                provenanceNotes = notes
            )
        }

        if (!state.redirectLocation.isNullOrBlank() || state.statusCode in 300..399) {
            notes.add(
                state.redirectDiagnosis
                    ?: "GET /api/user/state-login вернул HTTP ${state.statusCode ?: 307} -> ${state.redirectLocation ?: "—"}"
            )
            return RouterAuthDetectionResult(
                authMode = AuthMode.UNKNOWN,
                family = AuthFamily.UNKNOWN,
                loginState = state,
                profile = WebUiAuthProfile(
                    family = AuthFamily.UNKNOWN,
                    protocolKind = AuthProtocolKind.UNKNOWN,
                    provenance = ProvenanceTag.CONFIRMED_ON_ROUTER,
                    notes = notes
                ),
                provenanceNotes = notes
            )
        }

        notes.add("Не удалось определить семью авторизации (state-login вернул ${state.apiError?.code ?: "ошибку"})")
        return RouterAuthDetectionResult(
            authMode = AuthMode.UNKNOWN,
            family = AuthFamily.UNKNOWN,
            loginState = state,
            profile = WebUiAuthProfile(
                family = AuthFamily.UNKNOWN,
                protocolKind = AuthProtocolKind.UNKNOWN,
                provenance = ProvenanceTag.NOT_ESTABLISHED,
                notes = notes
            ),
            provenanceNotes = notes
        )
    }
}
