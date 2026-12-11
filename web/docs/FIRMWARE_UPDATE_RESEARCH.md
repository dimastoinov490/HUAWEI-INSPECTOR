# Huawei Router Inspector — штатное обновление и Custom Firmware (E5576-322)

Дата: 2026-12-09. Ветка: `research/firmware-update`.
Статус: исследование. Приложение не отправляло на роутер ни одного изменяющего запроса.

Уровни доказательств: `CONFIRMED IN SOURCE`, `CONFIRMED IN WEBUI`,
`CONFIRMED ON ROUTER`, `CONFIRMED IN FIRMWARE PACKAGE`, `HYPOTHESIS`,
`NOT ESTABLISHED`, `UNSUPPORTED`.

Важно: в этом репозитории нет E5576-322 BIN и нет снимка WebUI E5576-322.
Поэтому `CONFIRMED IN WEBUI` и `CONFIRMED ON ROUTER` в этом отчёте отсутствуют.

---

## A. Штатное обновление: восстановленная последовательность

Источник: JS-инвентарь и дампы WebUI старых сборок HiLink (E303/E3372/E5186), обёртка
`huawei-lte-api`, отчёт `WebUiResearchScanner` этого приложения, DEX-отчёт по APK
`com.huawei.mw 9.0.1.323`. Ни один шаг не подтверждён на E5576-322.

1. **Проверка версии.** WebUI вызывает `online-update/check-new-version`.
   В JS это `POST` с пустым телом, ответ `<response>OK</response>` — это триггер, а не
   результат. `huawei-lte-api` вызывает и GET, и POST с пустым телом.
   Уровень: `CONFIRMED IN WEBUI` (другие сборки), для E5576-322 — `HYPOTHESIS`.
2. **Чтение статуса.** `GET /api/online-update/status` отдаёт
   `CurrentComponentStatus`, `CurrentComponentIndex`, `TotalComponents`, `DownloadProgress`
   (снятый ответ E303: `CurrentComponentStatus=14`).
   Уровень: `CONFIRMED IN WEBUI`, для E5576-322 — `HYPOTHESIS`.
3. **Список компонентов.** `GET /api/online-update/url-list` отдаёт
   `ComponentList/Component` с `ComponentName`, `Version`, `ComponentSize`.
   Уровень: `CONFIRMED IN WEBUI`, для E5576-322 — `HYPOTHESIS`.
4. **Подтверждение пользователя.** `POST /api/online-update/ack-newversion` с телом
   `<request><userAckNewVersion>0</userAckNewVersion></request>`.
   Уровень: `CONFIRMED IN WEBUI`. Смысл значения 0 не установлен.
5. **Загрузка файла.** Загрузку выполняет сама прошивка по адресу из `url-list` и
   `config/update/config.xml`. Отдельного API «дай файл» в подтверждённых источниках нет.
   Уровень: `NOT ESTABLISHED`.
6. **Проверка файла.** Контрольные суммы и подпись проверяет загрузчик. Публичного
   описания проверки для 10.0.5.1 нет. Уровень: `NOT ESTABLISHED`.
7. **Установка и перезагрузка.** Есть `cancel-downloading` (по сообщениям, может
   перезагрузить модем) и `upgrade-messagebox`. Точная последовательность для E5576-322
   не установлена. Уровень: `HYPOTHESIS`.
8. **Проверка результата.** После перезагрузки версия читается из
   `/api/device/information` (`SoftwareVersion`, `WebUIVersion`) — этот путь и поля
   подтверждены в APK. Уровень: `CONFIRMED IN SOURCE` (чтение), не проверено на устройстве.

`GET /api/online-update/status` в APK `com.huawei.mw` не найден. В каталоге приложения он
числится как `HYPOTHESIS`. Ответ на реальном E5576-322 не снят.

## B. API-карта

