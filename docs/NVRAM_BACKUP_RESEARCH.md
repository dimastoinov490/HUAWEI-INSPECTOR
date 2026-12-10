# NVRAM BACKUP RESEARCH

Device: Huawei E5576-322, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

## 1. Status of the material

| Item | Status |
|---|---|
| File `nvram.bak`, about 27 KB, saved from the WebUI | Reported by the user. **Not present in this workspace** (searched the whole file system on 10.12.2026) |
| Signature, header, blocks of the real file | `NOT_ESTABLISHED` — the file was not read |
| Algorithm and key | `NOT_ESTABLISHED` |
| Salt, IV, integrity field | `NOT_ESTABLISHED` |
| Password used for the file | Unknown; the app does not ask for it and does not try it |

The reader, the library, the wrapper check, the byte comparison and the report are implemented and
tested on synthetic data. The real values must be filled after the file arrives.

## 2. How the router makes the file (new evidence)

Source: the open HiLink clients `Salamek/huawei-lte-api` (`huawei_lte_api/enums/device.py`) and
`pearlxcore/Huawei-Router-Tool` (`API_Remarks.cs`). Both describe the same flow.

| Step | Fact | Level |
|---|---|---|
| 1 | WebUI sends `POST /api/device/control` with `<Control>3</Control>` = "backup configuration" | `PARTIALLY_CONFIRMED` |
| 2 | The file is then at `http://192.168.8.1/nvram.bak` and needs an admin session | `PARTIALLY_CONFIRMED` |
| 3 | The clients call the payload a base64-encoded NVRAM dump | `PARTIALLY_CONFIRMED` |
| 4 | `Control` value 2 is a **settings reset**, not a backup | `PARTIALLY_CONFIRMED` |
| 5 | No public project parses or decrypts `nvram.bak` | `CONFIRMED_IN_SOURCE` (absence in public code) |
| 6 | The answer of E5576-322 to any of these calls | `NOT_ESTABLISHED` |

What this changes: before this wave the download path was `NOT_ESTABLISHED`. It is now documented,
but still not confirmed on this model, and the trigger is a write, so the app never sends it.
`docs/API_CATALOG.md` and `ApiEvidenceBook` carry the two entries.

## 3. What public sources prove about the encryption

Searched: GitHub code search for `nvram.bak` (three repositories, none parses the file), OpenWrt,
xda, 4pda, and the Huawei ONT / CPE reverse-engineering projects.

| Claim | Result |
|---|---|
| AES / 3DES / DES for `nvram.bak` | No public source states it |
| Key derivation, salt, IV | No public source states it |
| Magic bytes of `nvram.bak` | None documented |
| HiLink WebUI `configuration.js` / `restore.js` | Shipped gzip-compressed in the extracted WebUI tree; not decompressed in this wave, so client-side crypto is **not proven and not disproven** |
| An `nvram.bak` placeholder in the WebUI package | `web/WebApp/common/factory/device/nvram.bak`, 0 bytes — the name is a firmware artifact, not a client invention |
| AES container `01 00 00 00` + AES-256-CBC(GZIP) + HMAC-SHA256 | Exists, but for Huawei **ONT** devices; a different family |
| `$2…$` field encryption with a vendor key | ONT field format, not a HiLink file format |
| TLV config container (type BE, length BE, fresh key per export) | Huawei AX3-class routers; published legacy keys did not decrypt it |
| HiSuite phone backup (PBKDF2 + AES) | Phone backups, not router configuration |

Why the ONT and AX3 schemes are not reused here: a scheme that belongs to another firmware family
would produce garbage on E5576-322, and the app must not claim a decrypt that did not happen. They
are listed as container profiles in the app, marked `HYPOTHESIS`, so a user can see the resemblance
without reading it as a result.

## 4. What the analyzer measures now (implemented)

`backup/NvramBackupAnalyzer.kt`, one streaming pass, plus one extra pass when a base64 wrapper is
found:

| Measurement | Limit of the statement |
|---|---|
| Size and SHA-256 of the file on disk | Facts about the file |
| Base64 wrapper: all bytes in the alphabet, length divisible by 4, decode test | A fact about the text; decoding does **not** give a key |
| Analysis of the decoded bytes (container, entropy, strings, probes) | Facts about the decoded bytes; outer SHA-256 stays the file hash |
| CRC32 of the whole file and of every byte except the last four | A match with the trailer is a fact; no match is not damage |
| Shannon entropy of the whole file and of 1 KiB blocks | High entropy suggests compression or encryption, nothing more |
| Printable byte ratio | Tells text from binary |
| Container by magic bytes: GZIP, ZIP, Balong `A5 5A AA 55`, XML | Facts about bytes |
| Container profiles: Balong, ONT `01 00 00 00`, TLV, "no magic" | `HYPOTHESIS` / `NOT_ESTABLISHED` — resemblance only |
| Header probes at offsets 0, 4, 8, 12, 16, 24, 32 | Numbers, not fields |
| ASCII and UTF-16LE strings, up to 400 | Text only; secrets masked at read time |
| Device hints (model pattern `E####-###`, known version strings) | Found as text, not as fields |

The reader never writes to the file and keeps memory bounded (64 KiB head, 1 MiB text prefix).

## 5. Comparison of two backups (implemented)

`backup/BackupComparison.kt` now has two parts:

1. **Field comparison** — container, kind, size, SHA-256, entropy, integrity, strings, device hints,
   base64 wrapper.
2. **Byte comparison** — `BackupByteDiff.compare(left, right)` reads both files in parallel and
   reports only the ranges that differ: offset, length, and the first bytes of each side. Limits:
   8 MiB scanned, 64 ranges, 32 bytes per range. Both are reported; `compatibilityProven` is always
   `false`.

This is the measurement that answers "what changes when one setting changes": it gives an offset
range, not a field name. The step that turns a range into a field is not possible until the format
is known.

## 6. Rules the app follows

- No brute force, no dictionary attack, no bypass.
- No password in a log, a report, a file name or a commit.
- A failed decrypt is reported as a failure, never as "empty configuration".
- Wi-Fi passwords, admin passwords, SIM data, IMEI, IMSI and phone numbers stay masked.
- Base64 is never called encryption, and a decoded payload is never called decrypted.

## 7. What the screen can and cannot do

Can:

- import the file into a private local library, with size, date and SHA-256;
- detect and decode a base64 wrapper locally, then analyse the decoded bytes;
- show the measured structure, entropy profile, strings, container profiles and CRC32 result;
- compare two stored files on the field level and on the byte level;
- export a masked text report;
- show the documented acquisition flow, so the user can repeat it in the WebUI by hand.

Cannot:

- decrypt the file;
- restore it;
- download it from the router automatically (the trigger is a write);
- prove that a file is complete or valid for this device.

## 8. The next measurement, in order

1. Import `nvram.bak` into the app and export the report. It gives the exact header, entropy,
   wrapper and CRC result — `CONFIRMED_IN_SOURCE` for this file.
2. Make a second copy after one change (for example the SSID). Compare. If the ranges align to
   16-byte boundaries, a block cipher is likely; if one small range changes, the layout is probably
   a record table.
3. Make a copy with a different admin password. If the whole file changes, the password is in the
   key; if one range changes, it is a check value.
4. Only after a confirmed algorithm: a local decrypt with a password the user types, never stored.

| Field | Offset | Size | Meaning | Level |
|---|---|---|---|---|
| (to be measured) | | | | |

The table stays empty on purpose. An empty table is honest; a guessed table is not.
