package com.huawei.routerinspector.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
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
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.SessionInfo
import com.huawei.routerinspector.ui.theme.BorderSubtle
import com.huawei.routerinspector.ui.theme.CardSurface
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.MonoTextStyle
import com.huawei.routerinspector.ui.theme.PrimaryBackground
import com.huawei.routerinspector.ui.theme.SecondarySurface
import com.huawei.routerinspector.ui.theme.StatusError
import com.huawei.routerinspector.ui.theme.StatusErrorContainer
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun RouterLoginFormContent(
    hostInput: String,
    hostError: String?,
    usernameInput: String,
    passwordInput: String,
    rememberCredentials: Boolean,
    sessionInfo: SessionInfo,
    isLoggingIn: Boolean,
    onHostChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onRememberChanged: (Boolean) -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onClearSavedClick: () -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }
    val isAuthenticated = sessionInfo.state == AuthSessionState.AUTHENTICATED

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

        if (!isAuthenticated) {
            OutlinedTextField(
                value = hostInput,
                onValueChange = onHostChanged,
                label = { Text("IP-адрес роутера") },
                placeholder = { Text("192.168.8.1") },
                singleLine = true,
                isError = hostError != null,
                supportingText = hostError?.let { err ->
                    { Text(err, color = StatusError) }
                },
                textStyle = MonoTextStyle.copy(color = TextPrimary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = BorderSubtle,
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
                value = usernameInput,
                onValueChange = onUsernameChanged,
                label = { Text("Имя пользователя") },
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
                    unfocusedBorderColor = BorderSubtle,
                    focusedLabelColor = CyanAccent,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = CyanAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_username_input")
            )

            OutlinedTextField(
                value = passwordInput,
                onValueChange = onPasswordChanged,
                label = { Text("Пароль администратора") },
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
                keyboardActions = KeyboardActions(onDone = { onLoginClick() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanAccent,
                    unfocusedBorderColor = BorderSubtle,
                    focusedLabelColor = CyanAccent,
                    unfocusedLabelColor = TextSecondary,
                    cursorColor = CyanAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_password_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Сохранить учётные данные",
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
                        checkedThumbColor = PrimaryBackground,
                        checkedTrackColor = CyanAccent,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SecondarySurface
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

            if (sessionInfo.state == AuthSessionState.ERROR || sessionInfo.state == AuthSessionState.EXPIRED) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StatusErrorContainer)
                        .padding(12.dp)
                ) {
                    Column {
                        Text(
                            text = sessionInfo.errorCode?.let { "Ошибка авторизации (код $it)" } ?: "Ошибка авторизации",
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusError
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sessionInfo.errorDetail ?: sessionInfo.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            Button(
                onClick = onLoginClick,
                enabled = !isLoggingIn && passwordInput.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("login_submit_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanAccent,
                    contentColor = PrimaryBackground,
                    disabledContainerColor = SecondarySurface,
                    disabledContentColor = TextSecondary
                )
            ) {
                if (isLoggingIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = CyanAccent
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Выполняется вход…", style = MaterialTheme.typography.labelLarge)
                } else {
                    Text("Войти", style = MaterialTheme.typography.labelLarge)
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
                label = "Протокол входа",
                value = sessionInfo.authProfile.protocolKind.labelRu,
                valueColor = TextPrimary
            )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Text(
                text = "Вход в роутер Huawei",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            RouterLoginFormContent(
                hostInput = hostInput,
                hostError = hostError,
                usernameInput = usernameInput,
                passwordInput = passwordInput,
                rememberCredentials = rememberCredentials,
                sessionInfo = sessionInfo,
                isLoggingIn = isLoggingIn,
                onHostChanged = onHostChanged,
                onUsernameChanged = onUsernameChanged,
                onPasswordChanged = onPasswordChanged,
                onRememberChanged = onRememberChanged,
                onLoginClick = onLoginClick,
                onLogoutClick = onLogoutClick,
                onClearSavedClick = onClearSavedClick
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}
