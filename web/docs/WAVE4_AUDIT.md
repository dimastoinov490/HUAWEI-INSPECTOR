# WAVE 4 — AUDIT AND RESULT

Reference device: **Huawei E5576-322**, hardware `CL3E5576M`, firmware
`10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`, CUST `E5576-322-CUST 10.0.5.1(C965)`.
Router address: `192.168.8.1`.

Wave 4 continues Wave 1, Wave 2 and Wave 3 in the same repository. No new project was started and
no working function was removed.

## 1. Base and branch

| Item | Value |
|---|---|
| Base branch | `main` |
| Base commit | `c25c8ef` — "feat(wave3): tri-state client evidence, firmware signatures and compatibility" |
| Working branch | `research/wave4-complete-router-inspector` |
| Merge into `main` | **not done**: the task needs a separate confirmation |

## 2. Audit of the existing project (before the changes)

The code was read, not only the document names:

- 88 Kotlin source files: navigation, one ViewModel (1696 lines), 7 repositories, the HiLink
  client (1455 lines), the WebUI scanner (1414 lines), the scanner package, the firmware package,
  the monitor package and 20 UI screens.
- 26 test files, `:app:testDebugUnitTest` = 217 tests before this wave.
- GitHub Actions builds every push to `main`, `master`, `feature/**` and `research/**`.
- The screens from Wave 1–3 exist and are connected in `RouterNav.kt`: overview, network, Wi-Fi,
  Wi-Fi repeater, traffic, more, device, diagnostics, research, firmware, router tools, SMS,
  event log, settings, LTE monitor, connected devices.

Problems found in this audit:

1. There was **no local backup section**. The Firmware Manager spoke only about BIN files and about
   `/api/device/restore` (a settings reset). A `nvram.bak` file could not be read at all.
2. `docs/` had no NVRAM research, no recovery document and no full WebUI feature matrix.
3. `EvidenceLevel` had no `PARTIALLY_CONFIRMED`, although the task requires that level. A partially
   confirmed claim had to be written as `HYPOTHESIS` or as a confirmed fact.
4. The Firmware Manager had no entry to a backup library, so the four different things
   (configuration backup, user data, firmware image, memory dump) could be confused.
5. The provided archive `scrin.zip` (47 screenshots and `nvram.bak`) is **not in the workspace**.
   No screenshot was analysed in this wave. See section 6.

## 3. What was added

### 3.1 Backup research package (`backup/`)

| File | Purpose |
|---|---|
| `BackupModels.kt` | Four file kinds, container types, integrity verdicts, findings with `EvidenceLevel`, fixed research text |
| `NvramBackupAnalyzer.kt` | One-pass streaming reader: SHA-256, CRC32, entropy (whole file and 1 KiB blocks), header probes, ASCII and UTF-16LE string catalogue, device hints, CRC32 trailer test |
| `BackupComparison.kt` | Field-by-field comparison of two analysed files; `compatibilityProven` is always `false` |
| `BackupLibraryStore.kt` | Private local library: copy in, list, open, delete, sidecar record, 64 MiB cap, safe file names |
| `BackupReport.kt` | Text report with masked strings and an explicit "no decryption was done" line |

Facts about the reader:

- The file is read once. Memory use stays at a 64 KiB head, a 1 MiB text prefix and small counters;
  strings and probes cover only the prefix of a large file (`truncated = true`).
- The source file is never modified. The library copy is a new file.
- Secrets are masked with the existing `SecretRedactor` at read time, and masked again in the report.
- No password is asked for, stored or tried. There is no brute force and no bypass.
- A CRC32 mismatch is **not** reported as corruption. The verdict `NO_CHECKSUM_FOUND` means only
  that this test did not find a trailer value.

### 3.2 Backup screen

New screen `ui/backup/BackupScreen.kt`, route `backup`, entry from the Firmware Manager:

- the four kinds of backup and the warning that `nvram.bak` is not firmware;
- import of a local file into the library;
- analysis card: size, SHA-256, container, kind, entropy, printable ratio, integrity, encryption
  and compression as hypotheses, "decryption: not performed";
- findings with their evidence level, device hints, masked strings, block entropy, header probes;
- comparison of two stored files;
- library rows with "Разобрать", "Сравнить", delete;
- report export through the Android share sheet;
- a fixed block on restore with the reason and the list of missing evidence.

### 3.3 Evidence level

`EvidenceLevel.PARTIALLY_CONFIRMED` was added and is used by the backup classifier. The other
levels are unchanged.

## 4. What was checked against the real device

Nothing. There was no router, no original BIN, no WebUI source and no `nvram.bak` in this
environment. All tests use synthetic bytes. The status of every device-dependent claim stays
`NOT_ESTABLISHED`.

## 5. Tests

`./gradlew :app:testDebugUnitTest` runs the whole suite: **239 tests, 0 failures, 0 errors,
0 skipped** (217 before this wave + 22 new). Build: `:app:assembleDebug` — success, APK
20 953 662 bytes. Wave 4 adds `Wave4BackupUnitTest.kt` (22 tests):

- XML, GZIP, ZIP and unknown containers;
- high entropy is only a hypothesis of encryption;
- empty file, truncated 3 MiB stream, real size and block count;
- CRC32 trailer match, a wrong trailer is not called damage;
- secret masking in ASCII and XML, UTF-16LE strings, model hints, header probes;
- comparison: equal files, different files, `compatibilityProven = false`;
- library: import, list, delete, reload, empty file, size cap, unsafe file name;
- report: no secret, "decryption was not done", comparison section, block reason;
- the source file is not changed.

## 6. Materials that were missing

The task describes an archive `scrin.zip` with 47 screenshots and `nvram.bak`. It was not attached
to this workspace and no copy exists in the repository or the file system. Therefore:

- no screenshot was grouped, compared or used as a specification;
- `nvram.bak` was not analysed;
- the WebUI feature matrix is built from the code and from Wave 1–3 research, not from images.

The reader and the screen are ready for the file. When the archive arrives, the work is: analyse
the file, fill `docs/NVRAM_BACKUP_RESEARCH.md`, and correct the screens against the screenshots.

## 7. Limits and risks

- The restore path is not implemented. No button can write a backup to the router.
- The encryption algorithm, the key and the integrity scheme of `nvram.bak` are unknown.
- A local file analysis cannot prove that the file is complete or that the router will accept it.
- The UI was compiled and covered by unit tests, but was not opened on a phone with the router.

## 8. Plan for Wave 5

1. Receive `scrin.zip`; extract and group the 47 screenshots by page.
2. Run `nvram.bak` through the analyzer and record the real values.
3. Read the WebUI export/import JavaScript; identify the algorithm from code, not from bytes.
4. Build the screenshot matrix and fix every screen that differs.
5. Only after a confirmed import handler: design the restore with explicit confirmation and a
   recovery path.
