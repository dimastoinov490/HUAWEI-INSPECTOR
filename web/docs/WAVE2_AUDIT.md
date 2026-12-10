# Wave 2 — monitoring, WebUI research, BIN analysis

Target device: **Huawei E5576-322**. No real router was contacted during this wave. All new
features are either local (phone only) or read the snapshot that the existing read-only polling
already produced.

Evidence labels: `CONFIRMED IN SOURCE`, `CONFIRMED IN WEBUI`, `CONFIRMED ON ROUTER`,
`CONFIRMED IN FIRMWARE PACKAGE`, `HYPOTHESIS`, `NOT ESTABLISHED`, `UNSUPPORTED`.

## 1. GitHub

- Base: `main` = `4f18da1` (wave 1 merged and pushed).
- Branch: `research/wave2-monitoring-firmware`.
- New packages: `monitor/` (signal, traffic, client history), `firmware/` additions
  (streaming hash, comparison, update research, file history), `ui/monitor/` (LTE monitor,
  connected devices), `ui/components/MonitorCharts.kt`.
- New tests: `Wave2SignalMonitorUnitTest`, `Wave2TrafficMonitorUnitTest`,
  `Wave2ClientMonitorUnitTest`, `Wave2FirmwareUnitTest`, `Wave2MonitorUiRobolectricTest`.
- No file was deleted.

## 2. LTE monitoring

Available and implemented (shown only when the router answers):

| Parameter | Source | Status |
|---|---|---|
| RSSI, RSRP, RSRQ, SINR | `/api/device/signal`, `/api/net/signal-para` | `CONFIRMED IN SOURCE` for the path; empty on E5576-322 when the firmware does not answer |
| Level (bars) | `/api/monitoring/status` (`SignalIcon`, `maxsignal`) | `CONFIRMED IN SOURCE` |
| Network type, operator, MCC/MNC, connection state | `/api/monitoring/status`, `/api/net/current-plmn` | `CONFIRMED IN SOURCE` |
| Band, EARFCN, PCI, Cell ID, TAC/LAC | `/api/device/signal` fields | `HYPOTHESIS` on E5576-322 (path known, answer not captured) |
| SNR | — | Not a separate field in the captured material. The screen says so. |
| Frequency, bandwidth | `/api/device/signal` (`dlfrequency`, `dlbandwidth`) | `HYPOTHESIS` |

Missing values are `null`, never `0`. A real zero is stored and charted as zero.

### Signal history

- Stored on the phone (`filesDir/signal_history.txt`), max 2000 samples, 7-day retention.
- Default poll: **1 minute**. Options: 30 s, 1 min, 5 min, 15 min, manual.
- The monitor writes only inside the normal diagnostic refresh, so it adds **no** router requests.
- Samples with no measurement are not stored. Timestamps that do not grow are rejected.
- Chart with null-aware points, min/average/max per period (1 h, 6 h, 24 h, 7 days).
- Connection history: network type, cell, band, operator changes, loss and restore. A missing value
  never becomes a change event.

## 3. Wi-Fi clients

- List from `/api/wlan/host-list`, `/api/wlan/station-information`, `/api/lan/HostInfo`,
  `/api/ntwk/lan_host` (all reads).
- Name, IP, MAC, type, status, first and last seen. A missing name shows
  "Устройство без имени".
- MAC is normalised and validated; broken rows are counted separately, not invented.
- Local events: appeared / disappeared / returned, kept up to 200 entries on the phone.
- The screen names the source and the last update. DHCP lease is not shown as an active
  Wi-Fi association: `Active`/`Status` comes from the router answer as is.
- Security features (MAC filter, guest network, WPS) were implemented in wave 1; they are not
  duplicated here.

## 4. Traffic statistics

- Router counters: `/api/monitoring/traffic-statistics`, `/api/monitoring/month_statistics`,
  `/api/statistics_3days`, `/api/get-statistic-by-day` (already used in wave 1).
- New local history: one sample per minute at most. Rate = counter delta / elapsed time.
- No rate when: first sample, counter decrease (reboot or overflow), gap > 10 min, no connection,
  rate above 50 MiB/s.
- Local totals and daily totals are **local calculations**, labelled so in the UI. They are never
  presented as router statistics.
- Reset button clears only the local file.

## 5. WebUI research

- The existing scanner (HTML, JS, API discovery, secret redaction) is unchanged.
- No E5576-322 WebUI dump exists in the project, so no new hidden page was found in this wave.
  This is stated as a limitation, not filled with guesses.
- API catalogue extended in `ApiEvidenceBook`: `/api/device/signal`, `/api/net/signal-para`,
  `/api/monitoring/traffic-statistics`, `/api/wlan/host-list`, `/api/wlan/station-information`.
- Hidden functions (LTE band lock, PLMN, SMS, NAT, SIP ALG, WPS, guest network, auto reboot) keep
  their wave 1 status. No new write endpoint was promoted.

## 6. BIN analysis

- File is opened read-only. Size, SHA-256, head, container parse.
- Small files (≤ 128 MiB): full parse — Balong prefix, partitions, CRC-16 of headers and blocks,
  platform/version fields, compression markers, signature-block length.
- Large files: SHA-256 by stream (64 KiB buffer) + head only. Result says "только заголовок" and
  can never be compatible.
- Hex dump of the first 512 bytes is shown. A byte sequence is not called a signature or a
  checksum without a documented offset.
- Compatibility statuses: `CONFIRMED` (never returned in this wave), `LIKELY`,
  `MODEL_MISMATCH`, `PLATFORM_MISMATCH`, `VERSION_UNKNOWN`, `UNKNOWN_FORMAT`, `DAMAGED`,
  `INSUFFICIENT_DATA`.
- Two-file comparison: size, SHA-256, format, platform, version, build date, partition list,
  signature block, verdict, per-partition size/CRC. The report says explicitly that similar
  structure does not prove compatibility.
- Analysis history is stored on the phone (`firmware_history.txt`): name, size, SHA-256, versions,
  verdict, status, time. File bytes are not stored.

## 7. Update research — answers

1. **How does the stock router accept updates?** Not established for E5576-322. Only the 13-step
   chain skeleton is known; most steps are `NOT ESTABLISHED`.
2. **How does it check the BIN?** CRC-16 inside the container is confirmed by its structure.
   Signature and model checks are probable but unproven for this model.
3. **Confirmed signature check?** No. Only a tail block with a known length was detected; the
   content was not verified.
4. **Confirmed model check?** No. The model appears in the file name; an in-container model field
   is not confirmed.
5. **Can a file be sent locally?** Technically possible (phone HTTP server), but no receive address
   is confirmed for E5576-322.
6. **Confirmed local install path?** No.
7. **Custom firmware install?** Not confirmed. The app does not transfer or install anything.
8. **Remaining obstacles:** no E5576-322 WebUI capture, no E5576-322 BIN, no confirmed transfer
   protocol, signature check unproven.
9. **Needed data:** WebUI dump of E5576-322, original E5576-322 BIN, stock update log, read-only
   answers of `/api/online-update/*` on this model.

## 8. Limits

- UI was compiled and checked by Robolectric tests, not on a real phone or emulator.
- E5576-322 still does not give RSRP/RSRQ/SINR in any captured answer, so the charts can stay
  empty. That is shown as "Не подтверждено", not as zero.
- No write request was added in this wave.
