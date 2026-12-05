package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.CapabilityEntry
import com.huawei.routerinspector.models.DiagnosticErrorEntry
import com.huawei.routerinspector.models.DiscoveredApiEndpoint

data class ApiDiscoverySpec(
    val path: String,
    val groupName: String,
    val requiresAuthByDefault: Boolean,
    val description: String
)

data class ApiDiscoveryResult(
    val discoveredEndpoints: List<DiscoveredApiEndpoint>,
    val capabilityMatrix: List<CapabilityEntry>,
    val responsesByPath: Map<String, HiLinkHttpResponse>,
    val errors: List<DiagnosticErrorEntry>
)

class ApiDiscoveryService(
    private val client: HuaweiHiLinkClient
) {
    private val endpointSpecs = listOf(
        // Device Info
        ApiDiscoverySpec("/api/device/basic_information", GROUP_DEVICE, false, "Базовые сведения об устройстве"),
        ApiDiscoverySpec("/api/device/information", GROUP_DEVICE, true, "Полная информация (IMEI, Serial, ревизия)"),
        ApiDiscoverySpec("/api/device/feature-switch", GROUP_DEVICE, true, "Поддерживаемые функции прошивки"),
        ApiDiscoverySpec("/config/device/config.xml", GROUP_DEVICE, false, "Статическая конфигурация WebUI"),

        // Mobile Network
        ApiDiscoverySpec("/api/monitoring/status", GROUP_MOBILE_NET, false, "Статус подключения, SIM и сети"),
        ApiDiscoverySpec("/api/net/current-plmn", GROUP_MOBILE_NET, true, "Текущий оператор (PLMN / MCC / MNC)"),
        ApiDiscoverySpec("/api/net/net-mode", GROUP_MOBILE_NET, true, "Режим мобильной сети"),
        ApiDiscoverySpec("/api/monitoring/converged-status", GROUP_MOBILE_NET, true, "Сводный статус сети"),

        // Radio Signal
        ApiDiscoverySpec("/api/device/signal", GROUP_SIGNAL, true, "Параметры радиосигнала LTE/3G (RSRP, RSRQ, SINR, Cell ID)"),
        ApiDiscoverySpec("/api/net/signal-para", GROUP_SIGNAL, true, "Расширенные радиопараметры"),

        // Traffic
        ApiDiscoverySpec("/api/monitoring/traffic-statistics", GROUP_TRAFFIC, true, "Текущая скорость и общий трафик"),
        ApiDiscoverySpec("/api/monitoring/month_statistics", GROUP_TRAFFIC, true, "Помесячная статистика трафика"),

        // Wi-Fi
        ApiDiscoverySpec("/api/wlan/basic-settings", GROUP_WIFI, true, "Основные настройки Wi-Fi (SSID, канал)"),
        ApiDiscoverySpec("/api/wlan/multi-basic-settings", GROUP_WIFI, true, "Расширенные настройки SSID/диапазона"),
        ApiDiscoverySpec("/api/wlan/security-settings", GROUP_WIFI, true, "Настройки безопасности Wi-Fi"),
        ApiDiscoverySpec("/api/wlan/status-switch-settings", GROUP_WIFI, true, "Состояние беспроводного интерфейса"),

        // Wi-Fi Clients
        ApiDiscoverySpec("/api/wlan/host-list", GROUP_CLIENTS, true, "Список подключённых клиентов Wi-Fi"),
        ApiDiscoverySpec("/api/lan/HostInfo", GROUP_CLIENTS, true, "Информация о клиентах локальной сети")
    )

    suspend fun discover(
        baseUrl: String,
        isAuthenticated: Boolean,
        reloginProvider: (suspend () -> Boolean)? = null
    ): ApiDiscoveryResult {
        val discovered = mutableListOf<DiscoveredApiEndpoint>()
        val responses = linkedMapOf<String, HiLinkHttpResponse>()
        val errors = mutableListOf<DiagnosticErrorEntry>()

        for (spec in endpointSpecs) {
            if (!isAuthenticated && spec.requiresAuthByDefault) {
                discovered.add(
                    DiscoveredApiEndpoint(
                        path = spec.path,
                        groupName = spec.groupName,
                        format = "—",
                        status = ApiAvailabilityStatus.NOT_CHECKED,
                        note = "Не проверено (требуется авторизация)"
                    )
                )
                continue
            }

            val resp = client.authorizedGet(
                baseUrl = baseUrl,
                path = spec.path,
                reloginProvider = if (isAuthenticated) reloginProvider else null
            )
            responses[spec.path] = resp

            val formatLabel = when (HuaweiPayloadParser.detectFormat(resp.body)) {
                PayloadFormat.XML -> "XML"
                PayloadFormat.JSON -> "JSON"
                PayloadFormat.HTML -> "HTML"
                PayloadFormat.EMPTY -> "Пусто"
                PayloadFormat.OTHER -> "Текст"
            }

            val status = classifyResponse(resp)
            val note = buildEndpointNote(spec, resp, status)

            discovered.add(
                DiscoveredApiEndpoint(
                    path = spec.path,
                    groupName = spec.groupName,
                    format = formatLabel,
                    status = status,
                    httpCode = resp.statusCode,
                    apiErrorCode = resp.apiError?.code,
                    latencyMs = resp.latencyMs,
                    note = note
                )
            )

            if (status == ApiAvailabilityStatus.ERROR) {
                errors.add(
                    DiagnosticErrorEntry(
                        source = spec.path,
                        title = "Ошибка чтения ${spec.path}",
                        explanation = note,
                        technicalDetail = resp.errorType ?: resp.apiError?.rawMessage
                    )
                )
            }
        }

        val matrix = buildCapabilityMatrix(discovered, isAuthenticated)
        return ApiDiscoveryResult(
            discoveredEndpoints = discovered,
            capabilityMatrix = matrix,
            responsesByPath = responses,
            errors = errors
        )
    }

    private fun classifyResponse(resp: HiLinkHttpResponse): ApiAvailabilityStatus {
        if (!resp.reachable) return ApiAvailabilityStatus.ERROR
        if (resp.statusCode == 404) return ApiAvailabilityStatus.NOT_FOUND
        if (resp.statusCode == 401) return ApiAvailabilityStatus.AUTH_REQUIRED
        if (resp.statusCode == 403) return ApiAvailabilityStatus.FORBIDDEN

        val apiErr = resp.apiError
        if (apiErr != null) {
            return when {
                apiErr.isUnsupportedApi -> ApiAvailabilityStatus.NOT_FOUND
                apiErr.isAuthRequired || apiErr.isSessionExpired -> ApiAvailabilityStatus.AUTH_REQUIRED
                else -> ApiAvailabilityStatus.ERROR
            }
        }

        if (resp.statusCode in 200..299) {
            val format = HuaweiPayloadParser.detectFormat(resp.body)
            return if (format == PayloadFormat.XML || format == PayloadFormat.JSON) {
                ApiAvailabilityStatus.AVAILABLE
            } else if (format == PayloadFormat.EMPTY) {
                ApiAvailabilityStatus.ERROR
            } else {
                // HTML returned for an API path typically means WebUI redirect/block
                ApiAvailabilityStatus.AUTH_REQUIRED
            }
        }

        return ApiAvailabilityStatus.ERROR
    }

    private fun buildEndpointNote(
        spec: ApiDiscoverySpec,
        resp: HiLinkHttpResponse,
        status: ApiAvailabilityStatus
    ): String {
        return when (status) {
            ApiAvailabilityStatus.AVAILABLE -> spec.description
            ApiAvailabilityStatus.AUTH_REQUIRED -> resp.apiError?.userMessage ?: "Требуется авторизация администратора"
            ApiAvailabilityStatus.NOT_FOUND -> "Интерфейс не поддерживается прошивкой (${resp.apiError?.code ?: "HTTP 404"})"
            ApiAvailabilityStatus.FORBIDDEN -> "Доступ к интерфейсу запрещён (HTTP 403)"
            ApiAvailabilityStatus.NOT_CHECKED -> "Не проверено"
            ApiAvailabilityStatus.ERROR -> when {
                !resp.reachable -> resp.errorMessage ?: "Сетевой сбой при запросе"
                resp.apiError != null -> resp.apiError.userMessage
                resp.body.isNullOrBlank() -> "Пустой ответ от роутера (HTTP ${resp.statusCode ?: "—"})"
                else -> "Некорректный ответ (HTTP ${resp.statusCode ?: "—"})"
            }
        }
    }

    private fun buildCapabilityMatrix(
        endpoints: List<DiscoveredApiEndpoint>,
        isAuthenticated: Boolean
    ): List<CapabilityEntry> {
        val groups = listOf(
            GROUP_DEVICE,
            GROUP_MOBILE_NET,
            GROUP_SIGNAL,
            GROUP_TRAFFIC,
            GROUP_WIFI,
            GROUP_CLIENTS
        )
        return groups.map { group ->
            val items = endpoints.filter { it.groupName == group }
            val availableCount = items.count { it.status == ApiAvailabilityStatus.AVAILABLE }
            val authReqCount = items.count { it.status == ApiAvailabilityStatus.AUTH_REQUIRED }
            val notCheckedCount = items.count { it.status == ApiAvailabilityStatus.NOT_CHECKED }
            val notFoundCount = items.count { it.status == ApiAvailabilityStatus.NOT_FOUND }
            val forbiddenCount = items.count { it.status == ApiAvailabilityStatus.FORBIDDEN }

            val groupStatus = when {
                availableCount > 0 -> ApiAvailabilityStatus.AVAILABLE
                !isAuthenticated && (authReqCount > 0 || notCheckedCount == items.size) -> ApiAvailabilityStatus.NOT_CHECKED
                authReqCount > 0 -> ApiAvailabilityStatus.AUTH_REQUIRED
                forbiddenCount == items.size -> ApiAvailabilityStatus.FORBIDDEN
                notFoundCount == items.size -> ApiAvailabilityStatus.NOT_FOUND
                notCheckedCount == items.size -> ApiAvailabilityStatus.NOT_CHECKED
                else -> ApiAvailabilityStatus.ERROR
            }

            val detail = when {
                availableCount > 0 -> "Подтверждено интерфейсов: $availableCount из ${items.size}"
                groupStatus == ApiAvailabilityStatus.NOT_CHECKED -> "Требуется вход администратора для проверки"
                groupStatus == ApiAvailabilityStatus.AUTH_REQUIRED -> "Роутер ограничил доступ без авторизованной сессии"
                groupStatus == ApiAvailabilityStatus.NOT_FOUND -> "Прошивка не предоставляет эти API"
                groupStatus == ApiAvailabilityStatus.FORBIDDEN -> "Доступ запрещён прошивкой"
                else -> "Ошибка опроса интерфейсов"
            }
            CapabilityEntry(groupName = group, status = groupStatus, detail = detail)
        }
    }

    companion object {
        const val GROUP_DEVICE = "Информация об устройстве"
        const val GROUP_MOBILE_NET = "Мобильная сеть"
        const val GROUP_SIGNAL = "LTE-сигнал"
        const val GROUP_TRAFFIC = "Трафик и статистика"
        const val GROUP_WIFI = "Wi-Fi"
        const val GROUP_CLIENTS = "Клиенты Wi-Fi"
    }
}
