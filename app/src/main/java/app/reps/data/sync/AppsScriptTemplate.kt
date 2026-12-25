package app.reps.data.sync

/**
 * Provide the drop-in Google Apps Script (`Code.gs`) for the common sheet.
 *
 * Normalizes native Google Sheets `Date` cells to `YYYY-MM-DD`, pulls LLM-logged
 * weights from `Daily`, guards `Workouts` against accidental unimported shrinks,
 * and updates `Sleep` and `Steps` without overwriting `Daily` weights.
 */
object AppsScriptTemplate {
    val CODE_GS: String = """
// Paste into Extensions -> Apps Script in your Common Google Sheet ("Cut tracker")
// and deploy as a Web App (Execute as: Me, Who has access: Anyone).

const SECRET_TOKEN = "CHANGE_ME_SECRET_TOKEN";

function doGet(e) {
  const params = (e && e.parameter) || {};
  if (params.token !== SECRET_TOKEN) {
    return jsonOut({ ok: false, error: "unauthorized" });
  }
  if (params.type === "pull_weights") {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    return jsonOut({
      ok: true,
      workoutsRowCount: countWorkoutDataRows(ss),
      entries: readDailyWeights(ss),
    });
  }
  return jsonOut({ ok: false, error: "unknown get route" });
}

function doPost(e) {
  try {
    const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    if (body.token !== SECRET_TOKEN) {
      return jsonOut({ ok: false, error: "unauthorized" });
    }

    const ss = SpreadsheetApp.getActiveSpreadsheet();

    if (body.type === "pull_weights") {
      return jsonOut({
        ok: true,
        workoutsRowCount: countWorkoutDataRows(ss),
        entries: readDailyWeights(ss),
      });
    }

    if (body.type === "workouts") {
      const rows = Utilities.parseCsv(body.csv || "");
      const incomingDataRows = Math.max(0, rows.length - 1);
      if (incomingDataRows <= 0) {
        return jsonOut({ ok: false, error: "refusing to overwrite Workouts sheet with empty CSV" });
      }
      const sheet = getOrCreateSheet(ss, "Workouts", []);
      const existingDataRows = Math.max(0, sheet.getLastRow() - 1);
      if (existingDataRows >= 20 && incomingDataRows < Math.floor(existingDataRows * 0.5) && body.allowShrink !== true) {
        return jsonOut({
          ok: false,
          error: "Refused shrink from " + existingDataRows + " to " + incomingDataRows + " workout rows — import FitNotes history in Reps first",
        });
      }
      sheet.clearContents();
      sheet.getRange(1, 1, rows.length, rows[0].length).setValues(rows);
      return jsonOut({ ok: true, rows: incomingDataRows });
    }

    if (body.type === "body") {
      const daily = getOrCreateSheet(ss, "Daily", ["Date", "Weight (kg)", "Sleep (h)", "Steps", "Notes"]);
      upsertByHeader(ss, daily, body.date, {
        "Weight (kg)": body.weight,
        "Sleep (h)": body.sleep,
      });
      const bodySheet = getOrCreateSheet(ss, "Body", [
        "Date", "Weight (kg)", "Waist (cm)", "Sleep (h)", "Sleep Start", "Sleep End", "Sleep Source",
      ]);
      upsertByHeader(ss, bodySheet, body.date, {
        "Weight (kg)": body.weight,
        "Waist (cm)": body.clearWaist === true ? "" : body.waist,
        "Sleep (h)": body.sleep,
        "Sleep Start": body.sleepStart,
        "Sleep End": body.sleepEnd,
        "Sleep Source": body.sleepSource,
      });
      return jsonOut({ ok: true, updated: body.date });
    }

    if (body.date && typeof body.steps === "number") {
      const daily = getOrCreateSheet(ss, "Daily", ["Date", "Weight (kg)", "Sleep (h)", "Steps", "Notes"]);
      upsertByHeader(ss, daily, body.date, { "Steps": body.steps });
      return jsonOut({ ok: true, updated: body.date, steps: body.steps });
    }

    return jsonOut({ ok: false, error: "unknown payload" });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}

function countWorkoutDataRows(ss) {
  const sheet = ss.getSheetByName("Workouts");
  if (!sheet) return 0;
  return Math.max(0, sheet.getLastRow() - 1);
}

function normalizeSheetDate(rawVal, displayVal, tz) {
  if (rawVal instanceof Date && !isNaN(rawVal.getTime())) {
    return Utilities.formatDate(rawVal, tz, "yyyy-MM-dd");
  }
  const disp = String(displayVal || "").trim();
  if (/^\d{4}-\d{2}-\d{2}/.test(disp)) {
    return disp.slice(0, 10);
  }
  const rawStr = String(rawVal || "").trim();
  if (/^\d{4}-\d{2}-\d{2}/.test(rawStr)) {
    return rawStr.slice(0, 10);
  }
  return "";
}

function readDailyWeights(ss) {
  const tz = ss.getSpreadsheetTimeZone() || "Asia/Kolkata";
  const waistByDate = {};
  const bodySheet = ss.getSheetByName("Body");
  if (bodySheet && bodySheet.getLastRow() >= 2) {
    const bMeta = findHeaderMeta(bodySheet);
    const bRows = bodySheet.getLastRow() - bMeta.headerRow;
    if (bMeta.dateCol > 0 && bMeta.cols["waist (cm)"] && bRows > 0) {
      const bRange = bodySheet.getRange(bMeta.headerRow + 1, 1, bRows, bodySheet.getLastColumn());
      const rawVals = bRange.getValues();
      const dispVals = bRange.getDisplayValues();
      for (let i = 0; i < dispVals.length; i++) {
        const d = normalizeSheetDate(rawVals[i][bMeta.dateCol - 1], dispVals[i][bMeta.dateCol - 1], tz);
        const w = parseFloat(String(dispVals[i][bMeta.cols["waist (cm)"] - 1] || "").replace(/,/g, ""));
        if (d && !isNaN(w) && w > 0) waistByDate[d] = w;
      }
    }
  }

  const daily = ss.getSheetByName("Daily");
  if (!daily || daily.getLastRow() < 2) return [];
  const meta = findHeaderMeta(daily);
  const weightCol = meta.cols["weight (kg)"] || meta.cols["weight"];
  if (meta.dateCol <= 0 || !weightCol) return [];

  const numRows = daily.getLastRow() - meta.headerRow;
  if (numRows <= 0) return [];
  const range = daily.getRange(meta.headerRow + 1, 1, numRows, daily.getLastColumn());
  const rawData = range.getValues();
  const dispData = range.getDisplayValues();
  const entries = [];
  for (let i = 0; i < dispData.length; i++) {
    const dateStr = normalizeSheetDate(rawData[i][meta.dateCol - 1], dispData[i][meta.dateCol - 1], tz);
    const weightVal = parseFloat(String(dispData[i][weightCol - 1] || "").replace(/,/g, ""));
    if (dateStr && !isNaN(weightVal) && weightVal > 0) {
      entries.push({
        date: dateStr,
        weight: weightVal,
        waist: waistByDate[dateStr] || null,
      });
    }
  }
  return entries;
}

function findHeaderMeta(sheet) {
  const scanRows = Math.min(10, Math.max(1, sheet.getLastRow()));
  const scanCols = Math.max(1, sheet.getLastColumn());
  const grid = sheet.getRange(1, 1, scanRows, scanCols).getDisplayValues();
  for (let r = 0; r < grid.length; r++) {
    const cols = {};
    for (let c = 0; c < grid[r].length; c++) {
      const key = (grid[r][c] || "").trim().toLowerCase();
      if (key) cols[key] = c + 1;
    }
    if (cols["date"]) {
      return { headerRow: r + 1, dateCol: cols["date"], cols: cols };
    }
  }
  return { headerRow: 1, dateCol: 1, cols: { "date": 1 } };
}

function upsertByHeader(ss, sheet, dateStr, fieldsByHeader) {
  const tz = ss.getSpreadsheetTimeZone() || "Asia/Kolkata";
  const meta = findHeaderMeta(sheet);
  const lastRow = sheet.getLastRow();
  let rowIndex = -1;
  if (lastRow > meta.headerRow) {
    const dateRange = sheet.getRange(meta.headerRow + 1, meta.dateCol, lastRow - meta.headerRow, 1);
    const rawDates = dateRange.getValues();
    const dispDates = dateRange.getDisplayValues();
    for (let i = 0; i < dispDates.length; i++) {
      if (normalizeSheetDate(rawDates[i][0], dispDates[i][0], tz) === dateStr) {
        rowIndex = meta.headerRow + 1 + i;
        break;
      }
    }
  }
  if (rowIndex === -1) {
    rowIndex = Math.max(lastRow + 1, meta.headerRow + 1);
    sheet.getRange(rowIndex, meta.dateCol).setNumberFormat("@").setValue(dateStr);
  }
  Object.keys(fieldsByHeader).forEach(function (headerName) {
    const val = fieldsByHeader[headerName];
    if (val === undefined || val === null) return;
    let col = meta.cols[headerName.toLowerCase()];
    if (!col) {
      col = sheet.getLastColumn() + 1;
      sheet.getRange(meta.headerRow, col).setValue(headerName);
      meta.cols[headerName.toLowerCase()] = col;
    }
    sheet.getRange(rowIndex, col).setValue(val);
  });
}

function getOrCreateSheet(ss, name, headers) {
  let sheet = ss.getSheetByName(name);
  if (!sheet) {
    sheet = ss.insertSheet(name);
    if (headers.length > 0) sheet.appendRow(headers);
  }
  return sheet;
}

function jsonOut(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
""".trimIndent()
}
