# Life Anchor for Android

The Android app uses Kotlin, native Android controls, and a SQLite database on the phone. It starts with a fictional household and a few sample memories and routines. **Connected sharing** optionally uses Supabase for lunch questions and replies between Asha and Priya accounts.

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

- On first launch, **Continue to sign in** opens a separate sign-in screen. **Try on this phone** opens the local preview. Asha signs in to Home. Priya signs in to the shared lunch inbox.
- **Home** asks about everyday records. Try “Where are my glasses?”, “Did I have lunch today?”, or “Help me get ready.” Use the microphone or type.
- **Remember** shows saved people, places, and objects with their source. **My day** shows completed events and upcoming appointments. **Guide** shows one step at a time and remembers where you paused.
- **Ask Priya** creates a question only after Asha chooses to share. In **Family space**, set a local passcode, review the question, and save a reply or say you can’t confirm. Return to Asha and ask again to see the receipt.
- **Family space** also lets Priya edit memories, record activities, and prepare a routine from dictation. Review drafts before saving. Original audio for a routine step stays in the app's private files and is saved only after Priya opts in.
- **Profile** is where you manage connected sharing, open the local family space, change **Settings**, and read **About Life Anchor**.

The app runs on Android 8 and later. Voice input uses Android’s on-device speech service on Android 12 or later. On Android 14 or later, **Automatic** requests English and Hindi detection and switching when the speech service supports it and both models are installed. Settings also offers manual English and Hindi and a preferred fallback language. Spoken feedback uses an installed offline voice. Typing and reading work without speech. [Android language switching](https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_ENABLE_LANGUAGE_SWITCH)

Use only fictional information in this preview. See [connected sharing setup](backend.md) to use separate accounts. The local Family space remains available when signed out.

## Verified locally

The debug APK built and all five Android unit tests passed. Earlier checks on the connected Samsung covered Asha’s home, the glasses receipt with Priya’s name and the recorded time, the daily timeline, a sample routine step, and the family passcode entry.

The illustrated update was installed on the same phone. **Ask aloud** opened the Life Anchor microphone explanation, and **Not now** returned to Home without granting access. **Choose a date** opened the Life Anchor calendar. Switching months, selecting a date, returning to today, and dismissing with Android Back all worked. The phone returned to Home and no test records or passcodes were saved. Android still controls the permission screen shown after **Continue**. The family editor panels, physical speech recognition, audible playback, and TalkBack remain unverified on the phone.

For the separate browser judge demo, run Docker Compose from the repository root and open [the working demo](http://localhost:3000/demo).
