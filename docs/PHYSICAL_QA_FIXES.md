# LifeAnchor 1.3.1 physical QA candidate

## What changed

| Finding | Candidate behavior |
| --- | --- |
| Family intentions | Family sharing shows Start a family and Join a family. Starting creates the household and offers its QR and code. Joining opens the QR or manual entry flow, then reviews inviter, expiry and trusted-person role. The account screens and activity state retain the chosen path. |
| Incorrect starter role | The user can explicitly close an unused, unpaired household and accept another family's invitation. A connected helper or question history blocks the move. The user can sign out and use a different account without changing either family's records. |
| Join result and local data | The app checks that the RPC result and refreshed membership match the reviewed household and role. A duplicate error alone cannot confirm a join. The local profile still derives its identity from the endpoint and account UUID. The family alert scope follows the verified household and role. |
| Voice capture | Home, dictation and routine commands use one microphone control for starting and finishing. Preparing and processing disable it. Cancel is available during capture. Uncertain questions and changes still go through review. |
| Layout during capture | Home has a fixed position for its status and a one-line interim transcript. The question editor opens with the full recognition result when review is required. Answer playback keeps its control in place. |
| Region and time | Local dates and the zone follow Android. The clock can follow phone settings or use 12-hour or 24-hour display. Existing event zones and reminder zones stay stored. Connected question dates still use India time. |
| Family space protection | Device unlock can be enrolled directly. Android supplies biometrics or its own screen-lock prompt. The optional fallback is a six-digit, hashed LifeAnchor PIN. Existing passwords still unlock and can be migrated after verification. Leaving the app relocks protected screens. |
| Visual treatment | Home, My day, Guide, Family sharing and the shared-question inbox reuse the existing illustration set and light/dark palette. |
| Tutorial | New users open Home after the optional name and get a guided tour of Home, Remember, My day, Guide and Profile. Practice answers, memory saves and routine steps leave their records unchanged. Profile → Settings can replay it. |
| Home controls | The question field is always available. It has a microphone alongside it and a visible Ask action for typed questions. The tutorial shortcut is in Settings. |
| Calendar and question history | The month grid has weekday headers and an explicit confirmation. Narrow or large-text layouts offer date entry. Activities and reminders use the same native time picker. Family questions show peer identity, pending or answered groups, source and playback. Phone-only history is separate. |

## Supabase review

Both reported accounts were household starters. The one-membership constraint was working as designed, while the old invitation preview and join rejected every account that already had a membership. The Android client also treated SQLSTATE `23505` followed by any membership as success.

Review [family-recovery.sql](../supabase/family-recovery.sql) against the existing schema before applying it. It authorizes through `auth.uid()`, binds the reviewed destination and optional departing household, rechecks the owner, expiry and available helper slot, and changes the membership and invitations in one transaction. Starter membership locks serialize the move against in-flight question inserts. Existing RLS policies stay in place. The partner name endpoint exposes only the other member's display name in the caller's household.

The [rollback SQL](../supabase/family-recovery-rollback.sql) restores the prior RPCs and removes the new ones and their locking triggers. It preserves transitions users already confirmed. If rollback is needed, coordinate replacing the connected QA APK with a client that supports the prior RPCs. Do not restore old household rows or memberships by hand.

Disposable PostgreSQL 18 with synthetic Auth claims passed the existing sharing assertions and the new invitation, consent, RLS, old-history, role, expiry and rollback cases in [family-recovery.sql](../test/family-recovery.sql). Separate concurrent sessions confirmed that only one helper can consume an invitation and that an in-flight question insert prevents household abandonment. The reviewed migration was applied to the hosted project as `20261129202101_family_recovery`. Post-deployment inspection confirmed all three new public RPCs, both membership-locking triggers, and RLS on all six public tables. The owner subsequently reported successful physical use with Supabase; a read-only live database check independently confirmed one household containing a starter and a trusted helper. No live question/reply rows were present at that checkpoint, so consent, reply delivery and attribution after restart are not claimed as independently verified. No existing accounts were manually changed.

## Local Android evidence

- The separately signed QA APK builds as `com.lifeanchor.app.qa`, version `1.3.1-qa`, code `13010`. The 39 JVM tests passed. QA lint reported zero errors and 94 warnings.
- Android 16 emulator tests verified the fresh guided tour, practice isolation, account-entry intent across recreation, one-button microphone states, personal records, location history, and legacy passcode migration. The two opt-in legacy install fixtures in the device suite were skipped.
- Android's credential prompt enrolled and unlocked Family space on the emulator. During testing, rapid background and return initially left Family space open. The final APK relocked it after the same sequence.
- Light and dark screenshot runs covered everyday screens, connected-account entry, the calendar and the native time picker. The keyboard test passed at 320 dp with 200% text. The emulator run did not exercise physical speech recognition, a real two-phone connection, or physical biometric hardware.

## Physical review still required

The separately installed `com.lifeanchor.app.qa` candidate was approved by the owner after physical use. One connected household is independently confirmed in the hosted database. Detailed physical evidence for switching from a previously started empty family, rejecting a switch from a family with a helper or history, declining consent, sharing a separate question, replying, and reopening both apps to check attribution and timestamp has not yet been recorded. The public stable APK remains v1.3.0 until the original signer produces and verifies v1.3.1.

Verify live recognition and playback in English and extended Hindi, actual QR camera scanning, TalkBack, phone credential and biometric prompts, rotation during authentication, and reminders after reboot. The original signed stable upgrade and live-account migration remain independent physical checks.
