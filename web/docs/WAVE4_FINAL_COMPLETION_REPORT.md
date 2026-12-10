# WAVE 4 — FINAL COMPLETION REPORT

Device: **Huawei E5576-322**, hardware `CL3E5576M`, firmware `10.0.5.1(H695SP3C983)`,
WebUI `10.0.5.1(W11SP1C7201)`, CUST `E5576-322-CUST 10.0.5.1(C965)`, address `192.168.8.1`.
Date: 10.12.2026.

This report answers the 17 points of the task. Each claim carries the level that the project can
prove. Nothing was tested on a real router: no E5576-322, no BIN, no WebUI source and no
`nvram.bak` exist in this environment.

## 1. What the project had before this part

`main` at `ff61a1a`. Wave 4 (the first part) had added the local backup package, the backup screen,
`EvidenceLevel.PARTIALLY_CONFIRMED`, ten documents and 22 tests. `main` was at `c25c8ef` before
that; the Wave 4 branch was pushed and merged into `main` on the user's request.

## 2. What was already implemented

- 88 Kotlin source files, 20 screens, one ViewModel, 7 repositories, the HiLink client, the WebUI
  scanner, the firmware package and the monitor package.
- Backup package: `BackupModels`, `NvramBackupAnalyzer`, `BackupComparison`, `BackupLibraryStore`,
  `BackupReport` and `ui/backup/BackupScreen`.
- HiLink calls for device information, signal, traffic, host list, Wi-Fi settings, SMS, update check
  and local tools.
- 239 unit tests, APK 20 953 662 bytes, CI run `48523391140` success.

## 3. What this part fixed

| Defect | Fix |
|---|---|
| The hex head of a backup showed an ASCII column, so a Wi-Fi or admin password in a configuration backup appeared in clear text on the screen and in the exported report | `NvramBackupAnalyzer.hexOnly()` keeps byte values only. A test now fails if the head shows a readable secret. |
| A base64 backup looked like opaque text and was not analysed | The wrapper is detected, decoded locally and the decoded bytes are analysed. |
| "Where do two backups differ" could not be answered | `BackupByteDiff` reports every differing byte range with offset, length and both values. |
| Resemblance to known Huawei containers was invisible | Container profiles (Balong, ONT `01 00 00 00`, TLV, "no magic") are listed as hypotheses. |
| The backup download path was `NOT_ESTABLISHED` | It is documented as `PARTIALLY_CONFIRMED` in the app, the API catalogue and `ApiEvidenceBook`. |

## 4. New functions

1. **Base64 unwrap** (`NvramBackupAnalyzer.unwrapBase64`). Check: every byte in the alphabet, length
   divisible by 4, at most two `=` at the end, a real decode. The outer SHA-256 stays the hash of the
   file on disk; the decoded hash is stored next to it.
2. **Container profiles** (`BackupAcquisition.matchProfiles`). Balong magic, ONT container magic,
   a plausible TLV head (32-bit type, 32-bit length), and an honest "no magic" answer.
3. **Byte-level comparison** (`BackupByteDiff`). 8 MiB scan limit, 64 ranges, 32 bytes per range;
   both limits are reported.
4. **Documented acquisition flow** (`BackupAcquisition`). Four steps with levels, and a fixed
   statement why the app sends nothing.
5. **API evidence** for `POST /api/device/control` (`Control=3`) and `GET /nvram.bak`.
6. **Screen and report**: wrapper rows, profile card, byte-range list, acquisition card, masked
   report with the new sections.

## 5. What was learned about `nvram.bak`

- Two open HiLink clients (`Salamek/huawei-lte-api`, `pearlxcore/Huawei-Router-Tool`) document the
  flow: `POST /api/device/control` with `<Control>3</Control>`, then the file at
  `http://192.168.8.1/nvram.bak` with an admin session. Level: `PARTIALLY_CONFIRMED`.
- The same clients say the payload is a base64-encoded NVRAM dump. Level: `PARTIALLY_CONFIRMED`;
  this is a code comment, not a byte-level analysis.
- `Control` value 2 in the same enumeration is a **settings reset**. It is not a backup and not a
  restore.
- No public project parses or decrypts this file. GitHub code search for `nvram.bak` returns three
  repositories; all of them stop at "download it".
- An extracted HiLink WebUI tree of another build ships an empty `factory/device/nvram.bak`
  placeholder, so the name is a firmware artifact. Its `configuration.js` and `restore.js` are
  shipped gzip-compressed and were not decompressed here.
- The file itself was **not measured**: it is not in the workspace.

## 6. Is the encryption algorithm established?

No. `NOT_ESTABLISHED`.

Public material that exists belongs to other Huawei families and is not applied to this file:

