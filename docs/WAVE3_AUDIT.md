# WAVE 3 — AUDIT AND RESULT

Reference device: **Huawei E5576-322**, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.
Router address in the app: `192.168.8.1`.

Wave 3 is a continuation of Wave 1 and Wave 2. No new project was started and no working
function was removed.

## 1. Base and branch

| Item | Value |
|---|---|
| Base branch | `main` |
| Base commit | `8c809ba` — "docs: add wave 2 audit and update research answers" |
| Working branch | `research/wave3-firmware-foundation` |
| Merge into `main` | **not done**, as the task requires a separate confirmation |

## 2. What was found before the changes

The audit found these problems in the Wave 2 code:

1. `ClientMonitor.update` counted a device as active when the router gave no readable status:
   `if (activeFlag != false) active += entry`. Unknown therefore became active.
2. Only the texts "Подключено" and "Неактивно" were understood. English, Chinese and numeric
   status fields were read as active.
3. An empty client list was passed to `update`, so every known device was marked disconnected and
   a `DISAPPEARED` event was written. A failed read looked like a real disconnect.
4. The ViewModel skipped `update` when the list was empty, so the state in the UI stayed old and
   never said "нет ответа".
5. `describeDocument` returned size `0` when the content provider did not report a size. A large
   file with unknown metadata size was then analysed as an empty file (`DAMAGED`).
6. The BIN analyzer had no format search by magic bytes and could not scan a file by stream.
7. The compatibility status enum had no `PARTIALLY_CONFIRMED` and no `NOT_ESTABLISHED`, so a clean
   package that matches the model was reported with an unclear status.
8. There was no report export and no recovery section in the Firmware Manager.

## 3. What was fixed and added

### 3.1 Connected devices (main fix)

- New `ClientState` with `ACTIVE`, `INACTIVE`, `UNKNOWN`.
- New `ClientStateSource`: `ROUTER_FIELD`, `ROUTER_PRESENCE`, `UNKNOWN`. Router data and app
  conclusions are kept apart in the model.
- New `ClientStatusResolver` reads `1`/`0`, `true`/`false`, `Connected`/`Disconnected`,
  `Active`/`Inactive`, `Подключено`/`Отключено`, `已连接`/`未连接` and status sentences that start
  with one of them.
- `activeClients` contains only `ACTIVE` devices. A device with an unknown state goes to
  `unknownClients` and is never counted as connected.
- An empty answer now calls `ClientMonitor.noteEmptyAnswer`: no state changes, no events,
  `answerUsable = false`, and the UI says that the list did not arrive.
- A device that is gone from a **non-empty** answer becomes `INACTIVE` with
  `ROUTER_PRESENCE`. That is the only evidence that produces `DISAPPEARED` without a status field.
- Events are created only on real transitions: `APPEARED` (first confirmed connection),
  `DISAPPEARED` (confirmed connection lost), `RETURNED` (was confirmed inactive, now confirmed
  active). A change from `UNKNOWN` to `ACTIVE` is `APPEARED`, not `RETURNED`.
- Saved event history is loaded into the monitor at start, so a restart does not clear it.

### 3.2 Monitoring honesty

- The LTE screen now states that the write rate is limited by the diagnostic refresh interval and
  shows the current interval. No continuous telemetry is claimed.
- The traffic accumulator and the signal recorder stay as they were: a missing value stays `null`,
  a rate is computed only from two counters with a valid gap, and a counter decrease sets
  `counterReset` and writes no rate.
- A local rate is still labelled "локальный расчёт".

### 3.3 BIN analyzer

- `FirmwareSignatures`: 21 documented signatures (Balong `0xA55AAA55`, ELF, gzip, zlib, LZMA, XZ,
  uImage, Android boot, SquashFS, CramFS, JFFS2, UBI, UBIFS, ext2/3/4, FAT, ZIP, tar, Android
  sparse, DTB). A hit is bytes at an offset, not a working component.
