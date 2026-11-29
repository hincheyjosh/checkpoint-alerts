# Checkpoint Alerts — Android App Design Notes

## Concept
Modern Android app that checks for law enforcement checkpoints (sobriety + license/driver license checkpoints) and notifies the user on the day one is taking place near them.

## Decisions (from Joshua)
- Start with Tennessee (user's state). Add other states one by one, each with its own data source.
- Alert scope is a USER-SETTABLE option:
  - Whole state, OR
  - My county + surrounding/nearby counties
- Covers both sobriety checkpoints and license checkpoints.
- Checks for new announcements in the background, daily.
- Notification on the day a checkpoint is happening, with location. (No time — THP doesn't release times.)

## Data sources (verified Nov 20, 2026)
- Tennessee law requires agencies to announce sobriety checkpoints in advance. THP publishes the full month's list as a PDF on tn.gov: `tn.gov/content/dam/tn/safety/documents/thp-checkpoints/{YYYY}/{MONTH}.pdf` (e.g. `2026/NOVEMBER.pdf`). All 8 districts, DATE / COUNTY / LOCATION / TYPE rows. The app fetches the current month + next month.
- **Tennessee uses ONLY that official list.** v1.0 also read aggregators (duiblock.net, duicheckpointlocator.com) that republish the same announcements; the two copies worded each location differently, so the same checkpoint showed up twice. One official source = one entry per checkpoint. The parser was validated against the real November 2026 PDF (75 rows → 72 checkpoints after dropping 3 seat-belt rows, 0 duplicates), including its wrapped locations and the PDF's own "Sobreity" typo.
- No single official state API/feed. Per-state source handling required; some states ban sobriety checkpoints entirely.
- Example (Fri Nov 20, 2026): Sevier County — Collier Drive at Rainbow Road; Jefferson County — SR 113 near Nina Road.

## v1.1 (Nov 20, 2026)
- Tennessee source switched to the official THP monthly PDF only (above) — fixes the double-reporting Joshua found after installing v1.0.
- Added a notifications on/off switch in Settings (on by default). When off, the list still refreshes daily — it just never notifies.
- PDF parsing via pdfbox-android (PDFTextStripper, sortByPosition); parser unit tests include the real November 2026 PDF text.

## v1.2 (Nov 20, 2026)
- Notifications now warn on BOTH days around a checkpoint: the day before and the day of. Checkpoints usually run around midnight, so a checkpoint dated tomorrow warns today ("tomorrow") and again tomorrow ("today") — one warning per checkpoint per day, via the existing per-day notified set.
- Every screen (Home, Details, Settings) has a "Made with 🌿" footer at the bottom.

## v1.3 (Nov 20, 2026) — Play release build (versionCode 4)
- **Empty-list bug fix (v1.1 regression):** v1.1/v1.2 showed an empty list on the phone — "Never updated yet" + "Couldn't refresh". The app had never downloaded the THP PDF: tn.gov's edge blocks bare automated fetches (HTTP 403 / dropped connections). `TennesseeSource.downloadUrl` now sends a current Chrome-on-Android User-Agent plus normal browser headers (Accept, Accept-Language), retries once after 2 s on transient failure, and treats 404 as final (file not published yet). (Sec-Fetch-* headers were tried first but are forbidden headers that HttpURLConnection refuses to send — verified by the test.) A failed fetch or a 0-result parse is now a failure, not a silent empty list, and the reason (e.g. "HTTP 403") is surfaced in the "Couldn't refresh" text on Home and Settings. Covered by `TennesseeFetchTest` (local HTTP server: asserts the exact headers sent + 403 → null). **Not yet verified on a real device** — the list must be seen loading on Joshua's phone before this ships to Play.
- **Footer:** the 🌿 herb is gone. A drawn green cannabis fan leaf (`res/drawable/ic_cannabis_leaf.xml`, 7 serrated leaflets, generated from geometry — script at `/tmp/make_leaf.py`, preview at `/tmp/leaf-preview-white.png`) now sits next to "Made with" in the footer on all three screens, sized 16 dp.
- **Battery optimization:** Settings has a "Keep alerts running" section showing whether the app is exempt from battery optimization (`PowerManager.isIgnoringBatteryOptimizations`) and a button that opens the app's page in the system settings so the user can set it to Unrestricted. If not exempt, Home shows a one-time dismissible card pointing to Settings. No `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission and no whitelist intent — the manual settings route is the Play-policy-safe path. Status is re-checked on every app resume.
- **Play release:** compileSdk/targetSdk 36 (Android 16, required for new submissions since Aug 31, 2026), AGP 8.10.1, Gradle 8.11.1, `enableEdgeToEdge()` in MainActivity (Scaffold padding already handles the bars). Signed release AAB via the upload keystore in `~/workspace/checkpoint-app-release/` (never in the repo; `keystore.properties` is gitignored). Privacy policy (`PRIVACY.md`) and store listing (`STORE_LISTING.md`) live there too, plus the 512×512 icon and 1024×500 feature graphic made from the launcher icon. Privacy policy also copied into the project root for a later GitHub push.
- **Release AAB (verified Nov 20):** `app/build/outputs/bundle/release/app-release.aab` (18.9 MB). Bundletool manifest dump confirms package `com.checkpointalerts.app`, versionCode 4, versionName "1.3", compileSdk 36. Signed with the upload keystore — `jarsigner -verify` says "jar verified" and `apksigner verify` on a universal APK built from the AAB shows the signer's SHA-256 matching the keystore's certificate (14:18:28:FB…). Unit tests: 8/8 pass (TennesseeSourceTest 4, TennesseeFetchTest 2, RefreshWorkerTest 2).
- **Still needed from Joshua:** Play developer account ($25 + ID check), 2+ phone screenshots once the list loads, 12 testers opted in for a 14-day closed test before production access.

## v1.3.3 (Nov 20, 2026) — versionCode 7
- **About this data:** simplified to the single sentence "Checkpoint listings come straight from the Tennessee Highway Patrol's office."
- **Time removed everywhere:** THP doesn't release times, so the app no longer shows a time anywhere — no "Time not listed" in the list or the detail screen, no time in notifications, and `timeText` is gone from the Checkpoint model, the THP parser, and the JSON cache (old caches with a `time` field still load fine — the field is just ignored). List cards now show just the date label ("Today", "Tomorrow", or e.g. "Fri, Nov 20"). Settings footer now reads v1.3.3.
- **Footer:** now reads "Made with [leaf] in mind" — "in mind" added after the weed leaf at Joshua's request.
- Same signature as v1.3.2, so it installs over it. Still not verified on a real phone: the list must be seen loading before anything goes to Play. Note: the signed release AAB was built from the earlier About-only v1.3.3 — rebuild it (`bundleRelease`) before any Play submission so it matches this APK.

## Build
- Native Android (Kotlin). Toolchain setup (JDK 17 + Android SDK) delegated to subagent Nov 20, 2026 — pending report.
- Deliverable: APK installable on the user's moto g 2025.

## Toolchain (ready Nov 20, 2026 — test APK built OK)
- JDK: /home/hatch/jdk/jdk-17.0.21.1+2 (Eclipse Temurin 17.0.21.1+2); Gradle 8.7 at /home/hatch/gradle/gradle-8.7; Android SDK at /home/hatch/Android/Sdk (cmdline-tools 17.0, platform-tools 37.0.3, build-tools 34.0.0, android-34). Env: ~/android-env.sh (source it first — sets JAVA_HOME/ANDROID_HOME/PATH and starts the local proxy the VM needs for network).
- Test APK built Nov 20 (gradle assembleDebug, BUILD SUCCESSFUL in ~3 min): ~/workspace/android-test-app/app/build/outputs/apk/debug/app-debug.apk. Full notes: ~/workspace/android-setup.md.
- v1.3 toolchain: SDK 36 (platforms;android-36 rev 2, build-tools 36.0.0), AGP 8.10.1, Gradle 8.11.1 at /home/hatch/gradle/gradle-8.11.1. Upload keystore (RSA 2048, alias `upload`, 10,000-day validity) at ~/workspace/checkpoint-app-release/checkpoint-alerts-upload.keystore; password file + keystore.properties alongside it (chmod 600, gitignored, never in the repo). After the Nov 20 service restart the Gradle cache was wiped and the egress CA had rotated — fix was deleting the stale `egress-bundle-*` aliases from the JDK cacerts and re-running ~/android-proxy/import-ca.sh (121 certs re-imported), then a ~10 min cold build.
- Still missing: no emulator images (test on physical phone + adb), no release keystore (debug signing only), Kotlin plugin to be added by the app build. Gradle heap capped at 1536 MB, daemon off.

## v1.3.6 (Nov 29, 2026) — color scheme, versionCode 10
- Joshua's scheme, both modes: Facebook blue #1877F2 highlights.
- Dark mode: black background (#000000), dark gray #242526 cards/boxes, white text, secondary text #B0B3B8.
- Light mode: white background, light gray #F0F2F5 cards/boxes, black text (#050505), secondary text #65676B.
- Android: `CheckpointAlertsTheme` in MainActivity.kt now uses fixed custom Material 3 light/dark schemes, no dynamic/wallpaper colors, follows the system light/dark setting. Theme XML uses the valid platform Light parent in values/ (white window background) and the dark platform parent in values-night/ (black window background); Theme.Material.DayNight is AppCompat-only and AAPT rejects it.
- iOS: new `Views/AppColors.swift` with the same dynamic colors (#1877F2, black/white background, #242526/#F0F2F5 cards), app tint set to Facebook blue, lists use the app background, rows use the card background. Version 1.1 (build 2).
