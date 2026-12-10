# Wave 1 — audit, fixes and report

Date: 2026-12-09
Base: `main` at `6ce89a7` (`ci: build research branches on push`)
Branch: `freebuff/f56e91d4f6daa778c7103eda`

This report covers the first half of the update. Wave 2 (BIN analysis, firmware manager,
local update) is not part of it. The existing Firmware Manager code stays as it was.

No changing request was sent to a real router. Every result below comes from source code,
unit tests with mock servers, or the Android build.

---

## 1. Security and stability

### 1.1 Network

| Check | Result | Action |
| --- | --- | --- |
| Cleartext traffic | The E5576-322 WebUI has no HTTPS on the LAN. `usesCleartextTraffic="true"` and `cleartextTrafficPermitted="true"` are **required**. | Kept. The reason is written into `network_security_config.xml`. |
| Host validation | The client built a request for any absolute URL that a caller passed. A session cookie or a password could go to a public host. | **Fixed.** `hilink/LocalHostPolicy.kt` defines the allowed targets: loopback, 10/8, 172.16/12, 192.168/16, 169.254/16, private IPv6, `localhost`, single-label names and `.local/.lan/.home/.internal`. |
| Credentials to other hosts | Not checked before. | **Fixed.** `HuaweiHiLinkClient` refuses a request with a `Cookie` or `__RequestVerificationToken` header, and any XML/JSON POST body (the login body holds the password), when the target is not local. The answer has `errorType = "nonlocal_target"` and no socket is opened. |
| URL user info | `http://192.168.8.1@evil.example/api` would target `evil.example`. | **Fixed.** `hostOf()` drops `user:password@` before the host is read. |
| Redirects | OkHttp runs with `followRedirects = false` and `followSslRedirects = false`. The app follows a redirect only when host **and** port stay the same (`resolveRedirectOnSameHost`). | Confirmed in source. No change needed. |
| Timeouts | Connect 4 s, read 6 s, call 10 s; per-call override clamps to at least 100 ms. | Confirmed in source. |
| Retry / session restore | `authorizedGet` and `authorizedPostXml` re-login once on session expiry and refresh CSRF once on a CSRF error. | Confirmed in source. |
| Trust anchors | System certificates only. A user-installed CA cannot read the session. | Confirmed in source. |
| UI warning | The host field said nothing about a non-local address. | **Fixed.** The login card shows “Адрес вне локальной сети. Вход заблокирован…” (`login_host_nonlocal_warning`) before the user tries to log in. |

### 1.2 Storage

| Check | Result | Action |
| --- | --- | --- |
| Router password | `AndroidKeystoreCredentialVault`: AES/GCM with a key in Android Keystore, stored as Base64 in a private `SharedPreferences` file (`huawei_keystore_vault_prefs`). | Confirmed in source. No plain-text secret found. |
| Backup | `allowBackup="true"` and both backup rule files were the empty Android templates. | **Fixed.** `allowBackup="false"`. `backup_rules.xml` and `data_extraction_rules.xml` now exclude `sharedpref`, `file`, `database` and `external` for cloud backup **and** device transfer. The Keystore key never leaves the device, so a backup could only leak the host name and the encrypted blob. |
| Logs | Only `Log.w` for a missing `;enp` public key. No password, cookie or token is logged. | Confirmed in source. |
| Research export | `SecretRedactor` and `AuthMaterialFilter` filter the exported ZIP. Their tests pass. | Confirmed by tests. |

### 1.3 Huawei authorization

SCRAM-SHA256 and CSRF were **not** rewritten. The flow is unchanged:

`GET /api/user/state-login` → `GET /api/webserver/SesTokInfo` → `POST /api/user/challenge_login`
→ SCRAM proof → `POST /api/user/authentication_login` → RSA server-signature check.

Only new behavior: the client-level target guard. It stops a request before it is built, so no
token is consumed and the session state does not change.

## 2. Wi-Fi

The whole chain `WifiScreen` → `RouterInspectorViewModel` → `RouterControlRepository` →
`HuaweiHiLinkClient` was read.

- Security modes: `WEP`, `WPA2-PSK`, `WPA/WPA2-PSK`. Ciphers: `AES`, `TKIP`, `MIX`.
  Unknown values from the router are kept verbatim (`WifiSecurity.normalize*ForWrite`).
- WEP key check: 5/13 characters or 10/26 hex characters. WPA key check: 8..63 characters.
  A blank password means “keep the current one”.
