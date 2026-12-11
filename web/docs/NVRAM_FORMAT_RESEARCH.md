# NVRAM FORMAT RESEARCH — E5576-322

The app does not have a real `nvram.bak` of this model. Every statement below is about the code, the
public material or a hypothesis. No byte of a real E5576-322 backup was measured.

## 1. What the analyzer can measure today

`NvramBackupAnalyzer` reads a file once and reports:

| Check | Output | Meaning |
|---|---|---|
| SHA-256 | Outer hash of the file on disk | Identity of the file |
| CRC32 | Value over the whole file | Compared with a trailer value, if one exists |
| Entropy | Whole file and 1 KiB blocks | High entropy is a hint of compression or encryption, not proof |
| Header probes | First bytes against known Huawei containers | Resemblance only |
| Base64 wrapper | Detect, decode locally, hash the decoded bytes | Decoding is not decryption |
| Strings | ASCII and UTF-16LE, masked | Model names, keys, field names in clear text |
| TLV probe | 32-bit type and 32-bit length sequences that fit the file | A candidate list, not a parsed format |
| Byte diff | Ranges that differ between two files | Shows what a setting change touches |

Limits: 64 KiB head, 1 MiB text prefix, 8 MiB diff scan. A large file is marked `truncated = true`.

## 2. Container profiles and their status

| Profile | Signature | Status for E5576-322 |
|---|---|---|
| Balong image | Balong magic in the head | HYPOTHESIS — seen in Huawei firmware, not in a backup |
| ONT container | `01 00 00 00` + salt + AES-256-CBC(GZIP) + HMAC-SHA256 | HYPOTHESIS — other Huawei family |
| TLV container | 32-bit type, 32-bit length, payload | HYPOTHESIS — AX3-class CPE |
| Base64 text | Only base64 alphabet, length divisible by 4 | PARTIALLY_CONFIRMED — two open clients describe a base64 dump |
| No magic | Nothing recognised | Reported as unknown, not as an error |

A profile match raises a finding to `PARTIALLY_CONFIRMED` at most. It never becomes "the format".

## 3. Is the file encrypted?

Not established. Public material for other Huawei families uses AES with a key derived from a salt
or from the device, but no source states the scheme for this model, and no key, IV or KDF is known.

The app states "Расшифровка: не выполнялась" on the screen and in the report. It asks for no
password and tries none.

## 4. Is the file compressed?

Not established. GZIP and zlib are detected when the head or the decoded wrapper has the magic. A
negative result is not proof that the payload is not compressed, because encryption would hide it.

## 5. Integrity

A CRC32 trailer match is reported as `CRC32_TRAILER_MATCH`. A miss is reported as
`NO_CHECKSUM_FOUND`, which means only that this test did not find a value. It is never called
corruption.

## 6. What a second file would prove

| Experiment | What it separates |
|---|---|
| Two backups, one setting changed | Which bytes are the setting, which are noise or a timestamp |
| Two backups, different admin password | Whether the password takes part in a key |
| Two backups, different firmware | Header and version fields |
| The same file twice | Whether the dump is deterministic |

Each experiment is local and safe. No router write is needed to run it.

## 7. Status

| Question | Answer |
|---|---|
| Real file measured | No |
| Header known | No |
| Encryption known | No |
| Compression known | No |
| Key derivation known | No |
| Integrity scheme known | No |
| Parser for the payload | No; the TLV probe is a hypothesis only |
