# Stride

Stride is an Android routine tracker for people balancing work, study, fitness and SSB preparation.

**Version 1.2.0 · Planning and tracking.** All four screens use your local data. See [PROGRESS.md](PROGRESS.md) for verification and limitations.

## Backup and restore

Tap the download icon in the top bar. Choose **Export backup** and save the JSON file using Android's file picker. The file includes routines, checkmarks, subjects, revisions, SSB plans, finished study sessions, schedules, goals and logs. Theme settings and active timers are excluded. Backups from 1.1.0 can still be restored.

## Use planning and tracking tools

- **Plan → Work schedule** accepts dated shifts, including overnight hours, or `Off`. Review today's suggested starts for unfinished tasks. Suggestions are advisory and use a 06:00 planning start. Reminders can still be set in Today.
- **Plan → Revision planner** accepts a topic and study date, with an optional subject link. Reviews are due 1, 3, 7 and 14 days after study. Completing a linked review adds to the subject's revision history.
- **Plan → SSB practice log** records a group or exercise, time practiced and free-form scores or feedback.
- **Plan → Sleep log** takes the wake date and bedtime-to-wake time. It handles midnight and shows average time for entries in the last seven days. Logging is manual.
- **Reports → Weekly goals** shows progress toward recurring study minutes, completed tasks and SSB practice minutes. Study analytics also show session count, study days and average session length for the selected period.

To restore, finish or discard any active timer, choose **Import backup**, select the file and confirm replacement. Export your current data first if you need to keep it. Backup files contain private study topics and history and are unencrypted. Keep them in a trusted location. Imports are limited to 32 MB.

## Install on your phone

For Android 10 or newer, transfer the debug APK from the build owner to your phone and open it in Files. If prompted, allow that file manager to install this APK and turn the permission back off afterward. Alternatively, use Android Studio's Run button with USB debugging enabled. No account is required.

To update, install over the existing copy with the same application ID and signing key. A new computer usually creates a different debug key. If you need to switch signing keys, verify that your backup is saved somewhere outside the app before uninstalling.

## Use Today

1. Start with seven editable routines, all unchecked. Tap **+ Add task** or the pencil beside an existing task. Set the name, estimated minutes (0 for an untimed task), and optional subtasks, one per line.
2. Choose **Before work**, **Lunch break** or **After work**. Choose daily, weekdays or today only. Toggle individual weekdays for a custom schedule. Use **All tasks** to manage routines that are off today.
3. Optionally select **+ Reminder** and allow notifications. Choose a future local time. Android schedules approximate reminders and can delay them. Completed tasks are skipped. Clear the time to disable a reminder.
4. Expand a checklist and tick individual steps. All steps must be checked to finish the parent. Checking a parent sets all its steps at once. Each scheduled parent contributes one task to the daily total. Remaining minutes sum the full estimates of unfinished tasks.
5. Use the date arrows to review earlier days. A new local date starts a fresh checklist. Editing or deleting changes today and future dates only. Matching subtask names retain their checkmarks on edit. To delete, scroll to **Delete task** in the editor and confirm.

Data stays in the app's private Room database. Manual backup and restore are available through the top bar. Clearing app storage or uninstalling deletes local history. Install updates with the same app ID and signing key to preserve data.

## Use Plan

1. Under **Subjects**, select the circle beside a subject to use it today. Add a subject with **+ Add subject**. The pencil opens rename and removal controls.
2. Tap **Complete revision** under the subject you revised. Each tap adds one timestamped entry, even if you revised that subject earlier in the day. It also checks the scheduled Revision task once. Checking a generic task in Today does not create a subject revision.
3. The history icon opens one subject's records. **All revision history** includes removed subjects. Removing a subject archives it and retains earlier records.
4. Open **SSB groups** to choose Screening, Psychology, GTO or Interview. Add a group with a name and one task per line. Select its circle to show the checklist. The pencil lets you edit tasks or remove a group.
5. Check a group task in either Plan or Today. Switching groups preserves each group's progress separately. Only the selected group contributes to the linked SSB routine. The next day starts with fresh selections and checklists.

The original Study one topic, Revision and SSB screening routines have Plan links. A selected group replaces the default SSB steps for that day. If you renamed or removed a starter routine before upgrading, use the pencil or add a task in Today, then scroll to **Plan link**. Each link can belong to one active routine. Select None to release a link before assigning it elsewhere. Off-day routines do not earn completion credit.

## Use Focus

