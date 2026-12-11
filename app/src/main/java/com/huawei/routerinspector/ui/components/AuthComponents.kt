package com.huawei.routerinspector.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.hilink.LocalHostPolicy
import com.huawei.routerinspector.models.AuthFamily
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.LocalInspectorPalette
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.StatusWarningContainer
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.utils.NetworkUtils

@Composable
fun RouterLoginFormContent(
    hostInput: String,
    hostError: String?,
    usernameInput: String,
    passwordInput: String,
    rememberCredentials: Boolean,
    sessionInfo: SessionInfo,
    lockoutRemainingSeconds: Long,
    isLoggingIn: Boolean,
    onHostChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onRememberChanged: (Boolean) -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onClearSavedClick: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    var passwordVisible by remember { mutableStateOf(false) }
    var showUsernameOverride by remember { mutableStateOf(false) }
    val isAuthenticated = sessionInfo.state == AuthSessionState.AUTHENTICATED
    val isLockedOut = lockoutRemainingSeconds > 0L

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Состояние сессии",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            AuthStatusBadge(state = sessionInfo.state)
        }

        if (sessionInfo.authProfile.family != AuthFamily.UNKNOWN) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Режим: ${sessionInfo.authProfile.family.labelRu}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                ProvenanceBadge(provenance = sessionInfo.authProfile.provenance)
            }
        }

        if (!isAuthenticated) {
            OutlinedTextField(
                value = hostInput,
                onValueChange = onHostChanged,
                label = { Text("IP-адрес роутера") },
                placeholder = { Text("192.168.8.1") },
                singleLine = true,
                isError = hostError != null,
                supportingText = {
                    val err = hostError
                    // A public host would receive the router password. The client refuses such a
                    // request (hilink/LocalHostPolicy.kt); the user is told before the attempt.
                    val outsideLocalNetwork = err == null &&
                        NetworkUtils.isValidHostOrIp(hostInput) &&
                        !LocalHostPolicy.isPrivateOrLocalHost(hostInput)
                    when {
                        err != null -> Text(err, color = StatusError)
                        outsideLocalNetwork -> Text(
                            text = "Адрес вне локальной сети. Вход заблокирован: пароль не уйдёт наружу.",
                            color = StatusWarning,
                            modifier = Modifier.testTag("login_host_nonlocal_warning")
                        )
                        else -> Unit
                    }
                },
                textStyle = MonoTextStyle.copy(color = TextPrimary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = palette.borderSubtle,
                    errorBorderColor = StatusError,
                    focusedLabelColor = CyanAccent,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = CyanAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_host_input")
            )

            OutlinedTextField(
                value = passwordInput,
                onValueChange = onPasswordChanged,
                label = { Text("Пароль администратора WebUI") },
                supportingText = {
                    Text(
                        text = "В EMUI WebUI 6.0 (E5576) используется только пароль (логин: ${usernameInput.ifBlank { "admin" }})",
                        color = TextSecondary
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = TextSecondary)
                },
                trailingIcon = {
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_password_visibility")
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (passwordVisible) "Скрыть пароль" else "Показать пароль",
                            tint = TextSecondary
                        )
                    }
                },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    if (!isLockedOut && passwordInput.isNotEmpty()) onLoginClick()
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = palette.borderSubtle,
                    focusedLabelColor = CyanAccent,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = CyanAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_password_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showUsernameOverride = !showUsernameOverride }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Изменить логин (по умолчанию: admin)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Icon(
                    imageVector = if (showUsernameOverride) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showUsernameOverride) "Скрыть поле логина" else "Показать поле логина",
                    tint = TextSecondary
                )
            }

            AnimatedVisibility(visible = showUsernameOverride) {
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = onUsernameChanged,
                    label = { Text("Имя пользователя (опционально)") },
                    placeholder = { Text("admin") },
                    leadingIcon = {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = TextSecondary)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanAccent,
                        unfocusedBorderColor = palette.borderSubtle,
                        focusedLabelColor = CyanAccent,
                        unfocusedLabelColor = TextSecondary,
                        cursorColor = CyanAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login_username_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Сохранить пароль",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Шифрование через Android Keystore",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = rememberCredentials,
                    onCheckedChange = onRememberChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.background,
                        checkedTrackColor = CyanAccent,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = palette.secondarySurface
                    ),
                    modifier = Modifier.testTag("remember_credentials_switch")
                )
            }

            if (sessionInfo.rememberCredentialsEnabled) {
                TextButton(
                    onClick = onClearSavedClick,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Удалить сохранённый пароль", color = TextSecondary)
                }
            }

            if (isLockedOut) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StatusWarningContainer)
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = StatusWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Роутер временно блокирует вход",
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusWarning
                            )
                            Text(
                                text = "Повторная попытка возможна через $lockoutRemainingSeconds сек.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            } else if (sessionInfo.state == AuthSessionState.ERROR || sessionInfo.state == AuthSessionState.EXPIRED) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StatusErrorContainer)
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = sessionInfo.errorCode?.let { "Ошибка авторизации (код $it)" } ?: "Ошибка авторизации",
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusError
                        )
                        Text(
                            text = sessionInfo.errorDetail ?: sessionInfo.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        sessionInfo.remainingAttempts?.let { attempts ->
                            Text(
                                text = "Осталось попыток: $attempts",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusWarning
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onLoginClick,
                enabled = !isLoggingIn && !isLockedOut && passwordInput.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("login_submit_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = palette.background,
                    disabledContainerColor = palette.secondarySurface,
                    disabledContentColor = TextSecondary
                )
            ) {
                when {
                    isLoggingIn -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CyanAccent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Выполняется вход…", style = MaterialTheme.typography.labelLarge)
                    }
                    isLockedOut -> {
                        Text("Заблокировано ($lockoutRemainingSeconds с)", style = MaterialTheme.typography.labelLarge)
                    }
                    else -> {
                        Text("Войти", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            KeyValueRow(
                label = "Пользователь",
                value = sessionInfo.username,
                monospaceValue = true,
                valueColor = StatusSuccess
            )
            KeyValueRow(
                label = "Семья и протокол",
                value = sessionInfo.authProfile.protocolKind.labelRu,
                valueColor = TextPrimary
            )
            if (sessionInfo.rsaKeyVerified) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = StatusSuccess,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ServerSignature проверена • RSA-ключ получен",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusSuccess
                    )
                }
            }
            KeyValueRow(
                label = "Cookie / CSRF",
                value = buildString {
                    append(if (sessionInfo.hasSessionCookie) "Cookie активны" else "Без cookie")
                    append(" • ")
                    append(if (sessionInfo.hasCsrfToken) "CSRF готов" else "Без CSRF")
                },
                valueColor = CyanAccent
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onLogoutClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("logout_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Выйти из сессии")
            }
        }
    }
}

@Composable
fun RouterLoginDialog(
    hostInput: String,
    hostError: String?,
    usernameInput: String,
    passwordInput: String,
    rememberCredentials: Boolean,
    sessionInfo: SessionInfo,
    lockoutRemainingSeconds: Long,
    isLoggingIn: Boolean,
    onHostChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onRememberChanged: (Boolean) -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onClearSavedClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalInspectorPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Text(
                text = "Вход в роутер Huawei",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                RouterLoginFormContent(
                    hostInput = hostInput,
                    hostError = hostError,
                    usernameInput = usernameInput,
                    passwordInput = passwordInput,
                    rememberCredentials = rememberCredentials,
                    sessionInfo = sessionInfo,
                    lockoutRemainingSeconds = lockoutRemainingSeconds,
                    isLoggingIn = isLoggingIn,
                    onHostChanged = onHostChanged,
                    onUsernameChanged = onUsernameChanged,
                    onPasswordChanged = onPasswordChanged,
                    onRememberChanged = onRememberChanged,
                    onLoginClick = onLoginClick,
                    onLogoutClick = onLogoutClick,
                    onClearSavedClick = onClearSavedClick
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}
