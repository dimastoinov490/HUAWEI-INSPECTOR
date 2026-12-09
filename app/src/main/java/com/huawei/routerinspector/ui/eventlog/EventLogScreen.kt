package com.huawei.routerinspector.ui.eventlog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.ui.components.InspectorCard
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.TextSecondary

@Composable
fun EventLogScreen(
    snapshot: DiagnosticSnapshot,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf("Все") }
    val errors = snapshot.diagnosticErrors
    val steps = snapshot.diagnosticSteps
    val entries = when (filter) {
        "Ошибки" -> errors.map { it.title + ": " + it.explanation }
        "Инфо" -> steps.map { "${it.stepNumber}. ${it.title}: ${it.status.labelRu}" }
        else -> errors.map { it.title + ": " + it.explanation } + steps.map { "${it.stepNumber}. ${it.title}: ${it.status.labelRu}" }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("event_log_screen_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(eyebrow = "Журнал", title = "События", subtitle = "Ошибки и шаги диагностики")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Все", "Ошибки", "Инфо").forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) })
                }
            }
        }
        if (entries.isEmpty()) {
            item { InspectorCard { Text("Событий пока нет", color = TextSecondary) } }
        } else {
            entries.forEach { e ->
                item { InspectorCard { Text(e, color = CyanAccent) } }
            }
        }
    }
}