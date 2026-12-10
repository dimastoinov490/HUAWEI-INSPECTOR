# WAVE 4 — FULL IMPLEMENTATION REPORT

Device: **Huawei E5576-322**, hardware `CL3E5576M`, firmware `10.0.5.1(H695SP3C983)`,
WebUI `10.0.5.1(W11SP1C7201)`, CUST `E5576-322-CUST 10.0.5.1(C965)`, address `192.168.8.1`.
Date: 10.12.2026.
Branch: `research/wave4-full-feature-implementation`.

This report answers the 18 points requested for the full Wave 4 implementation. Every statement
keeps its evidence level. No router was contacted, no firmware was installed, no backup was
restored and no password was tried.

---

## 1. Functions from the 47 WebUI screenshots

The 47 screenshots were not available in this workspace, so no visual comparison was made.
The list below is the functional map taken from `docs/WEBUI_COMPLETE_FEATURE_MATRIX.md` and
`docs/DEVICE_IMPLEMENTATION_GAPS.md`. Statuses are the same as in those documents.

| WebUI area | App screen | State |
|---|---|---|
| Device information | `DeviceScreen` | Implemented |
| Masked identifiers | `DeviceScreen` | Partial |
| LAN / WAN addresses | `DashboardScreen`, `NetworkScreen` | Read only |
| System state | `DashboardScreen` | Implemented |
| Update check | `RouterToolsScreen` | Partial, hypothesis |
| Automatic update | — | Not implemented |
| Update status and package | `RouterToolsScreen`, `FirmwareManagerScreen` | Partial |
| Configuration backup | `BackupScreen` | Partial, documented flow only |
| Base64 wrapper of the backup | `BackupScreen` | Implemented |
| Backup comparison | `BackupScreen` | Implemented |
| Backup upload / restore | — | Not implemented, blocked |
| Reboot | `DeviceScreen`, `DashboardScreen` | Implemented |
| Scheduled reboot | `DeviceScreen` | Partial |
| Factory reset | `DeviceScreen` | Implemented |
| Diagnostics | `RouterToolsScreen` | Partial |
| Admin password change | `DeviceScreen` | Partial |
| Wi-Fi on/off, SSID, password, security, channel, width, sleep, MAC filter, WPS, guest Wi-Fi | `WifiScreen` | Implemented or partial; WPA3 not offered |
| DHCP on/off, router IP, range, client list | `RouterToolsScreen`, `ConnectedDevicesScreen` | Implemented or read only |
| DHCP lease time, IP/MAC binding | — | Not implemented |
| Firewall on/off | `RouterToolsScreen` | Implemented |
| IP/MAC filter rules, WAN ping block, port forwarding, virtual server | — | Not implemented |
| NAT mode, DMZ, SIP ALG, UPnP | `RouterToolsScreen` | Read only or implemented |
| Mobile data, roaming, network selection, APN, PLMN | `NetworkScreen` | Implemented or partial |
| Signal values, band, EARFCN, PCI, Cell ID, TAC | `LteMonitorScreen` | Implemented or partial |
| Wi-Fi repeater status, scan, connect, saved profiles, WPS | `WifiRepeaterScreen` | Partial |
| SMS inbox, read, send, delete | `SmsScreen` | Partial |
| SMS status reports, contacts | — | Not implemented |
| Traffic, monthly and total counters, clear history | `TrafficScreen` | Implemented |

No function is marked as working only because it looks correct. Write calls that are not confirmed
stay at `NOT_ESTABLISHED` or `HYPOTHESIS`.

---

## 2. What was already implemented

- 20 screens and one shared `RouterInspectorViewModel`.
- HiLink client with SCRAM-SHA256, SessionID and CSRF handling.
- Repositories for device information, network, Wi-Fi, traffic, diagnostics and control.
- WebUI research scanner, GET-only, with destructive-path blocking.
- Firmware package analysis and comparison.
- Monitor package: signal history, traffic history, client events.
- Backup package: models, analyzer, comparison, byte diff, library store, report, acquisition.
- 261 unit tests before this wave, successful `assembleDebug` and successful GitHub Actions.

---

## 3. What was fixed

- The hex head of a backup no longer has an ASCII column. Secrets cannot leak through the dump.
- A base64 backup is detected, decoded locally and analysed as bytes. Decoding is not called
  decryption.
- Two backups can now be compared byte by byte, with offsets and values.
- Container resemblance to other Huawei families is shown as a hypothesis.
- The stock backup flow is documented in the app, in the API catalogue and in `ApiEvidenceBook`.
- A plausible TLV sequence can now be reported as a hypothesis, without claiming a format.

---

## 4. What was added

1. `BackupTlvRecord` model and `NvramBackupAnalyzer.findPossibleTlvRecords`.
2. A possible TLV record card on `BackupScreen`.
3. TLV records in `BackupReportExporter`.
4. Two unit tests for the TLV hypothesis.
5. This report.

---

## 5. Functions not supported or not implemented

| Function | Reason |
|---|---|
| Restore of a configuration backup | Import handler and field layout are not confirmed |
| Decryption of `nvram.bak` | Algorithm and key are not established |
| Automatic backup download | The trigger is a write (`Control=3`) and is not confirmed on this model |
| Firmware upload and install | No transport, signature check or install command is confirmed |
| DHCP lease time and IP/MAC binding | Field names are not confirmed |
| Port forwarding and virtual server | Field names and validation are not confirmed |
| Firewall IP/MAC rules | Rule XML is not confirmed |
| SMS status reports and contacts | No confirmed path |
| WPA3 | Not confirmed for this model |
| Automatic update switch | Endpoint is not confirmed |

