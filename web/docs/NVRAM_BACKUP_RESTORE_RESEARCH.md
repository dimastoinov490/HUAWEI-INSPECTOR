# Huawei E5576-322: штатная резервная копия NVRAM и восстановление

Дата: 2026-12-10  
Устройство: Huawei E5576-322, hardware CL3E5576M  
Прошивка: 10.0.5.1(H695SP3C983), WebUI 10.0.5.1(W11SP1C7201), CUST 10.0.5.1(C965)  
Роутер: 192.168.8.1

## 1. Итог коротко

- Штатная цепочка создания копии на старых HiLink: `POST /api/device/control` с `<Control>3</Control>`, затем `GET /nvram.bak`.
- `Control=3` — создание резервной копии. `Control=2` — сброс настроек. `Control=1` — перезагрузка. `Control=4` — выключение.
- Для E5576-322 это **не подтверждено на устройстве**. Публичные реализации часто не доводят скачивание до конца. В `kenshaw/hilink` вызов `/nvram.bak` закомментирован.
- На новых Huawei CPE (AX3 и подобные) используется другая цепочка: `GET /api/system/downloadcfg` и `POST /api/device/uploadconfigfile` с multipart-полем `configurefilename`, затем опрос `GET /api/device/uploadconfigfileresult`.
- Формат файла зависит от платформы. Нельзя считать, что `/nvram.bak` — просто Base64 или просто XML. Новые CPE отдают TLV-контейнер с AES-блоками и digest. Для E5576-322 формат не установлен.
- В репозитории **нет** `NvramBackupAnalyzer.kt`, распакованных WebUI JS, gzip-файлов, прошивки или извлечённой файловой системы. Проверены `main` и все локальные/удалённые ветки. Поэтому заявленная в задании база анализа в этом репозитории отсутствует.
- Единственный существующий исследовательский инструмент — `WebUiResearchScanner.kt`. Он работает только через GET в уже авторизованной сессии и намеренно не вызывает backup/restore.

## 2. Что проверено в репозитории

Поиск выполнялся по:

- `nvram`, `backup`, `restore`, `configuration`, `export`, `import`, `factory`, `control`;
- `configuration.js`, `restore.js`, `backup.js`;
- `multipart/form-data`, `uploadconfigfile`, `downloadcfg`;
- `CryptoJS`, `AES`, `DES`, `3DES`, `SHA`, `HMAC`, `PBKDF2`, `gzip`, `zlib`.

Результат:

- `docs/` и `README.md` в текущей ветке отсутствуют.
- Нет `.js`, `.gz`, `.zip`, `.img`, `.bin` с WebUI или прошивкой.
- Нет `NvramBackupAnalyzer.kt` и связанных с ним тестов.
- `public/assets/aistudio/…txt` — отчёт по реверсу авторизации APK HiLink 9.0.1.323. В нём нет backup/restore.
- `WebUiResearchScanner` читает HTML/JS/XML и извлекает объявленные API-вызовы, но не выполняет POST.
- `WebUiResearchScanner` блокирует опасные сегменты: `reboot`, `reset`, `factory`, `restore`, `backup`, `upgrade`, `firmware`, `logout`, `plmn-list`, `erase`, `delete`, `unlock`, `simlock`, `pin-manage`, `pin_enable`, `disconnect`.
- `ApiDiscoveryService` не содержит `/nvram.bak`, `/api/system/downloadcfg`, `/api/device/uploadconfigfile`.
- `RouterControlRepository` использует `/api/device/control` только для reboot (`1`), factory reset (`2`), shutdown (`4`). Значение `3` не реализовано.

Вывод: исследовать фактический код WebUI E5576-322 по репозиторию невозможно. Нужен либо дамп WebUI с самого устройства, либо чтение страниц через существующий сканер. Файл `nvram.bak` для этого не требуется.

## 3. Подтверждённые публичные факты

