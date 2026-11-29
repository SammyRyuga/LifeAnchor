# Life Anchor stabilization progress

## Completed in RC 3

- Family sharing offers account creation, login, QR scanning and code entry. The invite names the trusted role and inviter and requires a separate confirmation. Public QA embeds the approved client's settings, checked with a read-only request to the existing Auth service.
- Family space uses stable controls for dictation and recording. Recognition results and step audio remain drafts until explicitly reviewed and saved. Cancellation clears outstanding microphone callbacks.
- Plans is reachable from Android Profile and the website footer. The README and site show genuine emulator captures with fictional records. The stable download stays at v1.2.5.

## Verification

- JDK 17 and Android SDK 36 built the release candidate. All 28 JVM tests and four Android 16 core tests passed. Lint reported zero errors and 80 warnings. Missing or invalid public backend settings failed the build. RC 3 installed over RC 2 with the same QA certificate and coexisted with v1.2.5.
- The emulator verified offline assistance, public account surfaces, Plans, cancelled microphone actions and the attributed family reply. A disposable service isolated all test accounts from the hosted project.
- Chrome on Node.js 24 and Docker Desktop passed the clean-volume voice, consent, reply, persistence, website reflow and 200% zoom checks. A second clean volume verified an unconfirmed reply. The four Node domain tests and all three disposable PostgreSQL assertion groups passed.
- See the [QA report](QA_REPORT.md) for Android runtime coverage and historical RC 1 and RC 2 evidence.

## Remaining

- The connected Render account has no access to the existing Life Anchor service. In the owning workspace, use **Manual Deploy → Deploy a specific commit** with the verified main SHA.
- Verify English and Hindi speech, physical microphones, camera pairing, TalkBack and notifications using the [physical test procedure](RELEASE_READINESS.md#physical-rc-3-checks).
- Verify the original signing identity and migration from v1.2.5 before updating the stable download. Keep hosted recovery disabled until its mail template and delivery are approved and verified.
