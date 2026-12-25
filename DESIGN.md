# DESIGN.md — Reps Visual & Interaction System

## Mode & Physical Context
- **Surface Mode:** Operate (one-handed gym-floor logging under bright overhead lights and dim bedroom sleep/morning checks).
- **Target Viewport:** Compact Android phone (`412x915dp` – `424x933dp` 19.8:9 AMOLED) + Adaptive Medium/Expanded `NavigationRail` for landscape/tablets.
- **Theme Support:** Dark-first high-contrast OLED palette (`RepsDarkColorScheme`) + Crisp daylight paper-slate palette (`RepsLightColorScheme`), both meeting WCAG AA (>= 4.5:1 body text, >= 3:1 large text & active borders) and tested up to `1.3x` system font scale.

## Color Roles
- **Dark Scheme:**
  - `background`: `#0A0D12`
  - `surface`: `#12161F`
  - `surfaceContainerHigh`: `#1A202D`
  - `surfaceVariant`: `#1B212E`
  - `outline` / `outlineVariant`: `#3B465E` / `#242C3D`
  - `onBackground` / `onSurface`: `#F2F5FA`
  - `onSurfaceVariant`: `#9EA8BC`
  - `primary` (Warm Athletic Amber): `#F5A623` (`onPrimary`: `#1A1100`)
  - `secondary` (Telemetry Cobalt): `#58A6FF` (`onSecondary`: `#001C3B`)
  - `tertiary` (PR / Positive Emerald): `#2FD897` (`onTertiary`: `#002113`)
  - `error` (Regression / Alert Coral): `#FF6B81` (`onError`: `#330009`)
- **Light Scheme:**
  - `background`: `#F5F7FB`
  - `surface`: `#FFFFFF`
  - `surfaceContainerHigh`: `#E4E9F2`
  - `surfaceVariant`: `#E5EAF3`
  - `outline` / `outlineVariant`: `#6F7B91` / `#CBD3E2`
  - `onBackground` / `onSurface`: `#111622`
  - `onSurfaceVariant`: `#455064`
  - `primary`: `#B36B00` (`onPrimary`: `#FFFFFF`)
  - `secondary`: `#0B5ED7` (`onSecondary`: `#FFFFFF`)
  - `tertiary`: `#0A7B50` (`onTertiary`: `#FFFFFF`)
  - `error`: `#C4233B` (`onError`: `#FFFFFF`)

## Muscle-Group Semantic Palette
Distinct, high-contrast hues paired with text labels (never color alone):
- Chest `#F472B6` · Back `#38BDF8` · Legs `#4ADE80` · Shoulders `#FBBF24` · Biceps `#C084FC` · Triceps `#2DD4BF` · Core `#FB923C` · Cardio `#94A3B8` · Forearms `#A3E635` · Full Body `#60A5FA`.

## Typography & Layout Rules
- Single clean sans family (Roboto system sans) with `fontFeatureSettings = "tnum"` on all data, tables, axis ticks, set rows, badges, and inputs.
- `48.dp` minimum interactive touch targets (`Modifier.minimumInteractiveComponentSize()`).
- Zero kicker/eyebrow labels above headings, zero gradient text, zero drop-shadow halos, zero nested cards (`1.dp` hairline border `outlineVariant` separates cards cleanly).
- Top-level navigation: 5 destinations (`Log`, `Calendar`, `Stats`, `Body`, `Sleep`) in bottom `NavigationBar` on compact width and side `NavigationRail` on medium/expanded width, plus persistent top-right `Sync & Backup` icon with live status indicator.
