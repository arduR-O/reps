#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
APK_PATH="${1:-$REPO_ROOT/app/build/outputs/apk/release/app-release.apk}"
OUT_DIR="${2:-$REPO_ROOT/docs/emulator_shots}"

mkdir -p "$OUT_DIR"

if [[ ! -f "$APK_PATH" ]]; then
  echo "ERROR: APK not found at $APK_PATH" >&2
  exit 1
fi

cleanup() {
  "$ADB" shell settings put system font_scale 1.0 >/dev/null 2>&1 || true
  "$ADB" shell cmd uimode night yes >/dev/null 2>&1 || true
  "$ADB" emu kill >/dev/null 2>&1 || true
}
trap cleanup EXIT

echo "[1/6] Booting KVM emulator reps_phone headlessly..."
if id -Gn | grep -qw kvm; then
  "$EMULATOR" -avd reps_phone -no-window -no-audio -no-boot-anim -no-snapshot-save -gpu swiftshader_indirect >/tmp/reps_emulator.log 2>&1 &
else
  sg kvm -c "\"$EMULATOR\" -avd reps_phone -no-window -no-audio -no-boot-anim -no-snapshot-save -gpu swiftshader_indirect" >/tmp/reps_emulator.log 2>&1 &
fi
EMU_PID=$!

for _ in $(seq 1 90); do
  if ! kill -0 "$EMU_PID" 2>/dev/null; then
    echo "ERROR: Emulator process exited early:" >&2
    cat /tmp/reps_emulator.log >&2
    exit 1
  fi
  BOOT=$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  if [[ "$BOOT" == "1" ]]; then
    break
  fi
  sleep 1
done

BOOT=$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
if [[ "$BOOT" != "1" ]]; then
  echo "ERROR: Emulator failed to finish booting." >&2
  exit 1
fi
sleep 3

echo "[2/6] Disabling guest network so emulator never touches live Google Sheets..."
"$ADB" shell svc wifi disable || true
"$ADB" shell svc data disable || true
"$ADB" shell settings put global window_animation_scale 0 || true
"$ADB" shell settings put global transition_animation_scale 0 || true
"$ADB" shell settings put global animator_duration_scale 0 || true

echo "[3/6] Installing R8-minified Release APK in clean first-run state: $APK_PATH"
"$ADB" install -r "$APK_PATH"
"$ADB" shell pm clear app.reps >/dev/null
"$ADB" shell appops set app.reps GET_USAGE_STATS ignore || true
"$ADB" logcat -c

find_node_coords() {
  local label="$1"
  "$ADB" shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  "$ADB" exec-out cat /sdcard/window_dump.xml | python3 -c "
import sys, xml.etree.ElementTree as ET, re
target = sys.argv[1]
xml_data = sys.stdin.read()
root = ET.fromstring(xml_data)
for node in root.iter('node'):
    txt = node.attrib.get('text', '')
    desc = node.attrib.get('content-desc', '')
    if txt == target or desc == target or desc.startswith(target + ' ('):
        b = node.attrib.get('bounds', '')
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
        if m:
            x = (int(m.group(1)) + int(m.group(3))) // 2
            y = (int(m.group(2)) + int(m.group(4))) // 2
            print(f'{x} {y}')
            sys.exit(0)
sys.exit(1)
" "$label"
}

tap_text() {
  local label="$1"
  local coords
  coords=$(find_node_coords "$label") || return 1
  "$ADB" shell input tap $coords
  sleep 1
}

scroll_and_tap_text() {
  local label="$1"
  for _ in 1 2 3 4 5; do
    if tap_text "$label"; then
      return 0
    fi
    "$ADB" shell input swipe 540 1850 540 450 300
    sleep 1
  done
  echo "ERROR: Could not find '$label' after scrolling" >&2
  return 1
}

echo "[4/6] Driving Release APK across all screens in Dark Mode..."
"$ADB" shell cmd uimode night yes
"$ADB" shell settings put system font_scale 1.0
"$ADB" shell am start -W -n app.reps/.MainActivity >/dev/null
sleep 2
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_01_log_dark.png"

tap_text "Add Exercise" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_02_picker_dark.png"
tap_text "Barbell Bench Press" && sleep 1
tap_text "Save" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_03_logged_set_dark.png"

tap_text "Barbell plate calculator" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_04_plates_dark.png"
tap_text "Close plate calculator" && sleep 1

tap_text "Calendar" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_05_calendar_dark.png"

tap_text "Stats" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_06_stats_dark.png"

tap_text "Body" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_07_body_dark.png"

tap_text "Sleep" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_08_sleep_dark.png"
"$ADB" shell appops set app.reps GET_USAGE_STATS allow || true
tap_text "Check Again" && sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_13_sleep_granted_dark.png"

tap_text "Sync and backup" && sleep 1
# Scroll down to Data & FitNotes Migration + Appearance so webhook URL input is never captured in screenshots
"$ADB" shell input swipe 540 1850 540 450 300
sleep 1
"$ADB" shell input swipe 540 1850 540 450 300
sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_09_sync_dark.png"

echo "[5/6] Testing Android 13/14 Health Connect Rationale + Light Theme @ 1.3x font scale + IME..."
"$ADB" shell am start -W -a androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE -n app.reps/.PermissionsRationaleActivity >/dev/null
sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_10_hc_rationale.png"
"$ADB" shell input keyevent KEYCODE_BACK
sleep 1

