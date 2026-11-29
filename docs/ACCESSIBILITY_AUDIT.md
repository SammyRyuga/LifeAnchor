# Accessibility audit

29 November 2026. The review used WCAG 2.1 AA contrast, reflow, keyboard and semantic criteria, plus W3C’s cognitive accessibility patterns for clear steps, recovery and help. [W3C cognitive accessibility guidance](https://www.w3.org/WAI/WCAG2/supplemental/)

## RC 4 review

- Revision 6 adds native Android radio choices and a keyboard-accessible website appearance menu. The web preference applies to the landing page, Plans, Ask and Reply. Android changes the existing views in place and keeps the open editor and text selection. True dark and light captures were inspected on the OnePlus.
- Sampled dark contrast ratios are 15.11:1 for page text, 7.46:1 for secondary text on the card surface, 4.54:1 for a card boundary against the card surface, and 8.39:1 for the focus color against that surface. Dark ink on green and yellow controls measured 11.09:1 and 11.38:1. These checks cover the sampled pairs and do not establish overall conformance.
- Both web themes fit at 320 CSS pixels and at native 200% zoom. Android dark-mode checks covered the width and font scale matrix, landscape, and the keyboard at 200% text. Physical TalkBack remains pending.

- On OnePlus Android 16, the revision 2 Quick memory screen put a large empty status area and several disabled actions before typing. Revision 3 places typing and speaking first. Dictation feedback and interim text appear after its controls. The routine regression compares the Repeat button position across a recorded and an unrecorded step.
- The Android palette contrast measured 13.64:1 for body text on paper, 7.76:1 for secondary text on paper, and 6.23:1 for the focus color on paper. Button text measured 12.73:1 on blue, 11.38:1 on yellow, and 11.09:1 on green. These samples do not establish full WCAG conformance.
- Guide pairs pictorial controls with text and a 48 dp minimum target. The step instruction reserves space for two lines and expands if necessary. Dictation keeps fixed Finish, Cancel and Review actions and caps the interim preview to two lines. The reviewed transcript remains editable.
- Android Home has a 20-combination width and font-scale matrix plus landscape. The browser checks keyboard focus and reflow through 200% native zoom. Verify the full Android surface inventory with TalkBack and the owner’s font and display settings before stable release.
- Interim speech updates avoid a live region. Home automatic speech is suppressed when touch exploration is active. Verify speech focus and announcements with TalkBack on a physical phone.

## Findings

| ID | Criterion or pattern | Baseline evidence | Stabilization change |
| --- | --- | --- | --- |
| LA-001 | Clear steps and help | The first-run route required an account and a family role before opening practice | Welcome leads to language and practice. Back, Next, Skip and Finish stay visible in the walkthrough. Setup resumes from phone storage. Home and Profile both reopen practice. |
| LA-005 | Identify errors and allow correction | A missing confidence score went straight to lookup, including for voice routine commands | Home opens an editable transcript when confidence is low or unavailable. Revision 5 runs an exact routine command directly when it applies and has no competing match. Uncertain matches can ask for confirmation, and unsupported phrases leave progress in place. |
| LA-006 | Alternatives and predictable feedback | Some failures from the Android speech engine had no playback status | A failed spoken reply leaves the text visible and reports playback failure. TalkBack users can hear a live answer announcement and control replay separately. |
| LA-007 | Reflow, label and touch target | The Android header removed visible action labels at narrow widths and larger text sizes | The header keeps the text label. Large text uses a two-column tab layout where needed. App actions target 48 dp minimum and Android 11+ hides the tab bar while the keyboard is visible. |
| LA-010 | Bypass blocks and focus order | Chrome moved the URL fragment after using Skip to content, and keyboard focus remained outside the main landmark at all tested widths | The main landmark takes focus on activation. Chrome confirmed visible skip-link focus and the target at every tested width. |
| LA-012 | Recovery and predictable controls | The browser could open its text form while the microphone was still recording | Type instead cancels capture and focuses the question. A microphone permission response arriving after cancellation releases its tracks. |
| LA-018 | Non-text contrast | API 36 screenshots showed white Android navigation controls over a near-paper system bar | The app draws a charcoal backdrop under the system navigation controls. The Android 16 comparison shows white icons over charcoal. |
| LA-019 | Reflow and prominent primary actions | At 320 dp and 200%, explanatory text obscured the typing action below the fold | The question actions appear directly after the heading, with fallback details below. |
| LA-021 | Clear information sources | A reply from a trusted person used the same heading as a personal record | The receipt identifies the trusted reply and leaves its author, timestamp and uncertainty visible. |
| LA-022 | Predictable layout and reflow | The ten physical screenshots show tall blank areas below short setup screens, a repeated bulky brand pill and headings squeezed beside illustrations | Short setup screens balance inside a scroll container. A shared column caps the reading width. Illustrations sit above welcome and practice introduction headings. |
| LA-023 | Predictable progress and consent | The example answer and routine step existed only in temporary views. Several separate controls competed for the next action | Practice preserves its answer, privacy choice, routine step and Home feedback. The sample routine names its own advance action. Both simulated and actual sharing choices have equal visual weight. |
| LA-024 | Touch targets and keyboard | A seven-column date grid gave days less than 48 dp on narrow displays. A tall scanner frame competed with its alternative actions in landscape | Compact calendars use a short labeled list and preserve day selection semantics. Scanner height adapts to short screens. Dialog widths and the main scrolling viewport respond to keyboard and screen insets. |

## Measured contrast

These ratios use the declared sRGB colors in the product site and Android palette, before decorative texture and interaction-state blending. Normal text needs 4.5:1. Relevant component boundaries and focus cues need 3:1.

| Pair | Colors | Ratio |
| --- | --- | --- |
| Standard text on paper | `#21271f` and `#f6f2e5` | 13.64:1 |
| Secondary text on paper | `#414f40` and `#f6f2e5` | 7.76:1 |
| Secondary text on a card | `#414f40` and `#fffdf4` | 8.53:1 |
| Primary button text on mint | `#21271f` and `#b9e9a2` | 11.09:1 |
| Microphone button text on yellow | `#21271f` and `#ffdb75` | 11.38:1 |
| Website focus outline on paper | `#1859a5` and `#f6f2e5` | 6.23:1 |
| Website focus outline against mint | `#1859a5` and `#b9e9a2` | 5.06:1 |

## Verification scope

- In Chrome 158 on Windows, the product page fit 320, 360, 390, 768, 1024, 1280, 1440 and 1920 CSS pixels. Chrome’s native 200% setting was also exercised for the product page, plans preview, Ask and Reply.
- The local browser suite exercised keyboard-only navigation through the skip link, question, recording cancellation, consent, reply, native time adjustment and playback controls. It checked accessible names and disabled the answer animation under reduced motion. Browser screen reader behavior needs a separate NVDA session.
- Android 16 Home navigation stayed within bounds and had labeled targets of at least 48 dp in the five portrait sizes from 320 to 800 dp across four font scales and in landscape at 150%. The final build repeated the 320 dp checks. At 200% the typing action appears before the introductory copy and above the fold. Complete screen-by-screen layout coverage, TalkBack, system gestures, keyboard and reduced motion on physical devices. [Executed Android checks](QA_REPORT.md)

## Consent-based usability protocol

Recruitment and sessions require a separate decision. Invite adults who experience memory difficulties and trusted caregivers to take part voluntarily. Share a short, plain-language consent sheet. Check that each participant is comfortable proceeding and can pause, decline a task, withdraw or bring a trusted person. Obtain separate consent for audio or screen recording. Use fictional records and test accounts.

Offer short, optional tasks with breaks. Ask participants to resume an interrupted setup, ask by typing, find the source of an answer, decline sharing, return Home, and pause then resume a routine. On a separate device, ask the trusted person to send an unconfirmed reply. Record whether the participant found the correct control, understood what would be shared, recognized uncertainty, and could recover from a mistake. Offer spoken or written feedback. Keep notes de-identified and confirm participant preferences for removal. Describe observed usability and avoid clinical conclusions.
