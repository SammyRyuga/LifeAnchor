# LifeAnchor

**A voice-first Android companion for the everyday details that are easy to forget.**

LifeAnchor helps people living with early-stage dementia or other memory difficulties find saved information, check their day, and follow familiar routines. A trusted person can help set up the phone or answer a question the user chooses to share. Answers show who saved or reported the information and when. When a record is missing, LifeAnchor says so.

![Stable Android release v1.2.5](https://img.shields.io/badge/stable-v1.2.5-486941) ![Android 8 and later](https://img.shields.io/badge/Android-8%2B-48714c) ![Kotlin](https://img.shields.io/badge/Android-Kotlin-6651a2) [![MIT license](https://img.shields.io/badge/license-MIT-455c71)](LICENSE)

| Channel | Where to find it |
| --- | --- |
| Stable · v1.2.5 | [Android APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.2.5/LifeAnchor-1.2.5.apk) · [Release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.2.5) |
| Testing · v1.3.0-rc.3 | [RC 3 testing APK](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.3.0-rc.3/LifeAnchor-1.3.0-rc.3-qa.apk) · [Testing notes and checksum](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.0-rc.3). A separate installation for fictional data. |
| Development | RC 4 local review candidate · [Changelog](CHANGELOG.md) · [Public RC 3 website](https://life-anchor.onrender.com/) |

## Everyday assistance

- **Welcome and practice.** Choose your answer language and regional preferences, try the interactive tutorial, then add a name if you like. You can skip or replay the tutorial without changing saved records.
- **Home and Remember.** Ask “Maya who?” or “Glasses where?” by voice or typing and choose **Listen** to hear the response. **Save a memory** on Home opens Quick memory. Remember offers both **Quick memory** and **Add a memory**, including categories, alternative names and optional expiry in the detailed editor. You can update your own records by speaking or typing. Location updates keep the previous location in history.
- **My day and Guide.** From My day, choose **Record an activity** to add a completed activity or appointment. Use **Create routine** in Guide to write steps, optionally record them in a familiar voice, and set a daily reminder.
- **Family space on this phone.** An optional PIN or password protects caregiver-authored records and shared requests. Personal records show “Recorded by you” or “Saved by you.” Caregiver records show the helper’s name.
- **Regional preferences.** Choose a date format, time zone, and 12- or 24-hour clock. Connected Family sharing uses the India household date.
- **Offline access.** The phone profile supports everyday assistance without an account, a family passcode, or internet access. Installed offline speech models and voices determine which spoken features are available.

### RC 4 preview images

<p>
  <a href="site/screenshots/rc4-welcome.webp"><img src="site/screenshots/rc4-welcome.webp" width="138" alt="LifeAnchor welcome and first-run setup"></a>
  <a href="site/screenshots/rc4-answer-language.webp"><img src="site/screenshots/rc4-answer-language.webp" width="138" alt="Choose English or Hindi and open Region and time settings"></a>
  <a href="site/screenshots/rc4-tutorial.webp"><img src="site/screenshots/rc4-tutorial.webp" width="138" alt="The tutorial offers practice questions and routines, with a choice to skip"></a>
  <a href="site/screenshots/rc4-optional-name.webp"><img src="site/screenshots/rc4-optional-name.webp" width="138" alt="Optional name screen after the tutorial, with an Open LifeAnchor button"></a>
</p>
<p>
  <a href="site/screenshots/rc4-home.webp"><img src="site/screenshots/rc4-home.webp" width="138" alt="LifeAnchor Home with a Save a memory shortcut"></a>
  <a href="site/screenshots/rc4-quick-memory.webp"><img src="site/screenshots/rc4-quick-memory.webp" width="138" alt="Quick memory entry showing two editable prompts"></a>
  <a href="site/screenshots/rc4-remember.webp"><img src="site/screenshots/rc4-remember.webp" width="138" alt="Remember showing Quick memory and Add a memory above personal records"></a>
  <a href="site/screenshots/rc4-update-location.webp"><img src="site/screenshots/rc4-update-location.webp" width="138" alt="Review the previous and proposed object locations before saving"></a>
</p>
<p>
  <a href="site/screenshots/rc4-guide.webp"><img src="site/screenshots/rc4-guide.webp" width="138" alt="Guide step with labeled icons for repeat, next, and pause"></a>
  <a href="site/screenshots/rc4-region.webp"><img src="site/screenshots/rc4-region.webp" width="138" alt="Date and clock format choices in Region and time"></a>
  <a href="site/screenshots/rc4-natural-query.webp"><img src="site/screenshots/rc4-natural-query.webp" width="138" alt="A typed Glasses where question returns the last recorded location"></a>
  <a href="site/screenshots/rc4-voice-memory-draft.webp"><img src="site/screenshots/rc4-voice-memory-draft.webp" width="138" alt="A reviewed fictional speech transcript and editable proposed memory"></a>
  <a href="site/screenshots/rc4-agenda.webp"><img src="site/screenshots/rc4-agenda.webp" width="138" alt="My day shows a fictional appointment at 4 PM"></a>
</p>

### RC 3 reference images

<p>
  <a href="site/screenshots/welcome.webp"><img src="site/screenshots/welcome.webp" width="138" alt="Welcome screen introduces memories, the day, and routines before setup"></a>
  <a href="site/screenshots/practice.webp"><img src="site/screenshots/practice.webp" width="138" alt="Practice question with a fictional answer and Listen again"></a>
  <a href="site/screenshots/home.webp"><img src="site/screenshots/home.webp" width="138" alt="Home with Type instead, suggested questions, and four main tabs"></a>
  <a href="site/screenshots/voice.webp"><img src="site/screenshots/voice.webp" width="138" alt="A routine step being recorded, with separate finish and cancel controls"></a>
  <a href="site/screenshots/remember.webp"><img src="site/screenshots/remember.webp" width="138" alt="Remember with a saved memory about glasses on the hallway shelf"></a>
</p>
<p>
  <a href="site/screenshots/my-day.webp"><img src="site/screenshots/my-day.webp" width="138" alt="My day with a fictional morning walk"></a>
  <a href="site/screenshots/guide.webp"><img src="site/screenshots/guide.webp" width="138" alt="Guide with a two-step Get ready routine"></a>
  <a href="site/screenshots/account.webp"><img src="site/screenshots/account.webp" width="138" alt="Create account form with email and password fields"></a>
  <a href="site/screenshots/family-qr.webp"><img src="site/screenshots/family-qr.webp" width="138" alt="Family sharing shows the one-time invitation QR from a disposable test family"></a>
  <a href="site/screenshots/family-reply.webp"><img src="site/screenshots/family-reply.webp" width="138" alt="A saved family reply shows the answer, who reported it, and when"></a>
</p>
<p>
  <a href="site/screenshots/family-invitation-review.webp"><img src="site/screenshots/family-invitation-review.webp" width="138" alt="Before joining, the trusted person reviews the inviter, role, and expiry"></a>
  <a href="site/screenshots/plans.webp"><img src="site/screenshots/plans.webp" width="138" alt="Plans and Subscription showing the free plan and its included features"></a>
  <a href="site/screenshots/family-plus.webp"><img src="site/screenshots/family-plus.webp" width="138" alt="Family Plus lists planned features and says it is unavailable for purchase"></a>
</p>

Captured on Android 16 with fictional records. The connected walkthrough used a disposable backend and a redeemed invitation.

## Connect with someone you trust

1. On the main phone, open **Profile → Family sharing → Create account** or **Log in**. Use your email and password. Follow the confirmation email if prompted.
2. Choose **I use LifeAnchor → Start a family**, enter the name your trusted person will see, then choose **Invite someone you trust** to show a QR code.
3. On the other phone, open **Profile → Family sharing → Scan a family invitation** or **Enter an invitation code**. Create a separate account or log in when prompted.
4. Check who sent the invitation, the trusted-person role, and the expiry. Choose **Join family** to confirm. Invitations work once and expire after 24 hours.
5. On the main phone, ask a question without a saved answer and explicitly choose **Share question**. The trusted person replies from **Shared questions**. Ask again on the main phone to see the reply with the person’s name and timestamp.

**Privacy.** SQLite holds memories, activities, and routines on each phone. Routine recordings stay in private app files, and Android processes speech on-device. Family sharing sends the questions you choose to share and their replies to the connected service. Supabase membership and row-level policies limit access to the household. Android Keystore protects the signed-in session. Signing out returns to the separate phone profile. [Backend and storage details](docs/backend.md)

## Plans

**LifeAnchor Free · ₹0** includes personal memories, voice and typed questions, a daily timeline, guided routines, basic family sharing, accessibility features, and essential reminders.

**LifeAnchor Family Plus · proposed ₹149/month** is a planned option for multiple trusted caregivers, optional secure backups, expanded family synchronization, extended care summaries, and additional family administration. Family Plus is unavailable for purchase. Essential assistance stays free.

## Run locally

With Docker running, clone the repository and run from its root.

```sh
git clone https://github.com/SammyRyuga/LifeAnchor.git
cd LifeAnchor
docker compose up --build
```

Open the [Ask view](http://localhost:3000/demo) and the [reply view](http://localhost:3000/reply) in Chrome. Ask “Did I have lunch today?”, choose **Share question**, save a reply with a name and a time that has passed, then ask again. The first run downloads a public English speech model. Typing works while it loads. The demo uses its own Docker volume and needs no credentials. Run `docker compose stop` to stop it.

## Build, test and review

- **Android** uses Kotlin, Android SDK 36, SQLite, Android’s on-device speech and text-to-speech, and ZXing for QR. Build with JDK 17 and the Gradle wrapper. Configure the approved client endpoint and publishable key for a connected QA build. [Android development instructions](docs/android.md)
- **Connected sharing** uses Supabase Auth and PostgreSQL with row-level access rules. **Browser demo** uses Node.js, Docker Compose, whisper.cpp, and local speech synthesis. **Product website** uses static HTML, CSS, and JavaScript. [Backend setup](docs/backend.md)
- **Verification** covers Android local assistance and release coexistence, browser voice and sharing with synthetic audio, and disposable PostgreSQL household isolation and invitation rules. See the recorded results and commands. [QA report](docs/QA_REPORT.md) · [Release readiness](docs/RELEASE_READINESS.md)
- **Known limits.** Android 8 or later supports the app. On-device recognition requires Android 12 or later and a compatible English or Hindi model. Automatic switching and interim text depend on the speech service. Spoken replies require a compatible installed offline voice. Saved text retains its original language. Android can delay reminders. Verify physical speech, TalkBack, and device unlock on the target phone. [Android speech API](https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_PARTIAL_RESULTS)

Built by **Team Honey Potato**. [MIT License](LICENSE)
