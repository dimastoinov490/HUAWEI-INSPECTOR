# API COMPATIBILITY — E5576-322

Reference: Huawei E5576-322, hardware `CL3E5576M`, firmware `10.0.5.1(H695SP3C983)`,
WebUI `10.0.5.1(W11SP1C7201)`, CUST `10.0.5.1(C965)`, address `192.168.8.1`.

This file says which calls the app may send, how dangerous each one is, and what is confirmed.
Classes: **A** read only, **B** changes settings, **C** critical.

## 1. Session and security

| Item | Status | Note |
|---|---|---|
| SCRAM-SHA256 login | CONFIRMED_IN_SOURCE | `HuaweiScramSha256`, unchanged |
| Legacy token login | CONFIRMED_IN_SOURCE | Kept as a fallback |
| `SessionID` cookie | CONFIRMED_IN_SOURCE | `HuaweiSessionManager` |
| CSRF token `__RequestVerificationToken` | CONFIRMED_IN_SOURCE | Sent on every write |
| Session expiry and one relogin | CONFIRMED_IN_SOURCE | No retry loop |
| Host check before a request | CONFIRMED_IN_SOURCE | `LocalHostPolicy`, local address only |
| Redirect to another host | CONFIRMED_IN_SOURCE | Not followed with credentials |
| `;enp` RSA body | PARTIALLY_CONFIRMED | Key from `/api/webserver/publickey`; body layout not captured |

## 2. Class A — read calls

| Path | Method | Status |
|---|---|---|
| `/api/device/information` | GET | CONFIRMED_IN_SOURCE |
| `/api/monitoring/status` | GET | CONFIRMED_IN_SOURCE |
| `/api/monitoring/traffic-statistics` | GET | CONFIRMED_IN_SOURCE |
| `/api/device/signal` | GET | CONFIRMED_IN_SOURCE |
| `/api/wlan/host-list` | GET | CONFIRMED_IN_SOURCE |
| `/api/wlan/station-information` | GET | CONFIRMED_IN_SOURCE |
| `/api/wlan/multi-basic-settings` | GET | CONFIRMED_IN_SOURCE |
| `/api/wlan/multi-security-settings-ex` | GET | PARTIALLY_CONFIRMED |
| `/api/dhcp/settings` | GET | PARTIALLY_CONFIRMED |
| `/api/security/dmz`, `/upnp`, `/firewall-switch` | GET | PARTIALLY_CONFIRMED |
| `/api/pin/status` | GET | HYPOTHESIS |
| `/api/sms/sms-list` | POST | PARTIALLY_CONFIRMED — the read uses POST |
| `/api/net/net-mode` | GET | PARTIALLY_CONFIRMED |

## 3. Class B — settings writes

| Path | Method | Status | Guard |
|---|---|---|---|
| `/api/dialup/mobile-dataswitch` | POST | PARTIALLY_CONFIRMED | Confirmation dialog |
| `/api/wlan/status-switch-settings` | POST | PARTIALLY_CONFIRMED | Confirmation dialog |
| `/api/wlan/multi-basic-settings` | POST `;enp` | PARTIALLY_CONFIRMED | Password rules from `WifiSecurity` |
| `/api/wlan/multi-security-settings-ex` | POST | PARTIALLY_CONFIRMED | Channel and mode from the confirmed lists |
| `/api/wlan/multi-macfilter-settings-ex` | POST | PARTIALLY_CONFIRMED | MAC format check |
| `/api/wlan/wps-switch`, `/wps-pbc` | POST | HYPOTHESIS | Explicit dialog |
| `/api/wlan/guestwifi`, `/guesttime-setting` | POST | HYPOTHESIS | Explicit dialog |
| `/api/dhcp/settings` | POST | PARTIALLY_CONFIRMED | Explicit dialog |
| `/api/security/dmz` | POST | PARTIALLY_CONFIRMED | IPv4 check before send |
| `/api/security/firewall-switch`, `/upnp` | POST | PARTIALLY_CONFIRMED | Explicit dialog |
| `/api/net/net-mode` | POST | PARTIALLY_CONFIRMED | Band mask computed locally |
| `/api/dialup/profiles` | POST | HYPOTHESIS | Activate only; no create or delete |
| `/api/net/register` | POST | HYPOTHESIS | Manual operator choice |
| `/api/sms/send-sms` | POST | PARTIALLY_CONFIRMED | `SmsComposer` phone and length check |
| `/api/sms/set-read`, `/delete-sms` | POST | PARTIALLY_CONFIRMED | Explicit tap |
| `/api/monitoring/start_date` | POST | PARTIALLY_CONFIRMED | Input range check |
| `/api/user/pwd` | POST | HYPOTHESIS | Length check, no log |
| `/api/pin/operate` | POST | HYPOTHESIS | Explicit dialog |
| `/api/diagnosis/*` | POST | PARTIALLY_CONFIRMED | Host input check |
| `/api/wlan/wifiaddprofile`, `/wifidial` | POST | HYPOTHESIS | Explicit confirmation, result not claimed |

## 4. Class C — critical

| Path | Effect | Guard |
|---|---|---|
| `/api/device/control` `Control=1` | Reboot | Named dialog, no auto retry |
| `/api/device/control` `Control=2` | Factory reset | Red dialog, settings loss named |
| `/api/device/control` `Control=4` | Power off | Named dialog |
| `/api/device/control` `Control=3` | Backup trigger | **Not sent** |
| `/api/device/reboot`, `/api/device/restore` | Reboot / settings reset | Present in source; unused by the UI |
| `/api/device/uploadconfigfile` | Configuration import | **Not built at all** |
| Firmware upload / install | Firmware change | **Not built at all** |

## 5. Calls that are never sent

- Any path on a host that is not the local router.
- Any write that the user did not start from a dialog.
- `Control=3`, `/nvram.bak`, `downloadcfg`, `uploadconfigfile`, `uploadconfigfileresult`
  (also blocked in `WebUiResearchScanner`).
- Any firmware file.
- Any credential retry: no password guessing, no bypass.

## 6. Compatibility summary

| Area | Calls that may work on E5576-322 | Calls that are hypotheses |
|---|---|---|
| Device and monitoring | 8 | 2 |
| Wi-Fi | 6 | 3 |
| Network | 3 | 3 |
| SMS | 4 | 0 |
| Backup and restore | 0 | 2 (not sent) |
| Update | 1 (check only) | 4 (not sent) |

"May work" means the path is in the source of this app or in a captured HiLink WebUI. It does not
mean a reply was captured on this model. Nothing here is `VERIFIED_ON_DEVICE`.
