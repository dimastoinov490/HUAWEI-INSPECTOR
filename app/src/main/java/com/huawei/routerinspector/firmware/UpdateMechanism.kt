package com.huawei.routerinspector.firmware

import com.huawei.routerinspector.hilink.EvidenceLevel

/**
 * The stock Huawei update chain, step by step.
 *
 * The status of every step is what this project can support TODAY. It is not copied from another
 * Huawei model: no E5576-322 WebUI source and no E5576-322 BIN were available while this file was
 * written. A step that no source confirms stays [UpdateStepStatus.UNKNOWN] or
 * [UpdateStepStatus.NOT_SUPPORTED], and it never turns into a working upload button.
 */
enum class UpdateStepStatus(val labelRu: String, val level: EvidenceLevel) {
    CONFIRMED_IN_APP("Подтверждено в приложении", EvidenceLevel.CONFIRMED_IN_SOURCE),
    CONFIRMED_IN_WEBUI("Подтверждено в WebUI", EvidenceLevel.CONFIRMED_IN_WEBUI),
    CONF_MERGED("Подтверждено пакетом прошивки", EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE),
    HYPOTHESIS("Гипотеза", EvidenceLevel.HYPOTHESIS),
    UNKNOWN("Не установлено", EvidenceLevel.NOT_ESTABLISHED),
    NOT_SUPPORTED("Не поддерживается", EvidenceLevel.UNSUPPORTED),
    NEEDS_DEVICE("Нужна проверка на роутере", EvidenceLevel.NOT_ESTABLISHED)
}

data class UpdateChainStep(
    val number: Int,
    val title: String,
    val status: UpdateStepStatus,
    val detail: String
)

/** How a firmware file could reach the router. */
enum class TransferFeasibility(val labelRu: String) {
    CONFIRMED("Подтверждено"),
    POSSIBLE_NOT_PROVEN("Возможно, но не доказано"),
    NOT_SUPPORTED("Не поддерживается"),
    INSUFFICIENT_DATA("Недостаточно данных")
}

data class FirmwareTransferOption(
    val name: String,
    val feasibility: TransferFeasibility,
    val detail: String,
    val risks: String
)

object UpdateMechanismResearch {

