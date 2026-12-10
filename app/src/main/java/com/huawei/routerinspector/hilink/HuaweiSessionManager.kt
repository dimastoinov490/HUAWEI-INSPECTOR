package com.huawei.routerinspector.hilink

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.models.WebUiAuthProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyStore
import java.security.interfaces.RSAPublicKey
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SavedCredentials(
    val host: String,
    val username: String,
    val password: String
)

interface CredentialVault {
    fun isRememberEnabled(): Boolean
    fun saveCredentials(host: String, username: String, password: String): Boolean
    fun loadCredentials(): SavedCredentials?
    fun clearCredentials()
}

class AndroidKeystoreCredentialVault(
    private val context: Context
) : CredentialVault {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun isRememberEnabled(): Boolean {
        return prefs.getBoolean(KEY_REMEMBER_ENABLED, false)
    }

    override fun saveCredentials(host: String, username: String, password: String): Boolean {
        return try {
            val secretKey = getOrCreateKey() ?: return false
            val payload = listOf(
                Base64.getEncoder().encodeToString(host.toByteArray(Charsets.UTF_8)),
                Base64.getEncoder().encodeToString(username.toByteArray(Charsets.UTF_8)),
                Base64.getEncoder().encodeToString(password.toByteArray(Charsets.UTF_8))
            ).joinToString("|")

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))

            prefs.edit()
                .putBoolean(KEY_REMEMBER_ENABLED, true)
                .putString(KEY_ENC_IV, Base64.getEncoder().encodeToString(iv))
                .putString(KEY_ENC_BLOB, Base64.getEncoder().encodeToString(encrypted))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun loadCredentials(): SavedCredentials? {
        if (!isRememberEnabled()) return null
        val ivB64 = prefs.getString(KEY_ENC_IV, null) ?: return null
        val blobB64 = prefs.getString(KEY_ENC_BLOB, null) ?: return null
        return try {
            val secretKey = getExistingKey() ?: return null
            val iv = Base64.getDecoder().decode(ivB64)
            val encrypted = Base64.getDecoder().decode(blobB64)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val decrypted = String(cipher.doFinal(encrypted), Charsets.UTF_8)
            val parts = decrypted.split("|")
            if (parts.size != 3) return null
            SavedCredentials(
                host = String(Base64.getDecoder().decode(parts[0]), Charsets.UTF_8),
                username = String(Base64.getDecoder().decode(parts[1]), Charsets.UTF_8),
                password = String(Base64.getDecoder().decode(parts[2]), Charsets.UTF_8)
            )
        } catch (_: Exception) {
            clearCredentials()
            null
        }
    }

    override fun clearCredentials() {
        prefs.edit()
            .putBoolean(KEY_REMEMBER_ENABLED, false)
            .remove(KEY_ENC_IV)
            .remove(KEY_ENC_BLOB)
            .apply()
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE)
        ks.load(null)
        return ks.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey? {
        getExistingKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "huawei_router_inspector_cred_aes_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "huawei_keystore_vault_prefs"
        const val KEY_REMEMBER_ENABLED = "remember_enabled"
        const val KEY_ENC_IV = "enc_iv"
        const val KEY_ENC_BLOB = "enc_blob"
    }
}

class InMemoryCredentialVault : CredentialVault {
    private var saved: SavedCredentials? = null
    private var remember = false

    override fun isRememberEnabled(): Boolean = remember

    override fun saveCredentials(host: String, username: String, password: String): Boolean {
        remember = true
        saved = SavedCredentials(host, username, password)
        return true
    }

    override fun loadCredentials(): SavedCredentials? = if (remember) saved else null

    override fun clearCredentials() {
        remember = false
        saved = null
    }
}

/**
 * Centralized session, cookie, CSRF token, and lockout state manager.
 * Coordinates `HuaweiTokenManager` and stores verified `RSAPublicKey` when SCRAM completes.
 * Never writes secrets, cookies, nonces, proofs, or tokens to logs.
 */
