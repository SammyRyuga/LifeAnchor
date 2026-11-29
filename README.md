# Life Anchor

![An anchor beside three steps showing a spoken question, a choice to share, and a reply with a source and timestamp.](docs/readme-flow.svg)

A voice-first companion for everyday memories and routines. When Life Anchor has no lunch record, it says so and asks if you want to share the question. A saved reply shows who recorded it and when.

[**Download Android 1.2.5**](https://github.com/SammyRyuga/LifeAnchor/releases/download/v1.2.5/LifeAnchor-1.2.5.apk) · [Run the browser demo](#run-locally) · [Product website](https://life-anchor.onrender.com/) · [Changelog](CHANGELOG.md)

## Run locally

Start Docker, then run this from the Life Anchor checkout.

```sh
docker compose up
```

Open the [Ask view](http://localhost:3000/demo) in Chrome. The [local product page](http://localhost:3000) also links to both demo views.

The first run builds the containers and downloads a public English speech model. You can use the page and type questions while the model loads. **Ask aloud** enables when voice is ready. Local voice runs without an `.env` file, credentials, or cloud speech services.

> [!TIP]
> A first run starts with an empty workspace. To start fresh again, stop the current containers with `docker compose stop`, then run `docker compose -p lifeanchor-judge up` with an unused project name. Each Compose project has its own data volume.

## Try the lunch flow

1. In the Ask tab, choose **Open reply view** to open the second tab.
2. Choose **Ask aloud**, say “Did I have lunch today?”, and choose **Finish speaking**. Allow microphone access if prompted.
3. When Life Anchor says it has no lunch record, choose **Share question** to send it to the reply view. Choose **No, thanks** to keep it private.
4. In the reply tab, enter a name and a lunch time that has already passed, then choose **Save reply**. Use **I can’t confirm** if you’re unsure.
5. Ask “Did I have lunch today?” again. Life Anchor reads the reply aloud and shows who saved it and when, in IST. Reload either tab to check that the reply persists.

<p>
  <a href="docs/screenshots/browser-share.png"><img src="docs/screenshots/browser-share.png" width="210" alt="Ask view showing no lunch record, with Share question and No, thanks buttons"></a>
  <a href="docs/screenshots/browser-reply.png"><img src="docs/screenshots/browser-reply.png" width="210" alt="Reply view showing the shared lunch question and a form for the responder’s name and lunch time"></a>
  <a href="docs/screenshots/browser-answer.png"><img src="docs/screenshots/browser-answer.png" width="210" alt="Saved lunch answer showing the time, who reported it, when it was recorded, and Listen again"></a>
</p>

*The local browser demo at 390 px, captured during the Compose walkthrough with prerecorded test audio.*

**Cancel recording** or Escape discards the current clip. If microphone access is denied or local voice is unavailable, type into the question field. “Did I eat lunch today?”, “Have I already had my lunch today?”, and “What time was lunch?” use the same lookup. Questions with an extra time, date, or place qualifier receive guidance on what Life Anchor can answer.

Turn off **Speak replies automatically** for text and screen-reader use. **Listen again** still plays the answer on demand.

Microphone audio goes to local containers for conversion and transcription. The Docker volume stores the shared question, reply, and timestamps. Both views are accessible from the same local workspace. [whisper.cpp](https://github.com/ggml-org/whisper.cpp/tree/v1.7.6)

## Android

The Kotlin app runs on Android 8 and later and starts with empty records. It includes voice questions, saved memories, a daily timeline, routines, and a passcode-protected **Family space** on the phone.

<p>
  <a href="site/release-listening.webp"><img src="site/release-listening.webp" width="210" alt="Ask aloud listening panel with a live audio meter and Cancel listening button"></a>
  <a href="site/release-notifications.webp"><img src="site/release-notifications.webp" width="210" alt="Settings switches for family questions and replies and routine reminders"></a>
  <a href="site/release-routine-reminder.webp"><img src="site/release-routine-reminder.webp" width="210" alt="Daily reminder controls for a saved routine in Guide"></a>
</p>

*Screens from the Android listening flow, notification settings, and routine reminders.*

- **Get started from this branch.** Choose an answer language, practice with a short tutorial, and create a profile on this phone. Open **How to use Life Anchor** from Home to practice again.
- **Use your voice.** Ask **“What’s on today?”** for a short update from your saved records. In **Guide**, say “repeat”, “next”, “pause”, or “resume”. The app offers to retry or type if your question is missed.
- **Share across phones.** In **Profile → Family sharing**, start a family and send an invitation. The trusted person scans the QR or enters the code, checks the inviter’s portrait and name, and chooses **Join family**. Each invitation works once and expires after 24 hours.

The connected service carries the everyday questions you choose to share and their replies. Routine, memory, and activity records stay on the phone. A connected account opens its own space. To return to the phone profile, sign out from Family sharing.

[Android build and installation](docs/android.md) · [Connected account setup](docs/backend.md) · [Release notes](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.2.5)

## Repeat the clean-start browser test

The automated test uses a separate Compose project and volume. Stop the regular app first if it is occupying port 3000. Use Node.js 22 or 24 and Chrome. The web container generates synthetic test WAVs with eSpeak NG and FFmpeg on Windows, macOS and Linux.

```sh
docker compose -p lifeanchor-check up --build -d
npm --prefix test ci
node --test test/lunch.test.mjs
npm --prefix test test
```

The test fills its disposable lunch record. Stop the test project to free the port. Use a new project name for another empty volume.

```sh
docker compose -p lifeanchor-check down
```

After starting another fresh local Compose project, run `npm --prefix test run test:unconfirmed` to verify an attributed reply with an uncertain outcome. See the [stabilization QA report](docs/QA_REPORT.md) for current results.

## Evidence from the published v1.2.5 release

- **Browser demo.** A clean-volume Compose run verified startup, transcription from synthetic English microphone input, consent, attribution, playback completion, and persistence.
- **Android QR scan.** A physical Samsung scanned a non-redeemable test QR from a Mac and showed the invitation and sign-in prompt.
- **Connected Android join.** Two confirmed temporary Supabase accounts verified membership and request access. The sender shared a request and generated the invite using the live API. The recipient scanned the code in the Android emulator, signed in, confirmed **Join family**, and opened the shared request.
- **Android voice.** On a physical Samsung, the app listened to a spoken lunch question and showed the lookup result. The person who asked confirmed hearing the spoken reply.
- **Database.** Local PostgreSQL checks with an Auth stub passed for household isolation, one-use invitations, role permissions, consent, future-time rejection, and duplicate replies.

<details>
<summary>Browser results and verification limits</summary>

On 28 November 2026, a separate copy built from the root Compose file using cached build layers. With an empty volume and images already built, the page responded after 0.53 seconds and speech reported ready after 0.54 seconds from `docker compose up`. Docker Desktop disconnected during the separate no-cache attempt, so a full first-download timing remains unmeasured.

| Check | Observed result |
| --- | --- |
| Speech startup | The Ask view loaded while speech was unavailable. The voice button enabled when the engine became ready. |
| Microphone and playback | Chrome captured synthetic English audio through its microphone interface. Local transcription returned the exact lunch question in 1.7–2.8 seconds after stopping capture. Chrome completed playback. |
| Denied microphone | A denied permission showed the text field, moved focus to it, and left the reply view empty. |
| Cancellation and consent | Keyboard cancellation discarded the clip before upload. Declining left the workspace empty. Explicit sharing delivered the question to the second tab. |
| Reply and persistence | The automated browser test saved a reply and read it back. The reply and timestamp survived a web-container restart and reload of both tabs. |
| Trust | A future time showed inline feedback and left the request pending. Unsupported time and place qualifiers did not reveal the saved reply. “I can’t confirm” stayed unconfirmed across a restart in a separate HTTP check. |
| Silence and phrasing | A silent clip produced “I didn’t hear you.” Four supported phrasings passed local transcription, including “Have I already had my lunch today?” and “What time was lunch?” |
| Accessibility | Keyboard controls retained or restored focus through cancellation, consent, and reply. The speech preference survived a reload, and on-demand playback worked. Both views fit at 320 and 390 CSS pixels and at Chrome’s native 200% zoom. The receipt reveal was disabled with reduced motion. |

Physical microphone capture, listening through speakers, and a live screen-reader walkthrough remain unverified for this browser run. The browser suite uses synthetic audio and checks that Chrome completes playback.

The product page and both browser views fit in Chrome at 320, 390, 800, and 1280 CSS pixels and at 200% zoom. [Android verification](docs/android.md#verified-locally)

</details>

[Original product brief](docs/original-brief.md)
