# FINAL IMPLEMENTATION REPORT

Device: Huawei E5576-322, hardware `CL3E5576M`, firmware `10.0.5.1(H695SP3C983)`,
WebUI `10.0.5.1(W11SP1C7201)`, CUST `E5576-322-CUST 10.0.5.1(C965)`, address `192.168.8.1`.
Date: 10.12.2026.

This report says what this branch really changed and what it could not change. Read it together with
`docs/FINAL_FEATURE_MATRIX.md`, `docs/TEST_RESULTS.md` and the NVRAM documents.

## 1. Base and branch

| Item | Value |
|---|---|
| Base branch | `main` |
| Base commit | `c1aec9f` (merge of the local NVRAM report into remote `main`) |
| Working branch | `research/final-complete-implementation` |
| Merge into `main` | **not done**, as the task requires |
| Existing branches | unchanged |

## 2. The audit before the change

The repository already holds the Wave 1–4 work: 96 Kotlin source files, 20 screens, one ViewModel,
7 repositories, the HiLink client with SCRAM-SHA256, the read-only WebUI scanner, the firmware
package, the monitor package and the backup package (`NvramBackupAnalyzer`, `BackupComparison`,
`BackupLibraryStore`, `BackupReport`, `BackupScreen`).

The audit found no empty screens and only two deliberately disabled buttons: the restore button
(`ResearchScreen`) and the firmware install button (`FirmwareManagerScreen`). Both show a fixed
reason. They are correct: no confirmed handler exists for either.

Two real gaps were left in the SMS area:

1. The send dialog did not check the message length, the encoding or the number. A user could type a
   4000-character message and the app would build one request.
2. Cyrillic text was never explained: the dialog gave no hint that a Russian message costs more
   characters than a Latin one.

## 3. What was implemented

### 3.1 `SmsComposer` — new file

`app/src/main/java/com/huawei/routerinspector/data/repository/SmsComposer.kt`

- GSM 03.38 basic and extension tables; extension characters count as two units.
- GSM-7: 160 units single, 153 per part after that. UCS-2: 70 / 67.
- `compose()` returns encoding, units, segments, segment size and the remaining space.
- A local cap of 10 parts.
- `phoneError()` rejects empty input, letters, a second `+`, fewer than 3 or more than 20 digits and
  characters outside digits, `+`, space, `-`, `(`, `)`.
- `normalizePhone()` keeps digits only.

Status: IMPLEMENTED, VERIFIED_WITH_FIXTURE (JVM tests). It makes no router call.

### 3.2 Send request guard

`app/src/main/java/com/huawei/routerinspector/data/repository/RouterControlRepository.kt`,
`sendSms()`

The phone and message checks now run before the XML is built. A broken input returns a
`RouterActionResult(false, …)` and **no request is sent**.

### 3.3 Send dialog

`app/src/main/java/com/huawei/routerinspector/ui/more/SmsScreen.kt`

- A live counter (`GSM-7 · 42/160 · 1 SMS` or `UCS-2 · 42/70 · 1 SMS`).
- A red error line for a broken phone or an overlong message.
- The "Отправить" button is disabled until both checks pass.
- A fixed hint: 160 characters per SMS in Latin script, 70 in Cyrillic.

Status: IMPLEMENTED. The UI was not opened on a device or an emulator; only the Kotlin code and the
unit tests were checked.

### 3.4 Tests and documents

- `SmsComposerUnitTest.kt` — 13 tests.
- New: `FINAL_FEATURE_MATRIX.md`, `FINAL_IMPLEMENTATION_REPORT.md`, `NVRAM_STOCK_BACKUP_MECHANISM.md`,
  `NVRAM_STOCK_RESTORE_MECHANISM.md`, `NVRAM_FORMAT_RESEARCH.md`, `NVRAM_EVIDENCE_MATRIX.md`,
  `NVRAM_RESEARCH_GAPS.md`, `API_COMPATIBILITY_E5576_322.md`, `TEST_RESULTS.md`.

Old reports were not rewritten. `WAVE4_*`, `SYSTEM_FEATURES_AUDIT.md` and
`DEVICE_IMPLEMENTATION_GAPS.md` stay as they were.

## 4. What was fixed in existing functions

