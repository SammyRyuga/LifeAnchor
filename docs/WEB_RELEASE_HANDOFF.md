# Website handoff for Android v1.3.3

The website currently links to the published v1.3.2 APK, release notes and checksum. Its newer Android gallery is labeled as a preview. The Render service publishes the `site/` directory and requires the current screenshot files at build time.

## Release order

1. Publish the stable v1.3.3 GitHub release with `LifeAnchor-1.3.3.apk` and `LifeAnchor-1.3.3.apk.sha256`. Verify the published APK’s SHA-256 and confirm that Android reports version code 8 and the same signature as the current stable APK.
2. Confirm that the public APK, checksum and release-note links return HTTP 200. The prepared patch uses the asset names above.
3. From the repository root, run `git apply --check docs/website-v1.3.3.patch`, then `git apply docs/website-v1.3.3.patch`. This updates the website’s release copy and links without changing layout, illustrations or demo behavior.
4. Check the updated site locally. Ryan can trigger the Render deployment after the website change is approved and the signed release is publicly available.

The prepared copy covers the hero, What’s New, screenshots, and installation and upgrade instructions. Family pairing uses the existing Start a family and Join a family paths. The website wording records the instructions without asserting that two-phone pairing or physical accessibility tests have passed.

## Local verification

The web process loads its static routes at startup. After adding screenshots, run `docker compose up --build -d` so the page and image registrations come from the same build. The named data volume persists across this rebuild.

Chrome verified that all five screenshots returned HTTP 200 and decoded on port 3000 and from a local mirror of Render’s static publish directory. The Render build command also passed on Linux. The isolated Compose demo regression passed voice capture, playback, sharing, attributed replies and persistence after restart.
