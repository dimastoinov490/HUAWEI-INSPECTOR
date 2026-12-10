# WEBUI COMPLETE FEATURE MATRIX

Device: Huawei E5576-322, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

**Important:** the 47 WebUI screenshots (`scrin.zip`) were not provided in this workspace. No
screenshot was read. The column "Screenshot" therefore says `не предоставлен` for every row, and
no visual comparison was made. The matrix reflects the app code and the Wave 1–4 research only.

Searched again on 10.12.2026 for the final completion of Wave 4: no `scrin.zip`, no image file and
no `nvram.bak` exists anywhere in the workspace. Nothing was invented to fill the gap.

State values in the last column:

- `Реализовано` — the app has a screen and a working local or read path.
- `Частично` — the app has the screen, but a field or an action is not confirmed.
- `Только чтение` — the app reads, and cannot change the value.
- `Нет` — no implementation.

## 1. Information and system

| WebUI area | App screen | State | Note |
|---|---|---|---|
| Device information (model, serial, hardware, software, WebUI, CUST) | `DeviceScreen` | Реализовано | Values come from `/api/device/information`; a missing field shows "не определена" |
| Masked identifiers | `DeviceScreen` | Частично | Serial and IMEI are shown after `SecretRedactor`; no explicit reveal button |
| LAN / WAN addresses | `DashboardScreen`, `NetworkScreen` | Только чтение | Shown when the answer contains them |
| System state | `DashboardScreen` | Реализовано | Connection and SIM state, no invented values |
| Update check | `RouterToolsScreen` | Частично | `GET /api/online-update/check-new-version` = `HYPOTHESIS` |
| Automatic update | — | Нет | No confirmed switch path |
| Update status and package | `RouterToolsScreen`, `FirmwareManagerScreen` | Частично | Status polling exists; no install |
| Backup of configuration | `BackupScreen` | Частично | Local analysis of a file the user saves. The stock flow is documented in the app: `POST /api/device/control` `Control=3`, then `GET /nvram.bak`. The app sends neither. |
| Base64 wrapper of the backup | `BackupScreen` | Реализовано | Detected and decoded locally; the decoded bytes are analysed. Decoding is not decryption. |
| Backup comparison | `BackupScreen` | Реализовано | Field comparison plus byte ranges that differ; `compatibilityProven` stays false |
| Backup upload / restore | — | Нет | Handler not confirmed; blocked with a reason |
| Reboot | `DeviceScreen`, `DashboardScreen` | Реализовано | Explicit confirmation dialog |
| Scheduled reboot | `DeviceScreen` | Частично | `setTimeReboot` exists; the WebUI field names are not confirmed |
| Factory reset | `DeviceScreen` | Реализовано | Explicit confirmation, settings reset only |
| Diagnostics (ping, traceroute, echo) | `RouterToolsScreen` | Частично | Local/system tools and one-key diagnostic; no simulated results |
| Admin password change | `DeviceScreen` | Частично | Request built; reply not confirmed |

## 2. Wi-Fi

| WebUI area | App screen | State | Note |
|---|---|---|---|
| Wi-Fi on/off | `WifiScreen` | Реализовано | `toggleWifi` |
| SSID and password | `WifiScreen` | Частично | `POST /api/wlan/multi-basic-settings` with `;enp` is `NOT_ESTABLISHED` |
| Hide SSID | `WifiScreen` | Частично | Field known in source; reply not captured |
| Security mode and encryption | `WifiScreen` | Частично | Mode and algorithm are separate fields; unknown values are kept |
| Channel and width | `WifiScreen` | Частично | `multi-security-settings-ex`; reply not captured |
| Sleep mode | `WifiScreen` | Частично | Read-only where the answer provides it |
| MAC filter | `WifiScreen` | Реализовано | Load and update with validation |
| WPS (PBC, PIN) | `WifiScreen` | Частично | PBC trigger and AP PIN exist |
| Guest Wi-Fi | `WifiScreen` | Частично | Duration and switch; fields not captured |
| Connected clients | `ConnectedDevicesScreen` | Реализовано | Tri-state evidence from Wave 3 |
| WPA3 | — | Нет | Not confirmed for this model; not offered |

