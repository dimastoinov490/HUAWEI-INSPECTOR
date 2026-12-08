package com.huawei.routerinspector.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.SettingsRow
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.TextPrimary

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
            subtitle = "Роутер и приложение"
        )
        SectionTitle(text = "Роутер")
        InspectorCard {
            SettingsRow(icon = Icons.Filled.Info, title = "Информация об устройстве", onClick = onOpenDevice)
            SettingsRow(icon = Icons.Filled.BugReport, title = "Диагностика", onClick = onOpenDiagnostics)
            SettingsRow(icon = Icons.Filled.ListAlt, title = "Журнал событий", onClick = onOpenEventLog)
            SettingsRow(icon = Icons.Filled.Message, title = "SMS: ${smsText ?: "—"}", onClick = onOpenEventLog)
        }
        SectionTitle(text = "Приложение")
        InspectorCard {
            SettingsRow(icon = Icons.Filled.Settings, title = "Настройки", onClick = onOpenSettings)
            SettingsRow(icon = Icons.Filled.BugReport, title = "WebUI-исследование", onClick = onOpenResearch)
        }
    }
}