- **Fixed:** the channel/mode dialog had a fixed channel list (1..13) and a fixed mode list.
  A channel or mode reported by the router but absent from the list was shown as nothing and
  could be replaced by “Авто”. `WifiSecurity.channelChoices` and `WifiSecurity.wifiModeChoices`
  now keep the current value and mark it “(текущий)”.
- Write is `POST /api/wlan/multi-basic-settings` with the `;enp` RSA body. The level stays
  `NOT ESTABLISHED`: only the path and the content-type suffix are proven.
- The save button is disabled while `isBusy`; the password is checked before the request; the
  dialog says that Wi-Fi will restart. A success message comes only from a parsed router answer
  (`HiLinkControlParsers.isWriteOk` / `evaluateWriteResponse`), never from a local guess.

## 3. Wi-Fi Repeater

- Scan: `POST /api/wlan/wifiscan` with `Scan=1`, then `GET /api/wlan/wifiscanresult` with
  retries. Both endpoints stay `NOT ESTABLISHED`.
- Profiles: `GET /api/wlan/wifiprofile` (`HYPOTHESIS`).
- Connect: `POST /api/wlan/wifiaddprofile` and `POST /api/wlan/wifidial` (`NOT ESTABLISHED`).
  The UI asks for an explicit confirmation and names the evidence level.
- **Fixed:** a connect command used to report success from the HTTP answer alone. Now the app
  re-reads `station-information`, and reports success only when the router shows the same SSID.
  Otherwise it shows “Роутер не подтвердил подключение… результат не доказан”.
- Deleting a profile stays blocked with an explanation, because no delete path is confirmed.

## 4. Screens and stubs

- `TODO`/`FIXME`/fake-response search over `app/src/main/java`: no functional stub found. The
  only matches are “stubbed in JVM unit tests” and Compose `placeholder` text fields.
- **Added:** the dashboard header now shows “Обновлено: <timestamp>”
  (`overview_last_updated`). Before this, `snapshot.timestampMillis` was collected but never
  displayed, so old data looked fresh. With no probe yet it reads “Не выполнялась”.
- Existing states are unchanged: `PROBING`, `UNREACHABLE`, per-section “Требуется вход”,
  `ApiAvailabilityStatus`, and `endpointUnsupported` for `100003`.
- Error codes `100003` and `125003` stay context-dependent: `100003` with an active session is
  treated as “endpoint not published”, `125003` as a CSRF error. No shared meaning was added.

## 5. Evidence system

`ApiEvidenceBook` gained three entries and a Wi-Fi summary:

| Entry | Path | Level |
| --- | --- | --- |
| `multiSecuritySettingsWrite` | `POST /api/wlan/multi-security-settings-ex` | `NOT ESTABLISHED` |
| `wpsSwitchWrite` | `POST /api/wlan/wps-switch` | `NOT ESTABLISHED` |
| `guestWifiWrite` | `POST /api/wlan/guestwifi`, `/guesttime-setting` | `NOT ESTABLISHED` |

`wifiSettingsSummary()` is shown in the Wi-Fi dialog, so every write group states its level.

## 6. Tests

- New file `Wave1SecurityUnitTest` (10 tests): local-network policy (private, public, names,
  user-info trick, cleartext), the client guard with a session cookie, channel/mode pickers with
  unknown router values, and evidence entries.
- Full run: `:app:testDebugUnitTest` → **141 tests, 0 failures**.
- All test URLs are `127.0.0.1` mock servers or synthetic strings. No router was contacted.

## 7. Build

- `:app:assembleDebug` completes. See the final answer for the APK size.
- GitHub Actions result is reported separately.

## 8. Still needs the physical E5576-322

These items cannot be confirmed from source alone. Each one needs a read-only GET, or a
deliberate user action on the real router:

1. `GET /api/wlan/multi-security-settings-ex` — field names and accepted channel/mode values.
2. `POST /api/wlan/multi-basic-settings` (`;enp`) — accepted field list and reply body.
3. `GET/POST /api/wlan/wifiscan`, `wifiscanresult` — real method, body, result block names.
4. `GET /api/wlan/wifiprofile` — profile block fields.
5. `POST /api/wlan/wifiaddprofile`, `wifidial` — optional, needs a real repeater target.
6. `GET /api/wlan/wps-switch`, `guestwifi`, `guesttime-setting` — field names.
7. SIM status table (`SimStatus`) — meaning of 0, 4 and 255 in each context.

## 9. Not in this wave

BIN analysis, firmware manager changes, local firmware upload, signature/Secure Boot work,
long signal history and traffic statistics stay for wave 2. The current code does not block
those directions.
