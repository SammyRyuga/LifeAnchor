# RC 4 physical-device QA

29 November 2026. OnePlus CPH2613, Android 16 (API 36), 1080 × 2412 px, density 480, font scale 1.0. The installed QA package started at `com.lifeanchor.app.qa` 1.3.0-rc.4, version code 13005. Its APK matched the local candidate byte for byte. Android reported a Google speech recognition service and microphone permission granted. Notification permission started off.

The owner confirmed the QA records were fictional. Tests used the existing phone profile. Device identifiers, credentials, app databases, and saved audio were excluded from the evidence. Two-phone testing was deferred.

## Physical baseline and corrections

| ID | Starting conditions and actions | Expected | Actual and evidence | Result | Owner involved |
| --- | --- | --- | --- | --- | --- |
| P01 | Open the installed RC 4 revision 2 through ADB. Inspect package, display and permissions. | Correct QA package and matching signer. | Version code 13005 and matching APK hash and certificate. | Pass | USB authorization and fictional-data confirmation |
| P02 | Home → Save a memory, then inspect Remember, Quick memory and the detailed form. | Personal entry points open directly. | All routes opened. Quick memory placed blank dictation space and disabled controls ahead of the typing fallback. | Pass for access. Layout fixed in revision 3. | No |
| P03 | Open My day → Record an activity → Add an activity or appointment, and Guide → Create routine. | Personal editors open without Family space. | Both editors opened on the unconnected local profile. Saved a fictional two-step routine and paused at step 1. | Pass | No |
| P04 | From Profile, inspect the protected Family entry, Settings, Region and time, Offline speech models, Notifications, Plans and About. | Main sections reachable. Family entry requires setup/unlock. | Screen captures show all seven surfaces. The local profile exposed passcode setup. Caregiver access settings were left alone. | Pass for navigation and entry protection | No |
| P05 | On revision 2, say “Glasses where?” and use Listen if needed. | Correct speech interaction and audible output. | Owner confirmed the full check worked on the OnePlus. Direct screenshots of the voice outcome were requested for revision 3. | Owner-confirmed pass | Yes |
| P06 | On revision 2, dictate “I want to meet Sammy tomorrow at sixteen hundred.” Open Review transcript. | Editable appointment for tomorrow at 16:00. | Owner confirmed the expected draft worked on the OnePlus. Direct screenshots of the voice outcome were requested for revision 3. | Owner-confirmed pass | Yes |
| P07 | Install revision 3 over revision 2 with the same QA signer. Reopen the phone profile and its paused routine. | Profile and paused progress survive. | Android reported a successful in-place update to version code 13006. The previous profile and the paused first step reopened. | Pass | Approved the phone's installer prompt |
| P08 | Revision 3. Open Quick memory and resume the paused routine. | Typing and speaking are prominent. Playback actions open on the same routine step. | The two entry controls appear together at the top. Resume returned to step 1. [Quick memory capture](../site/screenshots/rc4-phone-quick-memory.webp) · [routine capture](../site/screenshots/rc4-phone-routine.webp) | Pass | No |
| P09 | Revision 3. Say Next, Repeat, Say it again, Pause and Resume during the fictional routine. | Commands act on the intended step, with confirmation where offered. | Pending. | Pending | Yes |
| P10 | Set a near-term reminder for the fictional routine. Verify permission, delivery, deep link, pause, resume and remove. | The alert opens the correct routine when Android delivers it. | Permission started off. Pending delivery and deep link. | Pending | Yes |
| P11 | Create and edit a personal memory, change its location, and reopen it. | The prior location stays historical and the record remains personal. | Pending final physical fixture. Broader memory retrieval and integrity are covered by emulator/JVM tests. | Pending | No |
| P12 | Try English, Hindi and Automatic, quiet or hesitant speech, silence, and voice-to-type switching. | The Android engine either yields a reliable transcript or the app recovers to an editable or manual path. | Broader physical speech matrix is pending. Voice cancellation and transcript handling have separate emulator or synthetic coverage. | Not fully tested | Yes |
| P13 | Use a screen reader, biometric or supported device unlock, and test reminder scheduling across reboot. | Accessible reading order, explicit authentication, reminders restored where permitted. | Physical settings were left at the owner's original display and accessibility configuration. Phone reboot was deferred. | Not tested | Yes |

## Evidence boundaries

The OnePlus produced the physical screenshots. Owner observations cover spoken input and actual audibility. Emulator recording and synthesized input are listed separately in the [QA report](QA_REPORT.md). Recognition latency was not measured on the phone. The two-phone walkthrough remains in the [release checklist](RELEASE_READINESS.md#physical-rc-3-checks).

## Submission review

The team brief records the organizer's communicated deadline as **30 November 2026 at 11:59 PM IST**. Verify the submission fields in the participant dashboard before submission. The public event page describes the voice-first round, and its indexed schedule has shown both 29 and 30 November. The participant dashboard has the round-specific requirements. Genuine Wispr Flow development evidence remains for the team to supply. [Organizer event page](https://hackos.scaler.com/wispr/) · [Participant dashboard](https://hackos.scaler.com/wispr/dashboard.html)
