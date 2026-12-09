package com.huawei.routerinspector.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SettingsRow
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary

@Composable
fun MoreScreen(
    snapshot: DiagnosticSnapshot,
    onOpenDevice: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenEventLog: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenResearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val smsText = snapshot.deviceInfo.extraAttributes["SMS"]

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("more_screen_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(
            eyebrow = "Ещё",
            title = "Дополнительно",
            subtitle = "${snapshot.targetHost} · ${snapshot.connectionState.labelRu}"
        )

        SectionTitle(text = "Роутер")
        Panel(contentPadding = 12) {
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "Информация об устройстве",
                onClick = onOpenDevice,
                tone = Tone.INFO
            )
            SettingsRow(
                icon = Icons.Filled.BugReport,
                title = "Диагностика",
                onClick = onOpenDiagnostics,
                tone = Tone.SUCCESS
            )
            SettingsRow(
                icon = Icons.Filled.ListAlt,
                title = "Журнал событий",
                onClick = onOpenEventLog,
                tone = Tone.WARNING
            )
            SettingsRow(
                icon = Icons.Filled.Message,
                title = "SMS",
                value = smsText ?: "—",
                onClick = onOpenEventLog,
                tone = Tone.NEUTRAL,
                showDivider = false
            )
        }

        SectionTitle(text = "Приложение")
        Panel(contentPadding = 12) {
            SettingsRow(
                icon = Icons.Filled.Settings,
                title = "Настройки",
                onClick = onOpenSettings,
                tone = Tone.INFO
            )
            SettingsRow(
                icon = Icons.Filled.WifiFind,
                title = "WebUI-исследование",
                onClick = onOpenResearch,
                tone = Tone.MUTED,
                showDivider = false
            )
        }

        Panel(tone = Tone.MUTED, contentPadding = 14) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Только чтение и команды, которые вы подтверждаете. " +
                        "Пустые ответы роутера показываются как «—».",
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Версия приложения 0.1.0",
                    color = TextTertiary,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
