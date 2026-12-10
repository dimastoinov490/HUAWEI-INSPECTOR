# SYSTEM FEATURES AUDIT

Device: Huawei E5576-322. Levels: `CONFIRMED_IN_SOURCE`, `CONFIRMED_IN_WEBUI`,
`CONFIRMED_ON_ROUTER`, `CONFIRMED_IN_FIRMWARE_PACKAGE`, `PARTIALLY_CONFIRMED`, `HYPOTHESIS`,
`NOT_ESTABLISHED`, `UNSUPPORTED`.

The screenshots (`scrin.zip`) were not available. The audit below is a code audit, not a visual
comparison.

## 1. Information about the device

| Requirement | Implementation | Level | Limit |
|---|---|---|---|
| Model | `DeviceScreen`, `snapshot.deviceInfo.model` | CONFIRMED_IN_SOURCE | The answer of this exact build is not captured |
| Serial number | Read path, shown masked by `SecretRedactor` | PARTIALLY_CONFIRMED | Field name varies by firmware |
| Hardware version | Read path | PARTIALLY_CONFIRMED | Same |
| Software version | Read path | CONFIRMED_IN_SOURCE | Expected `10.0.5.1(H695SP3C983)` |
| WebUI version | Read path | CONFIRMED_IN_SOURCE | Expected `10.0.5.1(W11SP1C7201)` |
| CUST | Read when the answer has the field | PARTIALLY_CONFIRMED | Field name not confirmed for this build |
| LAN / WAN | Dashboard and Network screens | PARTIALLY_CONFIRMED | Shown only from the answer |
| System state | Dashboard | CONFIRMED_IN_SOURCE | No invented value |

Masked identifiers: serial, IMEI, IMSI and phone numbers go through `SecretRedactor`. The app has
no "reveal secret" switch, so a secret cannot be shown by an accidental tap.

## 2. Updates

| Requirement | Implementation | Level |
|---|---|---|
| Check for a new version | `checkForUpdates` → `GET /api/online-update/check-new-version` | HYPOTHESIS |
| Update metadata | `GET /api/online-update/status`, `url-list` | HYPOTHESIS |
| Automatic update | — | NOT_ESTABLISHED |
| Package information | Firmware Manager reads a local BIN | CONFIRMED_IN_SOURCE (local file only) |
| Compatibility check | `FirmwareCompatibilityEvaluator` | CONFIRMED_IN_SOURCE |
| Update status | Poll up to 3 times after the check | HYPOTHESIS |
| History of checks | Local firmware history | CONFIRMED_IN_SOURCE |
| Error handling | `RouterActionResult` message, no silent success | CONFIRMED_IN_SOURCE |
| Install button | Disabled with a fixed reason | — |

The app never uploads a firmware file and never calls an install endpoint.

## 3. Backup and restore

| Requirement | Implementation | Level |
|---|---|---|
| Create a backup | The user saves the file in WebUI; the app imports it | CONFIRMED_IN_WEBUI (user statement) |
| Download through the app | — | NOT_ESTABLISHED |
| Local storage | `BackupLibraryStore`, app private folder | CONFIRMED_IN_SOURCE |
| List, size, date | Library rows | CONFIRMED_IN_SOURCE |
| Device identifiers in the file | Text hints only | PARTIALLY_CONFIRMED |
| Structure analysis | Header probes, strings, entropy, CRC32 | CONFIRMED_IN_SOURCE (measured) |
| Integrity check | CRC32 trailer test; a miss is not damage | CONFIRMED_IN_SOURCE |
| Compare two backups | `BackupComparison` | CONFIRMED_IN_SOURCE |
| Operation history | Not kept yet | — |
| Report export | `BackupReportExporter` | CONFIRMED_IN_SOURCE |
| Restore | No button; reason shown | NOT_ESTABLISHED |

Four kinds are kept apart in the UI: configuration backup, user data, firmware image, full memory
dump. `nvram.bak` is never called a firmware image.

## 4. Reboot and schedule

| Requirement | Implementation | Level |
|---|---|---|
| Manual reboot | `POST /api/device/reboot` after a confirmation dialog | CONFIRMED_IN_SOURCE |
| Scheduled reboot | `setTimeReboot` | PARTIALLY_CONFIRMED |
| Switch the schedule on and off | Part of the same call | PARTIALLY_CONFIRMED |
| Connection loss handling | The session manager re-logins once; the UI shows the loss | CONFIRMED_IN_SOURCE |
| Check that the router returns | The next diagnostic run reports it | CONFIRMED_IN_SOURCE |

Every action needs an explicit confirmation and names the effect. The app does not retry a reboot
automatically.

## 5. Diagnostics

| Requirement | Implementation | Level |
|---|---|---|
| Connection check | `DiagnosticsScreen` | CONFIRMED_IN_SOURCE |
| Address availability | `NetworkProbe` / `RouterProbe` | CONFIRMED_IN_SOURCE |
| Echo tests | One-key diagnostic | PARTIALLY_CONFIRMED |
| Timeout | Client timeouts, reported as a timeout | CONFIRMED_IN_SOURCE |
| Mobile network diagnostics | Network screen and LTE monitor | CONFIRMED_IN_SOURCE |
| Diagnostic logs | Event log screen | CONFIRMED_IN_SOURCE |
| History | Signal, client and traffic history on the phone | CONFIRMED_IN_SOURCE |
| Export | Text report through the share sheet | CONFIRMED_IN_SOURCE |

No test result is simulated: a failed or empty answer stays a failure.

## 6. Passwords and SIM PIN

| Requirement | Implementation | Level |
|---|---|---|
| Change the admin password | Request built in `DeviceScreen` | PARTIALLY_CONFIRMED |
| Password requirements | Local check of length and emptiness | CONFIRMED_IN_SOURCE |
| Safe session work | SCRAM-SHA256, CSRF, session restore | CONFIRMED_IN_SOURCE |
| SIM PIN status | `GET /api/pin/status` | HYPOTHESIS |
| Enable / disable PIN | `operatePin` | PARTIALLY_CONFIRMED |
| Change PIN | `operatePin` with the new PIN | PARTIALLY_CONFIRMED |
| PUK | `operatePin` accepts a PUK | PARTIALLY_CONFIRMED |
| Remaining attempts | Shown when the answer has the field | PARTIALLY_CONFIRMED |

Passwords never go to a log, a report or a file name. The login dialog can remember a password, and
that blob is encrypted with an Android Keystore key.

## 7. Security rules kept from Wave 1–3

- Host check before every request (`LocalHostPolicy`).
- No credential, token or CSRF value in a report.
- A redirect to another host is not followed with credentials.
- A read failure is reported as a failure, never as zero data.
- No signature bypass, no bootloader work, no unknown write request.
