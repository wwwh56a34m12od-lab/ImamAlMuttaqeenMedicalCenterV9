#!/usr/bin/env bash
set -euo pipefail

DIAG_DIR="${GITHUB_WORKSPACE:?GITHUB_WORKSPACE is required}/android-migration-diagnostics"
WORKDIR="$GITHUB_WORKSPACE/source/ImamAlMuttaqeenMedicalCenterV9_FINAL/ImamAlMuttaqeenMedicalCenterV9"
mkdir -p "$DIAG_DIR"

collect_diagnostics() {
  local status=$?
  set +e
  adb logcat -d -v threadtime > "$DIAG_DIR/android-migration-logcat.txt" 2>&1
  adb devices -l > "$DIAG_DIR/adb-devices-final.txt" 2>&1
  adb shell getprop > "$DIAG_DIR/emulator-getprop-final.txt" 2>&1
  echo "ANDROID_MIGRATION_SCRIPT_EXIT_STATUS=$status" | tee "$DIAG_DIR/script-exit-status.txt"
  exit "$status"
}
trap collect_diagnostics EXIT

cd "$WORKDIR"
test -f settings.gradle.kts -o -f settings.gradle
test -s app/build.gradle.kts
test -s app/src/androidTest/java/com/imam/muttaqeen/v9/RoomV1ToV2MigrationTest.kt

if [ -x ./gradlew ]; then
  GRADLE=./gradlew
else
  GRADLE=gradle
fi

echo "ANDROID_TEST_WORKDIR=$PWD"
echo "ANDROID_TEST_GRADLE=$GRADLE"
adb devices -l > "$DIAG_DIR/adb-devices-before-test.txt"
adb shell getprop > "$DIAG_DIR/emulator-getprop-before-test.txt"
adb shell getprop sys.boot_completed | grep -qx 1
adb shell getprop ro.build.version.sdk | tee "$DIAG_DIR/android-api-level.txt"
echo "ANDROID_EMULATOR_BOOT_COMPLETED=1"
echo "ROOM_TEST_CLASS=com.imam.muttaqeen.v9.RoomV1ToV2MigrationTest"

"$GRADLE" :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.imam.muttaqeen.v9.RoomV1ToV2MigrationTest \
  --no-daemon --stacktrace 2>&1 | tee "$DIAG_DIR/android-migration-test.log"
