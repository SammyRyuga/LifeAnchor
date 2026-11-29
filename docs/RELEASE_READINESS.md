# Proposed 1.3.0 release readiness

**Hold stable publication.** The stable download remains Android 1.2.5, package `com.lifeanchor.app`, versionCode 4. The release checkpoint uses the separately installed, debug-signed `com.lifeanchor.app.qa` package. Its app storage starts empty and stays separate from the stable app.

| Release gate | Evidence or remaining work |
| --- | --- |
| Server and browser | Use the [current QA report](QA_REPORT.md) for fresh Compose, Windows Chrome and disposable PostgreSQL results. The product site retains the published 1.2.5 download and notes. |
| Android release identity | The published 1.2.5 APK verifies against its release hash and signing certificate. The established release keystore was unavailable in this checkout. Build and verify the candidate with that original identity in the owner’s signing environment. |
| In-place upgrade | A debug-to-debug update using the same test signer preserved a synthetic memory and paused routine. Repeat against the published v1.2.5 and a candidate with the established signing identity and versionCode 5. Check the older phone profile, same-account reopen, different-account empty space, sign-out, expired session and offline reopen. |
| Android devices | RC 2 passed phone-only smoke tests on APIs 26, 31, 33 and 34 and the Android 16 screen matrix. See the RC 3 QA report for this checkpoint. Complete English, Hindi, Automatic, low-volume and hesitant speech, TalkBack, reduced motion, notifications and end-to-end camera QR pairing on physical test devices. |
| Account security | Two synthetic users passed isolated Auth and sharing API tests. Android recovery uses a one-time email code when the approved project is configured. The public QA build leaves it off while the owner approves and stages the hosted reset template and mail settings. [Backend setup](backend.md) |
| Plans | Profile and the website footer link to the plans. Life Anchor Free is ₹0. Family Plus is proposed at ₹149/month and is unavailable for purchase. |
| Release and deployment | Public RC 3 uses versionCode 13003 and the QA application ID. Use v1.3.0 and versionCode 5 for the stable build after its signature and upgrade checks pass. Render auto-deploy is off. The workspace available to this session lists no Life Anchor service. The service owner can manually deploy the verified main commit from the existing service. |

Use the [accessibility audit](ACCESSIBILITY_AUDIT.md) for the scope of device checks and a consent-based usability protocol.

## Physical RC 3 checks

Use the separate Life Anchor QA installation on two Android phones and fictional test accounts.

1. Open Family sharing on the first phone, create an account or log in, and start a family. Scan the displayed QR on the second phone before signing in. Review the name, role, and expiry, then join. Repeat with code entry and check that a redeemed or expired code is refused.
2. Decline to share one unknown question. Share a different question from the first phone, reply from the second, and verify the first phone shows the answer, name, and timestamp after restarting.
3. Open **Family space → Record activities** and say one short activity, then a quiet or hesitant phrase. Check that the controls stay put. Review the text, change a field, and save only after review. Try silence, rapid taps, permission denial, cancellation at the permission prompt, and leaving the app while listening.
4. In **Teach a routine**, dictate and edit a draft. Record a step, cancel it, then record the step again and preview it before saving. Check that old callbacks never attach audio to a different step.
5. Try English, Hindi and Automatic with the installed Android models. Repeat with airplane mode, 200% font size, reduced motion, and TalkBack. Check typing and reading whenever a local speech model or voice is unavailable.