## 3. DHCP, firewall, NAT

| WebUI area | App screen | State | Note |
|---|---|---|---|
| DHCP on/off | `RouterToolsScreen` | Реализовано | `DhcpStatus` XML confirmed in source |
| Router IP and range | `RouterToolsScreen` | Только чтение | Shown from the answer |
| Lease time | — | Нет | Field not confirmed |
| IP/MAC binding | — | Нет | Field not confirmed |
| DHCP client list | `ConnectedDevicesScreen` | Реализовано | Host list |
| Firewall on/off | `RouterToolsScreen` | Реализовано | `FirewallMainSwitch` |
| IP/MAC filter rules | — | Нет | Rule fields not confirmed |
| WAN ping block | — | Нет | Not confirmed |
| NAT mode | `RouterToolsScreen` | Только чтение | Read path |
| Virtual server / port forward | — | Нет | Refused on purpose: no confirmed fields, risk of opening a port |
| DMZ | `RouterToolsScreen` | Реализовано | `DmzStatus`, `DmzIPAddress` with validation |
| SIP ALG | `RouterToolsScreen` | Частично | Read path |
| UPnP | `RouterToolsScreen` | Реализовано | `UpnpStatus` |

## 4. Mobile network and LTE

| WebUI area | App screen | State | Note |
|---|---|---|---|
| Mobile data on/off | `NetworkScreen`, `DashboardScreen` | Реализовано | Switch with confirmation |
| Roaming | `NetworkScreen` | Только чтение | State shown |
| Automatic network selection | `NetworkScreen` | Частично | Mode set path |
| Manual PLMN search and register | `NetworkScreen` | Частично | Actions exist; the answer of this model is not captured |
| APN profiles (list, select) | `NetworkScreen` | Частично | Load and activate; create/delete not offered |
| Preferred network type | `NetworkScreen` | Реализовано | `setNetworkMode` |
| SIM state, operator, network type | `NetworkScreen` | Реализовано | Read |
| Signal values (RSSI, RSRP, RSRQ, SINR) | `LteMonitorScreen` | Реализовано | Missing value stays empty, never zero |
| Band, EARFCN, PCI, Cell ID, TAC | `LteMonitorScreen` | Частично | Shown when present; not every field exists on this model |
| PLMN | `NetworkScreen` | Частично | Read |
| LTE history and charts | `LteMonitorScreen` | Реализовано | Local, rate limited by the refresh interval |

## 5. Wi-Fi repeater

| WebUI area | App screen | State | Note |
|---|---|---|---|
| Repeater status | `WifiRepeaterScreen` | Частично | Read path |
| Scan networks | `WifiRepeaterScreen` | Частично | `/api/wlan/wifiscan` = `NOT_ESTABLISHED` |
| Scan results | `WifiRepeaterScreen` | Частично | Shown only when the answer arrives |
| Connect to a network | `WifiRepeaterScreen` | Частично | Request built; reply not captured |
| Saved profiles, edit, delete | — | Нет | No confirmed delete path |
| WPS / PIN connect | `WifiRepeaterScreen` | Частично | Only confirmed fields |

## 6. SMS and contacts

| WebUI area | App screen | State | Note |
|---|---|---|---|
| Inbox, read, mark read | `SmsScreen` | Частично | Load and mark; reply not captured |
| Send SMS | `SmsScreen` | Частично | Request built |
| Delete SMS | `SmsScreen` | Частично | Request built |
| SMS status and reports | — | Нет | No confirmed status field |
| Contacts / SIM contacts | — | Нет | No confirmed path; not invented |

## 7. Unconfirmed and hidden functions

See `docs/WEBUI_HIDDEN_FEATURES.md`. The WebUI scanner lists hidden pages, but a string in
JavaScript is not a working function.
