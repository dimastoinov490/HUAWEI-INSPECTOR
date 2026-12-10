package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HuaweiSessionManager
import com.huawei.routerinspector.hilink.InMemoryCredentialVault
import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.WebUiAuthProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Credential fallback behavior mirrored from web/src/core/hilink/HuaweiSessionManager.ts. */
class HuaweiSessionManagerParityTest {
    @Test
    fun saved_vault_credentials_are_available_for_auto_relogin() {
        val vault = InMemoryCredentialVault()
        vault.saveCredentials("192.168.8.1", "saved-admin", "saved-password")
        val manager = HuaweiSessionManager(vault)

        assertEquals("saved-admin" to "saved-password", manager.getActiveCredentialsForRelogin())
    }

    @Test
    fun active_session_password_takes_precedence_over_saved_vault() {
        val vault = InMemoryCredentialVault()
        val manager = HuaweiSessionManager(vault)
        manager.markAuthenticated(
            baseUrl = "http://192.168.8.1",
            username = "active-admin",
            password = "active-password",
            rememberCredentials = false,
            hostForVault = "192.168.8.1",
            profile = WebUiAuthProfile()
        )
        vault.saveCredentials("192.168.8.1", "saved-admin", "saved-password")

        assertEquals("active-admin" to "active-password", manager.getActiveCredentialsForRelogin())
    }

    @Test
    fun no_credentials_returns_null() {
        assertNull(HuaweiSessionManager(InMemoryCredentialVault()).getActiveCredentialsForRelogin())
    }

    @Test
    fun logout_resets_stale_profile_and_timestamps_but_preserves_username_and_vault_preference() {
        val vault = InMemoryCredentialVault()
        val manager = HuaweiSessionManager(vault)
        manager.markAuthenticated(
            baseUrl = "http://192.168.8.1",
            username = "router-admin",
            password = "router-password",
            rememberCredentials = true,
            hostForVault = "192.168.8.1",
            profile = WebUiAuthProfile(
                family = AuthFamily.HOME,
                detectedUserName = "router-admin",
                loginEndpoint = "/api/user/login"
            )
        )

        manager.markLoggedOut(clearSavedVault = false)
        val state = manager.sessionInfo.value

        assertEquals(AuthSessionState.LOGGED_OUT, state.state)
        assertEquals("router-admin", state.username)
        assertNull(state.activeBaseUrl)
        assertEquals(WebUiAuthProfile(), state.authProfile)
        assertNull(state.lastAuthenticatedAtMillis)
        assertNull(state.lastVerifiedAtMillis)
        assertEquals(false, state.hasSessionCookie)
        assertEquals(false, state.hasCsrfToken)
        assertEquals(true, state.rememberCredentialsEnabled)
    }

}
