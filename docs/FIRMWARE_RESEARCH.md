# FIRMWARE RESEARCH — HUAWEI E5576-322

Reference device: **E5576-322**, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

This document says what the project can prove about a firmware file, what it can only guess, and
what it cannot say at all. The app never installs, sends or unpacks a firmware file.

## 1. What the analyzer reads

`FirmwareBinParser` reads the Balong update container. The layout comes from the public tools
`forth32/balongflash` (`ptable.h`, `ptable.c`, `util.c`, `signver.c`) and the balong-toolkit
documentation of a V7R11 image.

| Field | Offset | Level |
|---|---|---|
| `dload` id byte | 0x00 | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Partition magic `0xA55AAA55` (LE) | 0x5C | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Header size | magic + 0x04 | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Partition code | magic + 0x14 | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Payload size | magic + 0x18 | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Compatibility text | magic + 0x0C | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Build date / time | magic + 0x1C / 0x2C | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Version text `PLATFORM:VERSION` | magic + 0x3C (32 bytes) | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Header CRC-16 (stored) | magic + 0x5C | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Block size | magic + 0x5E | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Block CRC-16 table | after the 98-byte header | `CONFIRMED_IN_FIRMWARE_PACKAGE` |

The CRC is CRC-16/CCITT reflected (poly 0x8408, init 0xFFFF, final XOR 0xFFFF). The header CRC is
computed over 98 bytes with the CRC field itself set to zero.

**For E5576-322 itself this layout is `HYPOTHESIS`**: no original file of this model was analysed
in this project.

## 2. Partition names

`FirmwareBinParser.PARTITION_NAMES` maps codes from `ptable.h`:

`0x110000` Fastboot, `0x200000` M3Boot_R11, `0x90000` Kernel_R11, `0x220000` VxWorks_R11,
`0x590000`/`0x100000` System, `0x560000`/`0x5B0000` WEBUI, `0x570000`/`0x5A0000` APP,
`0x5C0000` CUST.

A code outside this table is shown as a number. No name is invented.

## 3. Signature block

A recognized container ends with a trailing block. The known lengths are 2958, 2694, 1110, 846 and
3750 bytes (`signver.c`). The parser only compares the **length** of the tail with that table.

- `CONFIRMED_IN_FIRMWARE_PACKAGE`: the tail has one of these lengths.
- `NOT_ESTABLISHED`: the content, the key and the algorithm for E5576-322.
- The app never says "подпись верна". It cannot verify it and does not try.

## 4. Magic signatures

`FirmwareSignatures` searches these byte patterns:

Balong partition, ELF, gzip, zlib (78 DA / 78 9C), LZMA, XZ, U-Boot uImage, Android boot,
SquashFS (hsqs / sqsh), CramFS, JFFS2, UBI, UBIFS, ext2/3/4, FAT, ZIP, tar, Android sparse, DTB.

Rules:

- Up to 8 hits per kind on a byte array, up to 4 per kind in the stream pass.
- A hit is a byte match at a known offset. It is **not** proof of a working file system, a bootable
  kernel or an installed component.
- A signature inside a compressed partition cannot be seen. Their absence is not proof that the
  partition has no file system.

## 5. Large files and unknown size

- Full parse limit: 128 MiB (`FirmwareAnalyzer.MAX_ANALYSIS_BYTES`).
- Above the limit, or when the content provider does not report a size, the file is read by
  `FirmwareStreamAnalyzer`:
  - SHA-256 over the whole stream,
  - 64 KiB head for the hex view,
  - signature scan with a 256 KiB chunk and a bounded overlap,
  - hard stop at 2 GiB, then `truncated = true`.
- An unknown size is stored as `null`, never as `0`. Size `0` from a provider is treated as
  "unknown", because Android providers commonly return `0` for a stream.
- A small file with unknown size is read again for the full pass. A large one keeps the head-only
  result with status `INSUFFICIENT_DATA`.

## 6. Comparison

`FirmwareComparison` compares size, SHA-256, format, platform, version, build date, partition count,
signature block size and verdict. Partitions are compared by code, payload size, compression and
CRC status.

A comparison never upgrades a verdict: `compatibilityProven` is always `false`. Two equal
structures with different SHA-256 are reported as "structure equal, content different".

## 7. What the analyzer cannot extract

| Component | Status |
|---|---|
| Partition table and sizes | `CONFIRMED_IN_FIRMWARE_PACKAGE` when the container parses |
| Platform and version text | `CONFIRMED_IN_FIRMWARE_PACKAGE` |
| Kernel / rootfs / WebUI content | `NOT_ESTABLISHED` — no unpacking is implemented |
| Digital signature content | `NOT_ESTABLISHED` |
| Encryption of a region | `NOT_ESTABLISHED` — only compression markers are detected |
| Model identifier inside the container | `NOT_ESTABLISHED` — no field is confirmed |

The app does not extract partitions. Extraction would need a verified container layout for
E5576-322 and a sandbox for untrusted data.

## 8. Data needed to go further

1. Original E5576-322 update BIN (full file, unmodified).
2. SHA-256 of that file, computed on the user side, to check the transfer.
3. A second BIN of a different E5576-322 version, for comparison.
4. `head -c 64K` and `tail -c 4K` dumps of both files (safe, small).
5. Firmware and WebUI version strings as the router reports them.

## 7. Wave 4 additions

- `EvidenceLevel.PARTIALLY_CONFIRMED` now exists and is used where a claim rests on measured bytes
  but not on a router answer.
- The backup reader (`backup/NvramBackupAnalyzer.kt`) is separate from the BIN reader. A
  configuration backup is never parsed as a firmware package, and a BIN is never parsed as NVRAM.
- The Firmware Manager links to the backup screen. The transfer button stays disabled.

Evidence table for the BIN work did not change: header and CRC checks are confirmed by the parser
on synthetic files, the signature content is `NOT_ESTABLISHED`, and no E5576-322 BIN was read.
