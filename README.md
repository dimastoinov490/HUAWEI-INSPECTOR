# Huawei Router Inspector (React Web Edition)

Веб-приложение на **React + TypeScript + Vite + Express** для технической диагностики, мониторинга и управления маршрутизаторами **Huawei HiLink** (целевое устройство: **Huawei E5576-322**, `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`, `http://192.168.8.1`).

## Основные возможности

- **Ядро HiLink & Авторизация**:
  - 13-шаговый пайплайн диагностики HTTP/HTTPS, HTML-инспекция WebUI и матрица возможностей (`CONFIRMED_ON_ROUTER` / `HYPOTHESIS`).
  - Авторизация **SCRAM-SHA256** (`/api/user/challenge_login` + `/api/user/authentication_login`), legacy fallback (Type 3 / Type 4), управление cookie `SessionID` и CSRF-токенами (`__RequestVerificationToken`), проверка подписи сервера и RSA-шифрование `;enp` (`/api/webserver/publickey`).
  - Встроенный сервер-прокси (`/api/hilink/proxy` в `server.ts`) с политикой `LocalHostPolicy` (разрешены только локальные/частные IP и локальные домены роутера).
- **Сеть и LTE (`NetworkScreen`, `LteMonitorScreen`)**:
  - Переключение мобильных данных, режимов сети (`4G/3G/2G`), **LTE Band Lock** с битовой маской (`B1`, `B3`, `B7`, `B8`, `B20`, `B38`, `B40`), настройка режима автоподключения и таймаута простоя (`/api/dialup/connectmode`), выбор APN и ручной поиск/выбор PLMN.
  - Мониторинг RSRP / RSRQ / SINR / RSSI, Cell ID, PCI, Band, EARFCN с графиками и журналом смены базовых станций.
- **Wi-Fi, клиенты и репитер (`WifiScreen`, `ConnectedDevicesScreen`, `WifiRepeaterScreen`)**:
  - Настройка SSID, пароля (`;enp`), скрытого режима (`WifiBroadcast`), режимов безопасности (`WEP`, `WPA2-PSK`, `WPA/WPA2-PSK`, `AES`/`TKIP`/`MIX`), канала и стандарта `802.11`, WPS (switch, PBC, AP-PIN), гостевого Wi-Fi (с таймером), Wi-Fi Handover и MAC-фильтра.
  - Монитор подключённых клиентов (активные/неактивные/история), сканер внешних Wi-Fi сетей и подключение репитера.
- **Устройство, инструменты, SMS и трафик (`DeviceScreen`, `RouterToolsScreen`, `SmsScreen`, `TrafficScreen`)**:
  - Информация об устройстве, управление **LED-индикатором** (`/api/led/appctrlled`), **автоперезагрузкой по расписанию** (интервал дней и время), питанием (перезагрузка/выключение/сброс), SIM PIN/PUK и сменой пароля WebUI.
  - Управление **NAT Type**, **SIP ALG**, **HTTPS Remote**, проверка **онлайн-обновлений** (`POST /api/online-update/check-new-version` с обработкой кодов `100002`/`100003` и опросом `/api/online-update/status`), DHCP, Firewall, DMZ, UPnP, Ping, Traceroute, 1-Click Diag и системный журнал.
  - Чтение/отправка/удаление SMS с валидацией GSM-7 / UCS-2 и счётчиками трафика.
- **Исследование WebUI, прошивки и NVRAM (`ResearchScreen`, `FirmwareManagerScreen`, `BackupScreen`)**:
  - Полноценный read-only **WebUI-сканер** (`WebUiResearchScanner`): обход HTML/JS/XML/JSON, классификация маршрутов (`AVAILABLE`, `REDIRECT_307`, `ERROR`, `UNSUPPORTED`, `AUTH_REQUIRED`), извлечённые поля, маскирование секретов (`AuthMaterialFilter`, `SecretRedactor`) и экспорт верифицированного ZIP-пакета, JSON и TXT.
  - Локальный анализатор и сравнение образов прошивок **Balong BIN** (`A55AAA55`, CRC заголовка/блоков, совместимость) и резервных копий **NVRAM** (Base64 unwrap, TLV, энтропия, побайтовый diff).

## Запуск (npm)

```bash
npm install
npm run dev      # Express + Vite dev-сервер на http://0.0.0.0:3000
npm run lint     # Проверка типов TypeScript (tsc --noEmit)
npm run build    # Сборка production-бандла Vite в dist/
npm start        # Запуск production-сервера Express
```