class HuaweiSessionManager(
    private val credentialVault: CredentialVault,
    val tokenManager: HuaweiTokenManager = HuaweiTokenManager()
) {
    private val sessionMutex = Mutex()

    private val cookies = linkedMapOf<String, String>()
    private var rawSetCookieHeader: String? = null
    private var activePasswordCharsInMemory: CharArray? = null
    private var verifiedRsaPublicKey: RSAPublicKey? = null

    private val _sessionInfo = MutableStateFlow(
        SessionInfo(rememberCredentialsEnabled = credentialVault.isRememberEnabled())
    )
    val sessionInfo: StateFlow<SessionInfo> = _sessionInfo.asStateFlow()

    suspend fun <T> withSessionLock(block: suspend () -> T): T {
        return sessionMutex.withLock { block() }
    }

    /**
     * Per DEX report (lib.d.a.c/d):
     * - Receiving Set-Cookie clears the CSRF token list before any new token header is pushed.
     * - Stores parsed Cookie pairs (standard CookieJar behavior) and trimmed Set-Cookie.
     */
    fun updateFromSetCookieHeaders(setCookieValues: List<String>) {
        if (setCookieValues.isEmpty()) return
        tokenManager.onSetCookieReceived()
        setCookieValues.forEach { header ->
            val trimmed = header.trim()
            if (trimmed.isNotEmpty()) {
                rawSetCookieHeader = trimmed
            }
            val firstPair = trimmed.substringBefore(";").trim()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx > 0) {
                val name = firstPair.substring(0, eqIdx).trim()
                val value = firstPair.substring(eqIdx + 1).trim()
                if (value.isNotEmpty() && !value.equals("deleted", ignoreCase = true)) {
                    cookies[name] = value
                } else {
                    cookies.remove(name)
                }
            }
        }
        syncTokenPresenceFlags()
    }

    fun updateSesInfo(sesInfo: String?) {
        val raw = sesInfo?.trim().orEmpty()
        if (raw.isEmpty()) return
        rawSetCookieHeader = raw
        val previousSessionId = cookies["SessionID"]
        val newSessionId: String? = if (raw.contains("=")) {
            val firstPair = raw.substringBefore(";").trim()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx <= 0) {
                null
            } else {
                val name = firstPair.substring(0, eqIdx).trim()
                val value = firstPair.substring(eqIdx + 1).trim()
                when {
                    value.isEmpty() || value.equals("deleted", ignoreCase = true) -> {
                        cookies.remove(name)
                        null
                    }
                    else -> {
                        cookies[name] = value
                        if (name.equals("SessionID", ignoreCase = true)) value else null
                    }
                }
            }
        } else {
            cookies["SessionID"] = raw
            raw
        }
        // A different SessionID means a different session: tokens issued for the old cookie are
        // not valid any more. Keeping them would make the next POST fail with 125003.
        if (newSessionId != null && !previousSessionId.isNullOrEmpty() && previousSessionId != newSessionId) {
            tokenManager.onSetCookieReceived()
        }
        syncTokenPresenceFlags()
    }

    fun pushCsrfToken(token: String?) {
        tokenManager.pushTokenHeader(token)
        syncTokenPresenceFlags()
    }

    /** Response token headers supersede every token issued before them (router rotation). */
    fun acceptResponseCsrfTokens(tokens: List<String>) {
        tokenManager.acceptResponseTokens(tokens)
        syncTokenPresenceFlags()
    }

    fun replaceCsrfToken(token: String?) {
        tokenManager.replaceWithTokInfo(token)
        syncTokenPresenceFlags()
    }

    fun peekCsrfToken(): String? = tokenManager.peekToken()

    fun popOrPeekCsrfToken(): String? {
        val token = tokenManager.consumeOrPeekToken()
        syncTokenPresenceFlags()
        return token
    }

    fun buildCookieHeader(): String? {
        if (cookies.isEmpty()) return rawSetCookieHeader
        return cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun hasActiveSessionMaterial(): Boolean = cookies.isNotEmpty() || tokenManager.hasToken()

    fun getCookieNames(): List<String> = cookies.keys.toList()

    fun getCsrfQueueSize(): Int = tokenManager.queueSize()

    fun clearAuthTrace(preserveWebUiScan: Boolean = false) {
        _sessionInfo.update { current ->
            val kept = if (preserveWebUiScan) {
                current.authTraceLogs.filter { it.startsWith("[WEBUI_JS_SCAN]") }
            } else {
                emptyList()
            }
            current.copy(authTraceLogs = kept)
        }
    }

    fun appendAuthTrace(stage: String, message: String) {
        val entry = "[$stage] $message"
        try {
            android.util.Log.i("HuaweiAuthTrace", entry)
        } catch (_: Throwable) {
        }
        _sessionInfo.update { current ->
            val updated = (current.authTraceLogs + entry).takeLast(MAX_AUTH_TRACE_ENTRIES)
            current.copy(authTraceLogs = updated)
        }
    }

    fun setVerifiedRsaPublicKey(key: RSAPublicKey?) {
        verifiedRsaPublicKey = key
        _sessionInfo.update { it.copy(rsaKeyVerified = key != null) }
    }

    fun getVerifiedRsaPublicKey(): RSAPublicKey? = verifiedRsaPublicKey

    fun setAuthProfile(profile: WebUiAuthProfile, baseUrl: String? = null) {
        _sessionInfo.update {
            it.copy(
                activeBaseUrl = baseUrl ?: it.activeBaseUrl,
                authProfile = profile
            )
        }
    }

    fun isCurrentlyLockedOut(nowMillis: Long = System.currentTimeMillis()): Long {
        val until = _sessionInfo.value.lockoutUntilMillis ?: return 0L
        return if (until > nowMillis) ((until - nowMillis + 999L) / 1000L) else 0L
    }

    fun markAuthenticating(baseUrl: String, username: String) {
        _sessionInfo.update {
            it.copy(
                state = AuthSessionState.AUTHENTICATING,
                username = username,
                activeBaseUrl = baseUrl,
                statusMessage = "Выполняется авторизация на $baseUrl…",
                errorCode = null,
                errorDetail = null
            )
        }
    }

    fun markAuthenticated(
        baseUrl: String,
        username: String,
        password: String,
        rememberCredentials: Boolean,
        hostForVault: String,
        profile: WebUiAuthProfile,
        rsaVerified: Boolean = verifiedRsaPublicKey != null
    ) {
        val now = System.currentTimeMillis()
        clearInMemoryPassword()
        activePasswordCharsInMemory = password.toCharArray()
        val vaultSaved = if (rememberCredentials) {
            credentialVault.saveCredentials(hostForVault, username, password)
        } else {
            credentialVault.clearCredentials()
            false
        }
        _sessionInfo.update {
            it.copy(
                state = AuthSessionState.AUTHENTICATED,
                username = username,
                activeBaseUrl = baseUrl,
                authProfile = profile,
                lastAuthenticatedAtMillis = now,
                lastVerifiedAtMillis = now,
                hasSessionCookie = cookies.isNotEmpty(),
                hasCsrfToken = tokenManager.hasToken(),
                statusMessage = "Сессия активна ($username)",
                errorCode = null,
                errorDetail = null,
                remainingAttempts = null,
                waitTimeSeconds = null,
                lockoutUntilMillis = null,
                rsaKeyVerified = rsaVerified,
                rememberCredentialsEnabled = rememberCredentials && vaultSaved
            )
        }
    }

    fun markSessionVerified() {
        val now = System.currentTimeMillis()
        _sessionInfo.update {
            it.copy(
                state = AuthSessionState.AUTHENTICATED,
                lastVerifiedAtMillis = now,
                hasSessionCookie = cookies.isNotEmpty(),
                hasCsrfToken = tokenManager.hasToken(),
                errorCode = null,
                errorDetail = null
            )
        }
    }

    fun markSessionExpired(reason: String = "Сессия роутера истекла") {
        cookies.clear()
        rawSetCookieHeader = null
        tokenManager.clear()
        verifiedRsaPublicKey = null
        _sessionInfo.update {
            it.copy(
                state = AuthSessionState.EXPIRED,
                hasSessionCookie = false,
                hasCsrfToken = false,
                rsaKeyVerified = false,
                statusMessage = reason,
                errorCode = "125002",
                errorDetail = reason
            )
        }
    }

    fun markAuthError(
        message: String,
        errorCode: String? = null,
        detail: String? = null,
        remainingAttempts: Int? = null,
        waitTimeSeconds: Int? = null
    ) {
        // `waitTime` alone (1s etc.) is a throttle hint, not a lockout: only 108007 blocks retries.
        val lockoutUntil = if (errorCode == "108007" && waitTimeSeconds != null && waitTimeSeconds > 0) {
            System.currentTimeMillis() + waitTimeSeconds * 1000L
        } else {
            null
        }
        _sessionInfo.update {
            it.copy(
                state = AuthSessionState.ERROR,
                statusMessage = message,
                errorCode = errorCode,
                errorDetail = detail ?: message,
                remainingAttempts = remainingAttempts,
                waitTimeSeconds = waitTimeSeconds,
                lockoutUntilMillis = lockoutUntil
            )
        }
    }

    fun markLoggedOut(clearSavedVault: Boolean = false) {
        cookies.clear()
        rawSetCookieHeader = null
        tokenManager.clear()
        verifiedRsaPublicKey = null
        clearInMemoryPassword()
        if (clearSavedVault) {
            credentialVault.clearCredentials()
        }
        _sessionInfo.update {
            it.copy(
                state = AuthSessionState.LOGGED_OUT,
                hasSessionCookie = false,
                hasCsrfToken = false,
                rsaKeyVerified = false,
                statusMessage = "Сессия завершена",
                errorCode = null,
                errorDetail = null,
                remainingAttempts = null,
                waitTimeSeconds = null,
                lockoutUntilMillis = null,
                rememberCredentialsEnabled = if (clearSavedVault) false else credentialVault.isRememberEnabled()
            )
        }
    }

    fun getActiveCredentialsForRelogin(): Pair<String, String>? {
        val chars = activePasswordCharsInMemory
        if (chars != null && chars.isNotEmpty()) {
            return _sessionInfo.value.username to String(chars)
        }
        // Match the web fallback, but read only from the encrypted Android Keystore vault.
        val saved = credentialVault.loadCredentials() ?: return null
        if (saved.password.isEmpty()) return null
        return saved.username to saved.password
    }

    fun loadVaultCredentials(): SavedCredentials? = credentialVault.loadCredentials()

    fun isRememberCredentialsEnabled(): Boolean = credentialVault.isRememberEnabled()

    fun clearVaultCredentials() {
        credentialVault.clearCredentials()
        _sessionInfo.update { it.copy(rememberCredentialsEnabled = false) }
    }

    private fun clearInMemoryPassword() {
        activePasswordCharsInMemory?.let { Arrays.fill(it, '\u0000') }
        activePasswordCharsInMemory = null
    }

    private fun syncTokenPresenceFlags() {
        _sessionInfo.update {
            it.copy(
                hasSessionCookie = cookies.isNotEmpty(),
                hasCsrfToken = tokenManager.hasToken()
            )
        }
    }

    private companion object {
        const val MAX_AUTH_TRACE_ENTRIES = 60
    }
}
