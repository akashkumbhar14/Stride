# Stride development log

This is the working record. [README.md](README.md) is the public guide for running and copying the project.

## Working agreement

Work on one approved step at a time. At the end of each step, record the changes, verification results, outstanding issues and next decision here. Update README.md with delivered features, instructions, changed folders and libraries. Ask Akash before beginning the next step. A proposed feature remains pending until implemented and tested.

## Milestones and acceptance checks

| Step | Scope | Check before moving on |
| --- | --- | --- |
| 1 | Android Studio project, wrapper, starter activity and two documentation files | Build a debug APK and verify that it opens on a test device. |
| 2 | Today, Plan, Focus and Reports screen structure, bottom navigation, dark/light switch, 15 dp card corners | Visit every tab, check small screens, rotate, restart and confirm the selected theme persists. |
| 3 | Local routine storage, multiple custom tasks, nested checklists, work schedule, recurring days and reminders | Complete individual steps, close and reopen, check day rollover, skipped days, edits and historical records. Count a parent task once. |
| 4 | Subject management, repeatable Complete revision action, SSB groups and group-specific tasks | Add a subject, log three revisions and confirm the count stays at three after restart. Check separate group progress and one daily revision credit. |
| 5 | Subject picker, topic entry, timer, session logs, optional calls-only focus rule | Check pause, resume, cancellation, background use, permission denial and automatic rule cleanup. Confirm logged time excludes pauses. |
| 6 | Weekly and monthly calendars, task breakdown, revision counts, study duration, streaks, badges and ratings | Verify seven days per week, correct month length, leap years, period boundaries and task totals against sample records. |
| 7 | Integrated testing and APK handoff | Build from a fresh checkout, check offline operation, device behavior, accessibility and installation. Document any outstanding limits and release signing requirements. |

## Step 1 · Setup · 20 December 2026

- Started with an empty project directory. Created a single Android app module, Kotlin launcher activity, vector checkmark and string resources.
- Added Gradle 9.4.1 wrapper scripts, plugin versions, Compose dependencies and Git ignore rules. The machine-specific SDK path stays in ignored local.properties.
- Minimum supported Android version is 10 (API 29). Compile and target SDK are 36. Debug application ID is dev.stride.routine.
- The only current UI is the setup confirmation. No task data is collected. No tracker permissions are requested.
- Preliminary model and service-related drafts made before the step-by-step request were set aside locally in ignored .drafts/. They are incomplete and excluded from the app and publication. Review them only when the relevant milestone is approved.
- No GitHub repository was created or uploaded.

### Verification

- The initial build overlapped a resource edit and failed to find the app name. The resource is present in the completed setup.
- Passed: `./gradlew clean assembleDebug` on Windows via gradlew.bat, 37 tasks executed. Generated `app/build/outputs/apk/debug/app-debug.apk`.
- Gradle packaged the AndroidX graphics path native library without stripping symbols. This did not prevent the debug build.
- Passed: installed the debug APK on a temporary read-only Medium Phone API 36.1 emulator. Cold launch returned OK. An Android System UI timeout dialog appeared during startup. After choosing Wait, the UI hierarchy confirmed package `dev.stride.routine` displayed “Stride” and “Setup complete · 0.1.0”. No physical phone was tested.

**Step 1 complete.** Akash approved Step 2.

## Step 2 · Navigation and themes · 20 December 2026

- Replaced the setup screen with four Compose tabs, Android Back handling, scrollable layouts and 15 dp cards. Version 0.2.0 uses Material Icons Extended 1.7.8.
- Added dark and light palettes, matching status bar icons and a SharedPreferences theme setting. Each tab retains its own preview state when switching tabs.
- Included clearly marked examples of expandable checklists, independent revision buttons, SSB groups, subject and topic selection, duration choices and two calendar layouts.
- No live tracking, database, permissions, background services or timer yet. Only the display preference persists across a fresh launch.
- Updated README.md with the new file layout, library and instructions for trying each screen.

### Verification

- Gradle assembleDebug passed. The compiler flagged the non-mirrored MenuBook icon as deprecated. The English layout uses this icon for the subject selector.
- Installed on a temporary Android API 36.1 emulator. The initial cold launch exceeded the adb wait timeout. A retry of the UI inspection showed Today and an empty crash log.
- Visited all four tabs. Exercise expanded to five items. The Geography revision example changed from 2 to 3 independently of Biology. Choosing 45 minutes changed the timer display to 45:00.
- Verified that Weekly displayed 9–15 November and 38/49 completed. Monthly displayed all 30 dates of November 2026 and 166/210 completed.
- Checked the Reports layout at 320 dp width and rotated to landscape. Monthly remained selected, and all four tabs stayed available. Restored the temporary display settings.
- Switched to light mode, force-stopped the app and confirmed a successful cold restart with light mode retained. Switched back to dark. Physical devices remain untested.

**Step 2 complete.** Akash approved Step 3.

## Step 3 · Daily routines · 20 December 2026

