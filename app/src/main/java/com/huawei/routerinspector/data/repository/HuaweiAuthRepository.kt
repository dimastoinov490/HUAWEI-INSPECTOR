package com.huawei.routerinspector.data.repository

import com.huawei.routerinspector.hilink.HiLinkAuthOutcome
import com.huawei.routerinspector.hilink.HuaweiHiLinkClient
import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.SavedCredentials
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.ProtocolScheme
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.models.WebUiAuthProfile
import com.huawei.routerinspector.utils.NetworkUtils
import kotlinx.coroutines.flow.StateFlow

class HuaweiAuthRepository(
    private val client: HuaweiHiLinkClient,
    private val sessionManager: HuaweiSessionManager
) {
    val sessionInfo: StateFlow<SessionInfo> = sessionManager.sessionInfo

    fun resolveBaseUrl(host: String, activeScheme: String? = null, protocolMode: ProtocolScheme = ProtocolScheme.AUTO): String {
        val cleanHost = NetworkUtils.sanitizeHost(host)
        val scheme = when {
            !activeScheme.isNullOrBlank() -> activeScheme.lowercase()
            protocolMode == ProtocolScheme.HTTPS_ONLY -> "https"
            else -> "http"
        }
        return "$scheme://$cleanHost"
    }

    suspend fun inspectAuthCapabilities(baseUrl: String): WebUiAuthProfile {
        return client.inspectWebUiAuthProfile(baseUrl)
    }

    suspend fun login(
        host: String,
        activeScheme: String?,
        protocolMode: ProtocolScheme,
        username: String,
        password: String,
        rememberCredentials: Boolean
    ): HiLinkAuthOutcome {
        val cleanHost = NetworkUtils.sanitizeHost(host)
        val baseUrl = resolveBaseUrl(cleanHost, activeScheme, protocolMode)
        val cleanUser = username.trim().ifEmpty { "admin" }

        sessionManager.markAuthenticating(baseUrl, cleanUser)
        val existingProfile = sessionInfo.value.authProfile.takeIf {
            sessionInfo.value.activeBaseUrl == baseUrl
        }

        return when (val outcome = client.login(baseUrl, cleanUser, password, existingProfile)) {
            is HiLinkAuthOutcome.Success -> {
                sessionManager.markAuthenticated(
                    baseUrl = outcome.baseUrl,
                    username = cleanUser,
                    password = password,
                    rememberCredentials = rememberCredentials,
                    hostForVault = cleanHost,
                    profile = outcome.profile
                )
                outcome
            }
            is HiLinkAuthOutcome.Failure -> {
                sessionManager.markAuthError(
                    message = outcome.reason,
                    errorCode = outcome.errorCode,
                    detail = outcome.reason
                )
                outcome
            }
        }
    }

    suspend fun tryAutoRelogin(): Boolean {
        val baseUrl = sessionInfo.value.activeBaseUrl ?: return false
        val creds = sessionManager.getActiveCredentialsForRelogin() ?: return false
        val profile = sessionInfo.value.authProfile
        return when (val outcome = client.login(baseUrl, creds.first, creds.second, profile)) {
            is HiLinkAuthOutcome.Success -> {
                sessionManager.markAuthenticated(
                    baseUrl = outcome.baseUrl,
                    username = creds.first,
                    password = creds.second,
                    rememberCredentials = sessionInfo.value.rememberCredentialsEnabled,
                    hostForVault = NetworkUtils.sanitizeHost(baseUrl),
                    profile = outcome.profile
                )
                true
            }
            is HiLinkAuthOutcome.Failure -> {
                sessionManager.markSessionExpired(outcome.reason)
                false
            }
        }
    }

    suspend fun verifyActiveSession(baseUrl: String): Boolean {
        val state = client.getLoginState(baseUrl)
        return when {
            !state.reachable -> false
            state.apiError?.isSessionExpired == true -> {
                val relogged = tryAutoRelogin()
                if (!relogged) {
                    sessionManager.markSessionExpired("Сессия истекла, требуется повторный вход")
                }
                relogged
            }
            state.isLoggedIn -> {
                sessionManager.markSessionVerified()
                true
            }
            state.stateCode != null && !state.isLoggedIn -> {
                if (sessionInfo.value.state == AuthSessionState.AUTHENTICATED) {
                    val relogged = tryAutoRelogin()
                    if (!relogged) {
                        sessionManager.markSessionExpired("Сессия завершена роутером")
                    }
                    relogged
                } else {
                    false
                }
            }
            else -> sessionInfo.value.state == AuthSessionState.AUTHENTICATED
        }
    }

    suspend fun logout() {
        val baseUrl = sessionInfo.value.activeBaseUrl
        if (!baseUrl.isNullOrBlank()) {
            client.logout(baseUrl)
        } else {
            sessionManager.markLoggedOut(clearSavedVault = false)
        }
    }

    fun loadSavedCredentials(): SavedCredentials? = sessionManager.loadVaultCredentials()

    fun isRememberEnabled(): Boolean = sessionManager.isRememberCredentialsEnabled()

    fun clearSavedCredentials() = sessionManager.clearVaultCredentials()
}