1. Choose a saved subject and enter a topic. Focus defaults to today's Plan selection when available. Switching subjects in Focus does not rewrite the daily plan.
2. Pick 15, 25, 30 or 45 minutes, or tap the pencil beside the presets to enter 1–240 minutes. Tap **Start focus**. Allow notifications to see the countdown and controls outside the app. You can use the timer without notifications.
3. **Pause** excludes break time. **Resume** continues the countdown. **Finish & save** records only elapsed study time. **Discard session** removes the current session after confirmation. At zero the session saves automatically.
4. Open **History** in Focus to see dates, subjects, topics and actual versus planned durations. Today shows saved study time. Sessions count toward the local date they started, including sessions that cross midnight. Mark tasks and revisions separately when you finish them.

### Optional calls-only mode

Turn on **Do Not Disturb** in Focus before starting and grant Stride access in Android settings. The temporary rule allows calls from anyone and can silence alarms, messages and media. Other Android modes or volume settings can still silence calls. Stride removes its own rule on pause, finish or discard. If access is denied, the timer works without the rule. Check Android's Modes or Do Not Disturb settings if you force-stop the app or revoke access during a session.

The countdown uses Android elapsed time and a bounded CPU wake lock while running. Pausing releases the lock. The service checkpoints progress every 30 seconds. Reopening on the same boot can recover a running countdown up to its target. After a reboot, an interrupted session resumes in a paused state at the last checkpoint.

## Use Reports

- Choose **Weekly** for Monday through Sunday or **Monthly** for a calendar month. Use the arrows to browse periods or **Back to current period** to return.
- Tap a date for scheduled tasks, individual checklist steps, saved topics, durations and revision counts. The heatmap uses five levels from zero to complete. Unscheduled and future dates have no fill. Today has an amber outline.
- The score divides completed parent tasks by scheduled parent tasks through today. Subtasks never count twice. Future dates, days before a task existed and rest days add nothing to the denominator. Today is provisional. Misses count only after the day ends.
- The task list groups identical titles together and sorts by most missed, then lowest completion rate. A renamed routine appears under its earlier name for earlier days. Study totals count finished sessions by start date. Repeated revisions count individually even when the daily task is already done.
- A perfect day means all scheduled tasks are complete. Streaks count consecutive perfect scheduled days, skipping rest days. An unfinished day breaks the streak only after midnight. Streaks and badges use all activity up to the selected period's end or today, whichever comes first.
- Tap the sun or moon on any screen to switch themes. Use the bottom bar to change tabs. Android Back returns to Today from the other tabs.

### Performance ratings

| Completion | Rating |
| --- | --- |
| 90–100% | Excellent |
| 75–89% | Good |
| 60–74% | Average |
| 40–59% | Needs improvement |
| 0–39% | Poor |

Percentages round down to whole numbers. Periods with no scheduled tasks have no rating. All screens work offline.

## Open and run

1. Install Android Studio with support for Android Gradle Plugin 9.2.1. In SDK Manager install Android SDK Platform 36, Android SDK Build-Tools 36.0.0 and Android SDK Platform-Tools. Use JDK 17 for Gradle. The first sync needs internet access.
2. Open the directory containing `settings.gradle` in Android Studio. Select the project root instead of the nested `app` directory. Allow Gradle sync to finish. Android Studio normally creates `local.properties` with the local SDK path.
3. In Device Manager start an emulator running Android 10 or newer, or connect a phone with USB debugging enabled and approve the computer on the phone.
4. Select the **app** run configuration and your device. Click **Run ▶**. Confirm Today opens with the progress ring and four tabs.
5. To resume development later, reopen the same project from Recent Projects. Edit `MainActivity.kt` or resources, run again, and check the Build and Logcat panels for errors.

### Windows PowerShell

Run from the repository root with JDK 17 on PATH. If the SDK path is missing, set `ANDROID_HOME` to your SDK directory or open the project in Android Studio first.

