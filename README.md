# Life Anchor · Round 2

A voice-first Android companion with a local browser demo for two fictional people, Asha and Priya.

## Run locally

With Docker running, open a terminal in this directory and run the root `docker-compose.yml`.

```sh
docker compose up
```

Open [the product page](http://localhost:3000) or go directly to [Asha’s browser demo](http://localhost:3000/demo) in Chrome. The first run builds the containers and downloads the public English speech model. Asha’s screen and typing are available while voice loads. **Ask aloud** enables when voice is ready. The app runs without a `.env` file, credentials, or cloud speech services.

A first run starts with an empty fictional workspace. To repeat from an empty workspace, stop the current containers with `docker compose stop`, then run `docker compose -p lifeanchor-judge up` with a fresh project name. Each project has its own data volume.

## Try the lunch flow

1. Open **Priya’s view** from Asha’s screen. Keep both tabs open.
2. In Asha’s tab, choose **Ask aloud**, say “Did I have lunch today?”, and choose **Finish speaking**. Allow microphone access if prompted. Life Anchor reads “I don’t have a lunch record for today” and asks whether to ask Priya.
3. Try **No, thanks** first. Priya’s tab stays empty. Ask the same question again and select **Ask Priya**. Priya sees the question and when Asha shared it.
4. In Priya’s tab, enter a fictional lunch time that has already occurred today in IST, then choose **Save reply**. Use 1:00 PM if it has passed. **I can’t confirm** saves an attributed reply without asserting that lunch happened.
5. Ask the same question aloud in Asha’s tab. For a 1:00 PM reply, Life Anchor says “Priya recorded that you had lunch at 1 pm.” The receipt shows **Reported by Priya** and when she saved the reply, in IST.
6. Reload both tabs. The reply and recording timestamp remain available. Asha’s answer is restored silently, and **Listen again** plays it.

**Cancel recording** or Escape discards the current clip. If microphone access is denied or local voice is unavailable, Asha can type into the labeled question field. “Did I eat lunch today?”, “Have I already had my lunch today?”, and “What time was lunch?” use the same lookup. Questions with an extra time, date, or place qualifier receive guidance on what Life Anchor can answer.

Turn off **Speak replies automatically** for text and screen-reader use. **Listen again** still plays the answer on demand.

Microphone audio goes only to the local containers for conversion and transcription. [whisper.cpp](https://github.com/ggml-org/whisper.cpp/tree/v1.7.6) transcribes it and eSpeak NG generates the spoken response. The Docker volume stores the shared lunch question, reply, and their timestamps. Asha and Priya are two roles in one shared local workspace. Use fictional data in both views.

## Android preview

The Kotlin app includes Asha’s voice home, saved memories, daily timeline and routines, plus Priya’s local family workspace. See the [Android build and installation guide](docs/android.md).

The [connected Android setup](docs/backend.md) covers the optional Supabase connection for sharing lunch requests across Asha and Priya accounts.

## Repeat the clean-start browser test

The test uses a separate Compose project and volume. Stop the regular app first if it is occupying port 3000. The test uses macOS’s built-in Samantha voice to generate fictional microphone input. It requires Node 22 and Chrome on the Mac.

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
| Speech startup | Asha’s page loaded with the voice button disabled while speech was unavailable. The button enabled when the engine became ready. |
| Microphone and playback | Chrome captured synthetic English audio through its microphone interface. Local transcription returned the exact lunch question in 1.7–2.8 seconds after stopping capture. Chrome completed playback. |
| Denied microphone | A denied permission showed the text field and moved focus to it. Priya’s tab stayed empty. |
| Cancellation and consent | Keyboard cancellation discarded the clip before upload. Declining sharing left Priya’s tab and the saved state empty. Explicitly choosing **Ask Priya** delivered the question to the second tab. |
| Reply and persistence | Priya entered an elapsed fictional lunch time and saved the reply. Asha repeated the same voice question and received the spoken attribution to Priya. The reply and timestamp survived a web-container restart and reload of both tabs. |
| Trust | A future time showed inline feedback and left the request pending. Unsupported time and place qualifiers did not reveal the saved reply. “I can’t confirm” stayed unconfirmed across a restart in a separate HTTP check. |
| Silence and phrasing | A silent clip produced “I didn’t hear you.” Four supported phrasings passed local transcription, including “Have I already had my lunch today?” and “What time was lunch?” |
| Accessibility | Keyboard controls retained or restored focus through cancellation, consent, and reply. The speech preference survived a reload, and on-demand playback worked. Both views fit at 320 and 390 CSS pixels and at Chrome’s native 200% zoom. The receipt reveal was disabled with reduced motion. |

Physical microphone capture, listening through speakers, and a live screen-reader walkthrough remain unverified. The browser suite uses synthetic audio and checks that Chrome completes playback.

The updated product page and both demo views fit in Chrome at 320, 390, 800 and 1280 CSS pixels and at 200% zoom. A separate typed two-tab run passed decline, consent, Priya’s attributed reply and persistence after reloading both tabs. PostgreSQL checks passed for household isolation, role permissions, consent, future-time rejection and duplicate replies using a local Auth stub.

[Original product brief](docs/original-brief.md)