- Switched Today to the private Room database. Version 0.3.0 includes a versioned schema, Room 2.8.4, KSP 2.3.4 and WorkManager 2.10.5.
- Seed seven editable routines once, with no completed tasks or reminders. Today shows scheduled tasks by workday slot, counts each parent once and sums remaining estimated minutes. All tasks includes routines off today.
- Added a task form with one subtask per line, time slot, estimate and daily, weekday, custom or today-only scheduling. Added confirmation before removing a task.
- Checkmarks are keyed by local calendar date. Earlier days are read-only. Editing closes the prior version and carries matching checklist items into the new version. Removing a routine retains earlier days.
- Optional reminders use notification access and approximate WorkManager scheduling. Past times are skipped, and the worker checks completion before posting. A reminder does not change DND.
- Updated README.md with instructions for tasks, storage, tests and libraries. Plan, Focus and Reports still use demonstration data.

### Verification

- Built both APKs with Gradle assembleDebug and assembleDebugAndroidTest. The preliminary dependency build ran before the reminder source was complete. The final combined build passed.
- Five instrumentation tests passed on the temporary API 36.1 emulator. Tests covered subtask completion and reset, history after edits/deletion, no reseeding after removing all tasks, weekday/custom/one-off reminder dates, and actual notification delivery versus suppression for completed tasks.
- The delivery test used immediate WorkManager requests with notification access granted on the disposable emulator. Actual scheduled times can vary with device power management.
- UI smoke check: Wake up moved progress to 1/7. Run moved Exercise to 1/5, leaving the parent incomplete. Adding Walk for 15 minutes moved the total to 1/8 and planned time to 170 minutes. A force-stop and relaunch preserved both counts and the new estimate.
- Both cold starts exceeded the adb wait timeout. The UI appeared afterward and the restart check passed. No physical phone was tested.

**Step 3 complete.** Akash approved Step 4.

## Step 4 · Study planning · 20 December 2026

- Replaced Plan examples with saved subjects, daily selection, repeatable revision entries, individual and combined history, and editable SSB groups. Removing a subject archives it so revision history remains available. Workday totals use actual scheduled tasks.
- Added Room schema 2 and an explicit migration from schema 1. Starter titles receive Plan links. Renamed tasks can be linked manually in Today's editor. No new runtime libraries.
- A revision records a timestamp for its subject and completes the scheduled revision task once. SSB selections retain independent daily checklists. Today and Plan update one another for the selected group. Prior dates retain snapshots.
- Updated README.md with usage, linking and storage details. Only Focus and Reports still use sample data.

### Verification

- Built isolated debug and instrumentation APKs with the isolatedTest Gradle property. The existing visible emulator could not run a second instance, so testing used a separate application ID on that emulator.
- All three Plan tests passed, covering schema upgrade with an existing mark and reminder, repeated revisions and archiving, and two-way checklist sync with group switching and day rollover. Four existing routine checks also passed. The opt-in notification test was skipped this time.
- UI check in the isolated package: selected Biology, tapped Complete revision three times, inspected three timestamps, confirmed Today showed 1/7 and selected Screening with 1/3 checked. Both selections and counts survived restart. Screenshots show test data.
- Removed the temporary packages. Rebuilt the normal app and upgraded dev.stride.routine in place. Verified version 0.4.0, seven scheduled tasks, the saved light theme and the live Plan tab. No physical device test.

**Step 4 complete.** Akash approved Step 5.

## Step 5 · Focus timer · 20 December 2026

- Replaced the Focus sample with saved Plan subjects, topic input, four duration presets and a custom 1–240 minute option. The current Plan selection is the default. Starting a timer does not silently complete a task.
- Added Room schema 3 and migration 2 → 3. History retains subject names, topics, dates, target durations and measured active time. Today sums saved elapsed time by the session start date.
- Added a foreground countdown service, bounded wake lock, notification actions, completion notice, early save, discard confirmation and checkpoint recovery. The service releases its lock and calls-only rule on pause or finish.
- Optional Do Not Disturb uses a Stride-owned AutomaticZenRule. The user must grant access. The timer continues without the rule if permission is unavailable.
- Updated README.md with operation, timing limits, settings and source layout. Reports is still the Step 2 sample.

### Verification

- The isolated test build passed elapsed-time, pause, cap, reboot checkpoint, history, discard and chained migration checks. Notification actions paused, resumed and saved a session. A one-minute background countdown saved 60 seconds. The no-access test left calls-only mode disabled.
- Verified calls-only policy independently on a new disposable API 36.1 emulator. Android reported priority mode, calls from anyone, disallowed messages and alarms, then removal of the Stride rule and restoration of the original filter. Access was revoked after the test. No call was placed and no physical phone was tested.
- The first small-screen check showed that the start button required scrolling. Moved custom duration to the pencil beside the presets and reduced the timer ring to 180 dp.
- Rechecked the smaller device. Start focus was visible, and Geography → River systems saved 13 seconds after pausing and finishing early. The screenshot under app/build/screenshots/Focus-step5.png shows that test session.
- Removed the disposable device and isolated packages. Rebuilt the regular APK, upgraded the existing app in place and verified version 0.5.0, seven tasks, light mode and a clean Focus history. Left the visible emulator on Focus without granting DND access to the regular app.

