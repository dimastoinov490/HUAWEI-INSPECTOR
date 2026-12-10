# API CATALOG — EVIDENCE PER CALL

Source of the table: `app/src/main/java/com/huawei/routerinspector/hilink/ApiEvidence.kt` and the
records of Wave 3. The table lists what is proven about each call and what is not.

Levels: `CONFIRMED_IN_SOURCE`, `CONFIRMED_IN_WEBUI`, `CONFIRMED_ON_ROUTER`,
`CONFIRMED_IN_FIRMWARE_PACKAGE`, `PARTIALLY_CONFIRMED`, `HYPOTHESIS`, `NOT_ESTABLISHED`,
`UNSUPPORTED`. `PARTIALLY_CONFIRMED` was added in Wave 4.

## 1. Read calls used by the app

| Path | Method | Level | Note |
|---|---|---|---|
| `/api/device/information` | GET | `CONFIRMED_IN_SOURCE` | Model and version answer used by the app |
| `/api/device/signal` | GET | `CONFIRMED_IN_SOURCE` | Fields rssi/rsrp/rsrq/sinr/cell_id/pci/band/earfcn exist in the APK; the answer of E5576-322 is not captured |
| `/api/monitoring/status` | GET | `CONFIRMED_IN_SOURCE` | Bars, connection state, SimStatus |
| `/api/monitoring/traffic-statistics` | GET | `CONFIRMED_IN_SOURCE` | Current and total counters |
| `/api/wlan/host-list` | GET | `CONFIRMED_IN_SOURCE` | Client list; field names vary by firmware |
| `/api/wlan/station-information` | GET | `CONFIRMED_IN_SOURCE` | Wi-Fi stations, used for clients and repeater |
| `/api/wlan/multi-basic-settings` | GET | `CONFIRMED_IN_SOURCE` | SSID blocks |
| `/api/webserver/publickey` | GET | `CONFIRMED_IN_SOURCE` | `encpubkeyn` / `encpubkeye` for `;enp` |
| `/api/pin/status` | GET | `HYPOTHESIS` | `SimState` value table not confirmed |
| `/api/net/signal-para` | GET | `HYPOTHESIS` | Catalogue path, answer not captured |

## 2. Write calls that the app builds but does not treat as confirmed

| Path | Method | Level | Note |
|---|---|---|---|
| `/api/wlan/multi-basic-settings` | POST `;enp` | `NOT_ESTABLISHED` | RSA body layout, fields, CSRF and reply not confirmed |
| `/api/wlan/multi-security-settings-ex` | POST | `NOT_ESTABLISHED` | Channel and mode; reply not captured |
| `/api/wlan/wps-switch` | POST | `NOT_ESTABLISHED` | Body and reply unknown |
| `/api/wlan/guestwifi`, `/api/wlan/guesttime-setting` | POST | `NOT_ESTABLISHED` | Fields unknown |
| `/api/wlan/wifiaddprofile` | POST | `NOT_ESTABLISHED` | Not in the APK, not in a captured WebUI |
| `/api/wlan/wifidial` | POST | `NOT_ESTABLISHED` | Same |
| `/api/wlan/wifiscan` | GET/POST | `NOT_ESTABLISHED` | Same |
| `/api/wlan/wifiscanresult` | GET | `NOT_ESTABLISHED` | Same |
| `/api/wlan/wifiprofile` | GET | `HYPOTHESIS` | Catalogue only |
| `/api/device/reboot` | POST | `CONFIRMED_IN_SOURCE` | Exists; used only by an explicit user action |
| `/api/device/restore` | POST | `CONFIRMED_IN_SOURCE` | Settings reset; not a firmware restore |

## 3. Online update candidates

| Path | Method | Level | Note |
|---|---|---|---|
| `/api/online-update/status` | GET | `HYPOTHESIS` | Answer of E5576-322 not captured |
| `/api/online-update/check-new-version` | GET | `HYPOTHESIS` | Other builds use POST with an empty body |
| `/api/online-update/url-list` | GET | `HYPOTHESIS` | Seen in other HiLink JavaScript |
| `/api/online-update/ack-newversion` | POST | `HYPOTHESIS` | Body and meaning unknown |
| `/api/online-update/cancel-downloading` | POST | `HYPOTHESIS` | Users report a reboot after it |
| `/api/device/uploadconfigfile` | POST multipart | `HYPOTHESIS` | Configuration file (`configurefilename`), not firmware |
| `/config/update/config.xml` | GET | `HYPOTHESIS` | Update server document in other builds |

No local firmware upload endpoint is confirmed for E5576-322.

## 3a. Configuration backup and NVRAM

| Path | Method | Level | Note |
|---|---|---|---|
| `/api/device/uploadconfigfile` | POST multipart | `HYPOTHESIS` | Configuration upload, field `configurefilename` |
| `/api/device/uploadconfigfileresult` | GET | `HYPOTHESIS` | Result of the upload, seen in other builds |
| Backup download path of E5576-322 | GET | `NOT_ESTABLISHED` | Not found in the app or in a captured WebUI |

The Wave 4 backup screen does not call any of these. It reads a file that the user saves in the
WebUI, keeps a private local copy and analyses it. No restore call exists.

## 4. Calls the app does not use

Any call with an unknown method, an unknown body or a write effect is not sent. The app also never
sends a firmware file and never calls an install command.

## 5. Security rules for every call

- Host check before the request: only the local router address is accepted
  (`LocalHostPolicy`).
- No credential, token or CSRF value in a report, a log or a file name.
- HTTP and HTTPS are both handled through the same client; a redirect to another host is not
  followed with credentials.
- A read failure is reported as a failure. It is never turned into zero data.
- SCRAM-SHA256, the legacy token flows, CSRF handling and the session manager are unchanged.

## 6. Data needed to raise a level

1. A read-only capture of each GET answer on E5576-322.
2. The WebUI page source and JavaScript of the update, Wi-Fi and client screens.
3. The reply of each write from a WebUI action that the user performs manually.
4. The router log around a stock update.
