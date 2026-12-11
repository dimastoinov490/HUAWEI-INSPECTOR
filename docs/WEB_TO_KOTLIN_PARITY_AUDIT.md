# Web → Kotlin migration parity audit

Date: 2026-12-10  
Target branch: `migration/android-kotlin-preserve-web`  
Reference implementation: `archive/web-version-2026-12-10`

## Purpose

This document is the working inventory for transferring the complete web implementation into the native Android/Kotlin application. The web implementation remains preserved under the archive branch and under `web/` in the migration branch. The Android application is the primary deliverable.

A matching filename or method name is an inventory signal, not proof of equivalent behavior. Each item must be checked against source, tests, UI behavior and available device evidence before it is marked complete.

## Repository inventory

- Archived web implementation: 76 TypeScript/TSX source files, 17 screens, core modules for HiLink, router control, monitoring, scanner, firmware and backup.
- Android implementation in the migration branch: 96 Kotlin production source files, native Jetpack Compose navigation and screens.
- The web source tree is retained under `web/`; the archived reference is also preserved in `archive/web-version-2026-12-10`.

## Native screen mapping

| Web screen | Kotlin screen / route | Inventory |
|---|---|---|
| DashboardScreen | DashboardScreen / overview | Present |
| DeviceScreen | DeviceScreen / device | Present |
| NetworkScreen | NetworkScreen / network | Present |
| WifiScreen | WifiScreen / wifi | Present |
| WifiRepeaterScreen | WifiRepeaterScreen / wifi_repeater | Present |
| TrafficScreen | TrafficScreen / traffic | Present |
| LteMonitorScreen | LteMonitorScreen / lte_monitor | Present |
| ConnectedDevicesScreen | ConnectedDevicesScreen / devices | Present |
| SmsScreen | SmsScreen / sms | Present |
| EventLogScreen | EventLogScreen / event_log | Present |
| DiagnosticsScreen | DiagnosticsScreen / diagnostics | Present |
| RouterToolsScreen | RouterToolsScreen / router_tools | Present |
| ResearchScreen | ResearchScreen / research | Present |
| FirmwareManagerScreen | FirmwareManagerScreen / firmware | Present |
| BackupScreen | BackupScreen / backup | Present |
| SettingsScreen | SettingsScreen / settings | Present |
| MoreScreen | MoreScreen / more | Present |

The screen inventory is complete by name and route. Visual and interaction parity still requires a screen-by-screen review.

## Core module mapping