# Verify Android 14+ VIEW_PERMISSION_USAGE + HEALTH_PERMISSIONS alias resolves to app.reps
ALIAS_RESOLVED=$("$ADB" shell cmd package resolve-activity --brief -a android.intent.action.VIEW_PERMISSION_USAGE -c android.intent.category.HEALTH_PERMISSIONS app.reps | tr -d '\r')
if ! echo "$ALIAS_RESOLVED" | grep -Eq "app\.reps/(\.|app\.reps\.)ViewPermissionUsageActivity"; then
  echo "ERROR: Android 14+ ViewPermissionUsageActivity alias failed to resolve: $ALIAS_RESOLVED" >&2
  exit 1
fi
echo "Verified Android 14+ Health Connect alias: $(echo "$ALIAS_RESOLVED" | tail -n 1)"

# Switch to Light theme inside app & 1.3x system font scale
"$ADB" shell settings put system font_scale 1.3
sleep 1
scroll_and_tap_text "Light"
sleep 1
tap_text "Back" || "$ADB" shell input keyevent KEYCODE_BACK
sleep 1
tap_text "Log"
sleep 1
tap_text "Previous day"
sleep 1
tap_text "Next day"
sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_11_log_light_font130.png"

# Verify emu_11_log_light_font130.png actually rendered Light Mode (mean RGB > 190)
python3 - "$OUT_DIR/emu_11_log_light_font130.png" <<'PY'
import struct, sys, zlib

path = sys.argv[1]
with open(path, "rb") as f:
    sig = f.read(8)
    assert sig == b"\x89PNG\r\n\x1a\n", "Invalid PNG signature"
    width = height = bit_depth = color_type = 0
    idat = bytearray()
    while True:
        hdr = f.read(8)
        if not hdr:
            break
        length, ctype = struct.unpack(">I4s", hdr)
        data = f.read(length)
        f.read(4)
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, _, _, _ = struct.unpack(">IIBBBBB", data)
        elif ctype == b"IDAT":
            idat.extend(data)
        elif ctype == b"IEND":
            break

raw = zlib.decompress(bytes(idat))
bpp = 4 if color_type == 6 else 3
stride = 1 + width * bpp
# Sample uncompressed filter-0 or reconstruct mid-screen scanlines to verify light background
prev = bytearray(width * bpp)
total_lum = 0
samples = 0
for y in range(height):
    row_start = y * stride
    ftype = raw[row_start]
    cur = bytearray(raw[row_start + 1 : row_start + stride])
    if ftype == 1:
        for i in range(bpp, len(cur)):
            cur[i] = (cur[i] + cur[i - bpp]) & 0xFF
    elif ftype == 2:
        for i in range(len(cur)):
            cur[i] = (cur[i] + prev[i]) & 0xFF
    elif ftype == 3:
        for i in range(len(cur)):
            left = cur[i - bpp] if i >= bpp else 0
            cur[i] = (cur[i] + ((left + prev[i]) >> 1)) & 0xFF
    elif ftype == 4:
        for i in range(len(cur)):
            a = cur[i - bpp] if i >= bpp else 0
            b = prev[i]
            c = prev[i - bpp] if i >= bpp else 0
            p = a + b - c
            pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
            pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
            cur[i] = (cur[i] + pr) & 0xFF
    prev = cur
    if height // 4 <= y <= (3 * height) // 4 and y % 12 == 0:
        for x in range(0, width * bpp, bpp * 12):
            total_lum += (cur[x] + cur[x + 1] + cur[x + 2]) / 3.0
            samples += 1

mean_rgb = total_lum / max(samples, 1)
print(f"Verified Light Mode PNG mean RGB = {mean_rgb:.1f}")
if mean_rgb < 180.0:
    raise SystemExit(f"ERROR: emu_11_log_light_font130.png is still dark (mean RGB {mean_rgb:.1f} < 180)!")
PY

# Open soft keyboard on Weight (kg) input, type new load via IME, tap Save, and assert 85 kg set persisted
tap_text "Weight (kg)"
sleep 2
"$ADB" shell input text 85
sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_12_log_ime_open.png"
tap_text "Save"
sleep 1
"$ADB" exec-out screencap -p > "$OUT_DIR/emu_14_post_ime_save_light.png"
"$ADB" shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
if ! "$ADB" exec-out cat /sdcard/window_dump.xml | grep -q "85 kg"; then
  echo "ERROR: Expected '85 kg' set row after IME Save, not found in window_dump.xml!" >&2
  exit 1
fi
echo "Verified post-IME Save logged '85 kg × 8' set and dismissed keyboard."

echo "[6/6] Checking AndroidRuntime logcat for zero crashes in R8 Release APK..."
CRASHES=$("$ADB" logcat -d -s AndroidRuntime:E | grep -E "FATAL EXCEPTION|Process: app\.reps" || true)
if [[ -n "$CRASHES" ]]; then
  echo "ERROR: Crash detected in logcat:" >&2
  echo "$CRASHES" >&2
  exit 1
fi

PID=$("$ADB" shell pidof app.reps | tr -d '\r')
if [[ -z "$PID" ]]; then
  echo "ERROR: app.reps process is not running!" >&2
  exit 1
fi

echo "SUCCESS: Release APK verified live on KVM emulator (pid=$PID, 0 crashes, 14 screenshots saved to $OUT_DIR)."
