#!/usr/bin/env bash
set -euo pipefail

WORKDIR="source/ImamAlMuttaqeenMedicalCenterV9_FINAL/ImamAlMuttaqeenMedicalCenterV9"
APK="$WORKDIR/app/build/outputs/apk/debug/app-debug.apk"
PACKAGE="com.imam.muttaqeen.v9"

test -s "$APK"
ADB_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
adb start-server
: > android12-adb-devices.txt
BOOT_DEADLINE=$((SECONDS + 180))
while (( SECONDS < BOOT_DEADLINE )); do
  adb devices -l > android12-adb-devices.txt
  STATE="$(adb -s "$ADB_SERIAL" get-state 2>/dev/null || true)"
  if [ "$STATE" = "device" ]; then
    BOOTED="$(adb -s "$ADB_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    if [ "$BOOTED" = "1" ]; then break; fi
  fi
  sleep 2
done
adb devices -l > android12-adb-devices.txt
STATE="$(adb -s "$ADB_SERIAL" get-state 2>/dev/null || true)"
BOOTED="$(adb -s "$ADB_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
if [ "$STATE" != "device" ] || [ "$BOOTED" != "1" ]; then
  echo "ANDROID12_ADB_WAIT=FAIL"
  echo "ANDROID12_ADB_SERIAL=$ADB_SERIAL"
  echo "ANDROID12_ADB_STATE=$STATE"
  echo "ANDROID12_BOOT_COMPLETED=$BOOTED"
  cat android12-adb-devices.txt
  exit 60
fi
SDK="$(adb -s "$ADB_SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')"
test "$SDK" = "31" || { echo "ANDROID_API_EXPECTED_31_GOT=$SDK"; exit 61; }

adb() { command adb -s "$ADB_SERIAL" "$@"; }

adb install -r "$APK"
adb logcat -c
adb shell am force-stop "$PACKAGE"
adb shell am start -W -n "$PACKAGE/.MainActivity"
sleep 10

adb shell dumpsys activity activities > android12-startup-activities.txt
adb logcat -d -v threadtime > android12-startup-logcat.txt

if grep -E "FATAL EXCEPTION|Process: $PACKAGE" android12-startup-logcat.txt; then
  echo "ANDROID12_STARTUP=FAIL_CRASH"
  exit 62
fi

PID="$(adb shell pidof "$PACKAGE" | tr -d '\r')"
test -n "$PID" || { echo "ANDROID12_STARTUP=FAIL_NO_PROCESS"; exit 63; }

grep -F "$PACKAGE" android12-startup-activities.txt >/dev/null || {
  echo "ANDROID12_STARTUP=FAIL_ACTIVITY_NOT_PRESENT"
  exit 64
}

echo "ANDROID_API_LEVEL=$SDK"
echo "ANDROID12_APP_PID=$PID"
echo "ANDROID12_STARTUP=PASS"
