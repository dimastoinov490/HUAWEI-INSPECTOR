package com.huawei.routerinspector.hilink

import com.huawei.routerinspector.models.ApiAvailabilityStatus
import com.huawei.routerinspector.models.CapabilityEntry
import com.huawei.routerinspector.models.DiagnosticErrorEntry
import com.huawei.routerinspector.models.DiscoveredApiEndpoint
import com.huawei.routerinspector.models.ProvenanceTag

data class ApiDiscoverySpec(
    val path: String,
    val groupName: String,
    val requiresAuthByDefault: Boolean,
    val provenance: ProvenanceTag,
    val description: String,
    /**
     * `false` for endpoints that must not be polled automatically: `/api/net/plmn-list` starts a
     * PLMN scan that blocks the router's single-threaded WebUI for tens of seconds.
     */
    val autoProbe: Boolean = true,
    /** Optional probe: a timeout means "not provided by this firmware", not a transport error. */
    val optionalProbe: Boolean = false,
    val probeTimeoutMs: Long? = null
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
        // Primary Monitoring (CONFIRMED IN DEX)
        ApiDiscoverySpec("/api/monitoring/status", GROUP_MOBILE_NET, false, ProvenanceTag.CONFIRMED_IN_DEX, "Основной мониторинг: статус, сеть, SIM, батарея, WAN IP, DNS, uptime"),
        ApiDiscoverySpec("/api/monitoring/converged-status", GROUP_MOBILE_NET, true, ProvenanceTag.HYPOTHESIS, "Сводный статус сети"),

        // Device Info (Section 9)
        ApiDiscoverySpec("/api/device/basic_information", GROUP_DEVICE, false, ProvenanceTag.CONFIRMED_IN_DEX, "Базовые сведения об устройстве"),
        ApiDiscoverySpec("/api/device/information", GROUP_DEVICE, true, ProvenanceTag.CONFIRMED_IN_DEX, "Полная информация (IMEI, IMSI, ICCID, Serial, MAC)"),
        ApiDiscoverySpec("/api/system/deviceinfo", GROUP_DEVICE, true, ProvenanceTag.CONFIRMED_IN_DEX, "Системные сведения (Home API)"),
        ApiDiscoverySpec("/api/device/feature-switch", GROUP_DEVICE, true, ProvenanceTag.HYPOTHESIS, "Поддерживаемые функции прошивки"),
        ApiDiscoverySpec("/config/device/config.xml", GROUP_DEVICE, false, ProvenanceTag.HYPOTHESIS, "Статическая конфигурация WebUI"),

        // Network & Operator (Section 9)
        ApiDiscoverySpec("/api/net/current-plmn", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX, "Текущий оператор (FullName, ShortName, Numeric)"),
        ApiDiscoverySpec("/api/net/net-mode", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX, "Режим мобильной сети"),
        ApiDiscoverySpec("/api/net/network", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX, "Настройки сети"),
        ApiDiscoverySpec(
            "/api/net/plmn-list", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX,
            "Список операторов (PLMN)", autoProbe = false
        ),

        // SIM & Dialup & Module Switch (Section 9)
        ApiDiscoverySpec("/api/pin/status", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX, "Статус PIN-кода SIM"),
        ApiDiscoverySpec("/api/pin/simlock", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX, "Статус SIM-lock"),
        ApiDiscoverySpec("/api/dialup/connection", GROUP_MOBILE_NET, true, ProvenanceTag.CONFIRMED_IN_DEX, "Параметры dialup-соединения"),
        ApiDiscoverySpec("/api/dialup/mobile-dataswitch", GROUP_MOBILE_NET, true, ProvenanceTag.HYPOTHESIS, "Переключатель мобильных данных"),
        ApiDiscoverySpec("/api/dialup/profiles", GROUP_MOBILE_NET, true, ProvenanceTag.HYPOTHESIS, "Профили APN"),
        ApiDiscoverySpec("/api/net/net-mode-list", GROUP_MOBILE_NET, true, ProvenanceTag.HYPOTHESIS, "Список режимов сети"),
        ApiDiscoverySpec("/api/global/module-switch", GROUP_DEVICE, false, ProvenanceTag.CONFIRMED_IN_DEX, "Переключатели модулей прошивки"),

        // Radio Signal (NOT ESTABLISHED in DEX; probed gently to verify router firmware support)
        ApiDiscoverySpec(
            "/api/device/signal", GROUP_SIGNAL, true, ProvenanceTag.CONFIRMED_ON_ROUTER,
            "RSRP/RSRQ/SINR/PCI/CellID/Band (подтверждено на E5576-322, HTTP 200)"
        ),
        ApiDiscoverySpec(
            "/api/net/signal-para", GROUP_SIGNAL, true, ProvenanceTag.NOT_ESTABLISHED,
            "Расширенные радиопараметры (не подтверждено для E5576-322)",
            optionalProbe = true, probeTimeoutMs = 3_000L
        ),

        // Traffic (Section 9)
        ApiDiscoverySpec("/api/monitoring/traffic-statistics", GROUP_TRAFFIC, true, ProvenanceTag.CONFIRMED_IN_DEX, "Объём трафика и время подключения"),
        ApiDiscoverySpec("/api/monitoring/month_statistics", GROUP_TRAFFIC, true, ProvenanceTag.CONFIRMED_IN_DEX, "Помесячная статистика трафика"),
        ApiDiscoverySpec("/api/monitoring/start_date", GROUP_TRAFFIC, true, ProvenanceTag.CONFIRMED_IN_DEX, "Дата начала учётного периода трафика"),
        ApiDiscoverySpec("/api/monitoring/statistics_3days", GROUP_TRAFFIC, true, ProvenanceTag.CONFIRMED_IN_DEX, "Статистика трафика за 3 дня"),
        ApiDiscoverySpec("/api/monitoring/get-statistic-by-day", GROUP_TRAFFIC, true, ProvenanceTag.CONFIRMED_IN_DEX, "Статистика трафика по дням"),

        // Wi-Fi & Clients (Section 9)
        ApiDiscoverySpec("/api/wlan/guesttime-setting", GROUP_WIFI, true, ProvenanceTag.HYPOTHESIS, "Настройки гостевого Wi-Fi (время действия)"),
        ApiDiscoverySpec("/api/wlan/wps-switch", GROUP_WIFI, true, ProvenanceTag.HYPOTHESIS, "Статус WPS"),
        ApiDiscoverySpec("/api/wlan/multi-macfilter-settings-ex", GROUP_WIFI, true, ProvenanceTag.HYPOTHESIS, "Настройки MAC-фильтра"),
        ApiDiscoverySpec("/api/wlan/basic-settings", GROUP_WIFI, true, ProvenanceTag.CONFIRMED_IN_DEX, "Основные настройки Wi-Fi (SSID, канал)"),
        ApiDiscoverySpec("/api/wlan/multi-basic-settings", GROUP_WIFI, true, ProvenanceTag.CONFIRMED_IN_DEX, "Расширенные настройки SSID/диапазона"),
        ApiDiscoverySpec("/api/wlan/security-settings", GROUP_WIFI, true, ProvenanceTag.HYPOTHESIS, "Настройки безопасности Wi-Fi"),
        ApiDiscoverySpec("/api/wlan/status-switch-settings", GROUP_WIFI, true, ProvenanceTag.HYPOTHESIS, "Состояние беспроводного интерфейса"),
        ApiDiscoverySpec("/api/wlan/host-list", GROUP_CLIENTS, true, ProvenanceTag.CONFIRMED_IN_DEX, "Список подключённых клиентов Wi-Fi"),
        ApiDiscoverySpec("/api/wlan/station-information", GROUP_CLIENTS, true, ProvenanceTag.CONFIRMED_IN_DEX, "Сведения о Wi-Fi станциях"),
        ApiDiscoverySpec("/api/sms/sms-count", GROUP_DEVICE, true, ProvenanceTag.HYPOTHESIS, "Счётчик SMS"),
        ApiDiscoverySpec("/api/diagnosis/time_reboot", GROUP_DEVICE, true, ProvenanceTag.HYPOTHESIS, "Расписание автоперезагрузки"),
        ApiDiscoverySpec("/api/lan/HostInfo", GROUP_CLIENTS, true, ProvenanceTag.CONFIRMED_IN_DEX, "Клиенты локальной сети (HostInfo)"),
        ApiDiscoverySpec("/api/ntwk/lan_host", GROUP_CLIENTS, true, ProvenanceTag.CONFIRMED_IN_DEX, "Клиенты локальной сети (lan_host)")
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
                        provenance = spec.provenance,
                        note = "Не проверено (требуется авторизация)"
                    )
                )
                continue
            }

            if (!spec.autoProbe) {
                discovered.add(
                    DiscoveredApiEndpoint(
                        path = spec.path,
                        groupName = spec.groupName,
                        format = "—",
                        status = ApiAvailabilityStatus.NOT_CHECKED,
                        provenance = spec.provenance,
                        note = "Не опрашивается автоматически: ${spec.description}. " +
                            "Запрос запускает длительную операцию роутера и выполняется только вручную"
                    )
                )
                continue
            }

            val resp = client.authorizedGet(
                baseUrl = baseUrl,
                path = spec.path,
                reloginProvider = if (isAuthenticated) reloginProvider else null,
                timeoutMs = spec.probeTimeoutMs
            )
            responses[spec.path] = resp

            val formatLabel = when (HuaweiPayloadParser.detectFormat(resp.body)) {
                PayloadFormat.XML -> "XML"
                PayloadFormat.JSON -> "JSON"
                PayloadFormat.HTML -> "HTML"
                PayloadFormat.EMPTY -> "Пусто"
                PayloadFormat.OTHER -> "Текст"
            }

            var status = classifyResponse(resp)
            if (spec.optionalProbe && !resp.reachable && resp.timedOut) {
                status = ApiAvailabilityStatus.NOT_FOUND
            }
            val effectiveProvenance = if (status == ApiAvailabilityStatus.AVAILABLE) {
                ProvenanceTag.CONFIRMED_ON_ROUTER
            } else {
                spec.provenance
            }
            val note = buildEndpointNote(spec, resp, status)

            discovered.add(
                DiscoveredApiEndpoint(
                    path = spec.path,
                    groupName = spec.groupName,
                    format = formatLabel,
                    status = status,
                    httpCode = resp.statusCode,
                    apiErrorCode = resp.apiError?.code,
                    redirectLocation = resp.redirectLocation,
                    cookiesPreserved = resp.cookiesPreserved,
                    csrfPreserved = resp.csrfPreserved,
                    latencyMs = resp.latencyMs,
                    provenance = effectiveProvenance,
                    note = note
                )
            )

            if (status == ApiAvailabilityStatus.ERROR || status == ApiAvailabilityStatus.REDIRECT_307) {
                errors.add(
                    DiagnosticErrorEntry(
                        source = spec.path,
                        title = if (status == ApiAvailabilityStatus.REDIRECT_307) {
                            "HTTP ${resp.statusCode ?: 307} на ${spec.path}"
                        } else {
                            "Ошибка чтения ${spec.path}"
                        },
                        explanation = note,
                        technicalDetail = resp.redirectLocation?.let { "Location: $it" }
                            ?: resp.errorType
                            ?: resp.apiError?.rawMessage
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
        if (resp.statusCode in 300..399) return ApiAvailabilityStatus.REDIRECT_307
        if (resp.statusCode == 404) return ApiAvailabilityStatus.NOT_FOUND
        if (resp.statusCode == 401) return ApiAvailabilityStatus.AUTH_REQUIRED
        if (resp.statusCode == 403) return ApiAvailabilityStatus.FORBIDDEN
        if (resp.endpointUnsupported) return ApiAvailabilityStatus.NOT_FOUND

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
            return when (format) {
                PayloadFormat.XML, PayloadFormat.JSON -> ApiAvailabilityStatus.AVAILABLE
                PayloadFormat.EMPTY -> ApiAvailabilityStatus.ERROR
                else -> ApiAvailabilityStatus.AUTH_REQUIRED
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
            ApiAvailabilityStatus.REDIRECT_307 -> resp.redirectDiagnosis
                ?: "HTTP ${resp.statusCode ?: 307} -> ${resp.redirectLocation ?: "Location не указан"} (возможен редирект из-за отсутствия SessionID или маршрута WebUI)"
            ApiAvailabilityStatus.NOT_FOUND -> when {
                resp.endpointUnsupported ->
                    "Не поддерживается этой прошивкой: роутер ответил 100003 при подтверждённой " +
                        "активной сессии, то есть путь не опубликован (альтернативы — в подтверждённых API)"
                spec.optionalProbe && resp.timedOut ->
                    "Не поддерживается: нет ответа за ${spec.probeTimeoutMs ?: 3_000} мс " +
                        "(подтверждённая альтернатива — /api/monitoring/status)"
                else -> "Не поддерживается прошивкой (${resp.apiError?.code ?: "HTTP 404"})"
            }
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
            val redirectCount = items.count { it.status == ApiAvailabilityStatus.REDIRECT_307 }
            val notCheckedCount = items.count { it.status == ApiAvailabilityStatus.NOT_CHECKED }
            val notFoundCount = items.count { it.status == ApiAvailabilityStatus.NOT_FOUND }
            val forbiddenCount = items.count { it.status == ApiAvailabilityStatus.FORBIDDEN }

            val groupStatus = when {
                availableCount > 0 -> ApiAvailabilityStatus.AVAILABLE
                !isAuthenticated && (authReqCount > 0 || notCheckedCount == items.size) -> ApiAvailabilityStatus.NOT_CHECKED
                authReqCount > 0 -> ApiAvailabilityStatus.AUTH_REQUIRED
                redirectCount > 0 -> ApiAvailabilityStatus.REDIRECT_307
                forbiddenCount == items.size -> ApiAvailabilityStatus.FORBIDDEN
                notFoundCount == items.size -> ApiAvailabilityStatus.NOT_FOUND
                notCheckedCount == items.size -> ApiAvailabilityStatus.NOT_CHECKED
                else -> ApiAvailabilityStatus.ERROR
            }

            val detail = when {
                availableCount > 0 -> "Подтверждено интерфейсов: $availableCount из ${items.size}"
                groupStatus == ApiAvailabilityStatus.NOT_CHECKED -> "Требуется вход для проверки"
                groupStatus == ApiAvailabilityStatus.AUTH_REQUIRED -> "Роутер ограничил доступ без авторизованной сессии"
                groupStatus == ApiAvailabilityStatus.REDIRECT_307 -> "Роутер вернул HTTP 307 (проверьте Location, SessionID cookie или адрес)"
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
        const val GROUP_SIGNAL = "Радиосигнал (LTE/3G)"
        const val GROUP_TRAFFIC = "Трафик и статистика"
        const val GROUP_WIFI = "Wi-Fi"
        const val GROUP_CLIENTS = "Клиенты Wi-Fi"
    }
}