```powershell
.\gradlew.bat --version
.\gradlew.bat assembleDebug
# With one emulator or test device connected
.\gradlew.bat installDebug
adb shell am start -n dev.stride.routine/.MainActivity
# Run database and schedule checks on a dedicated test emulator
.\gradlew.bat connectedDebugAndroidTest
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It is for testing. A Play Store release needs a separate signing key and release build. On macOS or Linux use `./gradlew` in place of `.\gradlew.bat`.

## Prepare a signed release

1. In Android Studio choose **Build → Generate Signed Bundle / APK**. Choose APK for direct distribution or Android App Bundle for Play.
2. Select the app module. Create or select a private signing key outside the repository. Securely back up the key and passwords. Never commit them.
3. Select the release variant and build. Install on a clean test device. Use a separate application ID for side-by-side installation with a differently signed debug copy.
4. Keep the same release key and increase `versionCode` for future updates. Review foreground-service declarations, notification behavior and Do Not Disturb access on a physical phone before publication.

For isolated testing use `.\gradlew.bat -PisolatedTest assembleDebug assembleDebugAndroidTest`. The test app ID ends in `.plancheck`. Use only a disposable test installation, as tests can write records. Enable notifications for the isolated app before testing its notification controls. Rebuild without the flag for the normal APK.

## Create your own copy

After this repository is on GitHub, choose **Fork** to copy it to your account. Replace YOUR-USERNAME and REPOSITORY below with the fork owner and repository name.

```powershell
git clone https://github.com/YOUR-USERNAME/REPOSITORY.git
Set-Location REPOSITORY
git switch -c my-changes
```

Open the cloned folder using the instructions above. For an independently installable app, change `applicationId` in `app/build.gradle` to a unique ID such as `com.example.mystride` and change `app_name` in `strings.xml`. Keep the Kotlin package and namespace together. If you change the app ID, launch through Android Studio or update the adb command with the new ID and the fully qualified activity class. A source copy does not include personal device data.

## Publish this local project to GitHub

For the project owner starting with a local folder, create an empty GitHub repository without a generated README or license. Install Git and authenticate to GitHub. Run these commands from the project root only for the first publication. Replace the example URL.

```powershell
git init -b main
git add .gitignore README.md PROGRESS.md settings.gradle build.gradle gradle.properties gradle gradlew gradlew.bat app
git update-index --chmod=+x gradlew
git status --short
git diff --cached --stat
```

Review the staged files before publishing. Keep the Gradle wrapper JAR. Exclude local SDK paths, private keys, credentials, logs, IDE state and generated builds. Then run

```powershell
git commit -m "Set up Stride Android project"
git remote add origin https://github.com/YOUR-USERNAME/REPOSITORY.git
git push -u origin main
```

For later changes, review `git status`, stage the intended files, commit and push to the appropriate branch. A public repository makes source code visible. Choose a license before granting reuse rights.

## Project structure

```text
Stride/
├── app/
│   ├── build.gradle                       Android versions and app libraries
│   ├── schemas/                           Versioned Room database schema
│   ├── src/androidTest/                   Database and reminder checks
│   └── src/main/
│       ├── AndroidManifest.xml            Launcher and app configuration
│       ├── java/dev/stride/routine/
│       │   ├── MainActivity.kt            Entry point, navigation and theme preference
│       │   ├── Theme.kt                   Palettes and shared Compose components
│       │   ├── Today.kt                   Daily progress, history and checklists
│       │   ├── TaskEditor.kt              Task form, schedule and reminder settings
│       │   ├── Routines.kt                Room tables and transactional updates
│       │   ├── Reminder.kt                Schedule and deliver task reminders
│       │   ├── Plan.kt                    Subjects, history and SSB group editor
│       │   ├── Study.kt                   Planning tables, queries and v1 → v2 migration
│       │   ├── Focus.kt                   Subject picker, countdown and history
│       │   ├── Session.kt                 Study time model and v2 → v3 migration
│       │   ├── FocusService.kt            Background timer and notification actions
│       │   ├── FocusRule.kt               App-owned calls-only rule
│       │   ├── Analytics.kt               Periods, scores, streaks and badges
│       │   └── Reports.kt                 Live reports, heatmap and date details
│       └── res/
│           ├── drawable/                  Launcher and notification icons
│           └── values/strings.xml         User-facing strings
├── gradle/wrapper/                        Pinned Gradle distribution and launcher
├── gradlew, gradlew.bat                   Unix and Windows build commands
├── settings.gradle                        Modules and dependency repositories
├── build.gradle                           Build plugin versions
├── gradle.properties                      Build settings
├── README.md                              Setup, usage and contribution guide
└── PROGRESS.md                            Implementation log and milestone checks
```

## Technology

| Component | Version | Purpose |
| --- | --- | --- |
| Android SDK | Minimum 29, compile and target 36 | Android 10 and newer |
| Gradle wrapper / Android Gradle Plugin | 9.4.1 / 9.2.1 | Reproducible builds and built-in Kotlin support |
| JDK / Kotlin Compose plugin | 17 / 2.2.10 | Compile Kotlin UI code |
| AndroidX Activity Compose | 1.11.0 | Host Compose in the launcher activity |
| Compose BOM / Material 3 | 2025.10.01 / BOM-managed | Align Compose versions and render screens |
| Material Icons Extended | 1.7.8 | Navigation, task and theme icons |
| Android SharedPreferences | Android SDK | Store the light or dark theme preference |
| Foreground service and AutomaticZenRule | Android SDK | Countdown and optional calls-only mode |
| Room / KSP | 2.8.4 / 2.3.4 | Offline SQLite storage and generated database code |
| WorkManager | 2.10.5 | Approximate background reminders |
| AndroidX Test Runner / JUnit extension | 1.6.2 / 1.2.1 | Emulator instrumentation tests |

The notification delivery test requires an isolated disposable emulator with notification permission and the instrumentation argument `disposable=yes`. It is skipped during normal test runs because it creates temporary tasks and posts a notification.