    val steps: List<UpdateChainStep> = listOf(
        UpdateChainStep(
            1, "Проверка наличия обновления", UpdateStepStatus.UNKNOWN,
            "Путь /api/online-update/check-new-version найден только в каталоге приложения. " +
                "Ответ E5576-322 не снят, поэтому сама проверка не подтверждена."
        ),
        UpdateChainStep(
            2, "Получение информации о версии", UpdateStepStatus.UNKNOWN,
            "Поля версии в ответе online-update не подтверждены. Версия WebUI и прошивки " +
                "читается из /api/device/information (CONFIRMED IN SOURCE)."
        ),
        UpdateChainStep(
            3, "Получение источника прошивки", UpdateStepStatus.UNKNOWN,
            "Список компонентов /api/online-update/url-list — гипотеза. Реальный сервер " +
                "Huawei и правило выбора файла для E5576-322 не установлены."
        ),
        UpdateChainStep(
            4, "Проверка модели устройства", UpdateStepStatus.NEEDS_DEVICE,
            "Проверка модели есть в любом штатном обновлении, но её место (WebUI, загрузчик, " +
                "подписанный пакет) для E5576-322 не установлено."
        ),
        UpdateChainStep(
            5, "Загрузка файла", UpdateStepStatus.UNKNOWN,
            "Официальный механизм загрузки на E5576-322 не обнаружен. Локальная форма загрузки " +
                "в WebUI этой модели не снята."
        ),
        UpdateChainStep(
            6, "Проверка целостности", UpdateStepStatus.CONF_MERGED,
            "BIN-контейнер Balong содержит CRC-16 заголовков и блоков данных. Проверка целостности " +
                "перед установкой вероятна, но порядок проверки неизвестен."
        ),
        UpdateChainStep(
            7, "Проверка подписи", UpdateStepStatus.HYPOTHESIS,
            "У контейнера есть хвостовой блок длиной 2958/2694/1110/846/3750 байт. Это размеры " +
                "блока подписи balongflash, но формат и ключ E5576-322 не подтверждены, и приложение " +
                "не проверяет подпись."
        ),
        UpdateChainStep(
            8, "Подготовка файла", UpdateStepStatus.UNKNOWN,
            "Распаковка и раскладка разделов выполняются загрузчиком. Точки вызова для E5576-322 " +
                "не установлены."
        ),
        UpdateChainStep(
            9, "Передача в механизм установки", UpdateStepStatus.UNKNOWN,
            "Протокол передачи (HTTP-форма, USB, Fastboot-подобный канал) не подтверждён."
        ),
        UpdateChainStep(
            10, "Установка", UpdateStepStatus.UNKNOWN,
            "Команда установки и её авторизация не подтверждены. Приложение не отправляет её."
        ),
        UpdateChainStep(
            11, "Перезагрузка", UpdateStepStatus.CONFIRMED_IN_APP,
            "Приложение умеет перезагрузить роутер через /api/device/reboot, но в рамках волны 2 " +
                "эта команда не выполняется и не связана с обновлением."
        ),
        UpdateChainStep(
            12, "Получение результата", UpdateStepStatus.UNKNOWN,
            "Статус /api/online-update/status — гипотеза. Поля прогресса и ошибок E5576-322 не сняты."
        ),
        UpdateChainStep(
            13, "Проверка новой версии", UpdateStepStatus.CONFIRMED_IN_APP,
            "После перезагрузки приложение может заново прочитать /api/device/information и сравнить " +
                "версию. Это единственный шаг, который уже работает в приложении."
        )
    )

    val transferOptions: List<FirmwareTransferOption> = listOf(
        FirmwareTransferOption(
            name = "Локальный HTTP-сервер на Android",
            feasibility = TransferFeasibility.POSSIBLE_NOT_PROVEN,
            detail = "Телефон может отдать BIN по своему IP в Wi-Fi сети роутера. Нужен адрес, " +
                "который роутер принимает как источник обновления. Такой адрес для E5576-322 не найден.",
            risks = "Если роутер начнёт загрузку и не проверит файл, возможна потеря устройства."
        ),
        FirmwareTransferOption(
            name = "Штатная форма загрузки WebUI",
            feasibility = TransferFeasibility.INSUFFICIENT_DATA,
            detail = "В WebUI других моделей Huawei есть страница выбора файла. Для E5576-322 её " +
                "разметка и путь POST не сняты, поэтому запрос не строится.",
            risks = "Неизвестные POST-запросы запрещены: это изменяющая операция."
        ),
        FirmwareTransferOption(
            name = "Официальный механизм online-update",
            feasibility = TransferFeasibility.INSUFFICIENT_DATA,
            detail = "Пути /api/online-update/* есть только в каталоге приложения. Серверный протокол " +
                "и проверка модели не подтверждены.",
            risks = "Проверка требует запросов к роутеру, которые не разрешены в этой волне."
        ),
        FirmwareTransferOption(
            name = "USB / Fastboot-подобный режим",
            feasibility = TransferFeasibility.NOT_SUPPORTED,
            detail = "У E5576-322 нет подтверждённого режима загрузки по USB. Обход загрузчика " +
                "не рассматривается.",
            risks = "Обход Secure Boot запрещён правилами проекта."
        )
    )

    val customFirmwareConclusion: String =
        "Установка Custom Firmware на E5576-322 не подтверждена. " +
            "Не установлены: формат проверки подписи, проверка модели, способ передачи файла и " +
            "команда установки. Приложение не передаёт и не устанавливает прошивку."

