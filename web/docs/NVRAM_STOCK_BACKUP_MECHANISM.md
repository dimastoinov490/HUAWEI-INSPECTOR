# NVRAM STOCK BACKUP MECHANISM — E5576-322

This document states what the project knows about the way the router itself makes a configuration
backup. It separates what is proven, what is likely and what is only a guess.

Reference device: Huawei E5576-322, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

## 1. The four steps of the stock flow

| Step | Action | Level | Note |
|---|---|---|---|
| 1 | `POST /api/device/control` with `<Control>3</Control>` | PARTIALLY_CONFIRMED | Documented in two open HiLink clients; not captured on this model |
| 2 | The router writes a configuration dump to its file system | HYPOTHESIS | No file listing, no log |
| 3 | `GET /nvram.bak` with the admin session | PARTIALLY_CONFIRMED | Same open clients; the file name is a firmware artifact |
| 4 | The browser saves the answer as `nvram.bak` | PARTIALLY_CONFIRMED | A plain GET, so the file name comes from the URL or `Content-Disposition` |

`Control=2` in the same enumeration is a **factory reset**. It is not a backup. The app never sends
`Control=2` except from the explicit "factory reset" dialog, and never sends `Control=3` at all.

## 2. Why the app does not download the file itself

`Control=3` is a write. The project rule is that an unconfirmed write is not sent to a real router
during research. The trigger is also not captured on this firmware: the two open clients are not
E5576-322 clients.

The app does something else instead: the user saves the file in the WebUI, imports it into the
backup library, and the app analyses it locally. This is safe and it produces evidence.

## 3. What the WebUI side would show

The pages that would carry the export button are `/html/backup.html`, `/html/restore.html` and the
scripts `configuration.js`, `restore.js`, `reset.js`. The research scanner now seeds exactly these
paths (`WebUiResearchScanner`).

No E5576-322 WebUI tree is in the repository. An extracted tree of **another** HiLink build ships
`configuration.js` and `restore.js` gzip-compressed, and an empty `factory/device/nvram.bak`
placeholder. That proves the file name is a firmware artifact. It does **not** prove this model's
flow.

## 4. Session and security facts that apply to the download

- The download uses the same admin session as the rest of the WebUI: `SessionID` cookie and CSRF
  token.
- The app sends no request to `/nvram.bak`. `WebUiResearchScanner` lists `nvram` in
  `BLOCKED_SEGMENT_PREFIXES`, so even a real scan never fetches it.
- A backup contains the admin password hash and the Wi-Fi key. The app treats every imported file
  as secret: the hex head has no ASCII column, strings are masked, the report is masked twice.

## 5. Error handling that the stock flow has, as far as it is known

| Case | Expected behaviour | Level |
|---|---|---|
| Not logged in | `GET /nvram.bak` is refused | HYPOTHESIS — normal HiLink rule |
| `Control=3` not supported | API error code, no file | HYPOTHESIS |
| No free space | Dump fails, file is empty or missing | NOT_ESTABLISHED |
| Busy router | The control call waits or fails | NOT_ESTABLISHED |

The app shows no invented error text for a flow it does not run.

## 6. Status summary

| Question | Answer |
|---|---|
| Is the trigger known? | PARTIALLY_CONFIRMED (`Control=3`) |
| Is the file path known? | PARTIALLY_CONFIRMED (`/nvram.bak`) |
| Is the file format known? | No — see `NVRAM_FORMAT_RESEARCH.md` |
| Is the flow captured on E5576-322? | No |
| Does the app download it? | No, by design |
