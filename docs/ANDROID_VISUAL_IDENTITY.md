# LifeAnchor Android visual identity

Style reference: `1f525d1567531177e48ac3bc4d352995e04ade8d` (v1.3.1). Layout reference: `b755b5fcc53d63e1042a466afba5514ad7c14154` (v1.3.2 UI QA).

## Preservation checklist

| Component | Restore from v1.3.1 | Preserve from v1.3.2 UI QA |
| --- | --- | --- |
| Buttons and microphone | Stamped fills, solid 2 dp shadows on primary and mic actions, original outlines and 11 dp radii, native ripple | Typography, action priority, accessible icon names, compact mic and 48 dp minimum target |
| Cards, fields and choices | Stamped cards, dark light-mode outlines, original dark-mode outlines, original two-dp field borders and mint selection | Card padding, field alignment, Optional styling, native radio semantics and focus |
| Colour, texture and illustrations | Theme palettes, tinted feature cards, paper dots and navigation rules | Readable grey supporting text, improved title scale, existing illustrations and their responsive placement |
| Screen layout | Shared surface treatment applied consistently | Top-aligned onboarding, compact invitation details, scroll-safe dialog, spaced tutorial actions, responsive Home and reorganized Profile, Settings, About and Plans |
| Behavior and release | Existing app and QA signing identities | Preserve backend, storage, speech, reminders, pairing and the existing unsigned stable APK |

The baseline uses a native ripple for press feedback. It disables the platform elevation animator and has no explicit button translation animation. Shadows are inset layers inside the existing view bounds.

## Restoration

- The shared Android surfaces use the v1.3.1 palette, 11 dp corners, 2 dp field and card outlines, and solid 2 dp offset shadows on cards, primary buttons and microphones. QA 13013 uses the original focused outline and press ripple.
- Mint selection and profile accents, the lavender About card, the original paper dots and navigation rules are restored. Supporting copy and optional labels retain the UI QA grey text colours. The illustrations and compact controls keep their UI QA positioning and dimensions.

## Verification

- The unsigned stable v1.3.1 APK still matches its recorded SHA-256.
- The 39 Android JVM tests and four Node tests passed on the final QA build. QA lint reported zero errors and 94 warnings. Both Compose browser suites and the disposable PostgreSQL sharing and rollback suites passed at the previous visual QA checkpoint.
- The Android viewport matrix verified Home navigation and Ask across 20 portrait viewport/text-scale combinations and a 150% landscape layout. The screenshot checks passed at 394 dp in light and dark, 320 dp with 200% text in dark, and 480 dp with 150% text in light. They checked 48 dp controls, a scannable fixture QR with a white quiet zone, and a reachable invitation Close button.
- Device regressions covered first run, private memory and activity workflows, Family access controls, typed questions, account entry, QR dialogs, appearance switching, routine recording and cancellation, calendar navigation, and the large-text keyboard path. Two legacy-data fixture tests were skipped in this run.
- Compact microphone screenshots use the real control with fixture states for ready, listening and processing. The emulator has no on-device speech recognizer, so the ordinary Home screenshot shows its typed fallback. Physical speech recognition, TalkBack, camera-based pairing and reminder delivery after reboot remain pending for this build.

## Final QA correction

- The OnePlus had version code 13011. Its installed APK SHA-256 matched the flat UI build (`6b43ba105166fdedbf470912f2591bedb7df97ec9e63145de16524b7af91250c`). An emulator install of 13012 matched the artifact from `46460a5cfef230c96c47361b689ebf268cd27506` and rendered the stamped Settings cards and original mint. This confirmed an older APK on the phone as the cause of the flat rendering.
- Code 13013 uses the exact v1.3.1 surface, offset shadow and ripple implementation. Custom buttons, fields and radio rows clear any existing platform background tint. Each button prepares its drawable before attaching it so Android retains the drawable's enabled state. The dark activity editor test caught the selected navigation tab using the disabled fill and now checks its rendered mint. Settings keeps the current grouping and uses the shared outlined button treatment. The Settings test samples the original mint, card outline and offset shadow in both themes.
- Date and time fields share the same 48 dp accessory button and 8 dp gap. The existing calendar and time pickers open from labeled icons. The instrumentation test checks alignment and confirms that selecting a time updates the form.
- The QA launcher is labeled LifeAnchor QA, and About displays the QA version and code. The OnePlus and emulator reported version `1.3.2-ui-qa.3` (13013), and both installed APK hashes matched `501d1129dfcb49d5b8fbae5a2bfac84cec44cd88938527b916c38d31bdd1ea2d`. The APK uses the existing QA signing certificate.
- The OnePlus rendered the original `#B9E9A2` selection fill with dark outlines and offset shadows. The activity editor displayed equally sized calendar and clock buttons in the same column. The clock opened the existing picker and it was dismissed without saving.

## Development baseline verification

- The owner approved QA.3 (13013) for development integration. The rebuilt application and the APK installed on the final-test emulator matched the approved SHA-256 above.
- The scanner activity opened from Family sharing. Its **Enter a code instead** action handed off to manual entry, a fictional invitation reached the sign-in review, and the code survived recreation. The generated fixture QR decoded to the expected token and preserved its white quiet zone. The installed camera scanner remained private to the QA app.
- The branch comparison verified identical scanner and QR parsing code, Supabase migrations and rollback, authentication and pairing client, speech engine, local storage, and reminder scheduler. The visible invitation changes are limited to layout, copy, and control styling.
- Node domain tests, both browser suites with disposable Compose volumes, and the PostgreSQL pairing, isolation, recovery and rollback assertions passed. A live two-phone camera scan, connected-account migration and attributed reply after reconnect remain release checks, along with extended Hindi recognition, physical TalkBack and reminders after reboot.