| Web module | Kotlin implementation | Audit note |
|---|---|---|
| HuaweiHiLinkClient | hilink/HuaweiHiLinkClient.kt | Browser proxy replaced by native OkHttp transport; compare auth, cookies, CSRF, redirects, retries and response limits. |
| HuaweiSessionManager | hilink/HuaweiSessionManager.kt | Native session/token state and credential vault. |
| HuaweiScramSha256 | hilink/HuaweiScramSha256.kt | Native crypto implementation; preserve Huawei-specific HMAC ordering and bounds. |
| HuaweiEnpCipher | hilink/HuaweiEnpCipher.kt | Native RSA block encryption. |
| HuaweiErrorMapper / HuaweiPayloadParser / HuaweiXmlCodec | matching Kotlin classes | Compare malformed XML, repeated values, JSON payloads and error mapping. |
| ApiDiscoveryService | hilink/ApiDiscoveryService.kt | Compare endpoint inventory, provenance and safe/manual-only classifications. |
| RouterControlRepository | data/repository/RouterControlRepository.kt | Every named web repository operation has a Kotlin counterpart in the current source inventory. This is not yet proof that every request body and fallback is identical. |
| HiLinkControlParsers | data/repository/HiLinkControlParsers.kt | Compare all parser fixtures and write-response classifications. |
| HiLinkControlXmlBuilders | RouterControlRepository.kt and HuaweiXmlCodec.kt | There is no dedicated Kotlin builder file; XML construction is implemented in native repository methods. Golden request-body tests are required. |
| WifiSecurity / LteBandMask | matching Kotlin objects | Compare aliases, unknown-value preservation, masks and validation. |
| WebUiResearchScanner | scanner/WebUiResearchScanner.kt | Native GET-only scanner; audit traversal, blocked operations, truncation and skipped-resource accounting. |
| ResearchPackageExporter | scanner/ResearchPackageExporter.kt | Native ZIP exporter; verify manifest, checksums, redaction and archive reopening. |
| AuthMaterialFilter / SecretRedactor | matching Kotlin classes | Compare redaction fixtures and ensure secrets never enter logs or exports. |
| FirmwareBinParser / FirmwareAnalyzer / FirmwareComparison / FirmwareCompatibility / FirmwareReport / FirmwareSignatures | matching Kotlin firmware package | Compare parsing offsets, CRC, signatures, compatibility verdicts, stream analysis and reports. |
| BackupAcquisition / BackupComparison / BackupLibraryStore / BackupReport / NvramBackupAnalyzer | matching Kotlin backup package | Compare limits, hashes, CRC, entropy, strings, Base64 wrapper detection, TLV hypotheses, redaction and reports. |
| ClientMonitor / TrafficMonitor / SignalHistory | matching Kotlin monitor package | Compare state transitions, sampling, persistence and chart data. |
| AppStateContext / App.tsx / main.tsx | RouterInspectorViewModel / RouterNav / MainActivity | Native state and navigation replace React state and browser entry points. |
| server.ts | Native OkHttp and local-host policy | The Express proxy is intentionally not copied into Android; its transport behavior must be represented natively. |
| ui/theme/palette.ts | ui/theme/* and Compose palette | Native theme implementation; visual parity still requires comparison. |

## Initial parity findings

1. The 17 web screens have named native Kotlin screen counterparts and corresponding navigation routes.
2. A method inventory of the web RouterControlRepository found no web operation missing by name from the Kotlin RouterControlRepository.
3. The web-only files without a same-basename Kotlin file are composition/entry-point, state, palette and control-model modules. Their responsibilities have native equivalents; the XML request builders live in `RouterControlModels.kt` and are audited separately.
4. The native transport is deliberately different from the web transport: browser `fetch('/api/hilink/proxy')` is replaced by direct, local-network OkHttp requests. This is a platform adaptation, not a feature omission.
5. The current Kotlin scanner/exporter source already contains resource truncation metadata, skipped-resource reasons, package-size limits, manifest/checksum generation and ZIP verification. These capabilities still need regression tests against the web behavior.
6. The firmware and NVRAM packages have native counterparts, but their algorithms and edge cases must be compared using shared fixtures rather than relying on matching class names.

## Required completion gates

- [ ] Compare every web core module against its Kotlin counterpart, including constants, defaults, limits, validation, errors and fallback paths.
- [ ] Port any behavior found only in the web implementation; do not replace a more complete Kotlin implementation with an older web version.
- [ ] Add golden tests for all web XML request builders and compare exact serialized request bodies.
- [ ] Add shared fixtures for HiLink XML/JSON parsing, repeated tags, SCRAM, ENP, Wi-Fi security and LTE masks.
- [ ] Verify scanner safety: GET-only behavior, path-segment blocking, static-page exceptions, response-size limits, truncation metadata and explicit skip reasons.
- [ ] Verify ZIP contents, path traversal rejection, redaction, manifest completeness, SHA-256 values and reopening of the generated archive.
- [ ] Compare firmware parser/analyzer outputs and NVRAM analyzer outputs against the same synthetic fixtures in both implementations.
- [ ] Compare all 17 screen interactions and state transitions. No router write, reset, reboot, backup trigger or firmware operation may run without explicit user confirmation.
- [ ] Run the full Kotlin unit test suite and Android APK build; run the web build from `web/`.
- [ ] Keep the web archive and `web/` source until the user accepts the completed migration.

## Evidence limits

No physical E5576-322 interaction is claimed by this audit. A successful build or fixture test proves code behavior in that environment only; it does not prove that an unconfirmed API write is accepted by the router. WPA3, firmware installation, backup restore and other unconfirmed operations must remain unavailable or explicitly marked unconfirmed until supported by device evidence.


## Migration progress — 2026-12-10 (LTE band-mask parity)

- [x] Ported the web `supportedBands` metadata into Kotlin as `supportedBands` with band ID, display label, frequency and bit value.
- [x] Ported `ALL_BANDS_HEX`.
- [x] Ported `decodeSelectedBands`, including optional `0x` prefix, malformed-input handling and the `ALL` sentinel.
- [x] Ported `formatBandMaskSummary` and its Russian labels.
- [x] Corrected an observable behavior mismatch: the web implementation returns the all-bands mask for an empty or unrecognized selection; Kotlin previously returned `0`. Kotlin now matches the web fallback.
- [x] Added `LteBandMaskParityTest.kt` covering known band bits, combined masks, empty/unknown fallback, decoding, summaries and unsupported IDs.
- [ ] Await CI for commit `891dff426a35e403ea6c5025647a76ca6cb066a9`; no physical-router write was performed.

This is a verified source-level parity correction, not evidence that LTE band locking is accepted by the physical router. Any actual band-lock write remains subject to explicit user confirmation and device validation.


## Migration progress — 2026-12-10 (Wi-Fi security parity tests)

- [x] Compared web `WifiSecurity.ts` and Kotlin `WifiSecurity.kt` function by function.
- [x] Confirmed that canonical auth/encryption aliases, unknown-value preservation, WEP/WPA password validation, channel choices and mode choices already match the web implementation.
- [x] Added `WifiSecurityParityTest.kt` to lock these matching behaviors in regression tests, including explicit rejection of unconfirmed WPA3/OPEN options and preservation of router-reported unknown values.
- [ ] Await CI for the latest commit.
- [ ] Runtime verification against the physical E5576-322 remains pending; tests validate pure logic only.

No Wi-Fi settings were sent to the router. WPA3 is not added as an offered mode because the archived web UI does not confirm support for it on this device.


## Migration progress — 2026-12-10 (firmware analyzer and CI regression corrections)

- [x] Compared the Balong BIN parser's header layout, partition traversal, CRC-16 calculations, compression markers, signature-block size heuristics and extracted metadata. Kotlin already implements the same parsing rules; its stream-based analysis is an additional native capability.
- [x] Found and corrected a real parity gap for files over the 128 MiB in-memory limit: Kotlin now marks `file.analyzedFully = false`, returns `INSUFFICIENT_DATA`, and explicitly reports that size metadata is known, matching the web analyzer.
- [x] Added regression assertions for the oversized-file metadata/status behavior.
- [x] Corrected two Wi-Fi parity test fixtures that contradicted the web source: unknown values are trimmed before writing, and a five-character WEP key is valid (the invalid fixture is now six characters). No production Wi-Fi behavior needed changing.
- [ ] Re-run the Android workflow after these corrections and inspect all remaining failures. The previous run had five Robolectric class setup failures caused by Maven artifact download IOExceptions, separate from the two incorrect Wi-Fi assertions.
- [ ] Continue full semantic audit of HiLink authentication/session handling, scanner/export, backup/NVRAM, firmware reporting and screen interactions.


## Migration progress — 2026-12-10 (HiLink XML request-builder parity)

- [x] Compared the web request-builder operations with the native Kotlin builder object.
- [x] Corrected key-name preservation for router variants: firewall, WPS, NAT, SIP ALG, remote HTTPS, LED, connection mode and idle timeout now select the same existing field names as the web implementation.
- [x] Corrected whitespace normalization for repeater MAC/security values, network band and handover priority. Kept the web behavior for non-empty whitespace-only repeater passwords.
- [x] Matched the web builder's dynamic XML tag sanitization in multi-SSID requests.
- [x] Added `HiLinkControlXmlBuildersParityTest.kt` with exact XML assertions for alias selection and value escaping/trimming.
- [ ] CI for the latest builder/test changes is running; verify the Android unit suite and APK build before marking this group complete.
- [ ] Continue auditing response parsers and screen-level state/confirmation flows. No live router write was issued.


## Migration progress — 2026-12-10 (HiLink HOME authentication detection)

- [x] Compared the MBB/HOME detector against the web client's `detectRouterAuth` logic.
- [x] Corrected HOME SCRAM capability-key matching to use the same case-insensitive substring variants as the web implementation.
- [x] Corrected HOME profile metadata to mark cookie-based sessions, matching the web profile.
- [x] Added an HTTP fixture test that serves an unsupported MBB state-login endpoint and a HOME JSON module-switch response, then verifies SCRAM mode, family, protocol and session metadata.
- [ ] Verify the new integration fixture in CI. Physical HOME-family router validation is not claimed.


## Migration progress — 2026-12-10 (saved credential relogin parity)

- [x] Compared web and Android session-manager credential lookup.
- [x] Found that Kotlin auto-relogin used only the in-memory password, while the web client also falls back to saved credentials.
- [x] Restored the fallback using the Android encrypted credential vault (Android Keystore), while keeping the active in-memory password first.
- [x] Added tests for saved-vault fallback, active-password precedence and the no-credentials case.
- [ ] Verify the expanded Android unit suite in CI.


## Migration progress — 2026-12-10 (HiLink control parser parity)

- [x] Compared all public helpers in web and Kotlin `HiLinkControlParsers`.
- [x] Corrected Wi-Fi repeater alias fallback when the preferred XML field exists but is an empty string; the web implementation falls through to the next alias.
- [x] Corrected empty SMS `BoxType` conversion to numeric zero and empty PLMN index conversion to null, matching JavaScript behavior.
- [x] Made write-response API error extraction unconditional instead of depending on a prior flat-field parse.
- [x] Added regression tests for Wi-Fi alias fallback, empty SMS box type and empty PLMN index.
- [ ] Verify parser tests and all accumulated integration tests in the latest Android workflow.


## Migration progress — 2026-12-10 (HiLink JSON payload parity)

- [x] Compared the web JSON flattening and object-array behavior with the native Moshi-backed codec.
- [x] Corrected Kotlin to retain scalar values nested in arrays, flatten nested objects using the same first-key-wins behavior, and handle root JSON arrays in flat-field parsing.
- [x] Preserved string whitespace exactly as the web parser does; numeric formatting remains normalized to JavaScript-style integer text when integral.
- [x] Added regression fixtures for nested objects, scalar arrays, root arrays and nested object-array entries.
- [ ] Verify the full parser/authentication suite in CI.


## Migration progress — 2026-12-10 (Huawei API error classification parity)

- [x] Corrected a semantic mismatch: CSRF errors 125001/125003 are no longer classified as expired sessions; session expiry remains limited to 125002/125004.
- [x] Restored the web classification of 108003 as an authentication-required condition.
- [x] Preserved positive `waitTime` as a throttle hint even when the error is not a true lockout; only 108007 sets the lockout flag.
- [x] Added fallback handling for a generic JSON `code` field and ported the web mappings for Wi-Fi, SIM, SMS, repeater and related errors.
- [x] Added regression tests for CSRF/session separation, 108003, throttle hints and generic JSON code fields.
- [ ] Verify the expanded error/parser suite in CI.


## Migration progress — 2026-12-10 (signal history codec parity)

- [x] Compared the 16-field signal history format and recorder behavior.
- [x] Corrected Kotlin decoding to trim text fields exactly as the web codec does.
- [x] Added a regression fixture containing whitespace around network type, band and connection status.
- [ ] Verify monitor tests in the latest Android workflow.


## Migration progress — 2026-12-10 (Wi-Fi dialog password parity)

- [x] Corrected the native Wi-Fi edit dialog to preserve any non-empty password string, including whitespace-only input that passes the same length validation as the web dialog.
- [x] Added a regression test for the web-equivalent eight-space WPA2 password edge case.
- [ ] Verify the latest Android UI/unit build in CI.


- CI follow-up: the first run after the error-classification correction exposed two pre-existing Kotlin assertions that still treated 125003 as session-expired. Updated those assertions to the web behavior (CSRF error, not session-expired); the production APK assembly itself completed in that run, while unit tests correctly failed on those stale expectations.


- Firmware research note parity: the native summary now preserves the web source's uncertainty for `/api/online-update/check-new-version` as `POST/GET`; it no longer states GET as established.


## Migration progress — 2026-12-10 (network-mode XML defaults)

- [x] Compared the full set of 65 web `RouterControlRepository` operations with Kotlin: all web operation names have native counterparts; no web operation is missing by name.
- [x] Compared the request-builder API inventory; added the missing default LTE band mask to the native `buildNetModeXml` signature so two-argument callers produce the same request as web.
- [x] Added an exact XML regression test for the default `7fffffffffffffff` LTE mask.
- [ ] Continue semantic comparison of operation implementations, response parsing, and screen-level interactions; matching method names alone does not establish full parity.


## Migration progress — 2026-12-10 (router dashboard refresh parity)

- [x] Found a real functional gap in native `refreshControlState`: it previously refreshed only a subset of the web dashboard state and omitted LTE band masks, supported network-mode values, dial-up auto-connect/idle timeout, LED, NAT, SIP ALG and HTTPS-remote state.
- [x] Added native reads and parsing for those router fields, including interval-days for scheduled reboot.
- [x] Added direct web-equivalent fields to `RouterControlState` for NetworkBand, LTEBand, network mode list and connect mode values while retaining existing native compatibility fields.
- [x] Updated ViewModel merging so the refreshed values are not discarded.
- [ ] UI parity work remains: compare the Network screen and settings interactions and expose all restored controls with confirmation for writes.
- [ ] Verify on CI; no live router was contacted.


- [x] Ported the web Network screen's LTE Band Lock selector and Dial-Up auto-connect/idle-timeout controls into the native Compose Network screen.
- [x] Wired both controls to the existing native repository/ViewModel write paths; successful writes now update the corresponding UI state. The actions are explicit button presses, not automatic writes.
- [ ] Compare remaining Network screen sections and the other 16 screens for visual/interaction parity; this is not a claim that the whole UI migration is finished.


- [x] Matched the web LTE selector's initial `ALL` selection and all-bands toggle behavior.
- [x] Added confirmation dialogs before changing network mode, applying LTE Band Lock, and saving Dial-Up settings. No network write occurs until the user confirms the dialog.
- [ ] Verify the new Compose controls and confirmation dialogs with the Android CI build and tests.


## Migration progress — 2026-12-10 (backup library retention parity)

- [x] Compared native file-backed backup storage with the web localStorage-backed store.
- [x] Ported the web library's 30-entry retention limit to native storage; oldest backup file and metadata are removed after a successful import when the limit is exceeded.
- [x] Kept the native 64 MiB streamed import and full private-file persistence, which are more suitable for Android than the web's 256 KiB localStorage blob threshold.
- [x] Added tests for newest-30 retention and deleting both payload and metadata.
- [ ] Verify tests in Android CI.


## Migration progress — 2026-12-10 (API discovery unauthenticated probe parity)

- [x] Compared web and Kotlin API discovery endpoint policies.
- [x] Corrected a missed web exception: `/api/device/information` is now passively probed while unauthenticated, matching the web service; other authenticated endpoints remain unqueried until login.
- [x] Kept the native-only `manualOnly` safety classification for endpoints whose request semantics are not established.
- [ ] Verify the API discovery suite in CI.


## Migration progress — 2026-12-10 (router refresh edge-case parity)

- [x] Corrected guest Wi-Fi refresh fallback: when the guest SSID block exists but omits `WifiEnable`, Kotlin now queries `/api/wlan/guestwifi` just like web.
- [x] Corrected traffic accounting defaults: explicit zero values for `StartDay` and `MonthThreshold` now fall back to 1 and 90 respectively, matching JavaScript's `Number(value) || default` behavior.
- [ ] Verify these edge cases in Android CI.


## Migration progress — 2026-12-10 (API discovery response classification parity)

- [x] Corrected the native classification of non-empty HTTP 2xx responses: HTML/plain-text payloads now follow the web rule and are reported as available instead of being mislabeled as authentication-required.
- [x] Empty 2xx payloads remain errors, matching the web `isSuccessfulPayload` check.
- [x] Added regression tests for non-empty HTML and empty HTTP 200 responses.
- [ ] Verify API discovery tests in CI.


## Migration progress — 2026-12-10 (backup byte-diff limit parity)

- [x] Found a real edge-case mismatch in streamed backup comparison: Kotlin discarded an entire read buffer when it crossed the scan limit, while web compares bytes up to the exact limit.
- [x] Corrected Kotlin to compare the allowed prefix of the final buffer and report the exact compared-byte count.
- [x] Corrected the equality verdict so a truncated comparison can never claim that the full files are equal, even when the scanned prefixes match.
- [x] Updated the regression test and added a same-prefix/different-unread-tail fixture.
- [ ] Verify the backup comparison suite in Android CI.


## Migration progress — 2026-12-10 (firmware comparison unknown-state parity)

- [x] Corrected a three-state comparison mismatch: when one firmware analysis has no parsed package, its signature-block field now remains unknown rather than being rendered as an established absence.
- [x] Added a regression fixture comparing an unparsed file with a parsed package that has no detected signature block.
- [ ] Verify firmware comparison tests in Android CI.


- Follow-up byte-diff edge case: the range-cap path now counts only bytes actually examined before stopping, matching the web loop's exact `comparedBytes` value. The 64-range fixture asserts the precise stop offset.


## Migration progress — 2026-12-10 (client MAC codec parity)

- [x] Compared the web and native MAC normalizers, including ASCII filtering and the exact set of retained hexadecimal characters.
- [x] Aligned Kotlin with the web rule that permitted non-hex ASCII letters are discarded before validating the 12 hexadecimal digits.
- [x] Added a regression fixture for that edge case alongside existing separator and invalid-address tests.
- [ ] Verify the client monitor tests in Android CI.


## Migration progress — 2026-12-10 (traffic-rate arithmetic parity)

- [x] Compared cumulative-counter rate derivation and found Kotlin's `Long * 1000` could overflow before division, unlike the web floating-point calculation.
- [x] Switched the native rate calculation to bounded floating-point arithmetic with floor semantics; values above the configured cap remain null.
- [x] Added a regression case where overflow previously could wrap a huge counter delta into a plausible low rate.
- [x] Confirmed the Android ViewModel uses the persistent file-backed traffic history store, not the in-memory default.
- [ ] Verify traffic monitor tests in CI.


- Performance parity follow-up: the full native control-state refresh now launches all independent read-only router endpoints together (including Wi-Fi, traffic, reboot schedule, and security/DHCP), matching the web `Promise.all` behavior rather than serially waiting on each request. The guest-Wi-Fi fallback remains conditional.


- Refresh-state follow-up: WPS state is now retained independently from the optional Wi-Fi configuration object. This matches web when the WPS endpoint responds but the primary SSID/security endpoints return no usable fields.


- Refresh-state edge cases: primary SSID selection now treats an empty `Index` as the web default `0`; Wi-Fi auth/encryption fields fall back to the primary SSID when the separate security response is blank; reboot time falls back from blank `RestartTime` to `Time` before using 03:00.


- Security/DHCP refresh now also fetches DHCP, firewall, DMZ and UPnP concurrently, matching the web `Promise.all` call; returned DHCP/DMZ IP fields are trimmed before entering state.


## Migration progress — 2026-12-10 (Huawei error-field precedence)

- [x] Matched the web parser's first-truthy-field precedence for `errorCode`, `errcode` and `code`; an explicit `errorCode: "0"` is treated as success and is not overridden by a lower-priority field.
- [x] Added a regression test for conflicting success/error fields.
- [ ] Verify the updated error-mapper test in Android CI.


## Migration progress — 2026-12-10 (XML request-builder golden coverage)

- [x] Expanded exact XML-body regression coverage across APN, PLMN, guest Wi-Fi duration, scheduled reboot, traffic limits, device control, MAC filtering, SMS, ping/traceroute, DHCP, DMZ, UPnP, Wi-Fi security, admin password, SIM PIN/PUK and WPS AP PIN.
- [x] Existing tests also cover network mode defaults, connect mode aliases, firewall/WPS/NAT/SIP/HTTPS/LED aliases, handover, repeater credentials and dynamic XML tag sanitization.
- [ ] Verify the expanded golden suite in the latest Android workflow.


## Migration progress — 2026-12-10 (full research workflow wired into Android)

- [x] Replaced the active route's older lightweight scanner with the full native `scanner.WebUiResearchScanner` engine; the old lightweight `hilink.WebUiResearchScanner` state and ViewModel path are no longer used.
- [x] Wired live progress, session-expiry pause/resume, manual stop/resume, JSON/TXT report saving, JSON/TXT clipboard export, and ZIP package export through the ViewModel.
- [x] Wired the full Research screen to the route, including document, endpoint, WebUI structure and function-catalog sections, login dialog, save/export/share actions.
- [x] ZIP export now receives the scanner's captured resources, network log, skipped-resource reasons and device identity metadata; authentication redaction and archive verification remain in the exporter.
- [x] Added a scanner test proving that a manual stop leaves the remaining queue resumable.
- [ ] Verify the full research route and stop/export path in Android CI; live router execution remains untested.


- Research explorer follow-up: ported the web screen's three-way API / HTML-JS / function-catalog tabs, cross-field search, API availability filters, full filtered result lists, response-field/method evidence, truncation indicators, and one-tap API-path copy.


- Research catalog follow-up: the Catalog tab now displays searchable full lists of menu items, interactive UI controls and their options, JavaScript files/functions, and API calls declared by scripts (clearly labeled as not executed), in addition to the function catalog.


- Research evidence follow-up: the native explorer now exposes paths not probed because of the scan budget and every resource omitted from the ZIP with its skip reason and size, rather than leaving this evidence only inside the archive.


- Research explorer now also shows scanner errors, probe-budget omissions, and ZIP omission reasons in the appropriate tabs; the UI exposes the same evidence categories retained by the report and archive.


## Migration progress — 2026-12-10 (Settings screen parity)

- [x] Added the missing `192.168.1.1` router host preset alongside HiLink and detected-gateway presets.
- [x] Restored the web screen's `Повторить диагностику` action and wired it to the existing native diagnostics ViewModel method.
- [x] Kept protocol selection, telemetry refresh interval, theme selection, saved-credential management, API diagnostics navigation and report copy actions.
- [ ] Verify Settings UI and navigation tests in the latest Android workflow.


## Migration progress — 2026-12-10 (Dashboard shortcut parity)

- [x] Restored missing dashboard shortcuts for LTE monitor, connected clients, SMS (including unread count), WebUI research, network settings, router tools and device information.
- [x] Wired every shortcut to the existing native navigation route; retained the Android dashboard's additional traffic, diagnostics and settings shortcuts.
- [ ] Verify dashboard UI and route tests in Android CI.


## Migration progress — 2026-12-10 (connected-client monitor reset parity)

- [x] Corrected the client-history clear action to reset the full local monitor (known devices, active/inactive/unknown state, event history and counters), matching the web `clearClientMonitor` behavior rather than clearing only the event list.


- Connected-device screen follow-up: restored one-tap copy of each active or known client's MAC address, matching the web screen, and wired it to the Android clipboard.


- Connected-device navigation follow-up: added the web screen's direct Wi-Fi settings shortcut alongside refresh, back, and per-client MAC copy.


## Migration progress — 2026-12-10 (Router Tools: advanced network and system log)

- [x] Matched the web screen's two distinct read actions: `Прочитать разделы сети` and `Загрузить системный лог`.
- [x] Connected system-log retrieval to the existing native repository calls for `/api/log/loginfo` and `/api/log/logexport`.
- [x] Added native display of the returned log, monospace formatting, loading state, and a visible error/empty result instead of silently failing.
- [x] Added a Robolectric UI regression test for the log action and output.
- [ ] Confirm this and the other current migration commits pass Android CI.
- [ ] Physical endpoint support remains firmware-dependent and still needs a real E5576-322 session.


## Migration progress — 2026-12-10 (Router Tools: NAT/SIP/HTTPS writes)

- [x] Replaced read-only NAT/SIP/remote-HTTPS summary rows with the web-equivalent native controls.
- [x] Added the two supported NAT choices from the web UI (Symmetric NAT 0 and Cone NAT 1).
- [x] Added SIP ALG and remote HTTPS switches; they remain disabled until the corresponding setting has been read, avoiding an accidental write based on a guessed default.
- [x] Wired all three controls to existing authenticated ViewModel/repository write operations.
- [x] Added Robolectric UI tests for NAT selection, SIP ALG toggle, remote HTTPS toggle, and system-log display/action.
- [ ] Confirm latest Android CI result.

## Migration progress — 2026-12-11 (CI batching and compile-error corrections)

- [x] Temporarily changed Android CI to `workflow_dispatch` only. Intermediate Kotlin commits no longer launch a full Android build automatically; the full unit-test + APK workflow remains available for deliberate batch verification.
- [x] Added Android build concurrency so a newer manually started build supersedes an older run for the same ref.
- [x] Kept the web archive workflow separate and temporarily switched it to manual `workflow_dispatch` only. The PR already contains `web/**` changes, so PR path filters would otherwise rerun it on every PR update.
- [x] Added `.github/workflows/cleanup-old-runs.yml`. Default mode is report-only; deletion requires selecting `delete` and entering `DELETE`. It preserves the newest configurable number of failed/cancelled runs per workflow (default 2), and does not touch source files, branches or commits.
- [x] Corrected dashboard route references to the existing `ROUTE_DEVICES` and `ROUTE_ROUTER_TOOLS` constants.
- [x] Moved system-log content into a `LazyColumn` item so Compose UI calls are emitted from a valid composable scope.
- [x] Wired the MAC-copy callback for inactive known clients as well as active/unknown client rows.
- [ ] Run the manually dispatched Android workflow after this batch and resolve any further compiler/test failures before treating these corrections as verified.
- [ ] Restore pull-request Android CI only for the final migration verification stage; do not leave required checks disabled when the PR is ready to merge.



## Migration progress — 2026-12-11 (HiLink login-state field alias parity)

- [x] Compared web and Kotlin `state-login` response mapping.
- [x] Found two case/alias gaps: the web client accepts both `firstLogin` and `FirstLogin`, and both `rsapadingtype` and `rsaPaddingType`; Kotlin previously accepted only the first spelling in each pair.
- [x] Updated the native parser to preserve the same fallback order as the web client.
- [x] Added a local HTTP integration fixture returning the alternate spellings and asserting both parsed values.
- [ ] Run the batched Android unit suite and APK build at the next planned checkpoint; this correction is source-updated but not yet CI-verified.


## Migration progress — 2026-12-11 (WebUI scanner transport-limit parity)

- [x] Compared the web research fetch callback with the Android ViewModel callback.
- [x] Found a material truncation mismatch: web research requests allow up to `WebUiResearchScanner.MAX_RESOURCE_BYTES` (2 MiB) with a 5-second timeout, while Android had silently used the ordinary HiLink response cap (128 KiB) and default timeout.
- [x] Updated the Android research callback to pass the same 2 MiB per-resource limit and 5-second timeout explicitly; ordinary router requests keep their smaller default cap.
- [x] Added an HTTP integration test proving that an authorized research read can retain a 200 KiB response without truncation when the research limit is supplied.
- [ ] Verify the batched Android unit suite and APK build at the next planned checkpoint; this correction is source-updated but not yet CI-verified.


## Migration progress — 2026-12-11 (HiLink logout/session reset parity)

- [x] Compared web and Kotlin session-manager logout transitions.
- [x] Found that Android logout cleared cookies, tokens and credentials from memory, but retained the previous router base URL, detected authentication profile, and authentication timestamps in the observable `SessionInfo`.
- [x] Updated Android logout to reset the full session snapshot while retaining the username, trace history and encrypted-vault preference; the credential vault is still cleared only when explicitly requested.
- [x] Added a unit test covering stale profile/timestamp removal and preservation of username and remembered-credential preference.
- [ ] Run the accumulated Android unit tests and APK build at the next planned checkpoint; this batch has not been CI-verified.


## Migration progress — 2026-12-11 (HiLink CSRF refresh fallback parity)

- [x] Compared web and Kotlin token-refresh fallback behavior.
- [x] Found a mismatch in the final fallback: web reports success whenever a CSRF token remains queued after refresh endpoints fail; Android additionally required a non-null profile token-source label, so it could incorrectly report failure despite retaining a usable token.
- [x] Removed the extra profile-label condition; Android now returns success based on the remaining token, matching web behavior.
- [x] Added an HTTP integration test where all refresh endpoints return 404 while an already-issued CSRF token remains available.
- [ ] Run the accumulated Android unit tests and APK build at the next planned checkpoint; this batch has not been CI-verified.
