# NVRAM EVIDENCE MATRIX

Each row is one claim, its level, and the source that supports it. Levels are the ones in
`ApiEvidence.kt`: `CONFIRMED_IN_SOURCE`, `CONFIRMED_IN_WEBUI`, `CONFIRMED_ON_ROUTER`,
`CONFIRMED_IN_FIRMWARE_PACKAGE`, `PARTIALLY_CONFIRMED`, `HYPOTHESIS`, `NOT_ESTABLISHED`,
`UNSUPPORTED`.

## 1. Acquisition

| # | Claim | Level | Source |
|---|---|---|---|
| 1 | `POST /api/device/control` exists in this app and in HiLink builds | CONFIRMED_IN_SOURCE | `RouterControlRepository`, APK strings |
| 2 | `Control=1` reboots, `Control=2` resets settings, `Control=4` powers off | CONFIRMED_IN_SOURCE | `HiLinkControlXmlBuilders` and the app screens |
| 3 | `Control=3` triggers a configuration dump | PARTIALLY_CONFIRMED | Two open HiLink clients |
| 4 | `/nvram.bak` serves the dump | PARTIALLY_CONFIRMED | Same clients; a firmware tree of another build has the file placeholder |
| 5 | The dump needs an admin session | HYPOTHESIS | Normal HiLink rule |
| 6 | The file name comes from the URL or `Content-Disposition` | HYPOTHESIS | Not captured |

## 2. Format

| # | Claim | Level | Source |
|---|---|---|---|
| 7 | The file is base64 text | PARTIALLY_CONFIRMED | A code comment in an open client; no byte check |
| 8 | The decoded payload is an NVRAM image | HYPOTHESIS | Same comment |
| 9 | The payload is AES encrypted | HYPOTHESIS | Resemblance to other Huawei families |
| 10 | The payload is GZIP compressed | HYPOTHESIS | Resemblance |
| 11 | A TLV record layout is used | HYPOTHESIS | AX3-class CPE material |
| 12 | A CRC32 covers the file | NOT_ESTABLISHED | The analyzer tests for it, no file seen |
| 13 | The admin password takes part in a key | NOT_ESTABLISHED | No experiment possible without files |

## 3. Restore

| # | Claim | Level | Source |
|---|---|---|---|
| 14 | The WebUI has a restore page | HYPOTHESIS | Menu of similar builds; not seen here |
| 15 | Upload uses `configurefilename` multipart | HYPOTHESIS | Other HiLink builds |
| 16 | `/api/device/uploadconfigfileresult` reports the result | HYPOTHESIS | Same |
| 17 | The router rejects a file of another model | HYPOTHESIS | Protective design, not captured |
| 18 | A failed restore needs a factory reset | HYPOTHESIS | User reports for other models |

## 4. What the app does with each level

| Level | App behaviour |
|---|---|
| CONFIRMED_IN_SOURCE | The call is built and can be sent after user confirmation |
| PARTIALLY_CONFIRMED | Shown with the level; a write is allowed only behind an explicit dialog |
| HYPOTHESIS | Read attempts allowed; writes are not automated and the UI says "not confirmed" |
| NOT_ESTABLISHED | No call is built; the screen shows the fixed reason |
| UNSUPPORTED | The entry is shown as unsupported, no retry loop |

## 5. Evidence that would raise rows 3–17

1. A saved `backup.html` / `restore.html` and the decompressed `configuration.js`.
2. One real `nvram.bak` and its SHA-256.
3. A second file after one setting change.
4. A second file after an admin password change.
5. A captured upload request and the router reply.

Items 2–4 are local file work and do not write to the router.
