# Android UI polish QA

The candidate is **1.3.3-ui-qa.1** (13014, `com.lifeanchor.app.qa`). It starts from public stable v1.3.2 (7), source commit `27507d8301ac3d4ddabbaed9979d0b90909b7925`. Stable Android metadata is 1.3.2 (7). The candidate uses the same QA certificate as QA.3 and installs as a separate app from stable.

## Screen audit

| Screen or component | Issue and change | Verification |
| --- | --- | --- |
| Welcome, language, name and tutorial | Existing typography, illustrations and setup flow. Skip and practice actions now use outlined controls where applicable. | Fresh-install guided tour, tutorial navigation and privacy assertions. |
| Home questions and answers | Answer playback used the question’s status line. The Listen control now owns playback. Share and Keep this private retain their consent flow. | Typed answer, missing-record actions, private choice, playback state and geometry. |
| Quick memory and detailed memory | Floating detailed editor and cancel actions. Dictation is beside its field and transcript review is visibly grouped. | Compact microphone, cancel, full review, typed fallback and unsaved field updates. |
| Remember cards and location updates | Speaker icon shifted the Listen label. Listen, Edit memory and Update location use aligned buttons. | Card bounds, attribution and local editing. |
| My day and activity review | Detached listening status and plain transcript. The input, feedback and review share a bordered group. The editor supports title dictation. | Stable control bounds across capture phases, full review, clock and calendar controls, and manual fallback. |
| Guide creation, editing and execution | Routine titles, aliases and individual steps lacked a microphone. Command feedback and cancel were separate. | Per-field apply, draft append, recording consent and cancellation, command rules and protected editing. |
| Profile and Settings | Settings organization and appearance selection already worked. Action borders now match neighboring screens. | Light, dark and device appearance, profile controls and tutorial replay. |
| Family space | Delete actions lacked a boundary. Protected memory, activity and routine editors use the shared field controls. | Caregiver ownership, access controls, delete styling and legacy profile fixtures. |
| Family sharing, sign-in and invitations | Sign out lacked a boundary. Sign out, Disconnect and destructive confirmations use rose. Protected input fields still use typing and dedicated controls. | Sign-out UI and cancel/confirm with fictional data, private QR scanner routing, synthetic QR decoding, manual entry and invitation restoration. |
| Shared questions and replies | Playback error feedback is local to its Listen control. Dictation can fill written replies after review. | Reply field targeting and no write before the existing save action. |
| Plans, About, dialogs and empty states | Outlined buttons carry through secondary and cancel actions. Existing layout, type, illustrations and empty-state copy are retained. | Screens and dialog controls reviewed on Android 16. |

## Voice and layout behavior

- Listening and processing retain the same local space. The panel appears directly with the controls during capture and disappears when there is no message or draft. The microphone changes to its existing stop icon. The outlined Cancel control has a descriptive accessibility label.
- The live partial is one line. The compact ready preview is two lines. Review keeps the original string, and applying it only edits the associated field. Closing that review keeps both the original field content and the pending transcript.
- **Parsing limitation.** “Go to the dentist” does not produce an activity draft with the existing parser. Review shows the words in full. Enter details by hand offers those words in the existing title field and leaves save to the user. The candidate adds no date, time or completed event inferred from the phrase. The manual editor retains its normal date default and time hint. Its time field is empty until the user enters a value.
- The playback label announces the local state and stays centered with balanced icon spacing. Rose account-exit text has measured contrast of 11.58:1 in light and 9.88:1 in dark using the Android palette values.

## Before and after evidence

The companion folder `LifeAnchor-Final-UI-Polish` pairs the ten reports by number and includes full emulator captures from both themes. Photos submitted with the report remain the physical-device reference. The paired evidence uses fictional data. The emulator has no offline recognizer or offline TTS service. Listening, transcript-ready and speaking screenshots use controlled states. The baseline examples use the original UI controls to reproduce those states. The candidate capture and review examples drive the production views with synthetic transcripts. The sign-out screenshots exercise the production confirmation UI with a fake completion callback, without an account.

## Regression results

- The Android QA build, all 39 JVM tests and the four Node regression tests passed. Android lint reported zero errors and 87 warnings.
- All six targeted UI tests passed, with capture and field review repeated at 320 dp and 200% text. The existing device suites passed, including onboarding, the private scanner, invitation restoration, consent, recorded routines, appearance, legacy personal and helper profiles, and account isolation using local fixtures. State-dependent tests ran on clean app data. The legacy test now asserts the existing capitalization of the Family space heading.
- The viewport matrix passed 20 portrait combinations and the landscape check. The on-screen keyboard and question submission passed at 320 dp and 200% text.
- The signed APK installed over QA.3. Synthetic memory, appointment and routine progress survived the update. Android reported 13014 and the installed APK matched the artifact SHA-256 `6bc4825111b88ee3c9cc0ec8784556783f679dd85b22ecfe4ee5b30bcb8f6938`.

## Change boundaries

- Shared presentation lives in `Ui.kt`, `Appearance.kt`, `Dictation.kt`, `ListenControl.kt` and `Panels.kt`. Screen files apply those controls to the existing flows. The invitation scanner only changes the visual tone of its existing Cancel button.
- `FinalUiPolishTest.kt` covers capture states, review, field isolation, consent, action alignment and sign-out confirmation. The Gradle version change is QA-only.
- Store and SQLite, recognition and intent parsing, reminder logic, CloudLunch authentication, QR generation and decoding, invitation and pairing contracts, production configuration, Supabase, the website, Docker and Render are outside the diff. The earlier unsigned v1.3.1 artifact retains its checksum.

## Physical follow-up

Install QA.1 beside stable and repeat live microphone capture, cancellation and field switching on a phone with offline speech. Confirm offline voice playback and Stop speaking on Home. Check real sign-out with a test account, TalkBack, extended Hindi recognition, two-phone pairing and replies, and reminder delivery after reboot. See [release readiness](RELEASE_READINESS.md).
