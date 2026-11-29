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

In LifeAnchor 1.3.0, open **Profile → Settings → Appearance** and choose **Light**, **Dark**, or **Use device settings**. The setting applies immediately and is saved on the device. The website and browser demo follow your device theme on first visit. Use the sun or moon button in the header to switch themes and save your preference.

### Android screens

<p>
  <a href="site/screenshots/rc4-welcome.webp"><img src="site/screenshots/rc4-welcome.webp" width="148" alt="Welcome screen with Get started and log in options"></a>
  <a href="site/screenshots/rc4-tutorial.webp"><img src="site/screenshots/rc4-tutorial.webp" width="148" alt="Interactive tutorial with an option to skip"></a>
  <a href="site/screenshots/rc4-phone-quick-memory.webp"><img src="site/screenshots/rc4-phone-quick-memory.webp" width="148" alt="Quick memory with typing and speaking actions near the top"></a>
</p>
<p>
  <a href="site/screenshots/rc4-remember.webp"><img src="site/screenshots/rc4-remember.webp" width="148" alt="Remember with Quick memory, Add a memory and personal attribution"></a>
  <a href="site/screenshots/rc4-phone-routine.webp"><img src="site/screenshots/rc4-phone-routine.webp" width="148" alt="Guide with a fictional step and controls to repeat, advance or pause"></a>
  <a href="site/screenshots/family-invitation-review.webp"><img src="site/screenshots/family-invitation-review.webp" width="148" alt="A trusted person reviews an invitation, its sender and expiry"></a>
</p>

The gallery uses genuine Android captures with fictional data. The invitation example comes from the earlier disposable connected-account walkthrough. [Spoken appointment draft from the OnePlus test](site/screenshots/rc4-phone-appointment.webp)

<p>
  <a href="site/screenshots/rc4-dark-home.webp"><img src="site/screenshots/rc4-dark-home.webp" width="148" alt="Dark-mode Home with a yellow Ask aloud button and green navigation selection"></a>
  <a href="site/screenshots/rc4-dark-routine.webp"><img src="site/screenshots/rc4-dark-routine.webp" width="148" alt="Dark-mode Guide retaining the paused second step of a fictional routine"></a>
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
| Stable · v1.3.0 | [APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0/LifeAnchor-1.3.0.apk) · [SHA-256](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0/LifeAnchor-1.3.0.apk.sha256) · [Release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.0) |
| Earlier stable · v1.2.5 | [Release notes and downloads](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.2.5) |
| Public testing · v1.3.0 RC 3 | [QA APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0-rc.3/LifeAnchor-1.3.0-rc.3-qa.apk) · [Testing notes and checksum](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.0-rc.3) |

For the public testing build, use fictional records. The QA package installs separately from the stable app. [Public product website](https://life-anchor.onrender.com/)

## Development and verification

- **Android** takes JDK 17 and Android SDK Platform 36. From `android/`, run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. Use `gradlew.bat` on Windows. Connected QA builds require the project's approved publishable client settings. [Build and install](docs/android.md)
- **Browser and database** checks cover the local demo with synthetic audio and household access rules against disposable PostgreSQL. [Commands and observed results](docs/QA_REPORT.md)
- **Device testing** records emulator results separately from owner-confirmed speech and playback on the OnePlus. [Physical QA](docs/PHYSICAL_QA_RC4.md) · [Accessibility audit](docs/ACCESSIBILITY_AUDIT.md)
- **Known limitations.** Android 12 or later and compatible installed models are required for on-device recognition. Automatic language switching and interim transcripts vary by device. Saved text keeps its original language. Android can delay reminders. Physical upgrade, live-account migration, two-phone physical pairing, extended Hindi recognition, physical TalkBack, and reminder behavior after reboot remain pending. [Release checklist](docs/RELEASE_READINESS.md)

## Plans and submission

**LifeAnchor Free** includes essential local help, reminders, and basic family sharing. **Family Plus** is proposed at ₹149/month for additional caregivers, optional backup, and broader family tools. Purchases are unavailable. [Plans](https://life-anchor.onrender.com/plans.html)

**Honey Potato — Samanyu Pattanayak and Ryan Fernandes.**

The team built LifeAnchor for India Runs on Voice, a Scaler × Wispr Flow hackathon. The Android app uses the device’s speech service, and the browser demo uses whisper.cpp. The team’s Wispr Flow development evidence is pending. [Organizer dashboard](https://hackos.scaler.com/wispr/dashboard.html)

[MIT License](LICENSE)
