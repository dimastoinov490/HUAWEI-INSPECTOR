# TEST RESULTS

Date: 10.12.2026. Branch: `research/final-complete-implementation`.

Command:

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Result: **276 tests, 0 failures, 0 errors, 0 skipped.** Build `BUILD SUCCESSFUL`.
APK: `app/build/outputs/apk/debug/app-debug.apk`, 21 548 093 bytes,
SHA-256 `dff8e4fda83bc53278c19ff9f12be0e5d9ac79bf6fce81093fe1cda3ec10fbff`.

These numbers are from this branch and this machine.

## 0. GitHub Actions and the CI APK

| Item | Value |
|---|---|
| Workflow | `Build Debug APK` (`.github/workflows/build-apk.yml`) |
| Run | `48597810883`, attempt 1 |
| Commit | `e576d23` |
| Result | success (tests and `assembleDebug`) |
| Artifact | `Huawei-Router-Inspector-debug`, id `16428399153`, 20 422 430 bytes |
| Artifact digest | `sha256:2d7272e85735fa8621fa2cfbd3ef9c491af6f5bb4ab38679613111e5e336049c` |
| APK inside the artifact | 20 986 430 bytes, SHA-256 `bde23a50faf526b702ffa01b64c33d42c2c2a7f0e8e9aa1bfb8a53a0fe84db34` |

Artifact link: `https://github.com/dimastoinov490/HUAWEI-INSPECTOR/actions/runs/48597810883`
(Artifacts section of that run).

The CI APK and the local APK have different sizes and hashes because they are two separate builds.
A documentation-only commit after `e576d23` does not change the code, but a new CI run makes a new
artifact with a new hash.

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