### 3.1 `Control=3` и `/nvram.bak`

Источники:

- https://github.com/kenshaw/hilink/blob/master/client.go
- https://github.com/pearlxcore/Huawei-Router-Tool/blob/master/Huawei%20Router%20Tool/API_Remarks.cs
- https://github.com/Hjbiki/5g-router-band-tuner/blob/main/docs/API_NOTES.md

Что подтверждено:

- `POST /api/device/control` принимает XML `<request><Control>N</Control></request>`.
- `N=1` — reboot.
- `N=2` — factory reset.
- `N=3` — создание резервной копии.
- `N=4` — shutdown.
- После `N=3` файл доступен по `http://192.168.8.1/nvram.bak`.
- В одном публичном описании указано, что `/nvram.bak` — Base64-encoded.
- В `kenshaw/hilink` метод `DeviceBackup` вызывает `Control=3`, но получение `/nvram.bak` оставлено закомментированным (`// res, err := cl.doReq("nvram.bak")`). То есть полная цепочка там не проверена.

Уровень доверия:

- `CONFIRMED` для смысла `Control=3` на ряде HiLink-устройств.
- `HYPOTHESIS` для E5576-322.
- `NOT ESTABLISHED` для точного формата файла E5576-322.

### 3.2 Новая цепочка CPE: `downloadcfg` / `uploadconfigfile`

Источник:

- https://github.com/Daniel-176/huawei-ax3s-root-enabler/blob/main/docs/API.md

Что подтверждено на AX3S:

- Скачивание: `GET /api/system/downloadcfg` → бинарный `.conf` с `Content-Disposition: attachment`.
- Загрузка: `POST /api/device/uploadconfigfile`, `multipart/form-data`.
- Поле файла: `configurefilename`.
- Скрытое поле: `csrf_token` в формате `csrf:<csrf_param><csrf_token>`.
- После загрузки: `GET /api/device/uploadconfigfileresult`.
- При успехе роутер перезагружается примерно через минуту.
- Экспорт — не открытый XML, а TLV-контейнер:
  - 4 байта type big-endian;
  - 4 байта length big-endian;
  - type 2 — заголовок с ключами/IV;
  - type 3 — зашифрованные блоки конфигурации;
  - type 4 — digest/подпись;
  - type 1 — метаданные.
- Два экспорта подряд имели разные ключи и ciphertext. Статический пароль/AES-ключ не найден.

Уровень доверия:

- `CONFIRMED` для AX3S.
- `HYPOTHESIS` для E5576-322. Не переносить без проверки.

### 3.3 Другие публичные варианты

- Некоторые Huawei ONT используют `aescrypt2`: первые 8 байт файла — тип и checksum, далее AES и gzip.
- Другие используют контейнер `magic + CRC32 + длина + ключ + AES-CBC + HMAC-SHA256`.
- Встречаются прошивки с AES-ключом, зашитым в `/etc/wap/aes_string`.

Это доказывает только одно: единого формата для всех Huawei нет. Для E5576-322 формат надо определять по фактическому файлу или по коду прошивки.

## 4. Цепочка создания копии (гипотеза для E5576-322)

1. Пользователь нажимает «Резервная копия» в WebUI.
2. WebUI отправляет `POST /api/device/control` с `<Control>3</Control>`.
3. Роутер сериализует конфигурацию из NVRAM/Flash.
4. Роутер упаковывает её в свой формат: Base64, TLV или AES-контейнер.
5. Файл сохраняется как `/nvram.bak` или отдаётся через `downloadcfg`.
6. WebUI скачивает файл и предлагает сохранить.
7. При восстановлении WebUI отправляет файл в `uploadconfigfile` или другой endpoint.
8. Роутер проверяет формат, модель, версию и целостность.
9. Роутер применяет конфигурацию и перезагружается.

Что в этой цепочке не установлено для E5576-322:

