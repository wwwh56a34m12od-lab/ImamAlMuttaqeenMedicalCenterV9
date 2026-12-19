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

# Run the exact Gradle asset task, then discover its output from the complete app/build tree.
# Do not assume an AGP-specific intermediates directory layout.
SCHEMA_RELATIVE="com.imam.muttaqeen.v9.data.local.AppDatabase/1.json"
CANONICAL_SCHEMA="app/schemas/$SCHEMA_RELATIVE"
test -s "$CANONICAL_SCHEMA"
sha256sum "$CANONICAL_SCHEMA" | tee "$DIAG_DIR/room-v1-schema-sha256.txt"
"$GRADLE" :app:mergeDebugAndroidTestAssets --no-daemon --stacktrace 2>&1 | tee "$DIAG_DIR/merge-android-test-assets.log"

mapfile -t MERGED_SCHEMAS < <(find app/build -type f -path "*/$SCHEMA_RELATIVE" -print | sort)
if [ "${#MERGED_SCHEMAS[@]}" -eq 0 ]; then
  echo "ANDROID_TEST_SCHEMA_ASSET_MISSING=$SCHEMA_RELATIVE"
  echo "ANDROID_TEST_ASSET_TREE_DIAGNOSTICS_BEGIN"
  find app/build -maxdepth 6 -type d \( -iname '*asset*' -o -iname '*androidtest*' \) -print | sort | tee "$DIAG_DIR/android-test-asset-directories.txt"
  find app/build -type f -name '1.json' -print | sort | tee "$DIAG_DIR/android-test-schema-candidates.txt"
  echo "ANDROID_TEST_ASSET_TREE_DIAGNOSTICS_END"
  exit 61
fi

for MERGED_SCHEMA in "${MERGED_SCHEMAS[@]}"; do
  cmp "$CANONICAL_SCHEMA" "$MERGED_SCHEMA"
  echo "ANDROID_TEST_SCHEMA_ASSET_MATCH=PASS:$MERGED_SCHEMA"
done
printf '%s\n' "${MERGED_SCHEMAS[@]}" > "$DIAG_DIR/android-test-schema-assets.txt"
echo "ANDROID_TEST_SCHEMA_ASSET_DISCOVERY=PASS count=${#MERGED_SCHEMAS[@]}"

echo "ANDROID_TEST_WORKDIR=$PWD"
echo "ANDROID_TEST_GRADLE=$GRADLE"
adb devices -l > "$DIAG_DIR/adb-devices-before-test.txt"
adb shell getprop > "$DIAG_DIR/emulator-getprop-before-test.txt"
adb shell getprop sys.boot_completed | grep -qx 1
API_LEVEL="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
echo "$API_LEVEL" | tee "$DIAG_DIR/android-api-level.txt"
test "$API_LEVEL" = "33"
echo "ANDROID_EMULATOR_API_LEVEL=33"
echo "ANDROID_EMULATOR_BOOT_COMPLETED=1"
echo "ROOM_TEST_CLASS=com.imam.muttaqeen.v9.RoomV1ToV2MigrationTest"

"$GRADLE" :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.imam.muttaqeen.v9.RoomV1ToV2MigrationTest \
  --no-daemon --stacktrace 2>&1 | tee "$DIAG_DIR/android-migration-test.log"

# Capture the actual per-test Logcat emitted by Android Gradle Plugin/UTP.
# The previous adb logcat -s filter returned an empty file despite valid test logs.
EVIDENCE_FILE="$DIAG_DIR/room-migration-evidence-logcat.txt"
EVIDENCE_SOURCES="$DIAG_DIR/room-migration-evidence-sources.txt"
: > "$EVIDENCE_FILE"
: > "$EVIDENCE_SOURCES"
TEST_LOGCAT_ROOT="app/build/outputs/androidTest-results/connected"
if [ -d "$TEST_LOGCAT_ROOT" ]; then
  while IFS= read -r -d "" TEST_LOGCAT; do
    if grep -Eq "V2_DATABASE_OPENED=PASS|PRAGMA_FOREIGN_KEY_CHECK|ROW_COUNT_(BEFORE|AFTER)" "$TEST_LOGCAT"; then
      cat "$TEST_LOGCAT" >> "$EVIDENCE_FILE"
      printf "ANDROID_TEST_LOGCAT=%s\\n" "$TEST_LOGCAT" >> "$EVIDENCE_SOURCES"
    fi
  done < <(find "$TEST_LOGCAT_ROOT" -type f \\( -name "logcat-*.txt" -o -name "*logcat*.txt" \\) -print0 | sort -z)