| # | Endpoint | Метод | Тело/параметры | Ответ | Уровень |
|---|---|---|---|---|---|
| 1 | `/api/online-update/check-new-version` | GET / POST (пустое тело) | нет подтверждённых полей | `<response>OK</response>` | CONFIRMED IN WEBUI (другие сборки); HYPOTHESIS для E5576-322 |
| 2 | `/api/online-update/status` | GET | нет | `CurrentComponentStatus`, `CurrentComponentIndex`, `TotalComponents`, `DownloadProgress` | CONFIRMED IN WEBUI; HYPOTHESIS здесь |
| 3 | `/api/online-update/url-list` | GET | нет | `ComponentList/Component{ComponentName, Version, ComponentSize}` | CONFIRMED IN WEBUI; HYPOTHESIS здесь |
| 4 | `/api/online-update/ack-newversion` | POST | `<request><userAckNewVersion>0</userAckNewVersion></request>` | `<response>OK</response>` | CONFIRMED IN WEBUI |
| 5 | `/api/online-update/ack-readytoupdate` | — | — | — | NOT ESTABLISHED (0 совпадений в публичных источниках) |
| 6 | `/api/online-update/cancel-downloading` | GET/POST | нет | — | HYPOTHESIS; есть сообщения о перезагрузке |
| 7 | `/api/online-update/upgrade-messagebox` | POST | `<messagebox>` | — | CONFIRMED IN WEBUI (другие сборки) |
| 8 | `/config/update/config.xml` | GET | нет | `ip`, `port`, `virtual_directory` | CONFIRMED IN WEBUI (другие сборки) |
| 9 | `/api/device/uploadconfigfile` | POST multipart | `configurefilename`, `csrf_token` | `/api/device/uploadconfigfileresult` | HYPOTHESIS: это файл конфигурации, не прошивка |
| 10 | `/api/filemanager/upload` | POST | файл для SD/файлового менеджера | — | HYPOTHESIS, не прошивка |
| 11 | `/api/device/information` | GET | нет | `SoftwareVersion`, `WebUIVersion`, `DeviceName` | CONFIRMED IN SOURCE |

Авторизация: cookie `SessionID` + `__RequestVerificationToken`; тела XML
(`text/xml`). Ошибки: `<error><code>N</code><message/></error>`; коды 100003 (нет прав),
100004 (занято), 100005 (формат), 125001–125003 (сессия/токен).
Уровень: `CONFIRMED IN SOURCE` для общей схемы, `HYPOTHESIS` для конкретных кодов обновления.

Отдельно проверены старые утверждения:

- `/api/online-update/status` ранее упоминался как «предполагаемый». Публичные дампы
  подтверждают сам путь и поля, но не версию прошивки E5576-322. Оставляем `HYPOTHESIS`.
- `/api/online-update/ack-readytoupdate` не найден ни в одном источнике. `NOT ESTABLISHED`.
- `/api/device/uploadconfigfile` существует, но это импорт конфигурации. Подменять его
  прошивкой нельзя. `HYPOTHESIS` для E5576-322, `UNSUPPORTED` как способ прошивки.

## C. Структура BIN (Balong V7R11)

Источник: `forth32/balongflash` (`ptable.h`, `ptable.c`, `signver.c`), `balong-toolkit/docs`.
E5576 относится к Balong V7R11/Hi6921 по данным сообщества. Байтового разбора именно
E5576-322 10.0.5.1 в проекте нет — файл не предоставлен.

| Смещение | Размер | Поле | Как определено | Достоверность |
|---|---|---|---|---|
| 0x00 | 1 | `dload_id` (тип образа; ≤7 без подписи, ≥8 с подписью) | balongflash | CONFIRMED IN FIRMWARE PACKAGE (для разобранной сборки) |
| 0x01–0x5B | 91 | Префикс файла | не документирован | NOT ESTABLISHED |
| 0x5C | 4 | Магия `55 AA 5A A5` (`0xA55AAA55`) | balongflash | CONFIRMED IN FIRMWARE PACKAGE |
| +0x00 | 4 | `magic` раздела | ptable.h | CONFIRMED |
| +0x04 | 4 | `hdsize` = заголовок + таблица CRC | ptable.h | CONFIRMED |
| +0x08 | 4 | `hdversion` | ptable.h | CONFIRMED |
| +0x0C | 8 | `unlock` (код совместимости, напр. `HWEW11.1`) | ptable.h | CONFIRMED |
| +0x14 | 4 | `code` (ID раздела: 0x200000 M3Boot_R11, 0x590000 System, 0x560000 WEBUI…) | ptable.h | CONFIRMED |
| +0x18 | 4 | `psize` (размер данных) | ptable.h | CONFIRMED |
| +0x1C | 16 | дата сборки `YYYY.MM.DD` | ptable.h | CONFIRMED |
| +0x2C | 16 | время сборки | ptable.h | CONFIRMED |
| +0x3C | 32 | `version`, формат `:ПЛАТФОРМА:ВЕРСИЯ` | util.c | CONFIRMED |
| +0x5C | 2 | CRC-16 заголовка (поле = 0 при расчёте) | util.c | CONFIRMED |
| +0x5E | 2 | `blocksize` для таблицы CRC | util.c | CONFIRMED |
| +0x62 | `hdsize-98` | таблица CRC-16 блоков (2 байта на блок) | ptable.c | CONFIRMED |
| далее | `psize` | данные раздела; zlib `78 DA` или LZMA `5D … FF` или без сжатия | ptable.c | CONFIRMED |
| конец | 2958/2694/1110/846/3750 | блок подписи | signver.c | CONFIRMED (размеры), содержимое не проверено |

