# Proposed 1.3.0 release readiness

**Hold stable publication.** The stable download remains Android 1.2.5, package `com.lifeanchor.app`, versionCode 4. The release checkpoint uses the separately installed, debug-signed `com.lifeanchor.app.qa` package. Its app storage starts empty and stays separate from the stable app.

| Release gate | Evidence or remaining work |
| --- | --- |
| Server and browser | Use the [current QA report](QA_REPORT.md) for fresh Compose, Windows Chrome and disposable PostgreSQL results. The product site retains the published 1.2.5 download and notes. |
| Android release identity | The published 1.2.5 APK matches its release checksum. Its signing certificate SHA-256 is `de7cf6c8535e0658a1ff66d8ec49827e9edbf0c2efd7b0e1bad15fd93d4bb09f`. The original private key is unavailable in this workspace. The QA certificate differs. Build and sign 1.3.0 in the owner’s signing environment and compare the certificate before testing the update. |
| In-place upgrade | A debug-to-debug update using the same test signer preserved a synthetic memory and paused routine. Repeat against the published v1.2.5 and a candidate with the established signing identity and versionCode 5. Check the older phone profile, same-account reopen, different-account empty space, sign-out, expired session and offline reopen. |
| Android devices | RC 2 passed phone-only smoke tests on APIs 26, 31, 33 and 34. RC 4 revision 5 passed the Android 16 layout matrix and verified spoken English commands, an appointment draft, and routine reminder delivery on the OnePlus. Broader English, Hindi and Automatic speech checks, TalkBack, reduced motion, reminder delivery after reboot, device unlock, and two-phone camera pairing remain pending. [Physical QA matrix](PHYSICAL_QA_RC4.md) |
| Account security | Two synthetic users passed isolated Auth and sharing API tests. Android recovery uses a one-time email code when the approved project is configured. The public QA build leaves it off while the owner approves and stages the hosted reset template and mail settings. [Backend setup](backend.md) |
| Plans | Profile and the website footer link to the plans. LifeAnchor Free is ₹0. Family Plus is proposed at ₹149/month and is unavailable for purchase. |
| Release and deployment | Stable source identifies itself as `1.3.0`, versionCode 5, package `com.lifeanchor.app`. Publish the `v1.3.0` tag, signed APK and SHA-256 file after the upgrade passes. Verify the public download before replacing the v1.2.5 links. Public RC 3 uses the separate QA application ID. |

Use the [accessibility audit](ACCESSIBILITY_AUDIT.md) for the scope of device checks and a consent-based usability protocol.

## Physical RC 4 review

Use the [physical-device QA matrix](PHYSICAL_QA_RC4.md) to plan the remaining checks before public release.

1. Enable USB debugging on the owner’s test phone and confirm it with `adb devices`. Check that it already has the `com.lifeanchor.app.qa` package if verifying the upgrade. Keep an export or note of the fictional records for comparison.
2. Verify the candidate checksum and run `adb -s SERIAL install -r LifeAnchor-1.3.0-rc.4-qa-r6.apk`. Open About and confirm **Testing build 1.3.0-rc.4**. Revision 6 uses version code 13009. Confirm that memories, activities and routine progress persist when changing **Profile → Settings → Appearance**.
3. Try “Maya who?”, “What do I need to do today?”, “Glasses where?”, and “Where did I put them?” with and without a recent object. Verify the named record and source. Say “I moved my glasses to the kitchen”, review and save. Check that the old location appears in history.
4. On a fresh phone profile, skip the optional name, leave Family space unconfigured, and use **Home → Save a memory**, **Remember → Add a memory**, and **My day → Record an activity**. Dictate “I want to meet Sammy tomorrow at 1600”, correct the transcript or time, and save the appointment. Repeat with silence, a denied microphone, and navigation while recording. Try both installed English and Hindi offline models.
5. In **Guide → Create routine**, record, preview, cancel and replace one step. Verify that “Next” advances directly, a competing match asks for confirmation, and “Next or pause” leaves the step in place. Set a near-term daily reminder and verify delivery and the link to the routine after restarting. Android alarms can arrive late.
6. Verify a caregiver-authored memory, activity and routine are readable from everyday screens and editable after unlocking Family space. Verify the legacy PIN, reject an incorrect current PIN, change to a test password, and opt in to device unlock. Confirm it works only after opt-in on a secured API 30+ device. Test TalkBack, 200% text, landscape, keyboard insets and reduced motion. Two-phone pairing remains deferred.

## Physical RC 3 checks

Use the separate LifeAnchor testing build installation on two Android phones and fictional test accounts.

1. Open Family sharing on the first phone, create an account or log in, and start a family. Scan the displayed QR on the second phone before signing in. Review the name, role, and expiry, then join. Repeat with code entry and check that a redeemed or expired code is refused.
2. Decline to share one unknown question. Share a different question from the first phone, reply from the second, and verify the first phone shows the answer, name, and timestamp after restarting.
3. Open **Family space → Record activities** and say one short activity, then a quiet or hesitant phrase. Check that the controls stay put. Review the text, change a field, and save only after review. Try silence, rapid taps, permission denial, cancellation at the permission prompt, and leaving the app while listening.
4. In **Teach a routine**, dictate and edit a draft. Record a step, cancel it, then record the step again and preview it before saving. Check that old callbacks never attach audio to a different step.
5. Try English, Hindi and Automatic with the installed Android models. Repeat with airplane mode, 200% font size, reduced motion, and TalkBack. Check typing and reading whenever a local speech model or voice is unavailable.
