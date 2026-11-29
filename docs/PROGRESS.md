# Life Anchor stabilization progress

Baseline `f401c76b6c057c976c130d2fc32d3679191d7c1e`. GitHub `main` and `v1.2.5` resolved to this commit on 29 November 2026. Work is isolated on `release/lifeanchor-1.3.0-stabilization`. The detached checkout at the baseline supports repeatable comparisons.

## Baseline evidence

- Node.js 24.19.0 passed all four browser domain tests. The baseline browser integration run on Windows failed at `spawnSync say ENOENT`.
- Disposable PostgreSQL 17 passed the three assertion groups in `test/lunch-sharing.sql`, including roles, household isolation, consent, attribution, uncertainty and invitation expiry.
- Chrome measured the product site at 320, 360, 390, 768, 1024, 1280, 1440 and 1920 CSS pixels. The local baseline returned 404 for three gallery images, and the skip link failed to move focus to the main landmark.
- The public website returned HTTP 200. The downloaded v1.2.5 APK matched SHA-256 `813d6b340ad56ad5bdf722295b801484cb0604518f32971e9d8db3aa3ef09f3b`.

## Current work

- The product site serves all three gallery images and focuses the skip target. The Windows Chrome integration suite passed on fresh Compose project `lifeanchor130qa7`. The unconfirmed end-to-end case passed on `lifeanchor130qa5`. The four Node domain tests and the updated disposable SQL suite passed.
- Browser and SQL changes are committed. Android stabilization and the contrast/typing corrections are committed through `f572dc3`. The debug APK, 28 JVM tests, lint and three Android 16 instrumentation tests passed. The baseline assembled and passed 21 JVM tests, with three lint errors fixed on the branch.
- The task-local Windows toolchain has Corretto JDK 17, SDK Platform 36, Build Tools 35 and 36, plus platform and command-line tools. The published APK and a same-debug-signer upgrade were tested in Android 16 emulators under WSL KVM. The official APK reproduced the tutorial order defect. The debug update retained synthetic records and routine progress.
- The isolated GoTrue, PostgREST and PostgreSQL stack passed two-account API flows. Mailpit verified confirmation-required signup and single-use password recovery. Android needs a recovery screen and an approved HTTPS redirect before exposing recovery to users.
- On Android 16 the connected sender signed in, saw a separate empty memory store, and explicitly chose which question to share. The older API runs were interrupted by the emulator host. No physical Android device appeared in ADB.
- GitHub `main` and `v1.2.5` still match the baseline. GitHub CLI reported no signed-in account. Publication remains on hold for the original signing identity and the outstanding checks in the release checklist.

## Next checks

1. Finish the Android trusted-person and attributed receipt walkthrough with separate emulator profiles.
2. Repeat older-platform and screen smoke tests where the emulator host permits.
3. Record the runtime results and remaining gates, verify the checkout, and attempt the authorized branch push.
