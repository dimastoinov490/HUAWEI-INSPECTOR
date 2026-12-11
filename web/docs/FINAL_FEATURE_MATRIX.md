# FINAL FEATURE MATRIX

Device: Huawei E5576-322, hardware `CL3E5576M`, firmware `10.0.5.1(H695SP3C983)`,
WebUI `10.0.5.1(W11SP1C7201)`, CUST `E5576-322-CUST 10.0.5.1(C965)`, address `192.168.8.1`.

Status values used here are the ones required by the task: `IMPLEMENTED`, `VERIFIED_ON_DEVICE`,
`VERIFIED_WITH_FIXTURE`, `PARTIALLY_IMPLEMENTED`, `READ_ONLY`, `UNCONFIRMED`, `UNSUPPORTED`,
`BLOCKED_FOR_SAFETY`.

**Nothing in this project has the status `VERIFIED_ON_DEVICE`.** No E5576-322 was reachable from
the build environment. Every row that depends on the router answer is checked against source code,
fixtures or public material, and the note says which.

## 1. Device information and monitoring

| Feature | Status | Where | Note |
|---|---|---|---|
| Model, firmware, hardware, WebUI, CUST | PARTIALLY_IMPLEMENTED | `DeviceScreen`, `/api/device/information` | Values come from the router answer; a missing field stays empty |
| Serial, IMEI, IMSI masking | IMPLEMENTED | `SecretRedactor` | No reveal switch in the UI |
| SIM state | IMPLEMENTED | `NetworkInformationRepository` | `SimStatus` 0/1/4/255 handled; unknown value shown as a code |
| Operator, network type, PLMN | PARTIALLY_IMPLEMENTED | `NetworkScreen` | Read from `/api/monitoring/status`, `/api/net/...` |
| Signal values RSSI/RSRP/RSRQ/SINR | IMPLEMENTED | `LteMonitorScreen` | A missing value is not shown as `0` |
| Cell ID, PCI, band, EARFCN, TAC | PARTIALLY_IMPLEMENTED | `LteMonitorScreen` | Shown only when the answer has the field |
| Traffic counters and history | IMPLEMENTED | `TrafficScreen`, `TrafficMonitor` | Local history on the phone |
| Clear traffic counters | PARTIALLY_IMPLEMENTED | `/api/monitoring/clear-traffic` | Path in source, reply not captured |
| Refresh interval and age of data | IMPLEMENTED | `DashboardScreen` | Age is shown next to the values |

## 2. Wi-Fi

| Feature | Status | Where | Note |
|---|---|---|---|
| Wi-Fi on/off | PARTIALLY_IMPLEMENTED | `setWifiEnabled` | `/api/wlan/status-switch-settings` with a fallback |
| SSID and password | PARTIALLY_IMPLEMENTED | `updatePrimaryWifiSettings` | Body with `;enp` not confirmed |
| Security mode | IMPLEMENTED | `WifiSecurity` | Only WEP, WPA2-PSK, WPA/WPA2-PSK; WPA3 is not offered |
| Cipher AES / TKIP / MIX | IMPLEMENTED | `WifiSecurity` | Unknown value from the router is kept |
| Channel and 802.11 mode | PARTIALLY_IMPLEMENTED | `setWifiChannelAndMode` | Reply not captured |
| Hide SSID | PARTIALLY_IMPLEMENTED | `WifiBroadcast` field | Reply not captured |
| MAC filter | PARTIALLY_IMPLEMENTED | `updateMacFilter` | Three path fallbacks; reply not captured |
| WPS PBC and AP PIN | PARTIALLY_IMPLEMENTED | `triggerWpsPbc` | Reply not captured |
| Guest Wi-Fi switch and timer | PARTIALLY_IMPLEMENTED | `setGuestWifiEnabled`, `setGuestWifiDuration` | Field set is partial |
| Connected clients | IMPLEMENTED | `ConnectedDevicesScreen` | Tri-state evidence |
| WPA3 | UNSUPPORTED | — | Not confirmed for this model, not offered |

## 3. DHCP, NAT, firewall

| Feature | Status | Where | Note |
|---|---|---|---|
| DHCP on/off | PARTIALLY_IMPLEMENTED | `setDhcpEnabled` | `DhcpStatus` in source |
| DHCP range and router IP | READ_ONLY | `SecurityAndDhcpState` | Read from the answer |
| DHCP lease time | UNCONFIRMED | — | Field name not captured; no invented endpoint |
| IP/MAC binding | READ_ONLY | `fetchAdvancedNetwork` (`/api/dhcp/static-addr-info`) | Shown as generic fields when the router answers |
| Firewall on/off | PARTIALLY_IMPLEMENTED | `setFirewallEnabled` | `FirewallMainSwitch` |
| IP/MAC filter rules | UNCONFIRMED | — | Rule XML not captured |
| DMZ | PARTIALLY_IMPLEMENTED | `setDmzSettings` | IP is validated before send |
| UPnP | PARTIALLY_IMPLEMENTED | `setUpnpEnabled` | Reply not captured |
| SIP ALG | READ_ONLY | `fetchAdvancedNetwork` | Shown when present |
| Port forwarding | BLOCKED_FOR_SAFETY | — | A wrong rule opens a port; fields not captured |

