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

- The shared Android surfaces use the v1.3.1 palette, 11 dp corners, 2 dp field and card outlines, and solid 2 dp offset shadows on cards, primary buttons and microphones. The offset stays in place during keyboard focus, and the press ripple stays on the button face.
- Mint selection and profile accents, the lavender About card, the original paper dots and navigation rules are restored. Supporting copy and optional labels retain the UI QA grey text colours. The illustrations and compact controls keep their UI QA positioning and dimensions.

## Verification

- QA build `1.3.2-ui-qa.2` (13012, `com.lifeanchor.app.qa`) installed over the prior UI QA build with the same QA certificate. The unsigned stable v1.3.1 APK still matches its recorded SHA-256.
- The 39 Android JVM tests, four Node tests, both Compose browser suites and the disposable PostgreSQL sharing and rollback suites passed. QA lint reported zero errors and 94 warnings, matching the prior UI QA checkpoint.
- The Android viewport matrix verified Home navigation and Ask across 20 portrait viewport/text-scale combinations and a 150% landscape layout. The screenshot checks passed at 394 dp in light and dark, 320 dp with 200% text in dark, and 480 dp with 150% text in light. They checked 48 dp controls, a scannable fixture QR with a white quiet zone, and a reachable invitation Close button.
- Device regressions covered first run, private memory and activity workflows, Family access controls, typed questions, account entry, QR dialogs, appearance switching, routine recording and cancellation, calendar navigation, and the large-text keyboard path. Two legacy-data fixture tests were skipped in this run.
- Compact microphone screenshots use the real control with fixture states for ready, listening and processing. The emulator has no on-device speech recognizer, so the ordinary Home screenshot shows its typed fallback. Physical validation of this build, including speech recognition, TalkBack, camera-based pairing and reminder delivery after reboot, is pending.
