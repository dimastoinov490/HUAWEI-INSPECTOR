# FIRMWARE COMPATIBILITY — RULES AND STATUSES

File: `app/src/main/java/com/huawei/routerinspector/firmware/FirmwareCompatibility.kt`

A compatibility result answers one question: "can this file be shown as a candidate for this
device?" It never answers "can this file be installed?". The second answer is always **no** in this
build, because no transfer and no signature check are confirmed for E5576-322.

## 1. Statuses

| Status | Meaning | How it is reached |
|---|---|---|
| `CONFIRMED` | Compatibility proven | Needs a verified signature and a confirmed install path. **Never returned today.** |
| `PARTIALLY_CONFIRMED` | Container is clean, model and version match | Clean CRC, model match, known version, signature block present. Signature content not verified. |
| `LIKELY` | Wave 2 label, kept for the old screen | Legacy value from `FirmwareCompatibilityChecker` |
| `NOT_ESTABLISHED` | Model matches, signature block missing | No tail block of a known length |
| `MODEL_MISMATCH` | File belongs to another model | Model found in the file name differs from the router model |
| `PLATFORM_MISMATCH` | Platform of the file differs | File platform is outside `BV7R11HS` / `BV7R11` |
| `VERSION_UNKNOWN` | No version in the container | Version field empty |
| `UNKNOWN_FORMAT` | Container not recognized | No `0xA55AAA55` at 0x5C |
| `DAMAGED` | File empty or CRC mismatch | CRC status `MISMATCH` on header or blocks |
| `INSUFFICIENT_DATA` | Not enough facts | Unknown size, unknown model, or head-only read |

## 2. Check order

1. Size: `0` → `DAMAGED`. `null` → check is `NOT_ESTABLISHED`, the read continues.
2. Container format: not Balong → `UNKNOWN_FORMAT`.
3. Partitions: none → check fails, status stays `UNKNOWN_FORMAT`.
4. CRC: any mismatch → `DAMAGED`, stop.
5. Model: file name model vs router model.
   - router model unknown → check `?`
   - no model in the name → check `?` (name does not contain a model id)
   - equal → model matched, **name is not a signature**
   - different → `MODEL_MISMATCH`, stop
6. Platform: file platform vs the expected set for the family.
   - The E5576 set `BV7R11HS` / `BV7R11` is `HYPOTHESIS` (community reports).
   - Outside the set → `PLATFORM_MISMATCH`, stop.
7. Signature: present or not. The check is always `?` — content is not verified.
8. Version: equal, newer or older is reported. Equal version gives a warning, not a block.
9. Final status from the facts above.

## 3. A file name with `E5576` is not enough

The model check reads the name only to **reject** a file. It can never accept one:

- `E5576-322_...bin` on an `E5576-322` router gives `PARTIALLY_CONFIRMED` at best.
- `E5576-320_...bin`, `E5573-322_...bin`, `E5576-508_...bin` give `MODEL_MISMATCH`.
- A file name without a model id never passes the model check.

Similar platform is not compatibility. E5573, E5576-320 and E5576-508 are different devices.

## 4. Install block

`CompatibilityReport.installAllowed` is always `false`. The reason is fixed:

> Установка заблокирована: способ передачи файла и проверка подписи для E5576-322 не подтверждены.

The UI has one disabled button that says so. There is no hidden path, no developer toggle and no
intent extra that enables it.

## 5. Evidence levels used

- Container layout and CRC: `CONFIRMED_IN_FIRMWARE_PACKAGE` (public tools and synthetic files).
- Platform of the E5576 family: `HYPOTHESIS`.
- Model identifier inside the container: `NOT_ESTABLISHED`.
- Signature algorithm and key: `NOT_ESTABLISHED`.
- Device-side acceptance of any file: `NOT_ESTABLISHED`.
- Real E5576-322 file: none, so no `CONFIRMED_IN_FIRMWARE_PACKAGE` entry mentions this model.

## 6. Data needed to raise a status

| To reach | Needed |
|---|---|
| `PARTIALLY_CONFIRMED` on a real file | An original E5576-322 BIN with clean CRC and a known version |
| `CONFIRMED` | Signature algorithm, key, verified signature of a real package, and a confirmed install path |
| A safe transfer | Captured WebUI upload page, method, fields, CSRF rule and reply |
| Recovery proof | Confirmed recovery mode or an official service procedure |

## Wave 4 note

- `PARTIALLY_CONFIRMED` was added to `EvidenceLevel` so the app can label a measured-but-unverified
  claim without calling it a hypothesis. The compatibility status enum is unchanged.
- `installAllowed` remains `false` with a fixed reason.
- A configuration backup is not checked by this evaluator. The backup screen reports its own
  findings and never says that a file is compatible.
