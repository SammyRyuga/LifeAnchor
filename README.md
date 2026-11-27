# Life Anchor · Round 2

A voice-first Android companion for checking everyday memories, following routines, and asking someone you trust. [Product website](https://life-anchor.onrender.com/)

## Run locally

With Docker running, open a terminal in this directory and run the root `docker-compose.yml`.

```sh
docker compose up
```

Open [the product page](http://localhost:3000) or go directly to [the Ask view](http://localhost:3000/demo) in Chrome. The first run builds the containers and downloads the public English speech model. The page and typing are available while voice loads. **Ask aloud** enables when voice is ready. The browser version runs without a `.env` file, credentials, or cloud speech services.

A first run starts with an empty workspace. To repeat from an empty workspace, stop the current containers with `docker compose stop`, then run `docker compose -p lifeanchor-judge up` with a fresh project name. Each project has its own data volume.

## Try the lunch flow

1. Open **Open reply view** from the Ask screen. Keep both tabs open.
2. Choose **Ask aloud**, say “Did I have lunch today?”, and choose **Finish speaking**. Allow microphone access if prompted. Life Anchor explains when no lunch record exists.
3. Choose **No, thanks** to keep the question private. To share, ask again and choose **Share question**.
4. In the reply view, the trusted person enters their name and an elapsed lunch time they can confirm. **I can’t confirm** saves an attributed reply without asserting that lunch happened.
5. Ask the same question again. Life Anchor reads the reply and shows who saved it and when, in IST.
6. Reload both tabs. The reply and timestamp remain available. **Listen again** plays the saved answer.

**Cancel recording** or Escape discards the current clip. If microphone access is denied or local voice is unavailable, type into the question field. “Did I eat lunch today?”, “Have I already had my lunch today?”, and “What time was lunch?” use the same lookup. Questions with an extra time, date, or place qualifier receive guidance on what Life Anchor can answer.

Turn off **Speak replies automatically** for text and screen-reader use. **Listen again** still plays the answer on demand.

Microphone audio goes to local containers for conversion and transcription. The Docker volume stores the shared question, reply, and timestamps. Both views are accessible from the same local workspace. [whisper.cpp](https://github.com/ggml-org/whisper.cpp/tree/v1.7.6)

## Android

The Kotlin app starts empty. It includes voice questions, saved memories, a daily timeline, routines, and a passcode-protected family space. See the [Android build and installation guide](docs/android.md).

The [connected Android setup](docs/backend.md) covers pairing two existing accounts to share lunch questions across phones.

## Repeat the clean-start browser test

The automated test uses a separate Compose project and volume. Stop the regular app first if it is occupying port 3000. The test uses macOS-generated audio and requires Node 22 and Chrome on the Mac.

```sh
docker compose -p lifeanchor-check up --build -d
npm --prefix test ci
node --test test/lunch.test.mjs
npm --prefix test test
```

The test fills its disposable lunch record. Remove the test project after the run to free the port and start with an empty test volume next time.

```sh
docker compose -p lifeanchor-check down -v
```

## Local verification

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

Physical microphone capture, listening through speakers, and a live screen-reader walkthrough remain unverified. The browser suite uses synthetic audio and checks that Chrome completes playback.

The product page and both browser views fit in Chrome at 320, 390, 800 and 1280 CSS pixels and at 200% zoom. PostgreSQL checks passed for household isolation, one-use invitations, role permissions, consent, future-time rejection, and duplicate replies using a local Auth stub.

[Original product brief](docs/original-brief.md)