These items stay blocked on purpose. The app does not send unconfirmed writes.

---

## 6. Confirmed APIs

- `/api/device/information` — GET, confirmed in source.
- `/api/device/signal` — GET, confirmed in source.
- `/api/monitoring/status` — GET, confirmed in source.
- `/api/monitoring/traffic-statistics` — GET, confirmed in source.
- `/api/wlan/host-list` — GET, confirmed in source.
- `/api/wlan/station-information` — GET, confirmed in source.
- `/api/wlan/multi-basic-settings` — GET, confirmed in source.
- `/api/webserver/publickey` — GET, confirmed in source.
- `/api/device/reboot` — POST, confirmed in source, used only by explicit user action.
- `/api/device/restore` — POST, confirmed in source, settings reset only.

---

## 7. APIs found only in source or other builds

- `/api/wlan/multi-basic-settings` POST `;enp` — not established.
- `/api/wlan/multi-security-settings-ex` POST — not established.
- `/api/wlan/wps-switch` POST — not established.
- `/api/wlan/guestwifi`, `/api/wlan/guesttime-setting` POST — not established.
- `/api/wlan/wifiscan`, `/api/wlan/wifiscanresult` — not established.
- `/api/online-update/status`, `check-new-version`, `url-list` — hypothesis.
- `/api/device/uploadconfigfile` POST multipart — hypothesis, configuration file, not firmware.
- `/api/device/control` POST `Control=3` — partially confirmed, not sent by the app.
- `/nvram.bak` GET — partially confirmed, not downloaded by the app.

---

## 8. What is established about stock NVRAM export

- Two open HiLink clients describe the same flow:
  1. `POST /api/device/control` with `<Control>3</Control>` means backup configuration.
  2. The file is then available at `http://192.168.8.1/nvram.bak`.
  3. The payload is described as a base64-encoded NVRAM dump.
- `Control` value 2 in the same enumeration is a settings reset, not a backup.
- The flow is `PARTIALLY_CONFIRMED`. It was not captured on E5576-322.
- No public project parses or decrypts `nvram.bak`.
- The app documents these steps and does not send the trigger.

---

## 9. What is established about stock NVRAM import

- An import handler for E5576-322 is not confirmed.
- URL, method, content type, multipart fields, session and CSRF rules are not confirmed.
- Model and version checks are expected but not located.
- Integrity and error handling are not confirmed.
- The app does not implement restore and does not send any import request.

---

## 10. Where decryption happens

Not established. Three possibilities remain open:

1. WebUI JavaScript decrypts the file.
2. The router decrypts it after upload.
3. A system component handles it.

The HiLink WebUI files `configuration.js` and `restore.js` are shipped gzip-compressed in extracted
trees of other builds. They were not decompressed in this project, so client-side crypto is neither
proven nor disproven.

---

## 11. Is the algorithm established?

No. `NOT_ESTABLISHED`.

Public schemes belong to other Huawei families and are not applied here:

| Scheme | Family | Use here |
|---|---|---|
| `01 00 00 00` + salt + AES-256-CBC over GZIP + HMAC-SHA256 | ONT | Resemblance only |
| `$2…$` field encryption with a vendor key | ONT | Not used |
| TLV container with fresh key material | AX3-class CPE | Resemblance only |
| PBKDF2 + AES | Huawei phone backups | Not used |

---

## 12. Was any decryption performed?

No. Base64 decoding happened only on synthetic test data, and base64 is not encryption. The app
reports `Расшифровка: не выполнялась`.

---

## 13. What is still needed

1. `nvram.bak` from a real E5576-322, about 27 KB, with its SHA-256.
2. A second copy after one setting change.
3. A copy made with a different admin password.
4. WebUI page source and JavaScript for backup, import, Wi-Fi, DHCP, NAT and update.
5. Read-only GET answers from the real router.
6. Router logs around a stock update or backup.

---

## 14. What is established about firmware update

- The 13-step update chain is documented in `docs/UPDATE_MECHANISM.md`.
- Only generic steps have source support: reboot and version read.
- CRC-16 in the firmware container is confirmed in the firmware package.
- Signature handling, transport, install command and compatibility checks are not established.
- No local firmware upload endpoint is confirmed for E5576-322.
- `POST /api/device/uploadconfigfile` remains a hypothesis and concerns configuration, not firmware.
- The app does not start an update, send a file or reboot for an update.

---

## 15. Test result

`:app:testDebugUnitTest` — **263 tests, 0 failures, 0 errors, 0 skipped**.

New tests in this wave cover possible TLV sequences. Existing tests still cover base64 detection,
outer hash, container profiles, byte comparison, comparison output, report content, the documented
flow, API evidence and the no-ASCII-column rule.

---

## 16. Build result

`:app:assembleDebug` — success.
APK: `app/build/outputs/apk/debug/app-debug.apk`, **21 445 129 bytes**.

---

## 17. Commits

| Item | Value |
|---|---|
| Base branch | `main` at `fed3e72` |
| Working branch | `research/wave4-full-feature-implementation` |
| Base for this branch | `fed3e72` |
| New commit | `e992c18` — possible TLV hypothesis reader and full implementation report |

---

## 18. APK artifact

GitHub Actions run for the branch head: `48577616956`, status `completed`, conclusion `success`.
Artifact: `Huawei-Router-Inspector-debug`, id `16419847819`, size 20 415 826 bytes (packed).
The local APK is 21 445 129 bytes.