CRC: CRC-16 с отражённым полиномом `0x8408`, init `0xFFFF`, xorout `0xFFFF`.
Идентификатор модели (`E5576-322`) внутри контейнера не найден: он есть в имени файла и в
пакетах CUST/WEBUI. Уровень: `HYPOTHESIS`.

Извлечение компонентов без изменения файла возможно (balongflash `-m`, `-e`), но в этом
проекте не выполнялось: нет исходного BIN.

## D. Защита прошивки

- CRC заголовка и таблица CRC блоков: `CONFIRMED IN FIRMWARE PACKAGE` (по формату).
- Подпись образа: блок известного размера в конце файла; алгоритм и ключ для 10.0.5.1
  не подтверждены. `HYPOTHESIS`.
- Загрузчик Balong V7R11: цепочка secuboot, корневой ключ в eFuse, проверка OEM-ключа и
  SHA-256-HMAC раздела M3Boot. `HYPOTHESIS` для E5576-322 (документировано для семейства
  ValdikSS, `Huawei-LTE-routers-mods/balong-signcheck`).
- Совместимость: `dload_id`, код `HWEW11.1`, платформа, версия и, по сообщениям, Flash/
  Datalock code. `HYPOTHESIS`.
- Ограничение отката: `NOT ESTABLISHED`. Поведение при установке старой версии не проверено.

Вывод: подпись — главный барьер. Обход подписи, Secure Boot и eFuse в этом проекте
запрещён и не исследовался.

## E. Возможность локального обновления

| Вариант | Что подтверждено | Что нужно выяснить | Ограничения и риск | Управление из Android |
|---|---|---|---|---|
| A. Штатное локальное обновление | Нет. `update_local.html` существует в WebUI других сборок, но вызов загрузки не снят | Есть ли страница и обработчик на 10.0.5.1; поля multipart; проверка подписи | Риск: несовместимый образ, потеря WebUI и связи | Только после подтверждения загрузчика и формата. Сейчас `NOT ESTABLISHED` |
| B. Локальный сервер обновлений | `config/update/config.xml` содержит `ip/port/virtual_directory` в других сборках. Смена источника на E5576-322 не подтверждена | Можно ли изменить документ и примет ли прошивка локальный HTTP-сервер; проверка подписи | Риск тот же; возможен отказ и блокировка | В перспективе: локальный HTTP-сервер + точный `CheckNewVersion.aspx`. Сейчас `NOT ESTABLISHED` |
| C. Загрузка файла через WebUI | `uploadconfigfile` — только конфигурация. Прошивочной загрузки нет в подтверждённых источниках | Настоящий multipart-endpoint прошивки | `UNSUPPORTED` без новых данных | Нельзя подключать |
| D. Другой механизм производителя | Загрузчик Balong с AT/HDLC (`^SIGNVER`) и boot-ROM загрузка существуют для семейства | Работает ли на E5576-322; нужен USB-доступ | Высокий риск; требует разборки/спецрежима | Из Android по Wi-Fi не управляется; `NOT ESTABLISHED` |

**Ответ на главный вопрос:** штатный механизм обновления, подтверждённый для семейства,
работает только с официальным источником. Локальная передача Custom Firmware не
подтверждена ни для одного варианта. Подменять источник без проверки подписи нельзя.

## F. Архитектура Android: Firmware Manager

Реализовано в этой ветке (режим исследования, без передачи):

- `firmware/FirmwareModels.kt` — `FirmwarePackage`, `FirmwarePartition`, `FirmwareSignature`,
  `FirmwareAnalysisResult`, `FirmwareVerdict`, `FirmwareHistoryEntry`.
- `firmware/FirmwareBinParser.kt` — чтение цепочки разделов, CRC-16, определение сжатия,
  поиск блока подписи по размеру. Файл только читается.
