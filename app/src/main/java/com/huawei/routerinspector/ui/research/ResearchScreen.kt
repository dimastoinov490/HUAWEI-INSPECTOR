package com.huawei.routerinspector.ui.research

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.AuthSessionState
import com.huawei.routerinspector.models.DiagnosticSnapshot
import com.huawei.routerinspector.scanner.CatalogStatus
import com.huawei.routerinspector.scanner.ResearchRunState
import com.huawei.routerinspector.scanner.ResearchStatus
import com.huawei.routerinspector.ui.design.Chip
import com.huawei.routerinspector.ui.design.DottedDivider
import com.huawei.routerinspector.ui.design.MetricTile
import com.huawei.routerinspector.ui.design.Notice
import com.huawei.routerinspector.ui.design.Panel
import com.huawei.routerinspector.ui.design.ScreenHeader
import com.huawei.routerinspector.ui.design.SectionTitle
import com.huawei.routerinspector.ui.design.Tone
import com.huawei.routerinspector.ui.theme.CyanAccent
import com.huawei.routerinspector.ui.theme.StatusSuccess
import com.huawei.routerinspector.ui.theme.StatusWarning
import com.huawei.routerinspector.ui.theme.TextPrimary
import com.huawei.routerinspector.ui.theme.TextSecondary
import com.huawei.routerinspector.ui.theme.TextTertiary
import androidx.core.content.FileProvider
import java.io.File