- точный endpoint скачивания;
- точный HTTP-метод и заголовки;
- multipart-поля;
- имя файла и расширение;
- наличие пароля;
- алгоритм шифрования и ключ;
- проверка модели/версии;
- checksum/подпись;
- endpoint импорта;
- необходимость перезагрузки.

## 5. Обратная цепочка восстановления

Публично подтверждённый вариант для новых CPE:

1. Пользователь выбирает файл.
2. WebUI формирует `multipart/form-data`.
3. Поле файла: `configurefilename`.
4. Поле `csrf_token`: `csrf:<csrf_param><csrf_token>`.
5. `POST /api/device/uploadconfigfile`.
6. WebUI опрашивает `GET /api/device/uploadconfigfileresult`.
7. Роутер проверяет контейнер и применяет настройки.
8. Роутер перезагружается.

Для E5576-322 это не подтверждено. Возможные альтернативы:

- `/api/device/uploadconfigfile`;
- `/api/system/uploadcfg`;
- `/api/system/restore`;
- `/api/device/restore`;
- скрытый обработчик из `configuration.js` / `restore.js`.

## 6. Что искать в WebUI E5576-322

Приоритетные статические файлы:

- `/html/backup.html`
- `/html/restore.html`
- `/html/reset.html`
- `/html/upgrade.html`
- `/js/configuration.js`
- `/js/backup.js`
- `/js/restore.js`
- `/js/reset.js`
- `/js/upgrade.js`
- `/config/global/config.xml`

В HTML/JS искать:

- `nvram.bak`
- `/api/device/control`
- `Control`
- `downloadcfg`
- `uploadconfigfile`
- `uploadconfigfileresult`
- `configurefilename`
- `multipart/form-data`
- `FormData`
- `application/octet-stream`
- `Content-Disposition`
- `CryptoJS`
- `AES`
- `DES`
- `3DES`
- `SHA256`
- `HMAC`
- `PBKDF2`
- `gzip`
- `zlib`
- `crc32`
- `checksum`
- `signature`
- `restore`
- `backup`

## 7. Безопасный план проверки на роутере

Не отправлять импорт и не менять настройки.

1. Запустить существующий WebUI-сканер в авторизованной сессии.
2. Прочитать `/html/backup.html`, `/html/restore.html`, `/html/reset.html`.
3. Прочитать `/js/configuration.js`, `/js/backup.js`, `/js/restore.js`.
4. Извлечь только объявленные URL, методы и имена полей.
5. Проверить, есть ли `Control=3` в коде страницы.
6. Проверить, есть ли `downloadcfg` или `nvram.bak`.
7. Проверить, есть ли `uploadconfigfile` и `configurefilename`.
8. Сравнить с публичной цепочкой AX3S.
9. Только после этого решать, нужен ли отдельный экран backup/restore.
10. Не вызывать `Control=3` автоматически при обычной диагностике.

## 8. Ограничения текущего репозитория

- Нет живого роутера.
- Нет WebUI-дампов.
- Нет прошивки и файловой системы.
- Нет `nvram.bak`.
- Нет подтверждённого формата файла.
- Нет `NvramBackupAnalyzer.kt`, хотя задание ссылается на него.

Поэтому нельзя честно утверждать, что механизм E5576-322 полностью восстановлен. Можно утверждать только публичную цепочку и список того, что надо проверить на устройстве.

## 9. Рекомендация для кода

Добавлять backup/restore в приложение можно только в два этапа:

1. **Read-only discovery.** Сканер читает страницы и скрипты, показывает найденные URL и поля. Никаких POST.
2. **Управляемый backup.** Отдельная кнопка с предупреждением: создать копию, скачать файл, показать размер и SHA-256. Импорт не включать, пока формат и проверки не подтверждены.

Импорт опасен: неверный файл или обрыв загрузки может оставить роутер без конфигурации. Без подтверждённого формата и проверки целостности его нельзя автоматизировать.
