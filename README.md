<img src="site/favicon.svg" width="56" height="56" alt="LifeAnchor anchor logo">

# LifeAnchor

**A voice-first, local-first memory companion for Android.**

LifeAnchor helps people experiencing everyday forgetfulness or early-stage dementia find saved details, check their day, and follow familiar routines. Use it independently or invite someone you trust to help. Answers show who recorded the information and when. When there’s no reliable record, LifeAnchor tells you.

[Android downloads](#android-downloads) · [Run the browser demo](#quick-start-for-judges) · [How it works](#how-it-works) · [QA evidence](docs/QA_REPORT.md)

## Run locally

### Quick start for judges

Install Docker with the Compose plugin, clone the repository, and start both services.

```sh
git clone https://github.com/SammyRyuga/LifeAnchor.git
cd LifeAnchor
docker compose up --build
```

Open [Ask](http://localhost:3000/demo) and [Reply](http://localhost:3000/reply) in Chrome. Ask “Did I have lunch today?”, choose **Share question**, then save a reply in the other view with a name and a time that has passed. Ask again to see the reply, who provided it, and when. The first build downloads an English speech model. Typing works if the speech service is still starting. The demo uses fictional data in its own local volume and needs no account, environment variables, or API key. Stop both services with `docker compose stop`.

### Environment variables

The Docker demo needs **no environment variables, `.env` file, or Supabase credentials**. Set the following only for the relevant development workflow.

| Workflow | Variables | Requirement |
| --- | --- | --- |
| Android toolchain | `JAVA_HOME`, `ANDROID_HOME` | Set these if Gradle cannot find JDK 17 or Android SDK Platform 36. Java can come from `PATH`, and the SDK path can come from `android/local.properties`. |
| Connected Android QA | `LIFEANCHOR_SUPABASE_URL`, `LIFEANCHOR_SUPABASE_PUBLISHABLE_KEY` | Required together for the connected QA build. Use the approved project URL and client publishable key. The phone-only debug build and QA builds with `-PlifeAnchorOfflineQa=true` can leave both unset. |
| Android development options | `LIFEANCHOR_INTERNAL_BACKEND`, `LIFEANCHOR_RECOVERY_CODES` | Optional and off by default. Set the first to `true` for isolated debug backend testing. Enable the second only after the hosted email recovery flow has been approved and verified. |
| Custom browser service | `DATA_DIR`, `SPEECH_URL` | Optional web process overrides. The checked-in Compose setup uses `/data` and `http://speech:8080`. |
| Browser regression tests | `LIFEANCHOR_TEST_PROJECT`, `LIFEANCHOR_TEST_ORIGIN`, `LIFEANCHOR_TEST_OVERRIDE`, `LIFEANCHOR_TEST_EVIDENCE` | Optional test-runner settings for the Compose project, browser URL, override file, and evidence directory. |

## Everyday use

| When you want to… | In LifeAnchor |
| --- | --- |
| Find your glasses or check who Maya is | Ask aloud or type a familiar phrase, such as “Glasses where?” or “Maya who?” |
| Remember where you left something | Open **Save a memory** on Home, speak or type the detail, and review it before saving. Remember also offers a detailed editor and previous locations. |
| Check lunch or an appointment | Open **My day** or ask “What do I need to do today?” You can record activities and appointments directly from My day. |
| Follow a familiar routine | Create steps in **Guide**, optionally record them in a familiar voice, and choose a daily reminder. Tap **Say a command** and say “Next” to advance directly when the command is clear. Uncertain matches can ask for confirmation. The pictured controls are always available. |
| Ask someone for help | Explicitly share an unanswered question and look for their attributed reply. |

Set up your answer language, regional preferences, and optional name. Try the tutorial or skip it and start using the app. English and Hindi speech availability depends on the Android device and its installed offline models and voices.

Open **Profile → Settings → Appearance** and choose **Light**, **Dark**, or **Use device settings**. The setting applies immediately and is saved on the device. The website and browser demo follow your device theme on first visit. Use the sun or moon button in the header to switch themes and save your preference.

### Approved Android development baseline

**1.3.3-ui-qa.1** (version code **13014**) passed the owner’s physical UI review. Dictation feedback and transcript review now sit beside the relevant input. Compact microphones cover memory details, activity titles, routine fields, and written family replies. Playback stays on the answer’s Listen control. Secondary actions have visible outlines, and destructive actions use a rose outline and fill. [Screen audit and QA evidence](docs/ANDROID_FINAL_UI_POLISH.md)

The gallery shows genuine emulator captures from the earlier 1.3.2 UI QA.3 baseline. Records and the invitation QR use fictional fixtures. [QA.3 visual and device verification](docs/ANDROID_VISUAL_IDENTITY.md)

<p>
  <a href="docs/screenshots/ui-qa-3/welcome.png"><img src="docs/screenshots/ui-qa-3/welcome.png" width="148" alt="Welcome with an illustration and a Get started action"></a>
  <a href="docs/screenshots/ui-qa-3/tutorial.png"><img src="docs/screenshots/ui-qa-3/tutorial.png" width="148" alt="Remember practice step with Next, Back and Skip tutorial controls"></a>
  <a href="docs/screenshots/ui-qa-3/home.png"><img src="docs/screenshots/ui-qa-3/home.png" width="148" alt="Home with a typed question field and a Save a memory action"></a>
</p>
<p>
  <a href="docs/screenshots/ui-qa-3/remember.png"><img src="docs/screenshots/ui-qa-3/remember.png" width="148" alt="Remember with Quick memory, Add a memory and a fictional saved detail"></a>
  <a href="docs/screenshots/ui-qa-3/activity.png"><img src="docs/screenshots/ui-qa-3/activity.png" width="148" alt="Activity form with matching calendar and clock buttons beside their fields"></a>
  <a href="docs/screenshots/ui-qa-3/guide.png"><img src="docs/screenshots/ui-qa-3/guide.png" width="148" alt="A fictional routine with controls to repeat a step, finish or pause"></a>
</p>
<p>
  <a href="docs/screenshots/ui-qa-3/invitation.png"><img src="docs/screenshots/ui-qa-3/invitation.png" width="148" alt="An invitation dialog with a fictional inviter, QR code and scan instructions"></a>
  <a href="docs/screenshots/ui-qa-3/settings-light.png"><img src="docs/screenshots/ui-qa-3/settings-light.png" width="148" alt="Light Settings with mint selection, dark outlines and offset card shadows"></a>
  <a href="docs/screenshots/ui-qa-3/settings-dark.png"><img src="docs/screenshots/ui-qa-3/settings-dark.png" width="148" alt="Dark Settings with a mint selection and outlined cards"></a>
</p>

## Personal and caregiver assistance

**On this phone.** Create and edit personal memories, activities, routines, recordings, and reminders without an account or passcode. An optional **Profile → Family space on this phone** lets a trusted helper use a PIN or password to manage caregiver-authored records. Personal records say “Recorded by you,” while caregiver records show the helper’s name.

**Across two phones.** Open **Profile → Family sharing** to create an account or log in. Start a family and display an invitation QR. On the second phone, scan the QR or enter the code, sign in with a separate account, then review and accept the invitation. A shared question is sent only after the person explicitly chooses **Share question**. On the other phone, open **Shared questions** and reply. The answer identifies the trusted person and the time of their reply. [Pairing and privacy details](docs/backend.md)

## How it works

Android’s offline recognizer turns speech into text when an installed model supports it. Kotlin interprets supported requests about people, objects, activities, appointments and routines, then searches the saved records. Ambiguous results can prompt a choice. Unknown, expired or conflicting records are handled as uncertainty. Android can read the displayed answer aloud with a compatible offline voice.

```mermaid
flowchart LR
    Person["Speak or type"] --> UI["Native Android · Kotlin"]
    Speech["Android offline speech and text-to-speech"] <--> UI
    UI --> Intent["Interpret question or review draft"]
    Intent --> Records["Retrieve local records"]
    Records <--> DB[("Private SQLite")]
    Records --> UI
    UI --> Audio["Private routine recordings"]
    UI --> Alarms["Android reminders"]
    UI -->|Explicit question sharing| Auth["Supabase Auth"]
    Auth --> Home[("Household-scoped PostgreSQL")]
    Home -->|Attributed reply| UI
    Browser["Docker browser demo"] --> Demo["Node.js · whisper.cpp · separate local data"]
```

Personal memories, activities, routines, and their audio stay in private application storage. The phone profile and connected accounts use separate local spaces. Supabase membership and row-level policies restrict shared questions and replies to the household. [Android storage and build](docs/android.md) · [Connected data model](docs/backend.md)

## Android downloads

| Channel | Install or review |
| --- | --- |
| Stable · v1.3.2 | [APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.2/LifeAnchor-1.3.2.apk) · [SHA-256](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.2/LifeAnchor-1.3.2.apk.sha256) · [Release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.2) |
| Earlier stable · v1.3.0 | [APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0/LifeAnchor-1.3.0.apk) · [SHA-256](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0/LifeAnchor-1.3.0.apk.sha256) · [Release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.0) |
| Earlier stable · v1.2.5 | [Release notes and downloads](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.2.5) |
| Public testing · v1.3.0 RC 3 | [QA APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0-rc.3/LifeAnchor-1.3.0-rc.3-qa.apk) · [Testing notes and checksum](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.0-rc.3) |

The approved **1.3.3-ui-qa.1** APK is an internal build that installs separately from the stable app. Use fictional records when testing. [Public product website](https://life-anchor.onrender.com/)

## Development and verification

- **Android** takes JDK 17 and Android SDK Platform 36. From `android/`, run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Use `gradlew.bat` on Windows. Connected QA builds require the project's approved publishable client settings. [Build and install](docs/android.md)
- **Browser and database** checks cover the local demo with synthetic audio and household access rules against disposable PostgreSQL. [Commands and observed results](docs/QA_REPORT.md)
- **Device testing** records the owner’s QA.1 physical UI approval separately from the emulator tests, including a QA.3-to-QA.1 upgrade with synthetic records and 200% text checks. [QA.1 verification](docs/ANDROID_FINAL_UI_POLISH.md) · [Physical QA history](docs/PHYSICAL_QA_RC4.md)
- **Known limitations.** Android 12 or later and compatible installed models are required for on-device recognition. Automatic language switching and interim transcripts vary by device. Saved text keeps its original language. Android can delay reminders. Physical upgrade with the stable signer, live-account migration, two-phone camera scanning and attributed replies after reconnect, extended Hindi recognition, physical TalkBack, and reminders after reboot remain pending. [Release checklist](docs/RELEASE_READINESS.md)

## Plans and submission

**LifeAnchor Free** includes essential local help, reminders, and basic family sharing. **Family Plus** is proposed at ₹149/month for additional caregivers, optional backup, and broader family tools. Purchases are unavailable. [Plans](https://life-anchor.onrender.com/plans.html)

**Honey Potato — Samanyu Pattanayak and Ryan Fernandes.**

The team built LifeAnchor for India Runs on Voice, a Scaler × Wispr Flow hackathon. The Android app uses the device’s speech service, and the browser demo uses whisper.cpp. The team’s Wispr Flow development evidence is pending. [Organizer dashboard](https://hackos.scaler.com/wispr/dashboard.html)

[MIT License](LICENSE)
