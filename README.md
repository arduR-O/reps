# Reps

Offline-first Android strength, body, and sleep tracker written in Kotlin + Jetpack Compose.

> **Note:** This is a niche personal project built around my own gym workflow, FitNotes history, Google Sheets webhook, and phone (OnePlus 15R). I am not planning to generalize it, add accounts/cloud sync, or take feature requests—it is open-sourced purely as a reference or in case someone else's setup happens to match.

## Download

Prebuilt APKs (~5.0 MB, Android 9+ / API 28+, no baked-in webhook credentials) are published on the [**Releases**](https://github.com/arduR-O/reps/releases/latest) page.

## Screenshots

<p align="center">
  <img src="docs/screenshots/log.png" alt="Log screen" width="18.5%" />
  <img src="docs/screenshots/calendar.png" alt="Calendar screen" width="18.5%" />
  <img src="docs/screenshots/muscle_heatmap.png" alt="Sculpted anatomical muscle heatmap" width="18.5%" />
  <img src="docs/screenshots/plate_calc.png" alt="Interactive barbell plate calculator and warmup ramp" width="18.5%" />
  <img src="docs/screenshots/session_poster.png" alt="1080x1350 shareable workout poster" width="18.5%" />
</p>

<p align="center">
  <img src="docs/screenshots/themes.png" alt="Themes and Companions Studio" width="18.5%" />
  <img src="docs/screenshots/aurora_fjord.png" alt="Aurora Fjord AGSL GPU world with Yuzu" width="18.5%" />
  <img src="docs/screenshots/liquid_prism.png" alt="Liquid Prism AGSL ferrofluid world with Byte" width="18.5%" />
  <img src="docs/screenshots/sakura.png" alt="Kyoto Sakura world with Bento" width="18.5%" />
  <img src="docs/screenshots/tokyo_rain.png" alt="Tokyo Rain world with Byte" width="18.5%" />
</p>

<p align="center">
  <img src="docs/screenshots/companions.png" alt="24x24 living pixel companions across OLED dark and daylight paper" width="18.5%" />
  <img src="docs/screenshots/dunes.png" alt="Sunlit Dunes daylight world" width="18.5%" />
  <img src="docs/screenshots/tide.png" alt="Aerial Tide coastal world" width="18.5%" />
  <img src="docs/screenshots/paper.png" alt="Daylight Paper light theme" width="18.5%" />
  <img src="docs/screenshots/settings.png" alt="Settings control room" width="18.5%" />
</p>

## What it does

- **Dual-mode gym-floor logging (`Log`)** — Defaults to the classic FitNotes vertical day overview (blank day with Quick Start routines, full scroll-down workout history on past days, 1-tap `Copy` workout text export, and 1-tap `Poster` editorial PNG share). Optionally enable **Guided Sessions** in Settings for a side-by-side exercise pager (`HorizontalPager`). Direct numeric Weight (kg) and Reps (or Distance + Time) entry, **Quick Log** natural-language input (`85 for 8`), **Superset Pairing** (`SS A/B/C`) with automatic partner advance, day templates with min–max rep ranges (`3 × 8–12`), slot-aware `"Beat last"` whispers, interactive **Barbell Plate Loader + 1-Tap Warmup Ramp** with customizable bar weight and gym plates, collapsed-by-default set notes, per-set clock timestamps, and Epley Est. 1RM / Max Weight / Rep PR detection. No rest timers, no swipe-to-delete, no stepper clutter.
- **Opt-in GPU Living Worlds, Atmosphere & `24×24` Companions (`Settings -> Themes & Companions`)** — Defaults to static dark OLED `Carbon` with companion off. Includes 12 curated WCAG-verified palettes: 3 Minimal (`Carbon`, `Pitch OLED`, `Daylight Paper`) and 9 GPU-accelerated AGSL `RuntimeShader` worlds on Android 13+ with Canvas fallback (`Kyoto Sakura`, `Tokyo Rain`, `Synthwave`, `Starfield`, `Abyssal Drift`, `Sunlit Dunes`, `Aerial Tide`, `Aurora Fjord`, `Liquid Prism`), optional **Live Circadian Sky** (Dawn / Golden Hour / Midnight lighting), optional **Zero-Permission Live Weather** via Open-Meteo city lookup (3h cached), **3D Tilt Parallax** (gyroscope depth shift, zero battery when off), and scroll-coupled shader inertia. Pairs with 5 `24×24` pixel-art gym companions (`Bento` Cat, `Kip` Ember-Dragon, `Byte` Retro CRT Bot, `Sora` Spirit Koi, `Yuzu` Zen Capybara) featuring cross-tab promenade locomotion, tap-to-pet hearts, set/PR/sync reactions, world-reactive palette morphs, and earnable **Milestone Gear** (`Chalk Puff`, `Power Belt`, `Champ Band`, `Iron Crown`).
- **System-surface shortcuts (all opt-in)** — **Lockscreen Live Workout Card** notification with 1-tap `Log Same` / `+2.5 kg` quick actions, **Home-Screen Cut-Status Widget**, **Quick Settings Tile** (`Reps Quick Log`), and `1080×1350` theme-matched **Workout & Cut-Block Share Posters**.
- **Training calendar (`Calendar`)** — Monthly grid with muscle-group bars, muscle filter strip, monthly summary metrics, and an expandable day preview that jumps directly into Log.
- **Local analytics (`Stats`)** — Overview (weekly volume/sets/workouts/reps-per-set bars, 16-week consistency heatmap, **Block Signals** cross-signal cut intelligence combining weight delta, sleep, Sheet macros, and relative strength retention), sculpted Front/Back **Muscle Heatmap** with tap-to-filter, filterable PR ledger, and per-exercise deep dive (Est. 1RM, **Relative 1RM** `× BW`, **IPF DOTS**, Max Weight, Volume, Max Reps, Total Reps, actual 1–12RM table, lifetime summary, searchable history). All charts are custom Jetpack Compose `Canvas` with crosshair touch scrubbing and fullscreen expansion.
- **Body & automatic sleep (`Body`)** — Daily weight (kg) with timestamp, waist (cm), optional calories/protein pulled from your Sheet, and a 7-day moving average chart, plus a zero-battery sleep estimator using `UsageStatsManager` screen/alarm/unlock events (including snoozed, rescheduled, and unattended ringing alarms) paired with Health Connect step confirmation, 7-day backfill/re-scan, and manual override protection.
- **Lossless FitNotes migration & full CSV/ZIP/SQLite portability (`Settings -> Backup & Data`)** — Direct `.fitnotes` and Reps v5 Room SQLite backup importer (workouts, notes, body metrics including calories/protein, routines with superset groups) with deduplication, RFC-4180 FitNotes CSV import/export (including FitNotes Body Tracker export), separate CSV schemas for Templates, Exercises, Body/Sleep, and App Config, plus a single-file ZIP backup/restore and raw Room SQLite snapshot export.
- **Health Connect & optional two-way webhook sync (`Body -> Steps & Sync`)** — Periodic 4-hour WorkManager sync reading today and yesterday's Health Connect steps, optional toggleable Health Connect write-back (`ExerciseSessionRecord`, `WeightRecord`), background JSON POSTs with Apps Script redirect/retry handling, and optional **Pull Weight & Macros from Sheet** (`pull_body`, letting your Sheet own daily weight/kcal/protein while Reps owns workouts and sleep).

## Stack

- **UI:** Kotlin, Jetpack Compose, Material 3, Navigation Compose, Android 13+ AGSL `RuntimeShader` + Canvas fallback worlds, custom `Canvas` charts & anatomical silhouettes, pure XML adaptive vector icon
- **Storage:** Room SQLite v5 (`minSdk 28`, `targetSdk 35`, `compileSdk 36`)
- **Background & Health:** WorkManager, Android Health Connect (`connect-client`), `UsageStatsManager`, OkHttp, AppWidget, `TileService`
- **Testing:** JUnit 4, Robolectric, MockWebServer, Room migration tests, Roborazzi headless JVM screenshot tests (210 unit tests + 73 rendered screens including `1.25x` font-scale stress cases), and live Android 15 KVM AGSL + `screenrecord` verification
- **Packaging:** R8 minified release APK (~5.0 MB)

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

The client sends `application/json` POSTs (preserving POST across Apps Script router bounces and following `/macros/echo` GET redirects):

- **Steps:** `{"token":"...","date":"YYYY-MM-DD","steps":10432}`
- **Workouts:** `{"token":"...","type":"workouts","csv":"<FitNotes 10-column CSV>"}`
- **Body & Sleep:** `{"token":"...","type":"body","date":"YYYY-MM-DD","weight":76.2,"waist":82.2,"sleep":7.4}` *(when **Pull Weight from Sheet** is enabled, `"weight"` and `"weightTime"` are omitted so Reps never overwrites Sheet-logged weigh-ins)*
- **Pull Weight & Macros (`v5.0`):** `{"token":"...","type":"pull_body","days":60}` -> returns `{"ok":true,"rows":[{"date":"YYYY-MM-DD","weight_kg":76.2,"waist_cm":82.2,"calories":1850,"protein_g":152.0}]}`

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

  if (body.type === "pull_body") {
    const sheet = ss.getSheetByName("Daily");
    if (!sheet || sheet.getLastRow() < 2) {
      return jsonResponse({ ok: true, rows: [] });
    }
    const days = Math.max(7, Math.min(365, Number(body.days) || 60));
    const cutoff = new Date();
    cutoff.setDate(cutoff.getDate() - days);
    const cutoffIso = Utilities.formatDate(cutoff, ss.getSpreadsheetTimeZone(), "yyyy-MM-dd");

    const data = sheet.getDataRange().getValues();
    const display = sheet.getDataRange().getDisplayValues();
    const headers = display[0].map(h => String(h).trim().toLowerCase());
    const colOf = (...names) => headers.findIndex(h => names.some(n => h === n || h.includes(n)));

    const dateCol = Math.max(0, colOf("date"));
    const weightCol = colOf("weight (kg)", "weight_kg", "weight");
    const waistCol = colOf("waist (cm)", "waist_cm", "waist");
    const kcalCol = colOf("kcal", "calories");
    const proteinCol = colOf("protein");

    const rows = [];
    for (let i = 1; i < data.length; i++) {
      const rawDate = data[i][dateCol];
      const dateStr = rawDate instanceof Date
        ? Utilities.formatDate(rawDate, ss.getSpreadsheetTimeZone(), "yyyy-MM-dd")
        : String(display[i][dateCol] || "").trim().slice(0, 10);
      if (!/^\d{4}-\d{2}-\d{2}$/.test(dateStr) || dateStr < cutoffIso) continue;

      const num = col => {
        if (col < 0) return null;
        const v = Number(String(data[i][col]).replace(/,/g, "").trim());
        return isFinite(v) && v > 0 ? v : null;
      };
      const weight = num(weightCol);
      const waist = num(waistCol);
      const kcal = num(kcalCol);
      const protein = num(proteinCol);
      if (weight !== null || waist !== null || kcal !== null || protein !== null) {
        rows.push({ date: dateStr, weight_kg: weight, waist_cm: waist, calories: kcal, protein_g: protein });
      }
    }
    return jsonResponse({ ok: true, rows });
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
