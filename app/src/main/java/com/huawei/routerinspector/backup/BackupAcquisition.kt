package com.huawei.routerinspector.backup

import com.huawei.routerinspector.hilink.EvidenceLevel

/**
 * How the router makes a configuration backup, as far as public sources prove it.
 *
 * The app does not call any of these endpoints. The WebUI trigger is a write
 * (`POST /api/device/control` with `<Control>3</Control>`), and the project rules forbid a write
 * that was not captured on this model. The screen only shows the documented steps, so the user can
 * repeat them by hand in the WebUI and then import the saved file.
 *
 * Source of the facts: the open HiLink clients `Salamek/huawei-lte-api`
 * (`huawei_lte_api/enums/device.py`) and `pearlxcore/Huawei-Router-Tool` (`API_Remarks.cs`). Both
 * describe Control 3 as "backup configuration", the file at `http://192.168.8.1/nvram.bak`, and
 * the payload as a base64-encoded NVRAM dump. Neither project parses or decrypts the file.
 * No router of this model answered during the research.
 */
object BackupAcquisition {

    /** One documented step of the stock backup flow. */
    data class Step(
        val number: Int,
        val title: String,
        val detail: String,
        val level: EvidenceLevel
    )

    /** Backup trigger. This is a write, so the app never sends it. */
    val controlBackup = Step(
        number = 1,
        title = "Запуск копии в WebUI",
        detail = "WebUI отправляет POST /api/device/control с телом <Control>3</Control>. " +
            "Публичные клиенты HiLink описывают значение 3 как «резервная копия конфигурации». " +
            "Значение 2 в том же перечислении — сброс настроек, его нельзя путать с копией.",
        level = EvidenceLevel.PARTIALLY_CONFIRMED
    )

    /** Documented download path of the produced file. */
    val fileDownload = Step(
        number = 2,
        title = "Скачивание файла",
        detail = "После запуска файл доступен по адресу http://192.168.8.1/nvram.bak. " +
            "Загрузка требует активной сессии администратора. Имя файла и адрес описаны в тех же " +
            "открытых клиентах; ответ E5576-322 не снят.",
        level = EvidenceLevel.PARTIALLY_CONFIRMED
    )

    /** What the payload is reported to be. */
    val payloadShape = Step(
        number = 3,
        title = "Содержимое файла",
        detail = "Те же клиенты называют файл NVRAM-дампом в base64. Ни один открытый проект " +
            "не разбирает и не расшифровывает его, поэтому алгоритм и ключ остаются неизвестными. " +
            "Приложение проверяет обёртку base64 локально и разбирает байты после декодирования.",
        level = EvidenceLevel.PARTIALLY_CONFIRMED
    )

    /** What the app does with the file. */
    val importStep = Step(
        number = 4,
        title = "Импорт в приложение",
        detail = "Сохранённый файл выбирается на экране «Резервные копии». Копия остаётся на " +
            "телефоне, разбор идёт локально, секреты маскируются, ничего не отправляется в сеть.",
        level = EvidenceLevel.CONFIRMED_IN_SOURCE
    )

    val steps: List<Step> = listOf(controlBackup, fileDownload, payloadShape, importStep)

    /** Why the app does not download the file by itself. */
    const val NO_AUTOMATIC_DOWNLOAD =
        "Приложение не запускает копию само: POST /api/device/control — это изменяющий запрос, " +
            "а его ответ на E5576-322 не снят. Кнопка скачивания без запуска вернула бы ошибку."

    /**
     * Known Huawei container layouts. A head that resembles one of them is reported as a
     * hypothesis about the family, never as a proven format of this device.
     */
    data class ContainerProfile(
        val name: String,
        val detail: String
    )

    val containerProfiles: List<ContainerProfile> = listOf(
        ContainerProfile(
            name = "Balong-раздел A5 5A AA 55",
            detail = "Магия раздела прошивки Balong. Конфигурация в таком виде не описана."
        ),
        ContainerProfile(
            name = "AES-контейнер ONT 01 00 00 00",
            detail = "Контейнер оптических терминалов Huawei: соль, AES-CBC поверх GZIP, HMAC. " +
                "Другое семейство устройств; для E5576-322 не подтверждён."
        ),
        ContainerProfile(
            name = "TLV: тип BE, длина BE",
            detail = "Первые два 32-битных поля читаются как тип 1..8 и правдоподобная длина. " +
                "Такое строение описано у других CPE Huawei, у E5576-322 не проверено."
        ),
        ContainerProfile(
            name = "HiLink nvram.bak без магии",
            detail = "У файла этого имени в WebUI нет описанной магии: содержимое начинается " +
                "с данных, а не с подписи. Поэтому распознавание идёт по обёртке и энтропии."
        )
    )

    /** Matches the head bytes against the known layouts. Empty when nothing fits. */
    fun matchProfiles(head: ByteArray, sizeBytes: Long): List<ContainerProfileMatch> {
        if (head.isEmpty()) return emptyList()
        val result = mutableListOf<ContainerProfileMatch>()

        fun byte(index: Int): Int = head[index].toInt() and 0xFF

        if (head.size >= 4 && byte(0) == 0xA5 && byte(1) == 0x5A && byte(2) == 0xAA && byte(3) == 0x55) {
            result += ContainerProfileMatch(
                name = containerProfiles[0].name,
                level = EvidenceLevel.HYPOTHESIS,
                detail = containerProfiles[0].detail
            )
        }
        if (head.size >= 4 && byte(0) == 0x01 && byte(1) == 0 && byte(2) == 0 && byte(3) == 0) {
            result += ContainerProfileMatch(
                name = containerProfiles[1].name,
                level = EvidenceLevel.HYPOTHESIS,
                detail = containerProfiles[1].detail
            )
        }
        if (head.size >= 8) {
            val type = beInt(head, 0)
            val length = beInt(head, 4).toLong() and 0xFFFFFFFFL
            val plausible = type in 1..8 && length in 8 until maxOf(sizeBytes, 9L)
            if (plausible) {
                result += ContainerProfileMatch(
                    name = containerProfiles[2].name,
                    level = EvidenceLevel.HYPOTHESIS,
                    detail = containerProfiles[2].detail + " Тип=$type, длина=$length."
                )
            }
        }
        if (result.isEmpty()) {
            result += ContainerProfileMatch(
                name = containerProfiles[3].name,
                level = EvidenceLevel.NOT_ESTABLISHED,
                detail = containerProfiles[3].detail
            )
        }
        return result
    }

    private fun beInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
