package com.huawei.routerinspector.hilink

/**
 * Evidence level of one router call.
 *
 * The labels are the ones used by the task and by the research report. A call never moves up a
 * level because the code compiles or a mock test passes: only source code, a WebUI document or a
 * real router answer can do that.
 */
enum class EvidenceLevel(val code: String, val labelRu: String) {
    CONFIRMED_IN_SOURCE("CONFIRMED IN SOURCE", "Подтверждено исходниками"),
    CONFIRMED_IN_WEBUI("CONFIRMED IN WEBUI", "Подтверждено WebUI"),
    CONFIRMED_ON_ROUTER("CONFIRMED ON ROUTER", "Подтверждено на роутере"),
    CONFIRMED_IN_FIRMWARE_PACKAGE("CONFIRMED IN FIRMWARE PACKAGE", "Подтверждено в пакете прошивки"),
    PARTIALLY_CONFIRMED("PARTIALLY CONFIRMED", "Подтверждено частично"),
    HYPOTHESIS("HYPOTHESIS", "Гипотеза"),
    NOT_ESTABLISHED("NOT ESTABLISHED", "Не установлено"),
    UNSUPPORTED("UNSUPPORTED", "Не поддерживается")
}

/**
 * One endpoint with the facts that are known about it.
 *
 * [detail] must name the evidence source. It is shown in the app, so it stays short.
 */
data class EndpointEvidence(
    val path: String,
    val method: String,
    val level: EvidenceLevel,
    val detail: String
) {
    val display: String get() = "${level.code} · $method $path"
}

/**
 * Evidence book for the Wi-Fi, repeater, online-update, `;enp` and SIM calls.
 *
 * Source of the entries: `public/assets/aistudio/Huawei_HiLink_9.0.1.323…txt` (DEX reverse
 * engineering of com.huawei.mw 9.0.1.323), the WebUI Research Scanner catalogue in this app, and
 * the code in this repository. No real router was contacted while this book was written.
 *
 * Important: a path present in the APK proves the URL and, at best, a response model. It does not
 * prove the HTTP method of a write, the request body, the mandatory fields, the CSRF header, the
 * body encryption or the error handling of that write.
 */
object ApiEvidenceBook {

    // ---- Wi-Fi settings -------------------------------------------------------------------

    /** GET is used by the app to read the SSID blocks before a write. */
    val multiBasicSettingsRead = EndpointEvidence(
        path = "/api/wlan/multi-basic-settings",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Путь и блок Ssid есть в APK (DEX). Структура ответа на реальном роутере не снята."
    )

    /**
     * The write that the app uses. The DEX only shows that encrypted Content-Type variants
     * (`;enc`, `;enp`) exist; it does not show the RSA layout, the field list or the reply.
     */
    val multiBasicSettingsWrite = EndpointEvidence(
        path = "/api/wlan/multi-basic-settings",
        method = "POST ;enp",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "В DEX есть только суффикс ;enp. Тело RSA, обязательные поля, CSRF и ответ не подтверждены."
    )

    /**
     * Channel and 802.11 mode. The app posts the field set it read back, so an unknown field is
     * kept. The write itself is not in the captured material.
     */
    val multiSecuritySettingsWrite = EndpointEvidence(
        path = "/api/wlan/multi-security-settings-ex",
        method = "POST",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Путь и поля WifiChannel/WifiMode есть только в каталоге приложения. " +
            "Метод, обязательные поля и ответ на E5576-322 не сняты."
    )

    /** WPS switch. Only the path is known; the reply and the field names are not. */
    val wpsSwitchWrite = EndpointEvidence(
        path = "/api/wlan/wps-switch",
        method = "POST",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Путь из каталога приложения. Тело запроса и ответ не подтверждены."
    )

    /** Guest Wi-Fi switch and timer. */
    val guestWifiWrite = EndpointEvidence(
        path = "/api/wlan/guestwifi, /api/wlan/guesttime-setting",
        method = "POST",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Пути из каталога приложения. Поля Enable/WifiGuestEnable и ответ не подтверждены."
    )

    /** GET of the public key that the `;enp` body needs. */
    val webserverPublicKey = EndpointEvidence(
        path = "/api/webserver/publickey",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Путь и ключи encpubkeyn/encpubkeye есть в APK (DEX)."
    )

    // ---- Repeater -------------------------------------------------------------------------

    val stationInformation = EndpointEvidence(
        path = "/api/wlan/station-information",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Путь Wi-Fi станций есть в APK (DEX). Поля статуса репитера не подтверждены."
    )

    val wifiScan = EndpointEvidence(
        path = "/api/wlan/wifiscan",
        method = "GET/POST",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Нет ни в APK, ни в снятом WebUI. Метод, тело Scan=1 и ответ не подтверждены."
    )