- `firmware/FirmwareAnalyzer.kt` — SHA-256, лимит размера, отчёт, `FirmwareCompatibilityChecker`.
- `firmware/FirmwareRepository.kt` — история (до 20 записей) и `MockFirmwareRepository`.
- `ui/firmware/FirmwareManagerScreen.kt` — выбор BIN через системный диалог, отчёт,
  разделы, предупреждения, история. Кнопка передачи отключена.
- Экран открывается из «Ещё» → «Менеджер прошивок»; есть поиск по меню.

Будущие шаги (только после подтверждения): загрузчик файла, экран этапов передачи,
проверка результата через `/api/device/information`. Прогресс в процентах не показывается,
пока роутер не отдаёт подтверждённый прогресс.

## G. Риски и восстановление

- Несовместимая прошивка: потеря WebUI, связи, загрузчика. Риск высокий.
- Повреждение загрузчика: восстановление только через boot-ROM/USB и разборку. Для
  E5576-322 в проекте не подтверждено.
- Откат на оригинальную прошивку: `NOT ESTABLISHED`. Официальный файл нужен, но его
  установка через WebUI не подтверждена.
- Восстановление по Wi-Fi: `NOT ESTABLISHED`. Кнопка RESET возвращает настройки, но не
  восстанавливает прошивку.
- Поэтому приложение не отправляет файл и не вызывает `reboot` в этом разделе.

## H. Матрица доказательств

| Утверждение | Уровень |
|---|---|
| `/api/online-update/check-new-version` существует в WebUI HiLink | CONFIRMED IN WEBUI (другие сборки) |
| На E5576-322 этот вызов работает | HYPOTHESIS |
| `/api/online-update/status` отдаёт `CurrentComponentStatus`/`DownloadProgress` | CONFIRMED IN WEBUI (другие сборки) |
| `/api/online-update/url-list` отдаёт список компонентов | CONFIRMED IN WEBUI (другие сборки) |
| `ack-readytoupdate` существует | NOT ESTABLISHED |
| Локальная загрузка BIN через WebUI | NOT ESTABLISHED |
| `uploadconfigfile` — это прошивка | UNSUPPORTED |
| Контейнер BIN: магия `0xA55AAA55`, 98-байтный заголовок, CRC-16 | CONFIRMED IN FIRMWARE PACKAGE (формат balongflash) |
| E5576-322 использует этот контейнер | HYPOTHESIS (нет файла) |
| Подпись проверяется загрузчиком | HYPOTHESIS для E5576-322 |
| Ограничение отката | NOT ESTABLISHED |
| Восстановление после неудачной прошивки | NOT ESTABLISHED |
| Смена источника обновления на локальный сервер | NOT ESTABLISHED |

## I. Следующий этап

1. Получить официальный BIN `E5576-322 10.0.5.1(H695SP3C983)` и снять `balongflash -m`.
   Это закроет структуру и подпись для `CONFIRMED IN FIRMWARE PACKAGE`.
2. Снять WebUI E5576-322: `/js/update.js`, `/html/update*.html`,
   `/config/update/config.xml`. Только GET, без изменяющих запросов.
3. Прочитать `GET /api/online-update/status` и `url-list` на устройстве (чтение, не запись).
4. Проверить, есть ли на 10.0.5.1 локальная страница обновления и какой запрос она шлёт.
5. Только после этого решать, подключать ли передачу. Без подписи и подтверждённого
   загрузчика передача остаётся отключённой.

## Источники

- `forth32/balongflash` — https://github.com/forth32/balongflash
- `Huawei-LTE-routers-mods/balong-signcheck` — https://github.com/Huawei-LTE-routers-mods/balong-signcheck
- `Huawei-LTE-routers-mods/README` — https://github.com/Huawei-LTE-routers-mods/README
- `Salamek/huawei-lte-api` (OnlineUpdate) — https://github.com/Salamek/huawei-lte-api
- Дамп WebUI и API (jdtech) — http://forum.jdtech.pl/Watek-hilink-api-dla-urzadzen-huawei
- Дамп ответа `/api/online-update/status` (E303) — https://gist.github.com/manuel-rabade/a4384d7f86027a665341
- `Daniel-176/huawei-ax3s-root-enabler` (uploadconfigfile) — https://github.com/Daniel-176/huawei-ax3s-root-enabler
- Официальный сервер обновлений — https://www.lteforum.at/mobilfunk/huawei-update-url-bestimmen.5931