fi
if ! grep -q "V2_DATABASE_OPENED=PASS" "$EVIDENCE_FILE"; then
  echo "EVIDENCE_FALLBACK=full-adb-logcat" | tee -a "$EVIDENCE_SOURCES"
  adb logcat -d -v threadtime > "$DIAG_DIR/android-migration-logcat-fallback.txt" 2>&1
  grep -E "V9_MIGRATION_EVIDENCE|TestRunner" "$DIAG_DIR/android-migration-logcat-fallback.txt" >> "$EVIDENCE_FILE" || true
fi
if ! grep -q "V2_DATABASE_OPENED=PASS" "$EVIDENCE_FILE"; then
  echo "EVIDENCE_FALLBACK=instrumentation-output-and-xml-diagnostics-only" | tee -a "$EVIDENCE_SOURCES"
  find "$TEST_LOGCAT_ROOT" -type f \\( -name "test-results.log" -o -name "TEST-*.xml" \\) -print | sort > "$DIAG_DIR/android-test-fallback-files.txt"
  while IFS= read -r FALLBACK_FILE; do
    [ -s "$FALLBACK_FILE" ] || continue
    printf "\\n--- FALLBACK_SOURCE=%s ---\\n" "$FALLBACK_FILE" >> "$DIAG_DIR/android-test-fallback-content.txt"
    cat "$FALLBACK_FILE" >> "$DIAG_DIR/android-test-fallback-content.txt"
  done < "$DIAG_DIR/android-test-fallback-files.txt"
  echo "MIGRATION_LOGCAT_EVIDENCE_MISSING: no actual V2_DATABASE_OPENED marker in test Logcat or full emulator Logcat."
  exit 62
fi
test -s "$EVIDENCE_FILE"
echo "ROOM_MIGRATION_EVIDENCE_BYTES=$(wc -c < "$EVIDENCE_FILE" | tr -d " ")"
echo "ROOM_MIGRATION_EVIDENCE_SOURCE_COUNT=$(wc -l < "$EVIDENCE_SOURCES" | tr -d " ")"

grep -Fq "V2_DATABASE_OPENED=PASS" "$DIAG_DIR/room-migration-evidence-logcat.txt"
grep -Fq "PRAGMA_FOREIGN_KEY_CHECK violations=0" "$DIAG_DIR/room-migration-evidence-logcat.txt"
grep -Fq "ROW_COUNT_BEFORE table=patients count=1" "$DIAG_DIR/room-migration-evidence-logcat.txt"
grep -Fq "ROW_COUNT_AFTER table=patients count=1" "$DIAG_DIR/room-migration-evidence-logcat.txt"
for table in patients departments visits department_visits clinical_records employees medical_terms diagnoses diagnosis_entries medical_term_translations medical_term_synonyms; do
  grep -Eq "ROW_COUNT_BEFORE table=$table count=[0-9]+" "$DIAG_DIR/room-migration-evidence-logcat.txt"
  grep -Eq "ROW_COUNT_AFTER table=$table count=[0-9]+" "$DIAG_DIR/room-migration-evidence-logcat.txt"
done
echo "MIGRATION_DATA_AND_FOREIGN_KEYS=PASS"

XML_REPORT_LIST="$DIAG_DIR/android-test-xml-reports.txt"
: > "$XML_REPORT_LIST"
for REPORT_ROOT in app/build/outputs/androidTest-results app/build/test-results; do
  if [ -d "$REPORT_ROOT" ]; then
    find "$REPORT_ROOT" -type f -name '*.xml' -print >> "$XML_REPORT_LIST"
  fi
done
sort -u "$XML_REPORT_LIST" -o "$XML_REPORT_LIST"
cat "$XML_REPORT_LIST"
test -s "$XML_REPORT_LIST"
python3 - "$XML_REPORT_LIST" <<'PY'
import pathlib, sys, xml.etree.ElementTree as ET
paths = [pathlib.Path(line) for line in pathlib.Path(sys.argv[1]).read_text().splitlines() if line.strip()]
tests = failures = errors = skipped = 0
for path in paths:
    root = ET.parse(path).getroot()
    suites = [root] if root.tag == "testsuite" else list(root.iter("testsuite"))
    for suite in suites:
        tests += int(suite.attrib.get("tests", 0))
        failures += int(suite.attrib.get("failures", 0))
        errors += int(suite.attrib.get("errors", 0))
        skipped += int(suite.attrib.get("skipped", 0))
if tests < 1:
    raise SystemExit(f"JUNIT_NO_TEST_CASES tests={tests}")
if failures or errors:
    raise SystemExit(f"JUNIT_FAILURES failures={failures} errors={errors} tests={tests}")
print(f"ANDROID_TEST_JUNIT_XML=PASS tests={tests} failures=0 errors=0 skipped={skipped}")
PY
echo "ANDROID_TEST_JUNIT_XML_REPORTS=PASS"