    val wifiScanResult = EndpointEvidence(
        path = "/api/wlan/wifiscanresult",
        method = "GET",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Нет ни в APK, ни в снятом WebUI. Имена блоков результата не подтверждены."
    )

    val wifiAddProfile = EndpointEvidence(
        path = "/api/wlan/wifiaddprofile",
        method = "POST",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Нет ни в APK, ни в снятом WebUI. Поля AP, WifiStatus и ответ не подтверждены."
    )

    val wifiDial = EndpointEvidence(
        path = "/api/wlan/wifidial",
        method = "POST",
        level = EvidenceLevel.NOT_ESTABLISHED,
        detail = "Нет ни в APK, ни в снятом WebUI. Тело запроса и ответ не подтверждены."
    )

    val wifiProfile = EndpointEvidence(
        path = "/api/wlan/wifiprofile",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Путь есть только в каталоге приложения. В APK не найден, на роутере не проверен."
    )

    // ---- Online update --------------------------------------------------------------------

    val onlineUpdateStatus = EndpointEvidence(
        path = "/api/online-update/status",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "В APK не найден. Путь из каталога приложения, ответ на роутере не снят."
    )

    val onlineUpdateCheck = EndpointEvidence(
        path = "/api/online-update/check-new-version",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "В APK не найден. В WebUI других сборок HiLink это POST с пустым телом. " +
            "Ответ и обязательные поля на E5576-322 не сняты."
    )

    val onlineUpdateUrlList = EndpointEvidence(
        path = "/api/online-update/url-list",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Путь из JS других сборок HiLink. На E5576-322 не проверен."
    )

    val onlineUpdateAckNewVersion = EndpointEvidence(
        path = "/api/online-update/ack-newversion",
        method = "POST",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Путь из JS других сборок HiLink. Тело и смысл значения не подтверждены."
    )

    val onlineUpdateCancelDownload = EndpointEvidence(
        path = "/api/online-update/cancel-downloading",
        method = "POST",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Путь из JS других сборок HiLink. Есть сообщения о перезагрузке после вызова."
    )

    val deviceUploadConfigFile = EndpointEvidence(
        path = "/api/device/uploadconfigfile",
        method = "POST multipart",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Известен как загрузка файла конфигурации (поле configurefilename), не прошивки. " +
            "Для E5576-322 не подтверждён."
    )

    val updateConfigDocument = EndpointEvidence(
        path = "/config/update/config.xml",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Документ с адресом сервера обновлений в других сборках HiLink. На E5576-322 не снят."
    )

    // ---- Configuration backup (wave 4 final) ------------------------------------------------

    /**
     * Documented backup trigger. Control 3 means "backup configuration" in the open HiLink
     * clients; Control 2 is a settings reset. The app never sends this write.
     */
    val deviceControlBackup = EndpointEvidence(
        path = "/api/device/control",
        method = "POST (Control=3)",
        level = EvidenceLevel.PARTIALLY_CONFIRMED,
        detail = "Открытые клиенты HiLink (Salamek/huawei-lte-api, pearlxcore/Huawei-Router-Tool) " +
            "называют Control 3 резервной копией конфигурации, а Control 2 — сбросом. " +
            "Ответ E5576-322 не снят, поэтому приложение этот запрос не отправляет."
    )

    /** The file that the router serves after the trigger. */
    val nvramBackupDownload = EndpointEvidence(
        path = "/nvram.bak",
        method = "GET",
        level = EvidenceLevel.PARTIALLY_CONFIRMED,
        detail = "Адрес файла копии после запуска, нужна сессия администратора. Те же источники " +
            "описывают содержимое как base64-дамп NVRAM. Ни один открытый проект его не разбирает. " +
            "На E5576-322 не снято."
    )

    // ---- Monitoring (wave 2) ---------------------------------------------------------------

    /** Radio measurements. The app reads them; E5576-322 answers only partly (bars on status). */
    val deviceSignal = EndpointEvidence(
        path = "/api/device/signal",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Путь и поля rssi/rsrp/rsrq/sinr/cell_id/pci/band/earfcn есть в APK. " +
            "Ответ E5576-322 не снят, поэтому пустые поля честно показываются как «Не подтверждено»."
    )

    val signalPara = EndpointEvidence(
        path = "/api/net/signal-para",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Путь есть в каталоге приложения. Состав ответа и поддержка E5576-322 не подтверждены."
    )

    val trafficStatistics = EndpointEvidence(
        path = "/api/monitoring/traffic-statistics",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Путь и счётчики CurrentDownload/TotalDownload есть в APK. READ-ONLY."
    )

