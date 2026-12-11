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

/** Outcome of a session check that keeps connectivity and authentication failures apart. */
enum class SessionVerification { ACTIVE, EXPIRED, UNREACHABLE }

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

        val lockoutRemaining = sessionManager.isCurrentlyLockedOut()
        if (lockoutRemaining > 0L) {
            val outcome = HiLinkAuthOutcome.Failure(
                reason = "Вход временно заблокирован роутером. Подождите $lockoutRemaining сек.",
                errorCode = "108007",
                isLockedOut = true,
                waitTimeSeconds = lockoutRemaining.toInt()
            )
            sessionManager.markAuthError(
                message = outcome.reason,
                errorCode = outcome.errorCode,
                detail = outcome.reason,
                waitTimeSeconds = lockoutRemaining.toInt()
            )
            return outcome
        }

        sessionManager.markAuthenticating(baseUrl, cleanUser)
        val existingProfile = sessionInfo.value.authProfile.takeIf {
            sessionInfo.value.activeBaseUrl == baseUrl
        }

        return when (val outcome = client.login(baseUrl, cleanUser, password, existingProfile)) {
            is HiLinkAuthOutcome.Success -> {
                val effectiveUser = outcome.profile.detectedUserName?.takeIf { it.isNotBlank() } ?: cleanUser
                sessionManager.markAuthenticated(
                    baseUrl = outcome.baseUrl,
                    username = effectiveUser,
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
                    detail = outcome.reason,
                    remainingAttempts = outcome.remainingAttempts,
                    waitTimeSeconds = outcome.waitTimeSeconds
                )
                outcome
            }
        }
    }

    suspend fun tryAutoRelogin(): Boolean {
        if (sessionManager.isCurrentlyLockedOut() > 0L) return false
        val currentState = sessionInfo.value
        if (currentState.errorCode in setOf("108006", "108007", "108002")) return false

        val baseUrl = currentState.activeBaseUrl ?: return false
        val creds = sessionManager.getActiveCredentialsForRelogin() ?: return false
        val profile = currentState.authProfile
        return when (val outcome = client.login(baseUrl, creds.first, creds.second, profile)) {
            is HiLinkAuthOutcome.Success -> {
                sessionManager.markAuthenticated(
                    baseUrl = outcome.baseUrl,
                    username = creds.first,
                    password = creds.second,
                    rememberCredentials = currentState.rememberCredentialsEnabled,
                    hostForVault = NetworkUtils.sanitizeHost(baseUrl),
                    profile = outcome.profile
                )
                true
            }
            is HiLinkAuthOutcome.Failure -> {
                if (outcome.isWrongCredentials || outcome.isLockedOut) {
                    sessionManager.markAuthError(
                        message = outcome.reason,
                        errorCode = outcome.errorCode,
                        detail = outcome.reason,
                        remainingAttempts = outcome.remainingAttempts,
                        waitTimeSeconds = outcome.waitTimeSeconds
                    )
                } else {
                    sessionManager.markSessionExpired(outcome.reason)
                }
                false
            }
        }
    }

    suspend fun verifyActiveSession(baseUrl: String): Boolean =
        verifySession(baseUrl) == SessionVerification.ACTIVE

    /**
     * Verifies the session while keeping "router unreachable" separate from "session expired".
     * Availability failures never call [tryAutoRelogin] or mark the session expired, so a flaky
     * link cannot masquerade as a logout.
     */
    suspend fun verifySession(baseUrl: String): SessionVerification {
        val state = client.getLoginState(baseUrl)
        return when {
            !state.reachable -> SessionVerification.UNREACHABLE
            state.apiError?.isSessionExpired == true -> {
                val relogged = tryAutoRelogin()
                if (!relogged) {
                    sessionManager.markSessionExpired("Сессия истекла, требуется повторный вход")
                    SessionVerification.EXPIRED
                } else {
                    SessionVerification.ACTIVE
                }
            }
            state.isLoggedIn -> {
                sessionManager.markSessionVerified()
                SessionVerification.ACTIVE
            }
            state.stateCode != null && !state.isLoggedIn -> {
                if (sessionInfo.value.state == AuthSessionState.AUTHENTICATED) {
                    val relogged = tryAutoRelogin()
                    if (!relogged) {
                        sessionManager.markSessionExpired("Сессия завершена роутером")
                        SessionVerification.EXPIRED
                    } else {
                        SessionVerification.ACTIVE
                    }
                } else {
                    SessionVerification.EXPIRED
                }
            }
            else -> if (sessionInfo.value.state == AuthSessionState.AUTHENTICATED) {
                SessionVerification.ACTIVE
            } else {
                SessionVerification.EXPIRED
            }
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
