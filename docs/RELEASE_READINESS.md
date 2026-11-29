# Proposed 1.3.0 release readiness

**Hold stable publication.** The stable download remains Android 1.2.5, package `com.lifeanchor.app`, versionCode 4. The release checkpoint uses the separately installed, debug-signed `com.lifeanchor.app.qa` package. Its app storage starts empty and stays separate from the stable app.

| Release gate | Evidence or remaining work |
| --- | --- |
| Server and browser | Use the [current QA report](QA_REPORT.md) for fresh Compose, Windows Chrome and disposable PostgreSQL results. The product site retains the published 1.2.5 download and notes. |
| Android release identity | The published 1.2.5 APK verifies against its release hash and signing certificate. The established release keystore was unavailable in this checkout. Build and verify the candidate with that original identity in the owner’s signing environment. |
| In-place upgrade | A debug-to-debug update using the same test signer preserved a synthetic memory and paused routine. Repeat against the published v1.2.5 and a candidate with the established signing identity and versionCode 5. Check the older phone profile, same-account reopen, different-account empty space, sign-out, expired session and offline reopen. |
| Android devices | APIs 26, 31, 33 and 34 passed the phone-only smoke test. API 36 passed three instrumentation tests and the two-account emulator walkthrough. Complete the screen matrix, English, Hindi, Automatic, low-volume and hesitant speech, permissions, interruption, TalkBack, reduced motion, notifications and end-to-end camera QR pairing on physical test devices. |
| Account security | Two synthetic users passed isolated Auth and sharing API tests. Mailpit verified confirmation and the password recovery API. Android still needs an end-user recovery screen and a verified redirect. Hosted configuration and remaining device cases need follow-through. [Backend setup](backend.md) |
| Plans | Life Anchor Free is ₹0. Life Anchor Family Plus is a planned ₹149/month offering for multiple trusted caregivers, optional secure backups, expanded family synchronization, extended care summaries and additional family administration capabilities. The Android preview opens through instrumentation and the local site serves `/plans.html`. Both are unlinked. |
| Release and deployment | Use 1.3.0 and versionCode 5 when the gates pass. Package the signed APK and checksum, verify the release links, then synchronize the release and website via the owner’s release workflow. |

Use the [accessibility audit](ACCESSIBILITY_AUDIT.md) for the scope of device checks and a consent-based usability protocol.
