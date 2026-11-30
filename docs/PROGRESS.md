# LifeAnchor stabilization progress

## Approved Android development baseline

- The owner approved `1.3.3-ui-qa.1` (13014) after physical UI review. It starts from public stable v1.3.2 (7) and adds outlined actions, field-specific microphones and transcript review, and answer-scoped playback. The approved APK and checksum remain in the internal QA handoff. The emulator verified the QA.3 upgrade and preservation of synthetic records. [Screen audit, regression results and remaining physical checks](ANDROID_FINAL_UI_POLISH.md)

## Earlier Android UI checkpoint

- The owner approved `1.3.2-ui-qa.3` (13013), built from `31419bf1fd2a436ba999736575332b57de8c979f`, as the development baseline. It restores the original visual styling, keeps the improved layouts, and adds a clock button next to time fields. [QA.3 evidence](ANDROID_VISUAL_IDENTITY.md)
- The README gallery shows QA.3 using genuine emulator captures and fictional data. QA.3 was an internal build. At that checkpoint the public stable release was v1.3.0. [Initial UI review](ANDROID_UI_OVERHAUL.md)
- Final regression verified the approved APK hash, the private scanner launch, manual invitation fallback and restoration after recreation, and QR decoding. The 39 JVM tests, four Node tests, two Compose browser suites, and disposable PostgreSQL assertions passed. Live two-phone camera scanning and the remaining physical release checks stay on the checklist. [Verification](ANDROID_VISUAL_IDENTITY.md#development-baseline-verification)

## v1.3.1 physical QA candidate

- Family sharing now has separate Start and Join paths. The proposed database migration allows a confirmed move from an unused starter household and leaves household history protected. The migration and rollback passed in disposable PostgreSQL. The production migration `20261129202101_family_recovery` is deployed. The owner approved physical QA use with Supabase, and a read-only database check independently confirmed one paired household. Detailed live question/reply and restart evidence remains pending. [QA findings and SQL review](PHYSICAL_QA_FIXES.md)
- Android combines the capture controls, follows the phone locale and timezone, restores the month grid, shares a native time picker, offers device unlock before an optional PIN, and provides a guided tour on the real app screens. The public v1.3.0 release remains the stable download.

## Stable v1.3.0

- GitHub has published v1.3.0. The downloaded APK matches the published SHA-256 and the original v1.2.5 signing certificate. Ryan reported an in-place emulator upgrade with records retained. Physical upgrade, live-account migration, two-phone pairing, extended Hindi recognition, physical TalkBack and reminders after reboot remain pending. [Release verification](RELEASE_READINESS.md)

## RC 4 candidate

- Revision 6 (13009) adds a saved appearance preference. The OnePlus passed in-place upgrade, appearance, data, voice, and reminder checks. Website and demo use a shared browser preference. Two-phone Family sharing and physical TalkBack remain pending.

- Revision 5 (version code 13008) is installed in place on the OnePlus review phone. The owner confirmed that “Next” advances directly, “Next or pause” leaves progress alone, and the delivered reminder opens the correct routine. Reminder change, pause, resume and removal also passed. The owner approved consolidating revision 5 into `main`. [Physical QA](PHYSICAL_QA_RC4.md)
- The approved RC 4 development started from `3e669f8781955101135f3a0a2f2780a05e0de279`. At that checkpoint the public downloads were v1.2.5 (stable) and RC 3 (pre-release).
- Onboarding now goes from language and region through the tutorial to an optional name. Earlier phone profiles keep their setup and data.
- Home and Remember save personal memories, My day records activities and appointments, and Guide creates, records, plays and schedules routines without a passcode or account. Protected Family space manages caregiver-authored records and shared requests.
- Android interprets more everyday questions, offers editable memory and activity drafts, keeps location history, and provides on-demand speech. Guide has labeled icons and applies exact voice commands with no competing match directly.
- Region and clock preferences affect local display and event entry. Existing events retain their original India-time interpretation. Connected sharing keeps the established household date. The helper editing area still accepts existing PINs and supports password changes and optional Android device unlock.
- QA revision 13005 passed phone-only assistance, both legacy profile fixtures, Family space protection, an in-place update from revision 13004, and the clean-volume Chrome suite. Broader physical speech, TalkBack, and reminder delivery after reboot remain open.
- See [QA evidence](QA_REPORT.md) and the [RC 4 device procedure](RELEASE_READINESS.md#physical-rc-4-review).

## Completed in RC 3

- Family sharing offers account creation, login, QR scanning and code entry. The invite names the trusted role and inviter and requires a separate confirmation. Public QA embeds the approved client's settings, checked with a read-only request to the existing Auth service.
- Family space uses stable controls for dictation and recording. Recognition results and step audio remain drafts until explicitly reviewed and saved. Cancellation clears outstanding microphone callbacks.
- Plans is reachable from Android Profile and the website footer. The README and site show genuine emulator captures with fictional records. At the RC 3 checkpoint the stable download was v1.2.5.

## Verification

- JDK 17 and Android SDK 36 built the release candidate. All 28 JVM tests and four Android 16 core tests passed. Lint reported zero errors and 80 warnings. Missing or invalid public backend settings failed the build. RC 3 installed over RC 2 with the same QA certificate and coexisted with v1.2.5.
- The emulator verified offline assistance, public account surfaces, Plans, cancelled microphone actions and the attributed family reply. A disposable service isolated all test accounts from the hosted project.
- Chrome on Node.js 24 and Docker Desktop passed the clean-volume voice, consent, reply, persistence, website reflow and 200% zoom checks. A second clean volume verified an unconfirmed reply. The four Node domain tests and all three disposable PostgreSQL assertion groups passed.
- On 29 November 2026, the live site matched the RC 3 tag byte for byte across the homepage, Plans page, stylesheet, script, favicon and 13 screenshots. The stable and QA APK downloads matched their published SHA-256 checksums.
- See the [QA report](QA_REPORT.md) for Android runtime coverage and historical RC 1 and RC 2 evidence.

## Remaining

- Verify English and Hindi speech, physical microphones, camera pairing, TalkBack and notifications using the [physical test procedure](RELEASE_READINESS.md#physical-rc-3-checks).
- Verify physical upgrade and live-account migration from v1.2.5. Keep hosted recovery disabled until its mail template and delivery are approved and verified.
