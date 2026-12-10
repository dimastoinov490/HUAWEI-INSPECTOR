# DEVICE IMPLEMENTATION GAPS

Device: Huawei E5576-322, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

This list says what the app does not do and what evidence is needed. It is a work list, not a
promise.

## 1. Blocked by missing evidence

| Gap | Why it is not implemented | Evidence needed |
|---|---|---|
| Firmware upload | No confirmed transport, no signature check, no install path | WebUI update page source, a captured upload request, a router log around a stock update |
| Restore of a configuration backup | Import handler and file format unknown; the trigger for export is known (`Control=3`), the trigger for import is not | WebUI import handler, two real backups, the router reply |
| Decryption of `nvram.bak` | Algorithm and key unknown. Public clients document the file as a base64 NVRAM dump; the app now decodes the wrapper locally, but no source states the cipher | Export/import JavaScript, two backups with different admin passwords, the file itself |
| Automatic update switch | Endpoint not confirmed | WebUI page and a captured request |
| Virtual server / port forwarding | Field names and validation unknown; a wrong rule opens a port to the internet | Captured form and reply |
| Firewall IP/MAC rules | Rule XML not confirmed | Captured form |
| DHCP lease time and IP/MAC binding | Fields not confirmed | Captured form |
| SMS status reports | No confirmed status field | Captured SMS send reply |
| Contacts / SIM contacts | No confirmed path | WebUI or API capture |
| Repeater profile delete | No confirmed delete path | Captured request |
| WPA3 | Not confirmed for this model | Firmware note or a captured form |

## 2. Implemented but not verified on the device

| Feature | What is missing |
|---|---|
| Reboot | The reply of this build, and the time until the router returns |
| Scheduled reboot | Field names and format |
| Wi-Fi SSID / password change | `;enp` RSA body layout and the reply |
| Channel and width | Reply |
| Guest Wi-Fi | Reply |
| WPS PBC and AP PIN | Reply |
| Admin password change | Reply and error codes |
| SIM PIN operations | `SimState` value table |
| APN activation | Reply |
| PLMN search and register | Timeout and reply |
| Online update check | Reply of this build |

## 3. UI gaps (not verified visually)

The provided screenshots were not available, so these are known from the code:

- No screenshot-driven layout comparison was made at all.
- The device screen shows a long list; grouping by section is not confirmed against WebUI.
- The backup screen is new and was tested by unit tests only.
- Russian text is present in the new screens; the rest of the app already had Russian resources.

## 3a. Closed in the final part of Wave 4

| Gap | What closed it |
|---|---|
| Backup download path was `NOT_ESTABLISHED` | Open HiLink clients document `POST /api/device/control` with `Control=3` and `GET /nvram.bak`. Level is `PARTIALLY_CONFIRMED`; the app shows it and sends nothing. |
| No way to see where two backups differ | `BackupByteDiff` reports the byte ranges that differ, with offset and both values. |
| A base64 file looked like opaque text | The analyzer detects the wrapper and reads the decoded bytes. |
| Container resemblance to other Huawei families was invisible | Container profiles (Balong, ONT, TLV, no magic) are listed as hypotheses. |

## 4. Evidence that unlocks the next step

1. `scrin.zip` with the 47 screenshots.
2. `nvram.bak` (about 27 KB) and its SHA-256.
3. A second `nvram.bak` made after one setting change.
4. A second `nvram.bak` made with a different admin password.
5. Saved WebUI pages: update, backup, Wi-Fi, DHCP, NAT, SMS.
6. Read-only GET answers of `/api/device/information`, `/api/device/signal`,
   `/api/monitoring/status`, `/api/wlan/host-list`.
7. The router system log around a stock update attempt, if the user ever runs one.

Each item raises a status. A missing item keeps the status at `NOT_ESTABLISHED`.
