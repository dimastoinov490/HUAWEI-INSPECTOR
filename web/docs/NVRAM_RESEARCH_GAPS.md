# NVRAM RESEARCH GAPS

This file lists what the project still cannot answer, why, and what would close each gap. It is a
work list, not a promise.

## 1. Gaps that block the stock download in the app

| Gap | Why it is open | What closes it |
|---|---|---|
| `Control=3` not captured on E5576-322 | It is a write; the project does not send unknown writes to a real router | A user-run WebUI export and a screenshot of the request, or a router log |
| `/nvram.bak` not requested | It contains the admin password hash and the Wi-Fi key, and the scanner blocks it | A user-saved file, shared without the secrets or with them changed |
| Unknown state after `Control=3` | No reply captured | The reply of one export |

## 2. Gaps that block the format work

| Gap | Why it is open | What closes it |
|---|---|---|
| No real file | Not in the repository, not in the workspace | One imported file |
| Header unknown | Follows from the missing file | The first 256 bytes of a real file |
| Encoding unknown (raw, base64, gzip) | Follows from the missing file | The analyzer report of a real file |
| Encryption and key unknown | No source states the scheme | Two files with different admin passwords, compared |
| Integrity scheme unknown | No trailer test has ever matched | A file whose trailer matches a recomputed CRC32 |

## 3. Gaps that block the restore

| Gap | Why it is open | What closes it |
|---|---|---|
| Upload call unknown | Not in a captured WebUI | The restore page and its JavaScript |
| Field names unknown | Same | One captured request |
| Model and version checks unknown | Same | A captured rejection of a wrong file |
| Recovery after a failed import unknown | No test device | A confirmed factory reset or service procedure |

## 4. Gaps in the WebUI research

| Gap | Why it is open | What closes it |
|---|---|---|
| WebUI JavaScript of this model | Not in the repository | One saved WebUI page set |
| gzip-compressed scripts | Only a tree of another build exists; it was not decompressed here | The same tree, or this model's tree |
| Hidden engineering pages | Not scanned on a real device | A read-only scan with the built-in scanner |

## 5. What the project does instead of waiting

- The scanner seeds `backup.html`, `restore.html`, `reset.html`, `upgrade.html` and the four
  configuration scripts, so one real scan collects the missing documents.
- The analyzer handles base64, gzip, zlib, CRC32, entropy, strings and a TLV probe, so one imported
  file gives a full report immediately.
- The restore stays blocked with a fixed, visible reason. No fake button exists.

## 6. Honest limit

No item in this list can be closed by more code alone. Each needs one observation from a real
E5576-322 or one saved WebUI file.