- `FirmwareStreamAnalyzer`: SHA-256 and signature scan by stream with a 256 KiB chunk and a
  bounded overlap. Memory does not grow with the file size.
- A file with unknown metadata size is never read into one array. The stream pass runs first; only
  a small file may be read again for the full partition pass.
- The signature list is added to the analysis result and shown on the screen (up to 20 rows).

### 3.4 Compatibility system

`FirmwareCompatibilityEvaluator` returns `CompatibilityReport` with a status, a reason, checks,
warnings and `installAllowed = false` with a fixed block reason. The status list now has
`PARTIALLY_CONFIRMED` and `NOT_ESTABLISHED` next to the existing values. See
`docs/FIRMWARE_COMPATIBILITY.md`.

### 3.5 Firmware Manager

- Signatures card, report export (Android share sheet, text only), recovery section, library note.
- The transfer button stays disabled.
- History keeps name, size, SHA-256, version, platform, verdict and status.

## 4. Tests

`./gradlew :app:testDebugUnitTest --no-daemon --offline` — **217 tests, 0 failures, 0 skipped**.

New file `Wave3UnitTest.kt` (26 tests) covers:

- unknown status is unknown and never active,
- localized status texts,
- flag wins over text,
- a missing list does not disconnect devices,
- a complete answer without the device gives `INACTIVE` + presence evidence,
- an unknown device becomes `APPEARED` only when the router confirms it,
- stored event history survives a restart,
- compatibility: unknown format, CRC mismatch, model mismatch, platform mismatch,
  partially confirmed, empty file, unknown device model,
- signature scan by offset and on random bytes,
- stream analysis with unknown size, 6 MiB file, and truncation limit,
- report export contains the status and no secret.

Two Wave 2 tests were corrected because the new behaviour is stricter and correct:
the disappearance test now uses a non-empty answer, and the empty-answer test expects
`answerUsable = false`.

## 5. Build

- `:app:assembleDebug` — success.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 21 750 046 bytes.
- GitHub Actions result: see the final report of this wave (the run starts on push of the branch).

## 6. Evidence summary for this wave

| Statement | Level |
|---|---|
| Client list paths and field names exist in the app sources | `CONFIRMED_IN_SOURCE` |
| Status texts differ between firmware builds and must be parsed | `CONFIRMED_IN_SOURCE` |
| A failed read must not change the device state | `CONFIRMED_IN_SOURCE` (logic rule) |
| Balong container header and CRC layout | `CONFIRMED_IN_FIRMWARE_PACKAGE` (synthetic + public tools) |
| E5576-322 uses this exact container layout | `HYPOTHESIS` |
| E5576-322 has a stock online update | `NOT_ESTABLISHED` |
| E5576-322 accepts a BIN over local HTTP | `NOT_ESTABLISHED` |
| E5576-322 installs a custom firmware | `NOT_ESTABLISHED` |
| Anything measured on a real E5576-322 | `CONFIRMED_ON_ROUTER` — **none in this project** |

## 7. Limits of this wave

- No real E5576-322 was contacted. No answer of this model was captured.
- No original E5576-322 BIN was analysed. All packages in tests are synthetic.
- The UI was checked by Robolectric tests only. It was not run on a phone or emulator with the
  router connected.

## 8. Plan for Wave 4

1. **Data first.** Capture read-only answers of the real device (see the list in the final report).
2. **Signature work.** Compare the tail block of an original E5576-322 BIN with the known
   balongflash signature sizes and identify the algorithm.
3. **Transfer research.** Only after a captured WebUI: find the upload form, its method, its field
   names, its CSRF requirement and its reply.
4. **Install path.** Confirm whether the router validates model, version and signature on the
   device side, and where.
5. **Recovery.** Confirm a recovery mode before any write is enabled.
6. **Code.** Add the confirmed transport behind a separate permission level with an explicit user
   confirmation. Keep every unsafe action disabled until then.
