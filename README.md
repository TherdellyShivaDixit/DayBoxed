# DayBoxed (Android • Kotlin + Jetpack Compose)

A minimalist, Letterboxd-inspired daily micro-diary Android app with 0.0–5.0 half-star ratings, Google Drive backup (`My Diaries/dayboxed_backup.json`), week/month progress histograms, "On This Day" highest-rated memories, and exact daily alarms.

## Features Implemented
- **Minimal Letterboxd Palette:** Charcoal `#14181C`, Slate `#1F262E`, Signature Green `#00E054`.
- **Separate Diary Profiles:** Personal and Professional diaries are separate, with support for custom profiles.
- **Half-Star & Zero-Star Logging:** Interactive drag/tap 0.0★ to 5.0★ (0.5 increments), 200-character limit, auto-selected today's date with Material 3 date picker to log or edit any past day.
- **Google Drive Sync (`My Diaries`):** Connects to your Gmail via Google Sign-In (`drive.file` scope), auto-backs up on save, and restores/merges seamlessly on a new phone.
- **On This Day Memories:** Shows the highest-rated entry from previous years for today's month & day (or stacks all tied winners), compares today's rating against your best year, and fires a **3:00 AM** home screen notification.
- **Smart Daily Reminders:**
  - Configurable end-of-day and morning times; reminders identify the profiles that still need a log.
  - The 3:00 AM On This Day memory notification is always scheduled across profiles.
  - Automatically rescheduled across phone reboots via `BootReceiver`.
- **Week & Month Progress:** Rating distribution histogram (0★–5★), averages, logged days, 7-day interactive strip, and monthly color-intensity heatmap.

## Quick Setup in Android Studio
1. Unzip `DayBoxed-Android.zip` and open the `DayBoxed` folder in **Android Studio**.
2. Wait for Gradle Sync to finish (uses Kotlin 2.0.21, AGP 8.7.3, Compose BOM, Room + KSP).
3. Run the app on your Android phone or emulator — local logging, Progress, Memories, and Notifications work immediately offline.

## Enabling Google Drive Backup (5-Minute One-Time Setup)
Because Google Sign-In verifies your app's debug signing fingerprint, register your package once in Google Cloud Console:
1. Open [Google Cloud Console](https://console.cloud.google.com/) and create a project named **DayBoxed**.
2. Go to **APIs & Services → Library**, search **Google Drive API**, and click **Enable**.
3. Go to **APIs & Services → OAuth consent screen**:
   - Choose **External** → enter App Name `DayBoxed` and your Gmail as developer/support email.
   - Add scope: `https://www.googleapis.com/auth/drive.file`.
   - Under **Test users**, add your own Gmail address.
4. The project uses `app/dayboxed-debug.keystore` for a stable debug signing fingerprint. Get it with:
   ```bash
   keytool -list -v -keystore app/dayboxed-debug.keystore -storetype PKCS12 -alias androiddebugkey -storepass android
   ```
5. Go to **APIs & Services → Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.dayboxed.app`
   - SHA-1 certificate fingerprint: paste the SHA-1 from step 4.
   - Click **Create** (no JSON file download needed for `play-services-auth` Android OAuth client).
6. Open DayBoxed → **Settings** → tap **Connect Gmail & Google Drive**. Your backup will appear in Google Drive under `My Diaries/dayboxed_backup.json`.

## Building an Installable APK Without Android Studio (GitHub Actions)
This project includes `.github/workflows/build-apk.yml` so you can compile the APK in the cloud and download it directly on your phone:
1. Create a new repository on GitHub and push/upload the contents of the `DayBoxed` folder (make sure `.github/workflows/build-apk.yml` is at the repo root).
2. Open the **Actions** tab → select **Build DayBoxed Android APK** (starts automatically on push, or tap **Run workflow**).
3. Wait ~3 minutes, scroll to **Artifacts**, and tap **DayBoxed-debug-apk** to download `app-debug.apk` directly onto your Android phone.
4. Open the downloaded `.apk` on your phone (allow "Install unknown apps" when prompted).

The local debug keystore is intentionally excluded from Git. GitHub-hosted Actions cannot use the same fingerprint without transferring that private key, so hosted builds use their runner's default debug keystore; use a privately managed self-hosted runner if identical CI signing is required.