| Scheme | Family | Use here |
|---|---|---|
| `01 00 00 00` + salt + AES-256-CBC(GZIP) + HMAC-SHA256 | ONT | listed as a resemblance only |
| `$2…$` field encryption with a vendor key | ONT | not used |
| TLV container with fresh key material | AX3-class CPE | listed as a resemblance only |
| PBKDF2 + AES (HiSuite phone backup) | phones | not used |

## 7. Is the key derivation established?

No. No salt, IV, nonce or KDF is confirmed for this model, and no password was requested, stored or
tried. The app does not brute force and does not bypass any protection.

## 8. Was any decryption performed?

No. A base64 decode happened on synthetic test data only, and base64 is not encryption. The app
reports "Расшифровка: не выполнялась" on the screen and in the report.

## 9. Materials that were absent

| Material | Result of the search |
|---|---|
| `scrin.zip` with 47 WebUI screenshots | Not found anywhere in the file system or the repository |
| `nvram.bak` (about 27 KB) | Not found |
| Any second backup, or a backup with another admin password | Not found |
| E5576-322 WebUI page source and JavaScript | Not found |
| Original E5576-322 BIN | Not found |
| A real router answer to any call | Not available |

Therefore: no screenshot was read, no visual comparison was made, no real header or entropy value
was measured, and no screenshot matrix row has evidence behind it.

## 10. Confirmed in source

- The scanner is GET-only and blocks destructive paths.
- The backup reader never writes to the file and keeps memory bounded.
- `BackupByteDiff` reports offsets and values that really differ.
- The hex head of a backup has no ASCII column.
- The app builds no restore call and no firmware upload call.
- Secret masking covers assignments, XML elements, JSON, headers, cookies, URLs, phone numbers and
  long hex values; the backup report is masked twice.

## 11. Confirmed in WebUI

Nothing. No E5576-322 WebUI file is available to the project.

## 12. Confirmed on the router

Nothing. No E5576-322 was contacted. The Wave 1–3 research reports five capabilities confirmed on the
router by an earlier scan; that result is reused as-is in `docs/API_CATALOG.md` and is not re-proven
here.

## 13. Still a hypothesis

- That `nvram.bak` of E5576-322 is base64 text.
- That `/nvram.bak` answers on this firmware.
- That a decoded payload is encrypted, compressed or plain records.
- The container profiles: they describe resemblance, not the format.
- Every Wi-Fi, guest network, WPS, DHCP, NAT, SMS and repeater write call.

## 14. What cannot be implemented yet

| Item | Blocking reason |
|---|---|
| Restore of a backup | No import handler, no field layout, and a wrong write can make the router unreachable |
| Decryption | No algorithm, no key derivation, no file |
| Automatic backup download | The trigger is a write (`Control=3`), not captured on this model |
| Local firmware install | No transport, no signature check, no install command |
| DHCP lease/binding, port forwarding, firewall rules | Field names and validation not captured |
| SMS status reports, SIM contacts | No confirmed path |
| WPS PIN, guest network fields | Only partial field sets |
| Screenshot-driven layout | The screenshots were not provided |

## 15. Test result

`:app:testDebugUnitTest` — **261 tests, 0 failures, 0 errors, 0 skipped** (239 before this part,
22 new in `Wave4FinalUnitTest.kt`). The new tests cover base64 detection, a broken and a short
base64 text, the outer hash rule, container profiles, byte comparison (equal, one byte, tail, scan
limit, range cap), comparison output, report content, the documented flow, the API book, and the
no-ASCII-column rule.

## 16. Build result

`:app:assembleDebug` — success. `app/build/outputs/apk/debug/app-debug.apk` = **21 271 484 bytes**.

## 17. Commits and branches

| Item | Value |
|---|---|
| Base branch | `main` at `ff61a1a` |
| Working branch | `research/wave4-final-completion` |
| Code commit | `97f8ada` — base64 unwrap, byte diff, documented backup flow, hex-head fix |
| Report commit | this document; see the branch head on GitHub |
| Merge into `main` | **not done**: it needs a separate approval |
| Existing branches | unchanged |

## 18. Next step that produces evidence

1. Import `nvram.bak` into the backup screen and export the report: header, wrapper, entropy, CRC.
2. Make a second copy after one setting change and compare: the ranges show what changes.
3. Make a copy with another admin password and compare: this shows whether the password is in the key.
4. Decompress `configuration.js` and `restore.js` from an extracted HiLink WebUI tree and read the
   export and import handlers.
5. Attach `scrin.zip`; then the 47 screenshots can be grouped and the matrix filled with real rows.

Each step raises a level. A missing step keeps it at `NOT_ESTABLISHED`.
