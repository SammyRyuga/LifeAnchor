# LifeAnchor changelog

## 1.3.3-ui-qa.1 · Approved development build

- Move dictation feedback and transcript review beside the corresponding input. Add compact microphones to memory, activity, routine and family reply fields.
- Keep playback state on the Listen control. Give secondary actions a visible outline and use rose for sign-out and destructive actions.
- The owner approved the UI on a physical device. The QA build (13014) installs separately. [QA evidence and remaining checks](docs/ANDROID_FINAL_UI_POLISH.md)

## 1.3.2 · Stable

- Published as the public stable Android build (version code 7), with the layout and accessibility improvements from UI QA.3. [Release notes and downloads](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.2)

## 1.3.2 UI QA.3 · Development checkpoint

- Retain the original solid offset shadows, outlines, mint selections, and light and dark palettes alongside improved typography, spacing, large-text layouts, onboarding and tutorial controls.
- Place compact microphones beside the controls they apply to, and matching calendar and clock buttons beside date and time fields. Keep the existing pickers and the transcript review flow.
- Organize Profile and Settings for easier navigation. Make the invitation dialog easier to scan and scroll, with the QR, send-code instructions, and a reachable Close button.
- The owner approved the separately installed QA APK (13013). At that checkpoint, the latest public stable release was v1.3.0. [Verification and remaining physical checks](docs/ANDROID_VISUAL_IDENTITY.md)

## 1.3.0 · Stable

- Use Home and Remember to save or update personal memories by voice or typing. Record activities and appointments, and create routines with familiar-voice instructions and daily reminders. Everyday assistance works without an account or Family space.
- Get started with language and regional settings, an interactive tutorial, and an optional name. Existing profiles keep their records and settings.
- Ask everyday questions in more natural language, review dictated appointments, and listen to saved answers. Exact routine commands such as “Next” act directly when the recognizer finds no competing command.
- Connect with a trusted helper using a QR invitation or code. Family space protects caregiver-authored records. Sharing a question requires consent, and replies identify who answered.
- Choose Light, Dark, or device appearance on Android. The website and browser demo follow the system initially and remember a manual theme choice.
- The published APK uses the same signing certificate as v1.2.5. Ryan confirmed the in-place upgrade on an isolated emulator. Physical upgrade, live-account migration, two-phone physical pairing, extended Hindi recognition, physical TalkBack, and reminder behavior after reboot remain pending. [Release and verification](docs/RELEASE_READINESS.md)

## 1.3.0 RC 4 · Local review candidate

- Revision 6 adds Light, Dark, and device-controlled appearance on Android.

- Revision 5 applies exact routine commands after a single microphone tap when no competing command was recognized. Competing commands and uncertain interpretations still prompt for review. Manual controls are always available.
- Revision 3 puts dictation controls ahead of the transcript and keeps the typing option visible at the top of Quick memory. Routine action placement no longer depends on a step having a recording.
- Use the LifeAnchor name across Android and the candidate site.
- Ask about people, objects, the agenda, or routines with more everyday phrases. An unclear name, spelling, or meal can prompt clarification.
- Speak or type a quick memory, or use the detailed editor. Explicitly update an object’s last recorded location and retain history.
- Review dictated appointments, including relative dates and spoken times. Android can show interim speech and offers a Finish listening action.
- Listen to answers on demand. Guide adds labeled icons, safer command confirmation and daily reminders from routine playback.
- Onboarding goes from language and region through the tutorial to an optional name. Both existing phone profile types gain the same everyday tools and keep their records.
- Save a memory from Home or Remember, record activities from My day and create or record routines in Guide without setting up Family space. Caregiver records retain their attribution and editing protection.
- Choose regional date and clock preferences. Protect Family space with its existing PIN or a password and optionally opt in to device unlock.

## 1.3.0 RC 3 · Family connection, dictation and plans

- Create an account or log in directly from Family sharing. Scan an invitation or enter its code before signing in, then review who invited you, the role, and expiry before joining.
- Public QA builds require the approved hosted client configuration. Android builds without it offer a phone profile and explain that connected Family sharing is unavailable.
- Activity and routine dictation keep their controls in place and ask you to review the text. Routine recording has separate finish and cancel actions.
- Open Plans & Subscription from Profile or Plans in the website footer. LifeAnchor Free is ₹0. The proposed ₹149/month Family Plus is unavailable for purchase.
- The LifeAnchor testing build used a separate installation. At the time, v1.2.5 was the stable release.

