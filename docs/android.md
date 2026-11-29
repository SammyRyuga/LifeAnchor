# LifeAnchor for Android

The Kotlin app keeps local memories, routines, and activities in SQLite. New installations start without records. **Family sharing** uses Supabase for questions and replies between two accounts.

## Build

Use Java 17 and Android SDK Platform 36. From the repository, run:

```sh
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, set `JAVA_HOME` and `ANDROID_HOME` to your JDK 17 and Android SDK, then run the wrapper:

```powershell
cd android
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Use a fresh disposable emulator for debug installs and automation. A debug APK and the published APK typically use different signing certificates. Use an isolated emulator for each signer.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.lifeanchor.app/.MainActivity
```

Run `:app:connectedDebugAndroidTest` with a disposable emulator. The suite changes a synthetic local profile and expects the welcome screen at the start of the onboarding test.

The **LifeAnchor testing build** build has application ID `com.lifeanchor.app.qa` and its own Android app data. It can run alongside the published stable APK. Use fictional records in QA. Set `LIFEANCHOR_SUPABASE_URL` and `LIFEANCHOR_SUPABASE_PUBLISHABLE_KEY` from the maintainer-approved project, then run `./gradlew :app:assembleQa`. The public QA build fails on missing or invalid configuration. The explicitly offline test variant uses `-PlifeAnchorOfflineQa=true` without those environment variables. Run `./gradlew -PlifeAnchorTestBuildType=qa :app:connectedQaAndroidTest` on a disposable emulator to test the QA variant. The normal debug and release builds keep the stable application ID.

## Try the app

For the RC 4 review candidate, **Remember → Quick memory** supports type or speech and a review before saving. The detailed editor keeps categories, aliases and expiry. A location update changes the active memory only after confirmation. **Settings → Region and time** adjusts the local display and event entry. **Family space → Family space access** uses the existing local secret to approve a change or opt in to Android device unlock.

**Guide → Create routine** supports personal steps and optional recordings. Configure daily reminders from the routine playback screen. Helpers can also configure reminders for caregiver-authored routines in Family space. New reminders store the selected zone at scheduling time. Existing reminders without a stored zone continue to follow the device. Android may delay delivery. [Android alarm scheduling](https://developer.android.com/develop/background-work/services/alarms/schedule)

- Follow **Welcome → Answer language and regional preferences → Tutorial → Optional name → Home**. Back and app restart preserve your place. Home and Profile both open **How to use LifeAnchor** again. Existing phone profiles keep their setup and data.
- The tutorial provides a separate practice question, replay, uncertainty and consent choices, a short practice routine, and a Home button. Practice records never enter SQLite.
- **Home** asks about everyday records. Try “Where are my glasses?”, “What’s on today?”, or “Help me get ready.” The day overview separates appointments from completed activities and reads a short preview from this phone’s records.
- **Ask aloud** shows when to wait, speak, or pause. The meter follows the live input and uses a static indicator when Android animations are disabled. **Cancel listening** closes the panel.
- **Remember** searches saved people, places, and objects by name or alternate name. Use **Add a memory** to save one yourself. Results include who recorded it. **My day** shows recorded activities and scheduled appointments.
- **Guide** shows one step at a time and remembers where you paused. Tap **Say a command** on phones with offline recognition. An exact command such as “Next” runs directly when it applies to the current step and has no competing match. Less clear matches can ask for confirmation. An unsupported phrase such as “Next or pause” leaves the step in place. The routine buttons are always available.
- **Share question** creates a request with your consent. In **Family space**, your trusted person sets their name and a local passcode, reviews the question, and saves a reply. Ask again to see the name and timestamp.
- **Remember**, **My day** and **Guide** let you create and edit personal records. Caregiver-authored records are edited from protected Family space. Existing activities and routines retain caregiver attribution because earlier builds created them in Family space. Optional routine recordings stay in the app’s private files.
- For sharing between phones, choose **Profile → Family sharing**. Create an account or log in, then select **I use LifeAnchor** and start a family. Choose **Invite someone you trust** to show a QR code. The other person scans it in the app or enters the text code, creates an account or logs in if needed, and chooses **Join family** after reviewing the invitation. Each invitation works once, expires after 24 hours, and replaces the previous invitation.
- **Profile** is where you choose a portrait, manage Family sharing, open the local family space, or change **Settings**. The invitation preview shows who invited you, their portrait, and when the invitation expires.
- **Profile → Settings → Notifications** has separate switches for family alerts and routine reminders. Family alerts require a connected account and are checked periodically. In **Guide**, open a saved routine and choose **Set reminder time** for a daily reminder. Android can delay delivery.
- **Settings → Voice input → Offline speech models** requests English or Hindi from Android on supported phones. If Android reports low confidence or leaves confidence unknown, review the transcript before tapping **Ask**.
- **Profile → Plans & Subscription** describes the free features and the planned Family Plus tier.

The app runs on Android 8 and later. Voice input uses Android’s on-device speech service on Android 12 or later and checks installed speech models on Android 13 or later. On Android 14 or later, **Automatic** requests English and Hindi detection and switching when the service supports both languages. It uses the model the phone reports as available when only one is installed. Settings also offers manual English and Hindi. Spoken feedback uses an installed offline voice. [Android language switching](https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_ENABLE_LANGUAGE_SWITCH)

See [connected sharing setup](backend.md) to pair accounts. The app holds the signed-in account’s local records on the phone and opens them again when the same account returns. A phone-only profile keeps its own records. An expired session can keep the account’s existing local records available when the app still knows the account identity.

## Evidence from the published v1.2.5 release

Ten Android unit tests passed, including installed-model selection, English/Hindi response routing, QR generation and decoding, rejection of unrelated QR payloads, and normalization of pasted invitation codes.

On a physical Samsung phone, LifeAnchor scanned a non-redeemable test QR displayed on a Mac. The app showed **Family invitation found** and **Sign in to continue**. This camera check ended at the prompt. Joining a family across two physical phones still needs an end-to-end check with confirmed accounts.

The hosted Android join passed with two temporary confirmed accounts. The recipient saw zero requests before joining. The invitation survived sign-in, the recipient selected **Join family**, and the earlier lunch request appeared under **Shared lunch requests** with **Review and reply**. The same flow passed again with a QR generated by the redesigned Android invitation screen.

On the Samsung, a person spoke the lunch question into the phone’s microphone, the app showed a lookup result, and the speaker confirmed hearing the spoken reply. **Keep this private** showed that the question was not shared. The walkthrough also covered the four navigation tabs, calendar, Profile, Settings, the interactive tutorial, About, the Family space passcode screen, and Family sharing. The spoken-reply switch was tested and restored to its starting setting.

The redesigned scanner read the test QR on the Samsung. A separate screenshot of its active camera preview showed that the video followed the inside curve of the frame. The updated **Type instead** panel passed empty-input validation, cancellation, a typed lunch lookup, and declining to share the result.

The Samsung sign-in check covered selecting either family role, switching between roles, and clearing the selection. The LifeAnchor wordmark and Profile button had matching top and bottom bounds on the phone.

An isolated copy on the Samsung checked swipe onboarding, separate sign-up and sign-in, empty records, the first-time guide, Profile, Settings, the spoken-replies switch, private decline, and the reply form. The local reply showed the name entered in Family space. A separate connected-account check displayed a Supabase reply with its source and timestamp before and after restarting the app. The temporary hosted QA accounts were removed after verification.

The Compose browser suite checked microphone permissions, the recording meter, local transcription, playback completion, consent, name attribution, and persistence at 320 CSS pixels and 200% zoom. Physical microphone and speaker checks in the browser demo and live bilingual switching on Android still need direct checks. [Docker Compose setup](../README.md#run-locally)
