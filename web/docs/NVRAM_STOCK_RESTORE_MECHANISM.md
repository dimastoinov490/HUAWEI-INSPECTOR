# NVRAM STOCK RESTORE MECHANISM — E5576-322

Reference device: Huawei E5576-322, firmware `10.0.5.1(H695SP3C983)`.

## 1. What is known

Almost nothing is confirmed about the stock restore of this model.

| Question | Answer | Level |
|---|---|---|
| Is there a restore page in the WebUI? | Almost certainly | HYPOTHESIS |
| Which request uploads the file? | Not captured | NOT_ESTABLISHED |
| Is the multipart field `configurefilename`? | Seen in other HiLink builds | HYPOTHESIS |
| Is there a result poll, `/api/device/uploadconfigfileresult`? | Seen in other builds | HYPOTHESIS |
| Does the router check the model and version inside the file? | Almost certainly | HYPOTHESIS |
| Does it check a checksum or a signature? | Unknown | NOT_ESTABLISHED |
| Does it reboot after a restore? | Reported by users of other models | HYPOTHESIS |

The candidate endpoints, from other Huawei CPE families:

```
GET  /api/system/downloadcfg              (export)
POST /api/device/uploadconfigfile         (import, multipart, field configurefilename)
GET  /api/device/uploadconfigfileresult   (poll)
```

None of these was observed on E5576-322.

## 2. Why the app does not restore

A wrong import can leave the router without a working configuration and without a reachable WebUI.
Recovery needs a factory reset or a hardware procedure, and the recovery path of this model is not
confirmed (`docs/RECOVERY_RESEARCH.md`).

The app therefore:

- has no restore button that sends a file;
- shows a fixed block with the missing evidence (`BackupResearchNotes.restoreBlockReason()`);
- validates nothing as "compatible": `BackupComparison.compatibilityProven` is always `false`.

## 3. Architecture that is ready for a future restore

The safe order is already fixed in the code and the screens:

1. The file is imported into the private library, not opened in place.
2. It is analysed: hash, container, wrapper, entropy, strings, fields.
3. Two files can be compared; the differing byte ranges are shown.
4. A restore would need, in this order: a confirmed format, a confirmed checksum rule, a confirmed
   upload call, and a confirmed recovery path.
5. Only then: an explicit user confirmation that names the file hash and the loss of settings.

No step 4 fact exists today, so step 5 is not reachable.

## 4. What would unblock the restore

1. The WebUI restore page and its JavaScript, decompressed.
2. One captured upload request and the router reply, including the error codes.
3. Two real backups of the same firmware, and one of a different firmware.
4. A confirmed recovery procedure for a failed import.

Until then the honest status is `BLOCKED_FOR_SAFETY`.
