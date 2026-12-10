# NVRAM BACKUP RESEARCH

Device: Huawei E5576-322, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

## 1. Status of the material

| Item | Status |
|---|---|
| File `nvram.bak`, about 27 KB, saved from the WebUI | Reported by the user. **Not present in this workspace.** |
| Signature, header, blocks of the real file | `NOT_ESTABLISHED` — the file was not read |
| Algorithm and key | `NOT_ESTABLISHED` |
| Salt, IV, integrity field | `NOT_ESTABLISHED` |
| Password used for the file | Unknown; the app does not ask for it and does not try it |

The reader, the library and the report are implemented and tested on synthetic data. The real
values must be filled after the file arrives.

## 2. What the analyzer measures (implemented)

`backup/NvramBackupAnalyzer.kt`, one streaming pass:

| Measurement | Limit of the statement |
|---|---|
| Size and SHA-256 | Facts about the file |
| CRC32 of the whole file, and of every byte except the last four | A match with the trailer is a fact; no match is not damage |
| Shannon entropy of the whole file and of 1 KiB blocks | High entropy suggests compression or encryption, nothing more |
| Printable byte ratio | Tells text from binary |
| Container by magic bytes: GZIP, ZIP, Balong `A5 5A AA 55`, XML | Facts about bytes |
| Header probes at offsets 0, 4, 8, 12, 16, 24, 32 | Numbers, not fields |
| ASCII and UTF-16LE strings, up to 400 | Text only; secrets masked at read time |
| Device hints (model pattern `E####-###`, known version strings) | Found as text, not as fields |

The reader never writes to the file and keeps memory bounded (64 KiB head, 1 MiB text prefix).

## 3. How the format will be identified

The order matters: code first, bytes second.

1. **Read the WebUI export handler.** Find the page that saves the file, its JavaScript, the
   function that builds the body, and any `CryptoJS`/`SubtleCrypto` use. This gives the algorithm,
   the mode, the key derivation and the field layout, or proves that the file is not encrypted.
2. **Compare two files.** One copy, then change one setting (for example the SSID), then a second
   copy. Equal blocks are fixed; changed blocks are settings. Changes at a 16-byte boundary suggest
   a block cipher.
3. **Compare two passwords.** A copy with admin password A, then a copy with password B. If the
   files differ everywhere, the password is in the key. If only a small area differs, it is likely
   a check value.
4. **Only then try a known password.** A local decrypt attempt with a password the user types is
   allowed when the algorithm is confirmed. Nothing is sent anywhere, and the password is not
   stored or logged.

## 4. Rules the app follows

- No brute force, no dictionary attack, no bypass.
- No password in a log, a report, a file name or a commit.
- A failed decrypt is reported as a failure, never as "empty configuration".
- Wi-Fi passwords, admin passwords, SIM data, IMEI, IMSI and phone numbers stay masked.

## 5. What the current screen can and cannot do

Can:

- import the file into a private local library, with size, date and SHA-256;
- show the measured structure, the entropy profile, the strings and the CRC32 result;
- compare two stored files;
- export a masked text report.

Cannot:

- decrypt the file;
- restore it;
- download it from the router automatically;
- prove that a file is complete or valid for this device.

## 6. Expected next results

When the file and the WebUI source arrive, this document will get a filled table:

| Field | Offset | Size | Meaning | Level |
|---|---|---|---|---|
| (to be measured) | | | | |

Until then the table stays empty on purpose. An empty table is honest; a guessed table is not.
