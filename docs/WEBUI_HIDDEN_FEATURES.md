# WEBUI HIDDEN FEATURES

Device: Huawei E5576-322. The scanner is the existing `WebUiResearchScanner`; Wave 4 did not add a
second scanner.

## 1. What the scanner does

- Logs in with the normal session and reads pages with GET only.
- Starts from `/`, follows links and script sources, and reads HTML, JavaScript, CSS, XML and JSON.
- Finds API paths in text, classifies them by HiLink family, and probes each path with a GET.
- Records HTTP status, error code, declared methods, request fields and response fields.
- Writes a catalogue entry per page and per endpoint (`ResearchCatalogEntry`).
- Refuses destructive paths: reboot, reset, factory, restore, backup, firmware upgrade, logout,
  PLMN list. They are recorded, never sent.
- Sends no POST, PUT or DELETE.

## 2. Status meanings in the catalogue

| Status | Meaning |
|---|---|
| `FOUND` | The page answered 2xx in an authorised session |
| `CONFIRMED_ON_ROUTER` | A GET answered successfully — **only after a real scan** |
| `API_IDENTIFIED` | The path exists in the WebUI code, but GET is not applicable or needs parameters |
| `ACCESS_DENIED` | 401 / 403 |
| `UNSUPPORTED` | 404, or the feature is switched off in the firmware (`x=0`) |
| `UNKNOWN` | No usable answer |

A string in JavaScript is not a working function. Only a successful answer from the router raises a
function to `CONFIRMED_ON_ROUTER`, and no scan of a real E5576-322 has been made.

## 3. Areas that the scanner looks at

| Area | What is searched | Current level |
|---|---|---|
| Engineering settings | Pages and calls with "engineering", "debug", "diag", "advanced" | HYPOTHESIS until a real scan |
| Extended diagnostics | "diag", "ping", "traceroute", "echo", "log" | HYPOTHESIS |
| LTE settings | "band", "earfcn", "lte", "cell", "plmn", "apn" | HYPOTHESIS |
| System functions | "system", "reboot", "factory", "time", "led", "log" | HYPOTHESIS |
| Backup | "backup", "nvram", "config", "restore" | HYPOTHESIS; the trigger and the file path are documented in open clients (`PARTIALLY_CONFIRMED`) |
| Update | "upgrade", "firmware", "online-update" | HYPOTHESIS |
| Wi-Fi extras | "wps", "guest", "mac", "handover", "sleep" | HYPOTHESIS |
| Network control | "dhcp", "nat", "dmz", "upnp", "sip", "firewall" | HYPOTHESIS |
| Unknown pages | Any linked page outside the normal menu | Found only by a real scan |

## 4. What is proven without a scan

| Statement | Level |
|---|---|
| The scanner reads pages and APIs with GET only | CONFIRMED_IN_SOURCE |
| Destructive paths are blocked by the scanner | CONFIRMED_IN_SOURCE |
| The app has a read path for the online-update group | CONFIRMED_IN_SOURCE |
| `/api/device/uploadconfigfile` exists in other HiLink builds | HYPOTHESIS |
| E5576-322 has hidden engineering pages | NOT_ESTABLISHED |
| E5576-322 exposes a local firmware upload | NOT_ESTABLISHED |
| The WebUI backup trigger is `POST /api/device/control` with `Control=3` | `PARTIALLY_CONFIRMED` — documented in two open HiLink clients, not captured on this model |
| The backup file is served at `/nvram.bak` and is base64 text | `PARTIALLY_CONFIRMED` — same sources; no public parser exists |

## 5. How to use the scanner on the real device

1. Connect the phone to the router Wi-Fi and log in as admin.
2. Open "More → Research" and start the scan. The scan is read-only.
3. Export the research package. Secrets are removed by `SecretPruner` / `SecretRedactor`.
4. Send the package back for the next wave. The catalogue then becomes evidence.

## 6. What a scan cannot prove

- A 200 answer to a GET does not prove that a POST of the same path changes anything.
- A page that answers does not prove that its form works.
- An error code 100005 or 100003 means the call needs parameters or another method, not that the
  function exists in a usable form.
