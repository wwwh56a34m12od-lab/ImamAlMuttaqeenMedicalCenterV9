#!/usr/bin/env bash
set -euo pipefail

WORKDIR="source/ImamAlMuttaqeenMedicalCenterV9_FINAL/ImamAlMuttaqeenMedicalCenterV9"
APK="$WORKDIR/app/build/outputs/apk/debug/app-debug.apk"
PACKAGE="com.imam.muttaqeen.v9"

test -s "$APK"
adb wait-for-device
SDK="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
test "$SDK" = "31" || { echo "ANDROID_API_EXPECTED_31_GOT=$SDK"; exit 61; }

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