@Composable
fun ResearchScreen(
    snapshot: DiagnosticSnapshot,
    state: ResearchRunState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onResume: () -> Unit,
    onSaveReport: () -> Unit,
    onExportPackage: () -> Unit,
    onCopyJson: () -> Unit,
    onCopyText: () -> Unit,
    onOpenLogin: () -> Unit,
    onBack: () -> Unit
) {
    val session = snapshot.sessionInfo
    val context = LocalContext.current
    val isAuthenticated = session.state == AuthSessionState.AUTHENTICATED
    val report = state.report
    val paused = report?.status == ResearchStatus.PAUSED_SESSION
    val progress = state.progress

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("research_screen_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "WebUI",
                title = "Полное исследование",
                subtitle = "Авторизованный обход страниц, скриптов и API роутера",
                trailing = {
                    TextButton(onClick = onBack) {
                        Text("Назад", color = CyanAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        if (!isAuthenticated) {
            item {
                Notice(
                    title = "Требуется вход в роутер",
                    message = "Сканирование работает только в уже авторизованной сессии приложения. " +
                        "Повторный пароль сканер не запрашивает — войдите штатно, и исследование продолжится.",
                    tone = Tone.WARNING
                )
            }
            item {
                PrimaryAction(
                    label = "Войти в роутер",
                    enabled = true,
                    onClick = onOpenLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("research_login_button")
                )
            }
        }

        item {
            Panel(tone = statusTone(report?.status, state.running)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                state.running -> "Сканирование выполняется"
                                paused -> "Сканирование приостановлено"
                                report == null -> "Исследование не запускалось"
                                else -> "Исследование ${report.status.labelRu.lowercase()}"
                            },
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${snapshot.targetHost} · ${session.username}",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Chip(
                        text = report?.status?.labelRu ?: ResearchStatus.IDLE.labelRu,
                        tone = statusTone(report?.status, state.running),
                        solid = true
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(
                        label = "Документы",
                        value = progress.documentsRead.toString(),
                        hint = "HTML, JS, XML",
                        accent = CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Пути / API",
                        value = progress.endpointsProbed.toString(),
                        hint = report?.let { "доступно: ${it.availableCount}" } ?: "не проверялись",
                        accent = StatusSuccess,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "В очереди",
                        value = progress.queued.toString(),
                        hint = if (state.running) "в работе" else "ожидает",
                        accent = StatusWarning,
                        available = state.running,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (state.running && progress.currentPath.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Сейчас: ${progress.currentPath}",
                        color = TextTertiary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(12.dp))
                when {
                    state.running -> {
                        PrimaryAction(
                            label = "Сканирование…",
                            enabled = false,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        SecondaryAction(
                            label = "Остановить сканирование",
                            enabled = true,
                            onClick = onStop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("research_stop_button")
                        )
                    }
                    paused -> {
                        PrimaryAction(
                            label = "Продолжить сканирование",
                            enabled = isAuthenticated,
                            onClick = onResume,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("research_resume_button")
                        )
                        Spacer(Modifier.height(8.dp))
                        SecondaryAction(
                            label = "Начать заново",
                            enabled = isAuthenticated,
                            onClick = onStart,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> PrimaryAction(
                        label = if (report == null) "Начать сканирование" else "Сканировать снова",
                        enabled = isAuthenticated,
                        onClick = onStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("research_start_button")
                    )
                }
            }
        }

        if (paused) {
            item {
                Notice(
                    title = if (state.requiresLogin) "Сессия истекла — сканирование на паузе" else "Сканирование остановлено",
                    message = report.note,
                    tone = Tone.ERROR
                )
            }
        } else if (!state.message.isNullOrBlank()) {
            item {
                Notice(
                    title = "Статус",
                    message = state.message,
                    tone = if (state.requiresLogin) Tone.WARNING else Tone.INFO
                )
            }
        }

        if (report != null) {
            item {
                Panel(tone = Tone.NEUTRAL) {
                    SectionTitle(text = "Отчёты")
                    Text(
                        text = report.note,
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    DottedDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryAction(
                            label = "Сохранить JSON + TXT",
                            enabled = true,
                            onClick = onSaveReport,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("research_save_button")
                        )
                        SecondaryAction(
                            label = "Копировать JSON",
                            enabled = true,
                            onClick = onCopyJson,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    PrimaryAction(
                        label = "Экспорт ZIP-пакета",
                        enabled = true,
                        onClick = onExportPackage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("research_export_button")
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryAction(
                        label = "Копировать TXT",
                        enabled = true,
                        onClick = onCopyText,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.savedFiles.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Сохранено:",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        state.savedFiles.forEach { path ->
                            Text(
                                text = path,
                                color = TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    state.exportedZipPath?.let { zip ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "ZIP: $zip",
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        SecondaryAction(
                            label = "Поделиться ZIP",
                            enabled = File(zip).exists(),
                            onClick = { shareResearchPackage(context, zip) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("research_share_button")
                        )
                    }
                }
            }

            item {
                Panel(tone = Tone.MUTED) {
                    SectionTitle(text = "Прочитанные страницы", index = report.documents.size.toString())
                    if (report.documents.isEmpty()) {
                        Text(
                            text = "Документы WebUI не прочитаны.",
                            color = TextTertiary,
                            fontSize = 12.sp
                        )
                    } else {
                        report.documents.take(30).forEachIndexed { index, doc ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = doc.path,
                                        color = TextPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Chip(text = doc.kind, tone = Tone.INFO)
                                }
                                Text(
                                    text = buildString {
                                        append("HTTP ${doc.statusCode ?: "—"} · ${doc.sizeBytes} Б")
                                        doc.title?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                        append(" · ссылок: ${doc.linksFound}, API: ${doc.apiPathsFound}")
                                    },
                                    color = TextTertiary,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index != report.documents.take(30).lastIndex) DottedDivider()
                        }
                        if (report.documents.size > 30) {
                            Text(
                                text = "Показаны первые 30 из ${report.documents.size}. Полный список — в JSON.",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            item {
                Panel(tone = Tone.MUTED) {
                    SectionTitle(text = "Найденные API (только GET)", index = report.endpoints.size.toString())
                    if (report.endpoints.isEmpty()) {
                        Text(
                            text = "Пути /api/ или /config/ не найдены.",
                            color = TextTertiary,
                            fontSize = 12.sp
                        )
                    } else {
                        report.endpoints.take(40).forEachIndexed { index, endpoint ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = endpoint.path,
                                        color = TextPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Chip(
                                        text = endpoint.status.labelRu,
                                        tone = endpointTone(endpoint.status)
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append("GET")
                                        endpoint.httpCode?.let { append(" · HTTP $it") }
                                        endpoint.apiErrorCode?.let { append(" · код $it") }
                                        endpoint.format?.let { append(" · $it") }
                                        append(" · ${endpoint.note}")
                                    },
                                    color = TextTertiary,
                                    fontSize = 11.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index != report.endpoints.take(40).lastIndex) DottedDivider()
                        }
                        if (report.endpoints.size > 40) {
                            Text(
                                text = "Показаны первые 40 из ${report.endpoints.size}. Полный список — в JSON.",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            item {
                Panel(tone = Tone.MUTED) {
                    SectionTitle(text = "Структура WebUI", index = report.menuItems.size.toString())
                    Text(
                        text = "Пунктов меню: ${report.menuItems.size} · элементов управления: " +
                            "${report.uiControls.size} · JS-функций: " +
                            "${report.jsFiles.sumOf { it.functions.size }} · объявленных API: " +
                            "${report.declaredApiCalls.size}",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    if (report.menuItems.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Пункты меню не найдены — разметка WebUI не содержит ссылок или страницы не читались.",
                            color = TextTertiary,
                            fontSize = 12.sp
                        )
                    } else {
                        Spacer(Modifier.height(8.dp))
                        report.menuItems.take(12).forEach { item ->
                            Text(
                                text = "\"${item.label}\" → ${item.target}",
                                color = TextTertiary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (report.menuItems.size > 12) {
                            Text(
                                text = "Показаны первые 12 из ${report.menuItems.size}. Полный список — в JSON.",
                                color = TextTertiary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            item {
                Panel(tone = Tone.INFO) {
                    SectionTitle(text = "Каталог функций", index = report.catalog.size.toString())
                    Text(
                        text = "Реестр для сверки переноса. Статус «проверена на роутере» здесь означает только " +
                            "доступность чтения (GET): изменение настроек сканер не выполняет.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CatalogStatus.values()
                            .filter { report.catalogCount(it) > 0 }
                            .take(3)
                            .forEach { status ->
                                Chip(
                                    text = "${status.labelRu}: ${report.catalogCount(status)}",
                                    tone = catalogTone(status)
                                )
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    report.catalog.take(25).forEachIndexed { index, entry ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = entry.api ?: entry.page ?: entry.title,
                                    color = TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Chip(text = entry.status.labelRu, tone = catalogTone(entry.status))
                            }
                            Text(
                                text = buildString {
                                    append(entry.section)
                                    if (entry.params.isNotEmpty()) {
                                        append(" · поля: ")
                                        append(entry.params.take(4).joinToString(", "))
                                    }
                                },
                                color = TextTertiary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (index != report.catalog.take(25).lastIndex) DottedDivider()
                    }
                    if (report.catalog.size > 25) {
                        Text(
                            text = "Показаны первые 25 из ${report.catalog.size}. Полный реестр — в JSON и TXT.",
                            color = TextTertiary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (report.skippedPaths.isNotEmpty()) {
                item {
                    Panel(tone = Tone.WARNING) {
                        SectionTitle(text = "Намеренно не опрашивалось")
                        Text(
                            text = "Потенциально опасные операции (перезагрузка, сброс, обновление, logout, PLMN-скан) " +
                                "сканер не выполняет даже через GET.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        report.skippedPaths.take(20).forEach { path ->
                            Text(
                                text = path,
                                color = TextTertiary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            Notice(
                title = "Только чтение",
                message = "Сканер использует действующие SessionID и CSRF-токены приложения, " +
                    "отправляет только GET-запросы и не меняет настройки роутера. " +
                    "Тела ответов, Cookie и токены в отчёт не попадают.",
                tone = Tone.INFO
            )
        }
    }
}

/** Opens the Android share sheet for a finished ZIP through a safe FileProvider content URI. */
private fun shareResearchPackage(context: Context, zipPath: String) {
    val file = File(zipPath)
    if (!file.exists()) return
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Отправить ZIP-отчёт").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }
}

private fun statusTone(status: ResearchStatus?, running: Boolean): Tone = when {
    running -> Tone.INFO
    status == ResearchStatus.COMPLETED -> Tone.SUCCESS
    status == ResearchStatus.PAUSED_SESSION -> Tone.ERROR
    status == ResearchStatus.FAILED -> Tone.ERROR
    else -> Tone.MUTED
}

private fun catalogTone(status: CatalogStatus): Tone = when (status) {
    CatalogStatus.TESTED, CatalogStatus.IMPLEMENTED -> Tone.SUCCESS
    CatalogStatus.CONFIRMED_ON_ROUTER -> Tone.INFO
    CatalogStatus.FOUND, CatalogStatus.API_IDENTIFIED -> Tone.MUTED
    CatalogStatus.UNSUPPORTED, CatalogStatus.UNKNOWN -> Tone.WARNING
    CatalogStatus.ACCESS_DENIED -> Tone.ERROR
}

private fun endpointTone(status: ApiAvailabilityStatus): Tone = when (status) {
    ApiAvailabilityStatus.AVAILABLE -> Tone.SUCCESS
    ApiAvailabilityStatus.AUTH_REQUIRED -> Tone.INFO
    ApiAvailabilityStatus.NOT_FOUND -> Tone.MUTED
    ApiAvailabilityStatus.FORBIDDEN -> Tone.WARNING
    ApiAvailabilityStatus.REDIRECT_307 -> Tone.WARNING
    ApiAvailabilityStatus.ERROR -> Tone.ERROR
    ApiAvailabilityStatus.NOT_CHECKED -> Tone.MUTED
}

@Composable
private fun PrimaryAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CyanAccent,
            contentColor = com.huawei.routerinspector.ui.theme.PrimaryBackground,
            disabledContainerColor = CyanAccent.copy(alpha = 0.25f),
            disabledContentColor = TextSecondary
        )
    ) {
        Text(text = label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun SecondaryAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = TextPrimary,
            disabledContentColor = TextTertiary
        )
    ) {
        Text(text = label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
