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
- **Home** asks about everyday records. Try “Where are my glasses?”, “Did I have lunch today?”, or “Help me get ready.” Use the microphone or type.
- The mic meter shows input level during listening. It clears when listening ends and uses a static indicator when Android animations are disabled.
- **Remember** shows saved people, places, and objects with their source. **My day** shows completed events and upcoming appointments. **Guide** shows one step at a time and remembers where you paused.
- **Share question** creates a request with your consent. In **Family space**, your trusted person sets their name and a local passcode, reviews the question, and saves a reply. Ask again to see the name and timestamp.
- **Family space** can also save memories, activities, and routines. Review drafts before saving. Optional routine recordings stay in the app’s private files.
- **Profile** is where you manage connected sharing, open the local family space, change **Settings**, and read **About Life Anchor**.

The app runs on Android 8 and later. Voice input uses Android’s on-device speech service on Android 12 or later and checks installed speech models on Android 13 or later. On Android 14 or later, **Automatic** requests English and Hindi detection and switching when the service supports both languages. It uses the model the phone reports as available when only one is installed. Settings also offers manual English and Hindi. Spoken feedback uses an installed offline voice. [Android language switching](https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_ENABLE_LANGUAGE_SWITCH)

See [connected sharing setup](backend.md) to pair accounts. Local records and Family space remain available when signed out.

## Verified locally

The debug APK built and seven Android unit tests passed, including installed-model selection and English/Hindi response routing. Earlier Samsung checks covered the microphone explanation, calendar selection, consent, and a saved Supabase reply. The browser workflow is available from the same repository through [Docker Compose](../README.md#run-locally).