**Step 5 complete.** Akash approved Step 6.

## Step 6 · Reports · 20 December 2026

- Replaced the last preview with live Room queries, calculated off the UI thread. Version 0.6.0 reuses schema 3 and the existing dependencies.
- Added Monday–Sunday and calendar-month reports, date navigation, a completion heatmap and individual day details. The summary includes scheduled tasks, rating, saved study duration, revision events and perfect days.
- Added missed-task ranking, subject time and revisions, current and longest streaks, and five badges based on all activity up to the report cutoff. The score includes today's scheduled tasks. Today's open tasks are pending and do not break a streak before midnight.
- Updated README.md with date, aggregation, score and streak rules. Equal task titles share one breakdown row. Subject totals use stable subject IDs, including archived subjects.

### Verification

- Six report tests passed on an isolated application ID. They cover leap years, weeks across New Year, all month lengths, rating boundaries, empty dates, rest days, unfinished today, streaks, badges, archived subjects, repeated revisions, versioned task edits, partial checklists and finished versus running sessions.
- Generated 35 days of test history only in the isolated build. The weekly report showed 33/49 tasks, 2h 21m and four revisions. The month through 20 December showed 106/140, 9h 30m and 13 revisions. The preceding month showed 91/112. Independent calculations matched.
- Checked the 1 December details, including five done, two missed, a 39-minute study session and one revision. The visible emulator's screenshot readback produced distorted images and OpenGL errors. Retried with a disposable software-rendered emulator.
- Repeated all six checks successfully on the disposable emulator. Captured Weekly.png, Monthly.png, Monthly-light.png and Day-details.png in app/build/screenshots using isolated test data. Removed the temporary device and test packages.
- Built the regular APK, upgraded the visible emulator in place and opened Reports. Confirmed version 0.6.0, the saved light theme and live totals rather than the isolated fixture. No physical phone was tested.

**Step 6 complete.** Akash approved Step 7.

## Step 7 · Personal build and handoff · 20 December 2026

- Set version 1.0.0 (code 7). Fixed a Focus form bug where changing the planned subject could leave a draft topic attached to the wrong subject. Updated installation, update, signing and isolated test instructions in README.md.
- Built a fresh source copy with cached dependencies in Gradle offline mode. The copy excluded personal SDK paths, build outputs and the IDE-generated daemon preference. Both the normal debug build and unsigned release build succeeded. Android apksigner verified the installable debug APK using signature scheme v2. The package has no INTERNET permission.
- The first emulator run reported a bind-application timeout during overlapping Gradle work. Retried after release compilation. Lint found a drive-letter escape error in the local SDK path, which was corrected.
- Keep the existing signing identity to update without losing data. No production credentials, store upload or GitHub publication were performed. Physical phone behavior, including calls and manufacturer-specific battery controls, remains unverified.
- Repeated the instrumentation suite after compilation. Android reported 19 tests with zero failures. Seventeen executed, including reminder delivery and background timer controls. Two gated checks (temporary-device DND and populated reports) were previously verified during Steps 5 and 6.
- Final debug lint passed with zero errors and 18 warnings. These cover SDK and dependency versions, preference writes, Kotlin helpers and Android backup configuration. The APK manifest has no internet permission.
- The first update stalled in Android's installer. Restarted only the emulator and installed 1.0.0 over 0.6.0 without uninstalling Stride. Seven tasks and five revisions remained. Completion changed from 0/7 before to 5/7 after, and the selected theme also changed. Both Today and Reports agreed on 5/7. The cause of the changes was not established.

**Step 7 complete for the personal build.** The debug APK and portable source ZIP are in dist. Release signing and physical-device verification are outstanding before public distribution.

## Improvement 1 · Backup and restore

- Added a versioned JSON export and import through Android's document picker. Restore confirms replacement and uses a database transaction. Active sessions and theme preferences are excluded. Restore is blocked during an active session.
- The backup contains private information in plain text. The interface explains this and the README covers safe storage.
- Isolated Android test passed for round-trip routines, marks and revisions, invalid JSON preservation and active-session protection.

## Improvement 2 through 7 · Planning and tracking

- Added dated shift entries and suggested start times for unfinished routines, a spaced revision queue, recurring weekly goals, session statistics, SSB practice notes and timed sleep logs.
- Added Room schema 4 and backup format 2. The app still accepts format 1 backups. Planning records share one table, and replacing saved data requires confirmation.
- Built Stride 1.2.0. Four isolated Android tests passed, including migration, legacy backup restore, planner data round trip and duplicate review completion protection. Opened the Sleep entry form and saved weekly targets through the emulator UI.

