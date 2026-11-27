# Life Anchor for Android

The Kotlin app keeps local memories, routines, and activities in SQLite. New installations start without records. **Connected sharing** uses Supabase for lunch questions and replies between two accounts.

## Build

Use Java 17 and Android SDK Platform 36. From the repository, run:

```sh
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

To install a debug preview on a connected Android phone with USB debugging enabled:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.lifeanchor.app/.MainActivity
```

## Try the app

- Swipe through the three welcome screens or use **Next**. **Sign up** creates a named local profile. **Sign in** opens the separate account screen for connected sharing. The person asking questions lands on Home, and their trusted person lands in the shared lunch inbox.
- **Start tutorial** opens a guided walkthrough of the actual screens for asking or replying. The tips sit above the normal controls, and **Next step** opens the next screen. Open **How to use Life Anchor** from **Profile** to revisit it.
- **Home** asks about everyday records. Try “Where are my glasses?”, “Did I have lunch today?”, or “Help me get ready.” Use the microphone or type.
- The mic meter shows input level during listening. It clears when listening ends and uses a static indicator when Android animations are disabled.
- **Remember** shows saved people, places, and objects with their source. **My day** shows completed events and upcoming appointments. **Guide** shows one step at a time and remembers where you paused.
- **Share question** creates a request with your consent. In **Family space**, your trusted person sets their name and a local passcode, reviews the question, and saves a reply. Ask again to see the name and timestamp.
- **Family space** can also save memories, activities, and routines. Review drafts before saving. Optional routine recordings stay in the app’s private files.
- For sharing between phones, choose **Profile → Connected sharing**. The person asking questions can choose **Invite someone you trust** to show a QR code. The other person chooses **Scan a family invitation** in Life Anchor, signs in if needed, and chooses **Join family** after reviewing the prompt. They can also enter the text code. Each invitation works once, expires after 24 hours, and replaces the previous invitation.
- **Profile** is where you manage connected sharing, open the local family space, change **Settings**, and read **About Life Anchor**.

The app runs on Android 8 and later. Voice input uses Android’s on-device speech service on Android 12 or later and checks installed speech models on Android 13 or later. On Android 14 or later, **Automatic** requests English and Hindi detection and switching when the service supports both languages. It uses the model the phone reports as available when only one is installed. Settings also offers manual English and Hindi. Spoken feedback uses an installed offline voice. [Android language switching](https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_ENABLE_LANGUAGE_SWITCH)

See [connected sharing setup](backend.md) to pair accounts. Local records and Family space remain available when signed out.

## Verified locally

Ten Android unit tests passed, including installed-model selection, English/Hindi response routing, QR generation and decoding, rejection of unrelated QR payloads, and normalization of pasted invitation codes.

On a physical Samsung phone, Life Anchor scanned a non-redeemable test QR displayed on a Mac. The app showed **Family invitation found** and **Sign in to continue**. This camera check ended at the prompt. Joining a family across two physical phones still needs an end-to-end check with confirmed accounts.

An isolated copy on the Samsung checked swipe onboarding, separate sign-up and sign-in, empty records, the first-time guide, Profile, Settings, the spoken-replies switch, private decline, and the reply form. The local reply showed the name entered in Family space. A separate connected-account check displayed a Supabase reply with its source and timestamp before and after restarting the app. The temporary hosted QA accounts were removed after verification.

The Compose browser suite checked microphone permissions, the recording meter, local transcription, playback completion, consent, name attribution, and persistence at 320 CSS pixels and 200% zoom. Live human microphone capture, audible playback, and bilingual switching still need a direct check. [Docker Compose setup](../README.md#run-locally)
