# Life Anchor stabilization progress

Baseline `f401c76b6c057c976c130d2fc32d3679191d7c1e`. GitHub `main` and `v1.2.5` resolved to this commit on 29 November 2026. Work is isolated on `release/lifeanchor-1.3.0-stabilization`. The detached checkout at the baseline supports repeatable comparisons.

## Baseline evidence

- Node.js 24.19.0 passed all four browser domain tests. The baseline browser integration run on Windows failed at `spawnSync say ENOENT`.
- Disposable PostgreSQL 17 passed the three assertion groups in `test/lunch-sharing.sql`, including roles, household isolation, consent, attribution, uncertainty and invitation expiry.
- Chrome measured the product site at 320, 360, 390, 768, 1024, 1280, 1440 and 1920 CSS pixels. The local baseline returned 404 for three gallery images, and the skip link failed to move focus to the main landmark.
- The public website returned HTTP 200. The downloaded v1.2.5 APK matched SHA-256 `813d6b340ad56ad5bdf722295b801484cb0604518f32971e9d8db3aa3ef09f3b`.

## Current work

- [RC 1](https://github.com/SammyRyuga/LifeAnchor/releases/tag/v1.3.0-rc.1) preserves the stabilization work at `3c37843339a05caa828837a393114d9866941f4e`. The debug-signed QA app has its own application ID. Both public assets were downloaded and matched the recorded SHA-256 hashes. Stable 1.2.5 installed beside QA on the Android 16 emulator.
- The ten user-supplied physical screenshots guided the Android layout refinement. The app now shares a bounded content column and slimmer header, retains practice state, presents neutral sharing choices, and gives compact calendar dates larger targets. The same virtual device setup captures the RC 1 and RC 2 comparison frames.
- RC 2 passed the 28 JVM and four Android 16 core tests, the Home width and font-scale matrix, full onboarding and typed-answer submission at 320 dp and 200%, and final phone-only smoke tests on APIs 26, 31, 33 and 34. Lint reported zero errors and 79 warnings. The fresh browser and disposable SQL reruns passed.
- The product site serves all three gallery images and focuses the skip target. The Windows Chrome integration suite passed on fresh Compose project `lifeanchor130qa7`. The unconfirmed end-to-end case passed on `lifeanchor130qa5`. The four Node domain tests and the updated disposable SQL suite passed.
- Browser and SQL changes are committed. Android stabilization, the contrast and typing fixes, and the trusted-reply heading are committed through `2e82d15`. The debug APK, 28 JVM tests, lint and three Android 16 instrumentation tests passed. The baseline assembled and passed 21 JVM tests, with three lint errors fixed on the branch.
- The task-local Windows toolchain has Corretto JDK 17, SDK Platform 36, Build Tools 35 and 36, plus platform and command-line tools. The published APK and a same-debug-signer upgrade were tested in Android 16 emulators under WSL KVM. The official APK reproduced the tutorial order defect. The debug update retained synthetic records and routine progress.
- The isolated GoTrue, PostgREST and PostgreSQL stack passed two-account API flows. The Android opt-in build requested a code via Mailpit and changed the synthetic account password. The hosted mail template still needs approval and staging verification before activation.
- Two Android 16 emulator profiles passed sign-in, invitation review, consent, sharing, attributed reply after a cold boot, and sign-out back to the earlier phone profile. The trusted person saw only the question explicitly shared. Android APIs 26, 31, 33 and 34 passed phone-only onboarding, showed the typing fallback and returned Home using Back from Guide. No physical Android device appeared in ADB.
- GitHub `main` and `v1.2.5` matched the baseline at the last fetch. Publication remains on hold for the original signing identity and the outstanding checks in the release checklist.

## Next checks

1. Complete the remaining compatibility and accessibility checks using the [QA report](QA_REPORT.md) and [accessibility audit](ACCESSIBILITY_AUDIT.md), including physical voice, TalkBack, camera and notifications.
2. Verify the approved hosted recovery mail template before enabling Android reset codes. Verify the original-signature upgrade before preparing stable build metadata for 1.3.0.
