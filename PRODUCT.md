# PRODUCT.md — Reps (v2)

## Purpose
Reps is an offline-first personal strength, body, and sleep tracker for Android built for the OnePlus 15R (6.83" 1272×2800 19.8:9 AMOLED, `424×933dp` at `480dpi`). It replaces FitNotes on the gym floor with zero-latency direct numeric set entry, day templates, expansive local training analytics with large interactive charts, automatic zero-battery sleep tracking, lossless `.fitnotes` SQLite migration, universal CSV import/export for every dataset and app configuration, and automatic sync to a personal Google Apps Script webhook and Android Health Connect.

## Usage Context (Operate Mode)
- Used one-handed in bright gym lighting or dim rooms between heavy working sets.
- Speed, scanability, visual calm, and numerical legibility beat visual decoration on every screen.
- Every number uses tabular figures (`tnum`) so tables, inputs, and charts align vertically and never jitter.
- Balanced density: enough information to make a training decision immediately, never cluttered and never sparse.

## Design Constraints (Non-Negotiable)
- **Flat OLED dark surfaces:** Canvas `#090B0E`, primary surface/card `#12151C`, raised surface `#181C26`, input well `#1A1F2B`, hairline borders/dividers `1.dp` `#222836` / `#333D52`, text `#F3F6FA` / `#9BA4B5` / `#727C91`, primary accent `#F5A623`, chart cobalt `#56A8FF`, gain `#2EE09A`, alert `#FF6B81`.
- **Zero decorative bloat:** No radial or ambient gradients, no glowing halos, no shimmer animations, no colored dot-pills, no kicker/eyebrow micro-labels above headings, no nested cards.
- **Zero patronizing copy:** No onboarding hints or instructional filler ("Tap to type", "Hold for...", "Swipe to...", "Start logging..."). Every button and field names its own action.
- **Direct numeric entry:** Weight (kg) and Reps (or Distance and Time) are typed directly via numeric keyboard in flush `48.dp` external-label inputs and saved in one tap. No `-2.5 / +2.5`, `-1 / +1`, or `-0.1 / +0.1` stepper buttons, no ghost session chips, and no overload coach banners.
- **Safe set deletion:** No `SwipeToDismissBox`. Deleting a set requires an explicit Delete action from the set's `⋮` menu or Edit dialog, backed by an Undo snackbar.
- **Above-the-fold Log density & zero layout shift:** Top bar (`48.dp`), exercise queue (`48.dp`), single-line exercise header (`52.dp` with fixed 3-icon cluster), Weight + Reps + Save input row (`72.dp`), and pinned bottom `Prev | Next` bar stay at pixel-locked vertical coordinates across day swipes and exercise switches so buttons never move under the thumb.
- **Notes collapsed by default:** Set comments and exercise notes never expand inline by default in Log rows or Calendar previews. Sets with notes show an amber note icon that opens the note on tap so row heights stay uniform and navigation controls never jump.
- **Large, legible charts:** Primary charts use generous `228–248.dp` vertical plot height with 1-tap fullscreen expansion, clean rounded gridline-aligned Y-axis ticks, linear time X-axis, and tactile crosshair scrubbing.
- **No rest timer, no cloud auth, no JitPack chart libraries.**

## Navigation & Data Portability Contract
- Four top-level destinations via Material 3 `NavigationBar`: `Log`, `Calendar`, `Stats`, `Body`, plus sub-destinations `stats/exercise/{exerciseId}`, `body/sleep`, and `body/data`.
- Managed by Jetpack Compose `NavHost` + `NavController` so Android system Back pops sub-destinations and prior tabs cleanly, exiting only at root `Log`.
- Edge-to-edge dark system bars with proper window insets on OnePlus 15R.
- Universal RFC-4180 CSV import & export for Workouts (FitNotes 10-column schema), Templates, Exercises, Body & Sleep Metrics, and App Config, plus auto-detecting CSV import and ZIP bundle backup/restore.
- Preserves existing `applicationId` (`com.cutstepssync`), 4-hour WorkManager Health Connect step sync, and configurable Google Apps Script webhook sync (`local.properties` or in-app settings).
