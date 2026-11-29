# LifeAnchor Android UI review

The Android UI overhaul starts from commit `1f525d1567531177e48ac3bc4d352995e04ade8d`. The QA build is `1.3.2-ui-qa`, package `com.lifeanchor.app.qa`, version code `13011`.

## Shared components

- Typography uses Android’s system sans serif, including its Devanagari fallback. Main titles are 30sp, section titles 23sp, card headings 21sp, body text 17sp, and supporting text and actions 16sp. Labels retain native font scaling.
- Spacing uses 4, 8, 12, 16, 24, and 32dp tokens. Cards have 16dp padding and light outlines. Forms use visible labels, a quieter Optional suffix, and 48dp minimum targets.
- The button system uses sage primary actions, outlined secondary actions, contextual icon buttons with accessible names, and quiet tertiary actions. Native radio buttons provide checked semantics and a separate selected appearance.
- Light and dark palettes retain the warm cream and charcoal-green surfaces. Informational illustrations are excluded from the accessibility tree. Captions and supporting copy use a distinct readable foreground.

| Measured pair | Light | Dark |
| --- | ---: | ---: |
| Main text on the app background | 13.64:1 | 15.11:1 |
| Supporting text on the measured surface | 6.74:1 on cream | 7.50:1 on a card |
| Field border against its surface | 4.17:1 | 5.25:1 |
| Focus outline against the card | 6.84:1 | 8.39:1 |

These measurements cover the listed pairs. Screen-reader behavior still needs physical verification.

## Screenshot corrections

| View | Change |
| --- | --- |
| 1. Invitation | The inviter has a compact horizontal identity row. The QR remains centered, black on white, with its original payload and quiet zone. |
| 2. Invitation footer | Short scan instructions, outlined code actions, quieter safety copy, and a reachable Close action. The dialog body scrolls on short displays. |
| 3. Shared questions | A compact partner card, a readable empty state, and consistent Refresh and Back actions. |
| 4. Welcome | Top-aligned illustration, clearer introductory copy, and a separate outlined login action. |
| 5. Answer language | Consistently inset selection cards with native radio semantics, a speech illustration, and an outlined Back action. |
| 6. Home and tutorial | Adjacent text and microphone controls, a compact feedback area, and responsive tutorial actions. |
| 7. Remember tutorial | Next and Back have space between them. Skip sits on its own line. |
| 8. Tutorial layout | Controls stack on narrow or large-text layouts and leave the real screen visible underneath. |
| 9. Settings | Preferences, appearance, voice and language, notifications, and help use shared typography and selection rows. |
| 10. Plans | Current price, planned price, and feature rows are readable separately. The paid preview remains unavailable for purchase. |
| 11. About | Shorter mission and release descriptions. Settings and guided-tour directions match the current app. |
| 12. Profile | A labelled edit icon sits beside the avatar. Family space and Family sharing stay distinct. Profile navigation rows have leading icons and chevrons. |
| 13. Memory form | More consistent labels, an optional-field treatment, and per-field microphone controls. |
| 14. Memory date and review | The calendar icon sits beside its date field. Dictation review appears when a transcript is ready and remains bound to its original field. |
| 15. Activities | A compact microphone sits beside the add action. The idle dictation area is collapsed. The empty state uses the calendar illustration. |
| 16. Routine editor | The multiline draft field and its microphone form one group. Transcript review and applying draft steps remain separate actions. |

## Backend and behavior review

- The branch has no changes to the Supabase SQL files, API client, manifest, permissions, voice engine, speech interpretation, local stores and space identity, reminder scheduling, website, or Render configuration.
- `CloudScreens.kt` still calls the existing invitation and shared-question operations with the same inputs. The QR and clipboard helpers retain the same encoding and sensitive-clipboard handling. The fixture invitation and names are synthetic.
- `EntryScreens.kt`, `FamilyAccess.kt`, and `ProfileAvatar.kt` style existing routes and controls. The authentication, device unlock and avatar callbacks retain their existing work.
- `AshaScreens.kt`, `Dictation.kt`, `FamilyScreens.kt`, `GuideScreens.kt`, and `QuickMemoryScreens.kt` change how existing controls and feedback are presented. They retain the recognizer, transcript review, saving, parsing, validation, and reminder operations. The detailed memory form binds each microphone directly to its own editor field.
- `MainActivity.kt`, `TutorialScreens.kt`, `Panels.kt`, and `RegionalPreferences.kt` update layout, button treatment, and existing coach cards. The walkthrough still uses practice data and the existing navigation callbacks.
- Stable package identity, stable version metadata, and the existing unsigned 1.3.1 output were preserved. The QA version is the only Android version metadata changed.

## Verification scope

Baseline QR and connected inbox captures use the original baseline Android build against a loopback-only synthetic service. The QA capture test uses the app’s actual invitation renderer, decodes its displayed QR bitmap, confirms the white quiet zone, and scrolls to the Close action. The connected inbox comparison uses fictional member identities and an empty fixture. Original physical screenshots and invitation tokens are excluded from the evidence package.

The gallery contains 16 baseline images and 64 QA images. QA variants cover light and dark at 394 dp and default text, dark at 320 dp and 200% text, and light at 480 dp and 150% text. Chrome decoded all linked captures and verified their widths.

- 39 Android JVM tests and four Node tests passed. Android QA lint reported zero errors and 94 warnings.
- Android 16 instrumentation passed onboarding, tutorial replay, invitation intent through recreation, personal records, theme changes, account entry, Plans, local share consent, calendar and time selection, microphone cancellation, and routine recording controls. The keyboard passed at 320 dp and 200% text. The two opt-in legacy-install fixtures were skipped.
- The final Home layout matrix passed 20 portrait width and font-scale combinations and landscape at 150% text. In wide landscape layouts, Ask sits beside the question field so it retains its full touch target.
- The existing database suite and family recovery rollback passed in disposable PostgreSQL. Production was outside the test environment.

Emulator checks are separate from physical testing. The new build still needs TalkBack, live recognition and transcript review, physical QR scanning and shared questions, keyboard and dialog checks on the owner’s phones, and an in-place update over the previous QA APK.
