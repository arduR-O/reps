# Reps

Offline-first Android strength, body, and sleep tracker written in Kotlin + Jetpack Compose.

> **Note:** This is a niche personal project built around my own gym workflow, FitNotes history, Google Sheets webhook, and phone (OnePlus 15R). I am not planning to generalize it, add accounts/cloud sync, or take feature requests—it is open-sourced purely as a reference or in case someone else's setup happens to match.

## Download

Prebuilt APKs (~4.8 MB, Android 9+ / API 28+, no baked-in webhook credentials) are published on the [**Releases**](https://github.com/arduR-O/reps/releases/latest) page.

## Screenshots

<p align="center">
  <img src="docs/screenshots/log.png" alt="Log screen" width="18.5%" />
  <img src="docs/screenshots/calendar.png" alt="Calendar screen" width="18.5%" />
  <img src="docs/screenshots/stats.png" alt="Exercise stats screen" width="18.5%" />
  <img src="docs/screenshots/body.png" alt="Body tracker screen" width="18.5%" />
  <img src="docs/screenshots/sleep.png" alt="Sleep tracker screen" width="18.5%" />
</p>

<p align="center">
  <img src="docs/screenshots/themes.png" alt="Themes and Companions Studio" width="18.5%" />
  <img src="docs/screenshots/sakura.png" alt="Kyoto Sakura world with Bento" width="18.5%" />
  <img src="docs/screenshots/tokyo_rain.png" alt="Tokyo Rain world with Byte" width="18.5%" />
  <img src="docs/screenshots/synthwave.png" alt="Synthwave world with Bento" width="18.5%" />
  <img src="docs/screenshots/abyssal.png" alt="Abyssal Drift world with Yuzu" width="18.5%" />
</p>

<p align="center">
  <img src="docs/screenshots/dunes.png" alt="Sunlit Dunes daylight world with Yuzu" width="18.5%" />
  <img src="docs/screenshots/tide.png" alt="Aerial Tide coastal world with Mochi" width="18.5%" />
  <img src="docs/screenshots/starfield.png" alt="Starfield observatory world with Sora" width="18.5%" />
  <img src="docs/screenshots/paper.png" alt="Daylight Paper light theme with Sora" width="18.5%" />
  <img src="docs/screenshots/settings.png" alt="Settings control room" width="18.5%" />
</p>

## What it does

- **Dual-mode gym-floor logging (`Log`)** — Defaults to the classic FitNotes vertical day overview (blank day with Quick Start routines, full scroll-down workout history on past days, and 1-tap `Copy workout` text export). Optionally enable **Guided Sessions** in Settings for a side-by-side exercise pager (`HorizontalPager`) with next/previous exercise switching. Direct numeric Weight (kg) and Reps (or Distance + Time) entry, day templates with min–max rep ranges (`3 × 8–12`), append-or-replace template loading, in-place exercise swap/remove with undo, customizable barbell/plate calculator, collapsed-by-default set notes, per-set clock timestamps, and Epley Est. 1RM / Max Weight / Rep PR detection. No rest timers, no swipe-to-delete, no stepper clutter.
- **Opt-in Living Worlds & Pixel Companions (`Settings -> Themes & Companions`)** — Defaults to static dark OLED `Carbon` with companion off. Includes 10 zero-bloat WCAG-verified palettes: 3 Essentials (`Carbon`, `Pitch OLED`, `Daylight Paper`) and 7 illustrated animated worlds (`Kyoto Sakura`, `Tokyo Rain`, `Synthwave`, `Starfield`, `Abyssal Drift`, `Sunlit Dunes`, `Aerial Tide`) with velocity-aligned rain physics, RenderNode layer isolation, zero-allocation hot draw loops, and 120Hz LTPO frame pacing. Pairs with 5 `20×20` pixel-art gym companions (`Bento` Cat, `Mochi` Shiba, `Byte` CRT Bot, `Sora` Kohaku Koi, `Yuzu` Zen Capybara) featuring tap-to-pet hearts, set/PR animations, and world-reactive pixel accessories, plus `Still` / `Subtle` / `Vivid` motion intensity, Reduce Motion support, and 1-tap `Classic` / `Reset`.
- **Training calendar (`Calendar`)** — Monthly grid with muscle-group bars, muscle filter strip, monthly summary metrics, and an expandable day preview that jumps directly into Log.
- **Local analytics (`Stats`)** — Overview (weekly volume/sets/workouts/reps-per-set bars, 16-week consistency heatmap, cut-safe regression watch), muscle-group breakdown, filterable PR ledger, and per-exercise deep dive (Est. 1RM, Max Weight, Volume, Max Reps, Total Reps, actual 1–12RM table, lifetime summary, searchable history). All charts are custom Jetpack Compose `Canvas` with crosshair touch scrubbing and fullscreen expansion.
- **Body & automatic sleep (`Body`)** — Daily weight (kg) with timestamp and waist (cm) check-in with a 7-day moving average chart, plus a zero-battery sleep estimator using `UsageStatsManager` screen/alarm/unlock events (including snoozed, rescheduled, and unattended ringing alarms) paired with Health Connect step confirmation, 7-day backfill/re-scan, and manual override protection.
- **Lossless FitNotes migration & full CSV portability (`Settings -> Backup & Data`)** — Direct `.fitnotes` SQLite backup importer (workouts, notes, body measurements, routines) with deduplication, RFC-4180 FitNotes CSV import/export (including FitNotes Body Tracker export), separate CSV schemas for Templates, Exercises, Body/Sleep, and App Config, plus a single-file ZIP backup/restore and raw Room SQLite export.
- **Health Connect & optional webhook sync (`Body -> Steps & Sync`)** — Periodic 4-hour WorkManager sync reading today and yesterday's Health Connect steps, optional toggleable Health Connect write-back (`ExerciseSessionRecord`, `WeightRecord`), and background JSON POSTs with retry/error formatting to a configurable HTTPS webhook (e.g., Google Apps Script).

## Stack

- **UI:** Kotlin, Jetpack Compose, Material 3, Navigation Compose, custom `Canvas` charts and generative backdrops, pure XML adaptive vector icon
- **Storage:** Room SQLite (`minSdk 28`, `targetSdk 35`, `compileSdk 36`)
- **Background & Health:** WorkManager, Android Health Connect (`connect-client`), `UsageStatsManager`, OkHttp
- **Testing:** JUnit 4, Robolectric, MockWebServer, Roborazzi headless JVM screenshot tests (186 unit tests + 57 rendered screens including `1.25x` font-scale stress cases)
- **Packaging:** R8 minified release APK (~4.8 MB)

## Building locally

Requires JDK 17 and an Android SDK with platform 36 installed (`sdk.dir` in `local.properties`).

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Render Roborazzi screenshots to app/build/outputs/roborazzi/
./gradlew recordRoborazziDebug

# Build debug or minified release APK
./gradlew assembleDebug
./gradlew assembleRelease
```

> Note: `release` is signed with the debug keystore in `app/build.gradle.kts` so local R8-minified builds upgrade cleanly over debug installs without wiping Room data. Swap `signingConfig` if you distribute your own builds.

## Optional Google Apps Script webhook

The app works 100% offline with no webhook configured. If you want automatic sync to your own Google Sheet or HTTPS endpoint, you can either:

1. Configure it inside the app under **Settings -> Webhook Endpoint** (or **Body -> Steps & Sync -> Edit**), or
2. Bake defaults into your local build by adding these keys to the gitignored `local.properties`:
   ```properties
   REPS_WEBHOOK_URL=https://script.google.com/macros/s/YOUR_DEPLOYMENT_ID/exec
   REPS_WEBHOOK_TOKEN=your-secret-token
   ```

The client sends `application/json` POSTs (and follows Apps Script's `302 -> GET` redirect):

- **Steps:** `{"token":"...","date":"YYYY-MM-DD","steps":10432}`
- **Workouts:** `{"token":"...","type":"workouts","csv":"<FitNotes 10-column CSV>"}`
- **Body & Sleep:** `{"token":"...","type":"body","date":"YYYY-MM-DD","weight":76.2,"waist":82.2,"sleep":7.4}`

<details>
<summary>Example Google Apps Script receiver (<code>Code.gs</code>)</summary>

Create a Google Sheet, open **Extensions -> Apps Script**, paste this into `Code.gs`, replace `SECRET_TOKEN`, and deploy as a **Web app** (**Execute as: Me**, **Who has access: Anyone**). Paste the resulting `/exec` URL and token into **Settings -> Webhook Endpoint**.

```javascript
const SECRET_TOKEN = "CHANGE_ME_SECRET_TOKEN";

function doPost(e) {
  const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
  if (body.token !== SECRET_TOKEN) {
    return jsonResponse({ ok: false, error: "unauthorized" });
  }

  const ss = SpreadsheetApp.getActiveSpreadsheet();

  if (body.type === "workouts") {
    const rows = Utilities.parseCsv(body.csv || "");
    const sheet = getOrCreateSheet(ss, "Workouts", []);
    sheet.clearContents();
    if (rows.length > 0) {
      sheet.getRange(1, 1, rows.length, rows[0].length).setValues(rows);
    }
    return jsonResponse({ ok: true, rows: Math.max(0, rows.length - 1) });
  }

  if (body.type === "body") {
    const sheet = getOrCreateSheet(ss, "Daily", ["Date", "Steps", "Weight (kg)", "Waist (cm)", "Sleep (h)"]);
    upsertDailyRow(sheet, body.date, {
      weight: body.weight,
      waist: body.waist,
      sleep: body.sleep,
    });
    return jsonResponse({ ok: true, updated: body.date });
  }

  if (body.date && typeof body.steps === "number") {
    const sheet = getOrCreateSheet(ss, "Daily", ["Date", "Steps", "Weight (kg)", "Waist (cm)", "Sleep (h)"]);
    upsertDailyRow(sheet, body.date, { steps: body.steps });
    return jsonResponse({ ok: true, updated: body.date, steps: body.steps });
  }

  return jsonResponse({ ok: false, error: "unknown payload" });
}

function getOrCreateSheet(ss, name, headers) {
  let sheet = ss.getSheetByName(name);
  if (!sheet) {
    sheet = ss.insertSheet(name);
    if (headers.length > 0) sheet.appendRow(headers);
  }
  return sheet;
}

function upsertDailyRow(sheet, dateStr, fields) {
  const lastRow = sheet.getLastRow();
  let rowIndex = -1;
  if (lastRow >= 2) {
    const dates = sheet.getRange(2, 1, lastRow - 1, 1).getDisplayValues();
    for (let i = 0; i < dates.length; i++) {
      if (dates[i][0] === dateStr) {
        rowIndex = i + 2;
        break;
      }
    }
  }
  if (rowIndex === -1) {
    rowIndex = lastRow + 1;
    sheet.getRange(rowIndex, 1).setNumberFormat("@").setValue(dateStr);
  }
  if (fields.steps !== undefined && fields.steps !== null) sheet.getRange(rowIndex, 2).setValue(fields.steps);
  if (fields.weight !== undefined && fields.weight !== null) sheet.getRange(rowIndex, 3).setValue(fields.weight);
  if (fields.waist !== undefined && fields.waist !== null) sheet.getRange(rowIndex, 4).setValue(fields.waist);
  if (fields.sleep !== undefined && fields.sleep !== null) sheet.getRange(rowIndex, 5).setValue(fields.sleep);
}

function jsonResponse(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
```

</details>

## License

[MIT](LICENSE)
