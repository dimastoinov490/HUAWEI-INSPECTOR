# STOCK UPDATE MECHANISM — WHAT IS KNOWN

Reference device: **E5576-322**, firmware `10.0.5.1(H695SP3C983)`, WebUI `10.0.5.1(W11SP1C7201)`.

The app does not start an update, does not send a file and does not reboot the router. Every step
below is a research statement, not a working feature.

## 1. The 13-step chain

Source: `UpdateMechanismResearch.steps`.

| # | Step | Status | Fact |
|---|---|---|---|
| 1 | Check for a new version | `NOT_ESTABLISHED` | `/api/online-update/check-new-version` is an app catalogue entry only |
| 2 | Read the new version info | `NOT_ESTABLISHED` | Version fields of the answer are not captured |
| 3 | Get the update source | `NOT_ESTABLISHED` | `/api/online-update/url-list` is a hypothesis |
| 4 | Check the device model | `NEEDS_DEVICE` | Model check surely exists; its place is unknown |
| 5 | Download the file | `NOT_ESTABLISHED` | No confirmed download path |
| 6 | Check integrity | `CONFIRMED_IN_FIRMWARE_PACKAGE` | CRC-16 in the container |
| 7 | Check the signature | `HYPOTHESIS` | Tail block of a known length only |
| 8 | Prepare the package | `NOT_ESTABLISHED` | Bootloader work, not visible from the network |
| 9 | Transfer to the installer | `NOT_ESTABLISHED` | Transport unknown |
| 10 | Install | `NOT_ESTABLISHED` | Command and authorization unknown |
| 11 | Reboot | `CONFIRMED_IN_SOURCE` | `/api/device/reboot` exists in the app; not used for updates |
| 12 | Get the result | `NOT_ESTABLISHED` | `/api/online-update/status` fields unknown |
| 13 | Check the new version | `CONFIRMED_IN_SOURCE` | `/api/device/information` is read after a refresh |

Only three steps have any source support, and two of them are generic app calls. Step 7 has one
measured fact: the length of the tail block. That fact does not prove a signature scheme.

## 2. Transfer options

Source: `UpdateMechanismResearch.transferOptions`.

| Option | Feasibility | Why |
|---|---|---|
| Local HTTP server on the phone | `POSSIBLE_NOT_PROVEN` | The phone can serve a file, but no source address is confirmed on the router side |
| Stock WebUI upload form | `INSUFFICIENT_DATA` | No captured page for E5576-322; an unknown POST is a write and is forbidden |
| Huawei online-update service | `INSUFFICIENT_DATA` | Paths are unconfirmed; the server protocol is unknown |
| USB / fastboot-like mode | `NOT_SUPPORTED` | No confirmed mode; bootloader bypass is forbidden by the project rules |

No option is marked `CONFIRMED`.

## 3. WebUI paths that are only candidates

- `GET /api/online-update/status` — `HYPOTHESIS`
- `GET /api/online-update/check-new-version` — `HYPOTHESIS`
- `GET /api/online-update/url-list` — `HYPOTHESIS`
- `POST /api/online-update/ack-newversion` — `HYPOTHESIS`
- `POST /api/online-update/cancel-downloading` — `HYPOTHESIS`
- `POST /api/device/uploadconfigfile` — `HYPOTHESIS`; it is a **configuration** upload, not firmware
- `GET /config/update/config.xml` — `HYPOTHESIS`; seen in other HiLink builds

A path in the DEX file or in another model's JavaScript proves the URL string, not the method, the
body, the CSRF rule and the answer of E5576-322.

## 4. Recovery

Source: `RecoveryResearch`.

| Option | Level | Fact |
|---|---|---|
| WebUI settings reset | `CONFIRMED_IN_SOURCE` | `/api/device/restore` resets settings. It does not restore a firmware partition. |
| Recovery mode | `NOT_ESTABLISHED` | No mode or entry sequence confirmed for E5576-322 |
| USB / service interface | `UNSUPPORTED` | No confirmed mode; bypass is forbidden |
| Hardware programmer (SPI/eMMC) | `NOT_ESTABLISHED` | Needs a full dump and board access; not an app function |

There is no recovery button in the app.

## 5. What a safe capture looks like

Read-only work that would raise the levels, with no write to the device:

1. `GET /api/device/information` — model, firmware, WebUI version.
2. `GET /api/online-update/status` — observe only, no install.
3. `GET /api/online-update/check-new-version` — a check only; no download and no install.
4. `GET /api/online-update/url-list` — the update source list.
5. The WebUI page source of the update screen and its JavaScript.
6. The router log lines around a stock update that the user starts from the WebUI.

All of these must be captured by the user on the real device. The app does not send write requests.

## 6. Blocking facts

- No E5576-322 WebUI source is available to the project.
- No E5576-322 BIN is available to the project.
- No answer of this model to any `/api/online-update/*` call is available.
- Therefore the transport, the checks and the install command are unknown, and the app shows them
  as unknown.

## Wave 4 note: `nvram.bak` is not an update package

The final part of Wave 4 closed the backup path and kept it away from the update path:

- The backup flow is `POST /api/device/control` with `<Control>3</Control>`, then `GET /nvram.bak`
  (`PARTIALLY_CONFIRMED`, open HiLink clients). This is a configuration dump, not firmware.
- `Control` value 2 is a **settings reset** in the same enumeration. It is not a restore of a file
  and not an update.
- No update endpoint answered for this model, and no E5576-322 update page source is available.
- An extracted HiLink WebUI tree of another build ships `configuration.js`, `restore.js` and the
  update pages **gzip-compressed**. They were not decompressed in this wave, so no client-side
  crypto or upload sequence is claimed from them. This is a concrete next artifact to read.

Therefore the 13-step chain above is unchanged: no step of the install path rises above
`NOT_ESTABLISHED` except the generic reboot and version read.

## Wave 4 note: local transfer from the phone

- No local firmware upload endpoint is confirmed for E5576-322. The app does not start a local
  HTTP server for the router and does not send a file.
- `POST /api/device/uploadconfigfile` remains `HYPOTHESIS` and is about a configuration file.
- The update check path is unchanged: `GET /api/online-update/check-new-version` is a hypothesis,
  and the reply of this build is not captured.
- The new backup screen does not download a backup from the router. The user saves the file in the
  WebUI and imports it into the app.
