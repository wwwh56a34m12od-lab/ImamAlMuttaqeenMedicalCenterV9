#!/usr/bin/env bash
set -euo pipefail

DIAG_DIR="${GITHUB_WORKSPACE:?GITHUB_WORKSPACE is required}/android-migration-diagnostics"
WORKDIR="$GITHUB_WORKSPACE/source/ImamAlMuttaqeenMedicalCenterV9_FINAL/ImamAlMuttaqeenMedicalCenterV9"
mkdir -p "$DIAG_DIR"

collect_diagnostics() {
  local status=$?
  set +e
  if adb get-state > "$DIAG_DIR/adb-get-state-final.txt" 2>&1 && grep -qx device "$DIAG_DIR/adb-get-state-final.txt"; then
    adb logcat -d -v threadtime > "$DIAG_DIR/android-migration-logcat.txt" 2>&1
    adb devices -l > "$DIAG_DIR/adb-devices-final.txt" 2>&1
    adb shell getprop > "$DIAG_DIR/emulator-getprop-final.txt" 2>&1
  else
    printf '%s\n' "ADB_UNAVAILABLE: get-state failed; logcat/getprop collection skipped." > "$DIAG_DIR/android-migration-logcat.txt"
    adb devices -l > "$DIAG_DIR/adb-devices-final.txt" 2>&1
  fi
  echo "ANDROID_MIGRATION_SCRIPT_EXIT_STATUS=$status" | tee "$DIAG_DIR/script-exit-status.txt"
  exit "$status"
}
trap collect_diagnostics EXIT

cd "$WORKDIR"
test -f settings.gradle.kts -o -f settings.gradle
test -s app/build.gradle.kts
TEST_FILE="app/src/androidTest/java/com/imam/muttaqeen/v9/RoomV1ToV2MigrationTest.kt"
test -s "$TEST_FILE"
sha256sum "$TEST_FILE" | tee "$DIAG_DIR/room-migration-test-sha256.txt"

if [ -x ./gradlew ]; then
  GRADLE=./gradlew
else
  GRADLE=gradle
fi

# Build the androidTest merged assets and prove the immutable V1 schema is packaged.
"$GRADLE" :app:mergeDebugAndroidTestAssets --no-daemon --stacktrace
SCHEMA_RELATIVE="com.imam.muttaqeen.v9.data.local.AppDatabase/1.json"
MERGED_SCHEMA="$(find app/build/intermediates/merged_assets -type f -path "*/$SCHEMA_RELATIVE" -print -quit)"
test -n "$MERGED_SCHEMA" || { echo "ANDROID_TEST_SCHEMA_ASSET_MISSING=$SCHEMA_RELATIVE"; exit 61; }
cmp "app/schemas/$SCHEMA_RELATIVE" "$MERGED_SCHEMA"
echo "ANDROID_TEST_SCHEMA_ASSET=PASS:$MERGED_SCHEMA"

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

XML_REPORT_LIST="$DIAG_DIR/android-test-xml-reports.txt"
: > "$XML_REPORT_LIST"
for REPORT_ROOT in app/build/outputs/androidTest-results app/build/test-results; do
  if [ -d "$REPORT_ROOT" ]; then
    find "$REPORT_ROOT" -type f -name '*.xml' -print >> "$XML_REPORT_LIST"
  fi
done
cat "$XML_REPORT_LIST"
test -s "$XML_REPORT_LIST"
echo "ANDROID_TEST_JUNIT_XML_REPORTS=FOUND"