## 4. Mobile network

| Feature | Status | Where | Note |
|---|---|---|---|
| Mobile data on/off | PARTIALLY_IMPLEMENTED | `setMobileDataEnabled` | `/api/dialup/mobile-dataswitch` |
| Roaming state | READ_ONLY | `NetworkScreen` | No switch without a confirmed field |
| Preferred network type | PARTIALLY_IMPLEMENTED | `setNetworkMode` | `/api/net/net-mode` |
| Manual PLMN search | PARTIALLY_IMPLEMENTED | `searchPlmnList` | 60 s read timeout |
| Manual PLMN register | PARTIALLY_IMPLEMENTED | `registerPlmnOperator` | Reply not captured |
| APN list and activation | PARTIALLY_IMPLEMENTED | `fetchApnProfiles`, `setActiveApnProfile` | Create and delete are not offered |
| LTE band lock | PARTIALLY_IMPLEMENTED | `setLteBandLock`, `LteBandMask` | Mask is computed locally and shown before send |

## 5. Repeater

| Feature | Status | Where | Note |
|---|---|---|---|
| Repeater status | READ_ONLY | `fetchRepeaterStatusAndProfiles` | From `/api/wlan/station-information` |
| Wi-Fi scan | UNCONFIRMED | `scanRepeaterNetworks` | `wifiscan` / `wifiscanresult` are not in a captured WebUI |
| Connect to a network | UNCONFIRMED | `connectRepeaterNetwork` | Explicit confirmation, result is not claimed as success |
| Saved profiles | READ_ONLY | `/api/wlan/wifiprofile` | Delete path not confirmed |

## 6. SMS

| Feature | Status | Where | Note |
|---|---|---|---|
| Inbox and outbox | PARTIALLY_IMPLEMENTED | `fetchSmsList` (`/api/sms/sms-list`) | Two box types |
| Mark as read | PARTIALLY_IMPLEMENTED | `markSmsRead` | Reply not captured |
| Send SMS | PARTIALLY_IMPLEMENTED | `sendSms` | Request in source; reply not captured |
| Message length and encoding | IMPLEMENTED | `SmsComposer` | GSM-7 160/153, UCS-2 70/67, 10 parts cap |
| Phone number check | IMPLEMENTED | `SmsComposer.phoneError` | Stops an empty or broken number before any call |
| Cyrillic text | IMPLEMENTED | `SmsComposer` | Cyrillic switches the counter to UCS-2 |
| Delete SMS | PARTIALLY_IMPLEMENTED | `deleteSms` | Reply not captured |
| Delivery reports | UNCONFIRMED | — | No status field captured |
| Contacts / SIM contacts | UNCONFIRMED | — | No confirmed path |

## 7. Backup, firmware, recovery

| Feature | Status | Where | Note |
|---|---|---|---|
| Local backup library | IMPLEMENTED | `BackupLibraryStore` | App private folder, 64 MiB cap |
| File analysis (hash, CRC32, entropy, strings) | IMPLEMENTED | `NvramBackupAnalyzer` | Bounded memory, masked output |
| Base64 wrapper | IMPLEMENTED | `NvramBackupAnalyzer.unwrapBase64` | Decode is not decryption |
| Compare two backups | IMPLEMENTED | `BackupComparison`, `BackupByteDiff` | `compatibilityProven` stays false |
| Report export | IMPLEMENTED | `BackupReportExporter` | Masked twice |
| Stock backup download from the app | BLOCKED_FOR_SAFETY | `BackupAcquisition` | Trigger `Control=3` is a write and is not captured for this model |
| Restore a backup | BLOCKED_FOR_SAFETY | `BackupResearchNotes` | No import handler, no format, no checksum rules |
| Online update check | UNCONFIRMED | `checkForUpdates` | All update paths are hypotheses |
| Firmware install | BLOCKED_FOR_SAFETY | — | No transport, no signature rule |

## 8. System

| Feature | Status | Where | Note |
|---|---|---|---|
| Reboot | PARTIALLY_IMPLEMENTED | `rebootRouter` | Explicit confirmation |
| Power off | PARTIALLY_IMPLEMENTED | `shutdownRouter` | Explicit confirmation |
| Scheduled reboot | PARTIALLY_IMPLEMENTED | `setTimeReboot` | Field names not captured |
| Factory reset | PARTIALLY_IMPLEMENTED | `factoryResetRouter` | `Control=2`, explicit warning |
| Admin password change | PARTIALLY_IMPLEMENTED | `changeAdminPassword` | Reply not captured |
| SIM PIN operations | PARTIALLY_IMPLEMENTED | `operatePin` | `SimState` table not confirmed |
| Local tools (ping, traceroute, one-key) | PARTIALLY_IMPLEMENTED | `RouterToolsScreen` | No simulated result |

## 9. What was added in this branch

`SmsComposer` (new file) and its screen integration. It closes the "message length, encoding and
Cyrillic" item of the SMS section. It changes no router call, and it adds a local guard before
`/api/sms/send-sms`.

Every other status in this matrix is the status that the code already had. No row was raised
without evidence.