## 1.3.0 RC 2 · Android layout and accessibility

- Short setup screens share a compact header, readable content width, and a vertically balanced layout. Larger text can scroll through the same controls.
- Answer language uses full-width choices with a clear selection. It controls answers and spoken replies.
- Practice keeps revealed answers and progress when you return. The sample routine and tutorial have distinct advance actions. Sharing practice offers equally styled choices and sends nothing.
- Home groups speaking and typing. Suggested questions stack at narrow widths and at larger text sizes. The local inbox describes which questions appear there.
- Compact date pickers have larger day targets. The invitation scanner adjusts its preview for shorter screens. Phone records stay outside Android cloud backup and device transfer.
- An optional email-code password reset is available in owner-configured builds after the recovery mail template has been approved and verified. Public QA builds leave recovery disabled.

## 1.3.0 RC 1 · testing checkpoint

- The separate **LifeAnchor testing build** app can coexist with the stable installation and uses its own records. The testing APK uses a debug certificate.

- Choose your answer language and try the interactive tutorial before setting up a phone profile. Tutorial examples stay inside practice, and you can resume onboarding after closing the app.
- Use Home, Remember, My day and Guide on this phone. Phone profiles and connected accounts each have their own local records.
- Add a personal memory from Remember. Answers identify who recorded it and keep future or conflicting activity times uncertain.
- Type when listening is unavailable, check a transcript when the speech service is unsure, and read the answer when spoken playback fails.
- Keep Home and the other main destinations readable at larger text sizes. Reopen the tutorial directly from Home.
- The local product site loads its release screenshots and moves keyboard focus into the page when Skip to content is activated.
- An unlinked plan preview describes LifeAnchor Free at ₹0 and the proposed Family Plus at ₹149/month.

## 1.2.5

- Sign up with an email and password after the welcome walkthrough, or log in with an existing account. Family setup explains the **I use LifeAnchor** and **I’m helping someone** roles.
- Ask **“What’s on today?”** to hear saved appointments and completed activities. If the app misses a question, the recovery prompt offers **Try again**, **Type instead**, and **Not now**.
- In **Guide**, use **Say a command** to repeat a step, move forward, pause, or resume.
- **Family sharing** supports everyday questions and named, dated replies. Existing check-ins appear in the same inbox.
- Choose a profile portrait. The QR invitation preview shows who invited you, their portrait, the role you will join as, and the expiry.

## 1.2.0

- **Ask aloud** shows when the microphone is getting ready, listening, and checking your words. A live meter shows input while listening.
- **Cancel listening** returns to the idle controls without an extra message. Switching to typing or a suggested question stops listening.
- **Ask aloud** and **Type instead** have matching edges and centered labels.
- **Family questions and replies** can send private Android alerts. LifeAnchor checks for updates periodically in the background and opens Shared lunch requests when you tap an alert.
- **Routine reminders** let you pick a daily time from any saved routine in Guide. Tap a reminder to open that routine.
- Both types of notifications start off. Manage them separately in **Profile → Settings → Notifications**. Android can delay background alerts and reminders.
- **Profile → Log in to a connected account** opens the family account screen directly. Profile also explains which records stay on the phone.
- **Remember** lets you search saved memories by name or an alternate name.
- The first welcome screen offers **Log in** and **Create a profile on this phone**. **Family sharing** explains the shared lunch flow and where to scan an invitation.
- On supported Android phones, choose **Offline speech models** in Settings to request English or Hindi. Review and edit uncertain transcripts before asking, and use more natural phrasing for local meal lookups.

## 1.1.0

- Clearer family role selection during sign-in, with the assigned role shown in Profile and Connected sharing.
- Rounded QR scanner, clearer invitation review, and the inviter’s name before joining.
- An updated typed-question panel and in-app release notes.

[All Android releases](https://github.com/SammyRyuga/LifeAnchor/releases)