    val hostList = EndpointEvidence(
        path = "/api/wlan/host-list",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Путь есть в APK. Поля HostName/MacAddress/Active зависят от прошивки, " +
            "поэтому пустое имя заменяется нейтральной подписью."
    )

    val stationListInfo = EndpointEvidence(
        path = "/api/wlan/station-information",
        method = "GET",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE,
        detail = "Список Wi-Fi станций. READ-ONLY; используется для списка клиентов и репитера."
    )

    // ---- SIM ------------------------------------------------------------------------------

    /**
     * Field names are in the APK, but the meaning of each value is not. 0 and 4 are different
     * states, and 255 belongs to the PIN answer, not to the monitoring answer.
     */
    val simStatus = EndpointEvidence(
        path = "/api/monitoring/status (SimStatus)",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Поле есть в APK. Таблица значений не подтверждена: 0, 4 и 255 имеют разный смысл."
    )

    val pinSimState = EndpointEvidence(
        path = "/api/pin/status (SimState)",
        method = "GET",
        level = EvidenceLevel.HYPOTHESIS,
        detail = "Поле есть в APK. Значение 255 читается как «нет SIM» только в ответе PIN."
    )

    val all: List<EndpointEvidence> = listOf(
        multiBasicSettingsRead,
        multiBasicSettingsWrite,
        multiSecuritySettingsWrite,
        wpsSwitchWrite,
        guestWifiWrite,
        webserverPublicKey,
        stationInformation,
        wifiScan,
        wifiScanResult,
        wifiAddProfile,
        wifiDial,
        wifiProfile,
        onlineUpdateStatus,
        onlineUpdateCheck,
        onlineUpdateUrlList,
        onlineUpdateAckNewVersion,
        onlineUpdateCancelDownload,
        deviceUploadConfigFile,
        updateConfigDocument,
        deviceControlBackup,
        nvramBackupDownload,
        deviceSignal,
        signalPara,
        trafficStatistics,
        hostList,
        stationListInfo,
        simStatus,
        pinSimState
    )

    fun find(path: String, method: String): EndpointEvidence? =
        all.firstOrNull { it.path == path && it.method.equals(method, ignoreCase = true) }

    /** Text for the Firmware Manager: what is proven about the update path and what is not. */
    fun firmwareSummary(): String = buildString {
        appendLine("Проверка версии: ${onlineUpdateCheck.level.code}, ${onlineUpdateStatus.level.code}.")
        appendLine("Список компонентов: ${onlineUpdateUrlList.level.code}.")
        appendLine("Подтверждение версии: ${onlineUpdateAckNewVersion.level.code}.")
        appendLine("Загрузка файла конфигурации: ${deviceUploadConfigFile.level.code}.")
        append("Локальная загрузка BIN: NOT ESTABLISHED.")
    }

    /** Text for the backup screen: what is documented about the backup flow. */
    fun backupSummary(): String = buildString {
        appendLine("Запуск копии: ${deviceControlBackup.level.code} (POST Control=3, не отправляется).")
        appendLine("Файл копии: ${nvramBackupDownload.level.code}.")
        appendLine("Загрузка конфигурации: ${deviceUploadConfigFile.level.code}.")
        append("Расшифровка nvram.bak: NOT ESTABLISHED.")
    }

    /** Text for the monitor screens: which read calls feed the history. */
    fun monitoringSummary(): String = buildString {
        appendLine("Сигнал: ${deviceSignal.level.code}, ${signalPara.level.code}.")
        appendLine("Трафик: ${trafficStatistics.level.code}.")
        appendLine("Клиенты: ${hostList.level.code}, ${stationListInfo.level.code}.")
        append("История хранится только на телефоне.")
    }

    /** Text for the Wi-Fi settings screen: read and write status of each group. */
    fun wifiSettingsSummary(): String = buildString {
        appendLine("Чтение SSID: ${multiBasicSettingsRead.level.code}.")
        appendLine("Запись SSID и пароля: ${multiBasicSettingsWrite.level.code}.")
        appendLine("Канал и режим: ${multiSecuritySettingsWrite.level.code}.")
        appendLine("WPS: ${wpsSwitchWrite.level.code}.")
        append("Гостевая сеть: ${guestWifiWrite.level.code}.")
    }

    /** Text for the repeater screen: what is proven and what is not. */
    fun repeaterSummary(): String = buildString {
        appendLine("Сканирование: ${wifiScan.level.code}, ${wifiScanResult.level.code}.")
        appendLine("Сохранённые профили: ${wifiProfile.level.code}.")
        appendLine("Подключение: ${wifiAddProfile.level.code}, ${wifiDial.level.code}.")
        append("Данные с реального роутера в этом отчёте отсутствуют.")
    }
}
