# TEST RESULTS

Date: 10.12.2026. Branch: `research/final-complete-implementation`.

Command:

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Result: **276 tests, 0 failures, 0 errors, 0 skipped.** Build `BUILD SUCCESSFUL`.
APK: `app/build/outputs/apk/debug/app-debug.apk`, 21 548 093 bytes,
SHA-256 `dff8e4fda83bc53278c19ff9f12be0e5d9ac79bf6fce81093fe1cda3ec10fbff`.

These numbers are from this branch and this machine. The GitHub Actions artifact is a separate
build and has its own hash. See the branch run on GitHub for the artifact link.

## 1. Tests added in this branch

`app/src/test/java/com/huawei/routerinspector/SmsComposerUnitTest.kt` — 13 tests:

| Test | What it proves |
|---|---|
| Latin text fits 160 | GSM-7 detection and the single-message limit |
| 161 characters | Two segments of 153 and the remaining count |
| Cyrillic 70 / 71 | UCS-2 switch and the 67-character multipart limit |
| Mixed text | One non-GSM character moves the whole message to UCS-2 |
| Extension characters | `€`, `{` cost two units |
| Emoji | UCS-2 and two units |
| Empty text | Zero segments, no crash |
| Too long | The 10-part cap rejects the message |
| Summary | The counter line shows the encoding and the number of SMS |
| Phone formats | `+7 999 000-11-22`, brackets, short numbers accepted |
| Broken phones | Empty, letters, two `+`, overlong, `#` rejected |
| Normalisation | Digits only for the request |
| Normal message | Not flagged |

These tests use JVM test data only. No router was contacted.

## 2. Tests that already existed

25 test files before this branch covered: SCRAM-SHA256, XML codec, the HiLink client against a
local server, ENP encryption, secret masking, the research package, the NVRAM analyzer, base64,
container profiles, byte diff, the backup library, firmware analysis, LTE band mask, Wi-Fi
security, signal and traffic monitors, client tri-state evidence, SIM status parsing, the WebUI
scanner and Robolectric UI smoke tests.

## 3. What was NOT tested

| Area | Why |
|---|---|
| Any call to E5576-322 | No router in the environment |
| The SMS reply of this firmware | Same |
| A real `nvram.bak` | No file |
| The send dialog on a device | Unit tests only; the UI was not opened on a phone |
| GitHub Actions result | Run after the push; see the branch |

## 4. Honest status

The suite proves compilation, parsing rules and local logic. It does not prove that any write call
is accepted by the target router.