    fun summaryLines(): List<String> = listOf(
        "Штатное обновление: цепочка из 13 шагов, подтверждённых шагов — " +
            steps.count { it.status == UpdateStepStatus.CONFIRMED_IN_APP || it.status == UpdateStepStatus.CONF_MERGED } + ".",
        "Локальная передача BIN: ${TransferFeasibility.INSUFFICIENT_DATA.labelRu}.",
        "Custom Firmware: не подтверждена."
    )

    /** The exact answers that the wave 2 report must give. */
    fun researchAnswers(): List<Pair<String, String>> = listOf(
        "Как штатный роутер принимает обновления?" to
            "Не установлено для E5576-322. Известны только шаги и пути online-update из каталога.",
        "Как проверяет BIN?" to
            "CRC-16 в контейнере подтверждён структурой Balong. Проверка подписи и модели вероятна, " +
                "но место и алгоритм не подтверждены.",
        "Есть ли подтверждённая проверка подписи?" to
            "Нет. Найден только хвостовой блок известной длины, содержимое не проверено.",
        "Есть ли подтверждённая проверка модели?" to
            "Нет. Модель видна в имени файла, внутри контейнера её поле не подтверждено.",
        "Возможно ли передать файл локально?" to
            "Возможно технически, но для E5576-322 не доказано: нет подтверждённого адреса приёма.",
        "Есть ли подтверждённый механизм локальной установки?" to
            "Нет.",
        "Возможна ли установка Custom Firmware?" to
            "Не подтверждено. Приложение этого не делает.",
        "Какие препятствия остаются?" to
            "Нет WebUI E5576-322, нет BIN этой модели, нет подтверждённого протокола передачи и " +
                "проверки подписи.",
        "Какие дополнительные данные нужны?" to
            "Снятый WebUI E5576-322, оригинальный BIN E5576-322, журнал штатного обновления и " +
                "read-only ответы online-update на этой модели."
    )
}

/**
 * Recovery options for a failed update.
 *
 * No recovery button exists in the app. Every option below is a fact about the device family, and
 * each one needs hardware or a confirmed bootloader mode that this project has not seen.
 */
data class RecoveryOption(
    val name: String,
    val level: EvidenceLevel,
    val detail: String,
    val needs: String?
)

object RecoveryResearch {

    val options: List<RecoveryOption> = listOf(
        RecoveryOption(
            name = "Сброс через WebUI",
            level = EvidenceLevel.CONFIRMED_IN_SOURCE,
            detail = "Приложение знает путь /api/device/restore (сброс настроек). Это НЕ восстановление " +
                "прошивки: сброс настроек не возвращает повреждённый раздел.",
            needs = null
        ),
        RecoveryOption(
            name = "Режим восстановления (recovery)",
            level = EvidenceLevel.NOT_ESTABLISHED,
            detail = "Для E5576-322 в этом проекте не подтверждён ни режим, ни способ входа в него.",
            needs = "Документация загрузчика или снятая последовательность включения."
        ),
        RecoveryOption(
            name = "USB-канал / сервисный интерфейс",
            level = EvidenceLevel.UNSUPPORTED,
            detail = "Нет подтверждённого режима загрузки по USB для E5576-322. Обход Secure Boot запрещён.",
            needs = "Официальная сервисная документация. Приложение не пишет в загрузчик."
        ),
        RecoveryOption(
            name = "Аппаратный программатор (SPI/eMMC дамп)",
            level = EvidenceLevel.NOT_ESTABLISHED,
            detail = "Восстановление возможно только при наличии полного дампа и доступа к плате. " +
                "Это не функция приложения.",
            needs = "Разбор устройства, программатор, полный дамп рабочей платы."
        )
    )

    val conclusion: String =
        "Подтверждённого программного восстановления прошивки E5576-322 нет. Сброс настроек не " +
            "восстанавливает прошивку. Кнопок восстановления в приложении нет."

    fun summaryLines(): List<String> = options.map { "${it.name}: ${it.level.code}" } + conclusion
}