| Defect | Fix | File |
|---|---|---|
| A message of any length could be sent | Length and segment check before the request | `SmsComposer`, `sendSms` |
| An empty or lettered phone reached the XML builder | Phone check before the request | `SmsComposer`, `sendSms` |
| No encoding hint for Cyrillic | Counter and hint in the dialog | `SmsScreen` |

No other existing function was changed. No call was reclassified without evidence.

## 5. Stubs and disabled controls

| Control | State | Why |
|---|---|---|
| Restore a backup | Disabled, reason shown | No import handler, no format |
| Install firmware | Disabled, reason shown | No transport, no signature rule |
| Download the stock backup from the app | Not built | `Control=3` is an unconfirmed write |
| WPA3 in the security list | Not offered | Not confirmed for this model |

No new stub was added. No disabled control was turned into a fake working button.

## 6. API confirmed for E5576-322

Nothing was confirmed **on the device** in this branch. The API levels are in
`docs/API_COMPATIBILITY_E5576_322.md`. In short:

- CONFIRMED_IN_SOURCE: the calls that exist in this app's own code, the session and CSRF flow, the
  host policy.
- PARTIALLY_CONFIRMED: `Control=3` → `/nvram.bak`, the Wi-Fi and DHCP writes, the SMS calls.
- HYPOTHESIS: WPS, guest Wi-Fi, repeater scan and connect, update calls, PIN calls.

## 7. NVRAM stock backup — what is established

- Trigger: `POST /api/device/control` with `<Control>3</Control>`. PARTIALLY_CONFIRMED.
- File: `GET /nvram.bak`. PARTIALLY_CONFIRMED.
- `Control=2` is a factory reset, not a backup. Confirmed in source.
- The app sends neither call. The scanner blocks `nvram` and `downloadcfg`.
- Details: `docs/NVRAM_STOCK_BACKUP_MECHANISM.md`.

## 8. Format and encryption

Not established. No real file, no header, no key, no confirmed cipher, no confirmed integrity
scheme. The analyzer measures what it can and says "Расшифровка: не выполнялась". Details:
`docs/NVRAM_FORMAT_RESEARCH.md` and `docs/NVRAM_EVIDENCE_MATRIX.md`.

## 9. Stock restore

Not established. The upload call, the field names, the model check and the recovery path are all
unknown. The app has no restore call and shows the reason. Details:
`docs/NVRAM_STOCK_RESTORE_MECHANISM.md`.

## 10. What stays unconfirmed and why

| Feature | Reason |
|---|---|
| Restore of a backup | No import handler, no format, a wrong write can brick the WebUI |
| Backup download from the app | Unconfirmed write trigger |
| Firmware install | No transport, no signature rule |
| DHCP lease time, IP/MAC binding write | Field names not captured |
| Port forwarding | Fields not captured; a wrong rule opens a port |
| Firewall rules | Rule XML not captured |
| Repeater scan and connect | Endpoints are not in a captured WebUI |
| SMS delivery reports, contacts | No confirmed path |
| WPA3 | Not confirmed for this model |
| Screenshot-driven layout | The 47 screenshots were never in the workspace |

## 11. Build and tests

| Item | Result |
|---|---|
| `:app:testDebugUnitTest` | 276 tests, 0 failures, 0 errors, 0 skipped |
| `:app:assembleDebug` | success |
| APK size | 21 548 093 bytes |
| APK SHA-256 | `dff8e4fda83bc53278c19ff9f12be0e5d9ac79bf6fce81093fe1cda3ec10fbff` |
| GitHub Actions | run `48597810883` on commit `e576d23`: success |
| CI artifact | `Huawei-Router-Inspector-debug`, id `16428399153` |
| CI APK | 20 986 430 bytes, SHA-256 `bde23a50faf526b702ffa01b64c33d42c2c2a7f0e8e9aa1bfb8a53a0fe84db34` |

The first APK hash above is the local build. The CI build makes a different file, so it has a
different hash; both hashes are given with their source. A later documentation-only commit starts a
new run and a new artifact.

## 12. Checked on the real device

**No function was checked on E5576-322.** The device was not reachable. Every "works" statement in
this report means "compiles and passes a local test", not "the router answered".

## 13. Next evidence that would close the biggest gaps

1. One read-only scan with the built-in scanner on the real router: the backup and restore pages and
   their scripts become visible.
2. One imported `nvram.bak`: the format section gets real values.
3. A second file after one setting change: the byte diff shows what the file stores.
