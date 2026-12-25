# Reps

Offline-first Android strength, cardio, body, and zero-battery automatic sleep tracker built in Kotlin + Jetpack Compose + Room SQLite.

## Data Ownership & Sync Model

| Dataset | Owner | Sync Direction | Wire Contract |
| :--- | :--- | :--- | :--- |
| **Workouts & Templates** | App (Room SQLite) | `App -> Sheet` (+ optional `Health Connect`) | `{"token":"...","type":"workouts","csv":"<10-col FitNotes CSV>"}` |
| **Sleep (`AUTO` / `MANUAL`)** | App (`UsageStatsManager` + Health Connect steps) | `App -> Sheet` | `{"token":"...","type":"body","date":"YYYY-MM-DD","weight":null,"waist":...,"sleep":...,"sleepStart":...,"sleepEnd":...,"sleepSource":"AUTO\|MANUAL"}` |
| **Daily Weight (kg)** | Common Google Sheet (LLM-logged) | `Sheet -> App` (+ optional `Health Connect`) | `{"token":"...","type":"pull_weights"}` -> `{"ok":true,"entries":[{"date":"YYYY-MM-DD","weight":102.0,...}]}` |
| **Daily Steps** | Android Health Connect | `Health Connect -> App -> Sheet` | `{"token":"...","date":"YYYY-MM-DD","steps":<int>}` (yesterday & today in local timezone) |

See [`docs/Code.gs`](docs/Code.gs) (or tap **Copy Code.gs** inside **Sync & Backup**) for the drop-in Google Apps Script receiver matching the `Daily`, `Body`, and `Workouts` tabs.

## Core Capabilities

1. **Pixel-Locked Gym Logging (`Log`):**
   - `WEIGHT_REPS` (fractional kg: `2.5`, `7.5`, `21.25`, `31.75`, `86.25`), `BODYWEIGHT_REPS` (`0.0 kg`), `TIME` (`H:MM:SS`), and `DISTANCE_TIME` (`km`/`m` + `H:MM:SS`, including `0.0 m` timed carries like Farmer Walk).
   - Fixed-coordinate date bar, session exercise rail, active exercise header, select-all-on-focus numeric set composer, 1-line last-session/what-to-beat strip, and bottom `Prev / Next` bar so controls never shift across exercises or notes.
   - Mid-workout exercise reorder, swap/replace (keep completed sets or migrate sets) with Undo, remove with Undo, set edit/delete with Undo, archive/delete template with Undo, clear unlogged planned slots, and save day as template.
   - Reusable Day Templates with target sets and min–max rep ranges (`3 × 8–12`) and **Replace vs Append** conflict resolution.
   - Automatic Epley Est. 1RM (`weight * (1 + reps / 30)` for `reps > 1`, else `weight`), Max Weight PR, Pareto Rep-at-Weight PR, and Cardio Distance/Duration/Pace PRs.
   - Barbell Plate Calculator supporting arbitrary custom bar weights (`18 kg` gym bars, `0 kg` sleds) and configurable gym plates (`25..1.25 kg`) with 1-tap apply to current set.

2. **History, Calendar & Analytics (`Calendar`, `Stats`):**
   - Monthly calendar with muscle-group color indicators, muscle filter strip, day summary preview, and 1-tap jump into `Log`.
   - Interactive custom `Canvas` progression charts (`1M / 3M / 6M / 1Y / All`) with touch crosshair scrubbing and fullscreen expansion.
   - All-time Rep-Max table (`1RM, 3RM, 5RM, 8RM, 10RM` actual vs Epley estimated), weekly sets & tonnage by muscle group, filterable PR ledger, 12-week consistency/streak view, and **Cut-Safe Strength Regression Watch** (2 consecutive sessions below prior 30-day peak).

3. **Body & Zero-Battery Automatic Sleep (`Body`, `Sleep`):**
   - Pulls LLM-logged daily weights from the Common Google Sheet, supports daily Waist (`cm`), editable weigh-in timestamps (`HH:mm`), notes, and plots daily values + calendar-aware **7-day moving average**.
   - Passive `UsageStatsManager` (`20:00` yesterday -> `14:00` today) + Health Connect step confirmation sleep inference with configurable fall-asleep offset (`0–60 min`, default `10 min`), silent lockscreen & `< 3 min` pre-`04:30` blip merging, 7-day initial backfill, circular average bedtime/wake time, and `MANUAL` override lock protection.

4. **Lossless FitNotes Migration & Universal Portability (`Sync & Backup`):**
   - Direct `.fitnotes` SQLite backup importer (`sqlite_master` + `PRAGMA table_info` introspection, polymorphic `Comment`, `Measurement`/`MeasurementUnit`/`MeasurementRecord` earliest morning weigh-in, `Routine` templates, default kg `Barbell` weight).
   - RFC-4180 CSV import/export across 6 schemas (FitNotes Workouts, FitNotes BodyTracker, Day Templates, Exercises & Cues, Body & Sleep, App Config) + smart header auto-detection, Full ZIP backup/restore, WAL-checkpointed raw `.db` export, and in-app CSV Format Guide with copyable samples.

## Build & Verify

```bash
# Run unit, Robolectric, MockWebServer, and Roborazzi screenshot tests
./gradlew testDebugUnitTest recordRoborazziDebug

# Build R8-minified release APK
./gradlew assembleRelease
```
