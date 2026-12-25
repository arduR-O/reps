# PRODUCT.md — Reps

## Outcome
Ship **Reps** (`app.reps`), a fast, offline-first Android strength, cardio, body, and zero-battery automatic sleep tracker built in Kotlin + Jetpack Compose + Room SQLite, with lossless `.fitnotes` SQLite & RFC-4180 CSV portability, Health Connect integration, and directional Google Apps Script sheet sync (pulling LLM-logged daily weights from the common sheet while owning and pushing workouts, sleep, and Health Connect steps).

## Ownership & Sync Architecture
- **Workouts (`App -> Sheet` & optional `App -> Health Connect`):** Owned by Reps in Room (`exercises`, `workout_day_slots`, `workout_sets`, `day_templates`, `day_template_items`). Pushed as 10-column RFC-4180 FitNotes CSV via `{"token":"...","type":"workouts","csv":"..."}` (guarded against empty-DB uploads). Optional `ExerciseSessionRecord` write-back on workout finish when `WRITE_EXERCISE` toggle is enabled.
- **Sleep (`App -> Sheet`):** Owned by Reps in Room (`sleep_entries`). Inferred with zero battery overhead from `UsageStatsManager` (`20:00` yesterday -> `14:00` today) + Health Connect step intervals, with 7-day initial backfill and strict `MANUAL` override lock (`AUTO` inference never overwrites `MANUAL`). Pushed via `type: "body"` with `"weight": null` so the app updates sheet sleep without ever clobbering LLM-logged sheet weights.
- **Body Weight (`Sheet -> App` + local FitNotes history import):** Logged daily by the user's LLM to the common Google Sheet (`Daily` tab) and pulled into Room (`body_entries`) via `{"token":"...","type":"pull_weights"}` on launch, manual sync, and 4-hour `WorkManager` sync. Historical pre-sheet weights and waist readings also import losslessly from `.fitnotes` SQLite and FitNotes BodyTracker CSV (earliest morning weigh-in wins on multi-entry days), and local waist/offline check-ins remain available without overwriting sheet weights.
- **Steps (`Health Connect -> App -> Sheet`):** Aggregated in local timezone via `HealthConnectClient.aggregate(StepsRecord.COUNT_TOTAL)` for yesterday and today, pushed via `{"token":"...","date":"YYYY-MM-DD","steps":<int>}`.

## Non-Negotiable Gym & Craft Rules
1. **Pixel-locked Log controls:** Day switcher, session exercise strip, single-line exercise header, and direct numeric set composer stay at fixed coordinates across exercise switches and day changes. Per-set notes and form cues remain collapsed behind fixed-size triggers until tapped.
2. **All 4 exercise types & fractional kg:** `WEIGHT_REPS` (fractional kg like `2.5`, `7.5`, `21.25`, `31.75`, `86.25`), `BODYWEIGHT_REPS` (`0.0 kg`), `TIME` (`H:MM:SS`), and `DISTANCE_TIME` (`km`/`m` + `H:MM:SS`, including `0.0 m` timed carries like Farmer Walk).
3. **Explicit destructive actions with Undo:** No accidental swipe-to-delete on sets; edit/delete set and remove/swap exercise provide Material 3 Snackbar Undo.
4. **Apps Script HTTP-200 error detection:** Treat HTML responses and JSON with `ok: false` or non-empty `error` as sync failures, persisting HTTP code, timestamp, and raw response body per stream for inspection.
5. **No bloat:** No rest timer, no accounts/cloud auth, no third-party charting libraries (custom Jetpack Compose `Canvas` charts with touch scrubbing), tabular numerals (`tnum`) on every numeric surface.
