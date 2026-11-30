<img src="site/favicon.svg" width="56" height="56" alt="LifeAnchor anchor logo">

# LifeAnchor

**Answers from records. Not guesses.**

“Did I have lunch today?” LifeAnchor checks what was saved and shows who recorded it and when. If a reliable record is missing, you can keep the question private or ask someone you trust.

LifeAnchor is a voice-first, local-first Android companion for people experiencing everyday memory difficulties or early-stage dementia. Use it to remember details, check your day, and follow familiar routines on your own phone.

[Official website](https://life-anchor.onrender.com/) · [Stable Android APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.3/LifeAnchor-1.3.3.apk) · [GitHub Releases](https://github.com/SammyRyuga/LifeAnchor/releases) · [Run locally with Docker](#quick-start-for-judges)

[Product screens](#product-showcase) · [Demo walkthrough](#five-step-demo) · [Architecture](#architecture) · [Configuration](#environment-variables-and-api-keys) · [Engineering evidence](#engineering-evidence)

## Product showcase

These are genuine Android emulator screenshots from the approved **1.3.3-ui-qa.1** build (13014). They use fictional records, a test invitation QR, and a controlled transcript example. [Android QA evidence](docs/ANDROID_FINAL_UI_POLISH.md)

<p align="center">
  <a href="docs/screenshots/ui-qa-1/home.webp"><img src="docs/screenshots/ui-qa-1/home.webp" width="148" alt="Home with a question field, example questions and a Save a memory action"></a>
  <a href="docs/screenshots/ui-qa-1/remember.webp"><img src="docs/screenshots/ui-qa-1/remember.webp" width="148" alt="Remember with a creation button, search and the saved location of fictional glasses attributed to a trusted person"></a>
  <a href="docs/screenshots/ui-qa-1/my-day.webp"><img src="docs/screenshots/ui-qa-1/my-day.webp" width="148" alt="My day with a calendar and a fictional activity"></a>
  <a href="docs/screenshots/ui-qa-1/guide.webp"><img src="docs/screenshots/ui-qa-1/guide.webp" width="148" alt="Guide with a saved fictional routine and an action to create another"></a>
  <br><sub>Home · Remember · My day · Guide</sub>
</p>
<p align="center">
  <a href="docs/screenshots/ui-qa-1/transcript-review.webp"><img src="docs/screenshots/ui-qa-1/transcript-review.webp" width="148" alt="Activity transcript review offering manual entry when the words do not form an activity draft"></a>
  <a href="docs/screenshots/ui-qa-1/family-invitation.webp"><img src="docs/screenshots/ui-qa-1/family-invitation.webp" width="148" alt="Family invitation with fictional inviter Alex and a test QR code"></a>
  <a href="docs/screenshots/ui-qa-1/dark-mode.webp"><img src="docs/screenshots/ui-qa-1/dark-mode.webp" width="148" alt="Settings in dark mode with the Dark appearance option selected"></a>
  <br><sub>Transcript review · Family invitation · Dark appearance</sub>
</p>

## Quick start for judges

Install Docker Desktop or Docker Engine with the Compose plugin. Run these commands in a terminal.

```sh
git clone https://github.com/SammyRyuga/LifeAnchor.git
cd LifeAnchor
docker compose up
```

| Open in Chrome | View |
| --- | --- |
| [http://localhost:3000/](http://localhost:3000/) | Product website |
| [http://localhost:3000/demo](http://localhost:3000/demo) | Ask a question |
| [http://localhost:3000/reply](http://localhost:3000/reply) | Reply as a trusted person |

The default workflow **requires no account, Android phone, environment variables, API keys, or Supabase credentials**. Compose builds both services, initializes the local data volume and downloads the English speech model during the first build. There are no separate database or speech model setup commands. That build needs internet access for images, dependencies and the model. Audio processing runs locally after setup.

The browser demo focuses on an English-language lunch question and reply. The Android app provides the broader experience with memories, activities, appointments, routines and optional connected Family sharing. Press Ctrl+C to stop the foreground demo. Saved demo data persists in its named volume.

### Five-step demo

1. Open [Ask](http://localhost:3000/demo) with an empty demo record for today.
2. Select **Ask aloud**, allow microphone access, say **“Did I have lunch today?”**, and select **Finish speaking**. **Type instead** accepts the same question.
3. LifeAnchor transcribes the speech locally, checks the saved lunch record, and explains that it has no record. It reads the result aloud when **Speak replies automatically** is enabled.
4. Choose **Share question**. Open [Reply](http://localhost:3000/reply), enter a fictional name such as **Alex**, choose a lunch time that has already passed in India time, and select **Save reply**. Choose **No, thanks** on Ask to keep the question private. On Reply, use **I can’t confirm** when you cannot verify lunch.
5. Return to Ask and repeat the question. The saved answer identifies who replied and when. A reply that could not confirm lunch remains uncertain. **Listen again** plays the answer on demand.

### Troubleshooting

| If this happens | What to check |
| --- | --- |
| Port 3000 is occupied | Stop the process using port 3000, then run the same startup command. |
| The first build takes time | Keep Docker connected while it fetches images, build tools and the speech model. |
| Chrome blocks microphone access | Allow the microphone for `localhost:3000` in site settings or choose **Type instead**. |
| Voice is still unavailable | Use typing while the speech service loads. Check its output with `docker compose logs speech`. |
| The page or images look stale | Rebuild from the current checkout with `docker compose up --build`. |

## Android features

| Area | What you can do |
| --- | --- |
| **Remember** | Save memories by voice or typing, find people, places and objects, update locations, and see earlier locations and who recorded a detail. |
| **My day** | Record activities and appointments, browse the calendar, and review dictated details before saving. |
| **Guide** | Follow routines one step at a time, record familiar-voice instructions, schedule reminders, and resume your progress. |
| **Family sharing** | Use a separate account on each phone. Scan a QR invitation or enter its code, review who invited you, and choose which questions to share. Replies show who answered and when. |

Personal records and routines work on the phone without an account. A trusted caregiver can manage caregiver-authored records in protected **Family space**. A guided tour introduces the app, and **Profile → Settings** lets you replay it or choose Light, Dark or device appearance.

English and Hindi recognition and spoken answers depend on the phone’s installed offline models and voices. Typing remains available. The approved QA build places microphones beside individual memory, activity, routine and reply fields, with transcripts to review before applying them. [Android feature and build details](docs/android.md) · [Approved UI changes](docs/ANDROID_FINAL_UI_POLISH.md)

## Architecture

### Android

```mermaid
flowchart TD
    speech["Spoken question"] --> asr["Android on-device speech recognizer"]
    asr --> intent["Kotlin intent interpretation"]
    typed["Typed question"] --> intent
    intent --> lookup["Look up saved information"]
    lookup <-->|"Phone or account space"| db[("Private SQLite records")]
    lookup --> answer["Sourced answer or explicit uncertainty"]
    answer --> tts["Android offline text-to-speech"]
    answer -->|"User chooses Share question"| auth["Supabase Auth"]
    auth --> pg[("Household-scoped PostgreSQL")]
    pg -->|"Trusted person's attributed reply"| answer
```

### Docker demo

```mermaid
flowchart TD
    browser["Browser · Ask and Reply"] --> web["Node.js web container"]
    web -->|"Recorded audio"| ffmpeg["FFmpeg · normalize audio"]
    ffmpeg --> whisper["whisper.cpp · local English transcription"]
    whisper -->|"Transcript"| handler["Structured lunch question and reply handling"]
    web -->|"Typed question or reply"| handler
    handler <-->|"Request, reply and attribution"| volume[("Persistent local JSON volume")]
    handler -->|"Answer text and source"| browser
    handler --> espeak["eSpeak NG · synthesize answer"]
    espeak -->|"WAV playback"| browser
```

Docker records stay in the demo's local volume. Android records stay in the app’s local spaces. The two experiences use separate stores. [Android internals](docs/android.md) · [Connected sharing and SQL](docs/backend.md)

## Environment variables and API keys

The default Compose workflow uses the services and volume in [docker-compose.yml](docker-compose.yml) and needs no `.env` file. The [committed .env.example](.env.example) is a reference for optional workflows. Set Android variables in the shell that runs Gradle. For a custom Node launch, pass service overrides to the Node process. Copying the example to `.env` does not inject variables into the checked-in services.

| Workflow | Variable | Purpose and default |
| --- | --- | --- |
| Default Docker demo | None | Compose starts the web and speech containers and creates the local volume. |
| Android toolchain | `JAVA_HOME` | JDK 17 location when Java cannot be found through the normal toolchain setup. |
| Android toolchain | `ANDROID_HOME` | Android SDK location when Gradle cannot resolve it. Install Platform 36. A local `android/local.properties` can supply the path instead. |
| Connected Android | `LIFEANCHOR_SUPABASE_URL` | Approved hosted project URL. Unset by default. Set it together with the publishable key for connected builds. |
| Connected Android | `LIFEANCHOR_SUPABASE_PUBLISHABLE_KEY` | Client publishable key for that project. Unset by default. Never supply a service-role or secret key. |
| Android development | `LIFEANCHOR_INTERNAL_BACKEND` | Optional debug-only loopback backend and configuration fields. Defaults to `false`. |
| Android development | `LIFEANCHOR_RECOVERY_CODES` | Optional email-code recovery. Defaults to `false`. Enable it only after the hosted recovery flow is verified. |
| Custom browser service | `DATA_DIR` | Optional directory for the local JSON store. Defaults to `/data`, backed by the Compose volume. |
| Custom browser service | `SPEECH_URL` | Optional address for the local transcription server. Defaults to `http://speech:8080`. |
| Browser tests | `LIFEANCHOR_TEST_PROJECT` | Compose project controlled by the full browser regression. Defaults to `lifeanchor-check`. |
| Browser tests | `LIFEANCHOR_TEST_ORIGIN` | Local browser-test URL. Defaults to `http://localhost:3000`. |
| Browser tests | `LIFEANCHOR_TEST_OVERRIDE` | Optional additional Compose YAML for an isolated test run. Unset by default. |
| Browser tests | `LIFEANCHOR_TEST_EVIDENCE` | Optional existing directory for browser captures. Unset by default, so captures are skipped. |

Public connected QA requires the URL and publishable key. A phone-only debug build can omit them, and a separate offline QA build uses the Gradle option `-PlifeAnchorOfflineQa=true`. [Build and test commands](docs/android.md)

## Technical stack

| Dependency | Role | Availability, cost and fallback |
| --- | --- | --- |
| Kotlin and native Android | UI, interpretation, local access and reminder scheduling | Android 8+ for the app. The browser demo covers the lunch workflow without a phone. |
| SQLite | On-device memories, activities and routines | Uses private device storage. Phone-only assistance works offline. |
| Android speech and text-to-speech | On-device recognition and spoken answers | Recognition needs Android 12+ and compatible installed models. Offline voices vary by device. Type questions and read replies when voice is unavailable. |
| Node.js 22 | Serves the browser demo and applies the lunch and consent rules | Runs in the Compose web container using its own local volume. It needs no remote API for typed questions. |
| whisper.cpp v1.7.6 and `base.en` | Local English transcription for the demo | The first build downloads the model. Local CPU capacity affects response time. Use typing while speech is unavailable. |
| FFmpeg | Converts browser recordings to the audio format used by whisper.cpp | Installed in the web image. Typing remains available if audio conversion fails. |
| eSpeak NG | Synthesizes browser replies locally | Installed in the web image. Answers remain readable if playback fails. |
| Supabase Auth and PostgreSQL | Optional sign-in and household-scoped sharing | Connected use needs a reachable configured service. Hosting limits and costs depend on the provider and plan. Phone-only tools remain available. |
| Docker Compose | Builds and starts the browser services and local volume | Requires a local Docker installation and initial downloads. The Android app runs independently. |
| Render static hosting | Hosts the public product pages | The hosted site’s availability and limits follow its service configuration. The same product pages are available in the local Compose app. |

Personal answers use saved records and local interpretation. They require no metered generative AI API. Local execution still uses device or computer resources.

## Privacy, reliability and safety

- Personal memories, activities, routines and recordings remain in private app storage. Connected accounts use separate local spaces.
- A family question leaves the phone only after **Share question**. Supabase Auth, household membership and PostgreSQL row-level security restrict connected access.
- Invitations work once, expire after 24 hours and can be replaced by creating a new one.
- Answers show their source. Missing, stale or contradictory records remain uncertain. LifeAnchor supplies no generated personal facts.
- The documented hosted flow allows sign-up without proving inbox ownership. Email-code recovery is off by default while the hosted mail flow is verified. [Authentication and privacy details](docs/backend.md)

LifeAnchor is an assistive prototype for everyday use. Its scope excludes diagnosis, medical-device use and emergency monitoring.

## Engineering evidence

| Check | Verified result |
| --- | --- |
| Android JVM and browser domain logic | 39 Android JVM tests and four Node domain tests passed. |
| Final Android UI | Six targeted tests passed. The emulator covered 21 viewport configurations, including 200% text and keyboard checks. Lint reported zero errors and 87 warnings. |
| QA upgrade | The signed QA.1 update over QA.3 retained a fictional memory, appointment and routine progress. |
| Physical review | The owner approved the QA.1 UI on a physical phone. Earlier OnePlus speech and reminder observations are documented separately. |
| Docker Compose | The browser regression passed local transcription using synthetic audio, playback, consent, reply attribution and persistence after restart. |
| Connected data controls | Disposable PostgreSQL tests passed household isolation, consent, invitation and pairing assertions. |

[Final Android UI QA](docs/ANDROID_FINAL_UI_POLISH.md) · [Browser and SQL evidence with commands](docs/QA_REPORT.md) · [Physical QA history](docs/PHYSICAL_QA_RC4.md) · [Release readiness](docs/RELEASE_READINESS.md)

Live two-phone QR pairing and reply testing, stable physical upgrade and live-account migration, broader Hindi recognition, TalkBack, reminder delivery after reboot, and clinical user testing remain pending. The emulator transcript tests exercised controlled input. The browser regression used prerecorded synthetic audio through Chrome’s test microphone.

## Android download and installation

**Latest stable v1.3.3** · version code 8 · Android 8 (API 26) or later.

[Download the APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.3/LifeAnchor-1.3.3.apk) · [SHA-256 file](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.3/LifeAnchor-1.3.3.apk.sha256) · [Release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.3) · [Earlier releases](https://github.com/SammyRyuga/LifeAnchor/releases)

Save the APK and checksum file together. Verify the download before opening the APK on your phone.

**Windows PowerShell**

```powershell
$apk = 'LifeAnchor-1.3.3.apk'
$expected = ((Get-Content "$apk.sha256" -TotalCount 1) -split '\s+')[0]
if ((Get-FileHash $apk -Algorithm SHA256).Hash -ne $expected) { throw 'Checksum mismatch' }
'SHA-256 verified'
```

**macOS or Linux**

```sh
shasum -a 256 -c LifeAnchor-1.3.3.apk.sha256    # macOS
sha256sum -c LifeAnchor-1.3.3.apk.sha256       # Linux
```

Open the APK on your phone and follow Android’s installer prompts. To upgrade from v1.3.2, leave the existing stable app installed and choose **Update** when prompted. The v1.3.3 release notes report that an in-place emulator upgrade from v1.3.2 preserved test records and started successfully offline. QA.1 installs as a separate internal package. [Previous v1.3.2 release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.2) · [Website release handoff](docs/WEB_RELEASE_HANDOFF.md)

## Pilot and roadmap

In 2021, about 57 million people worldwide lived with dementia. A nationwide Indian study estimated that 7.4% of adults aged 60 and older lived with dementia, or about 8.8 million people. These figures describe prevalence. [WHO dementia fact sheet](https://www.who.int/news-room/fact-sheets/detail/dementia) · [India prevalence study](https://iipsindia.ac.in/sites/default/files/66_AlzheimerPrevalence_of_dementia_in_India.pdf)

The proposed rollout starts with a small, consent-based usability pilot in India with people experiencing memory difficulties and trusted caregivers. It would test independent setup, finding a record, using the typing fallback and making an informed sharing decision. Broader rollout would follow physical accessibility and two-phone checks.

**LifeAnchor Free** provides essential local assistance and basic family sharing. **Family Plus** is proposed at ₹149/month for features such as additional caregivers and optional backups. It is planned and unavailable for purchase. [Plans](https://life-anchor.onrender.com/plans.html)

## Wispr Flow

Wispr Flow is the hackathon’s development dictation tool. The team is still gathering verified evidence of its use during development and documentation. Android uses the phone’s speech service at runtime, and the browser demo uses local whisper.cpp. [India Runs on Voice](https://hackos.scaler.com/wispr/)

## Repository structure

```text
LifeAnchor/
├── android/            Native Android app and Android tests
├── app/                Node.js demo and browser interfaces
├── site/               Static product website
├── supabase/           Household SQL, migrations and rollback
├── docs/               Architecture, QA, release handoff and screenshots
├── test/               Node, browser and PostgreSQL checks
├── .env.example        Optional configuration reference
├── docker-compose.yml  Local web and speech services
└── Dockerfile          Web and speech container builds
```

## Team and license

**Team Honey Potato** · Samanyu Pattanayak and Ryan Fernandes

**India Runs on Voice** · Scaler × Wispr Flow · Everyday Access for All

[MIT License](LICENSE) · [Third-party notices](docs/THIRD_PARTY_NOTICES.md)
