#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:?project directory required}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BASE="$PROJECT/app/src/main/java"
copy_patch() {
  local name="$1"
  local file="$ROOT/repair-patches/$name"
  test -s "$file" || { echo "MISSING_REVIEWED_SCREEN=$file"; exit 1; }
  local pkg
  pkg="$(sed -n 's/^package[[:space:]]\+//p' "$file" | head -n1)"
  test -n "$pkg" || { echo "MISSING_PACKAGE=$name"; exit 1; }
  local dest="$BASE/${pkg//.//}/$name"
  install -D "$file" "$dest"
  echo "FEATURE_SCREEN_OVERLAY=$dest"
}
for f in \
  DiagnosisScreen.kt DictionaryScreen.kt RadiologyScreen.kt \
  PharmacyScreen.kt PrescriptionScreen.kt InventoryScreen.kt \
  MaternityScreen.kt VaccinesScreen.kt NutritionScreen.kt \
  EmployeeScreen.kt AccountingScreen.kt SettingsScreen.kt \
  UserManagementScreen.kt ReportsScreen.kt LabScreen.kt; do
  copy_patch "$f"
done
# Overlay the matching data/view-model implementations required by the integrated screens.
for f in \
  AccountingViewModel.kt AccountingDao.kt AccountingRepository.kt \
  PharmacyDao.kt PharmacyRepository.kt \
  PrintHelper.kt HtmlRasterizer.kt; do
  copy_patch "$f"
done
copy_patch NavHost.kt
LAB_REPO="$BASE/com/imam/muttaqeen/v9/data/repository/LabRepository.kt"
python3 - "$LAB_REPO" <<'PY'
from pathlib import Path
import sys
p = Path(sys.argv[1])
s = p.read_text(encoding="utf-8")
old = """        val snapshot = ReferenceRangeSnapshot(selected?.id, selected?.minValue, selected?.maxValue, test.unit.orEmpty(), selected?.method ?: method, gender, ageMonths)
        return dao.saveResult(result.copy(unit=test.unit, referenceRangeId=selected?.id, notes=LabReferenceEvaluator.encodeSnapshot(snapshot, result.notes)))"""
new = """        val selectedUnit = result.unit?.takeIf { it.isNotBlank() } ?: test.unit.orEmpty()
        val snapshot = ReferenceRangeSnapshot(selected?.id, selected?.minValue, selected?.maxValue, selectedUnit, selected?.method ?: method, gender, ageMonths)
        return dao.saveResult(result.copy(unit=selectedUnit, referenceRangeId=selected?.id, notes=LabReferenceEvaluator.encodeSnapshot(snapshot, result.notes)))"""
if old not in s:
    raise SystemExit("LAB_REFERENCE_SNAPSHOT_UNIT_ANCHOR_MISSING")
p.write_text(s.replace(old, new, 1), encoding="utf-8")
print("LAB_SELECTED_UNIT_SNAPSHOT=PASS")
PY
NAV="$BASE/com/imam/muttaqeen/v9/core/navigation/NavHost.kt"
python3 - "$NAV" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1]); s=p.read_text(encoding="utf-8")
s=s.replace("import com.imam.muttaqeen.v9.feature.laboratory.LabManagementScreen",
            "import com.imam.muttaqeen.v9.feature.laboratory.LabScreen")
s=s.replace("LabManagementScreen(patientId = id, onBack = { navController.popBackStack() })",
            "LabScreen(onBack = { navController.popBackStack() }, initialPatientId = id)")
s=s.replace('LabManagementScreen(onBack = { navController.popBackStack() })',
            'LabScreen(onBack = { navController.popBackStack() })')
if "LabManagementScreen" in s: raise SystemExit("LAB_MANAGEMENT_SCREEN_REFERENCE_REMAINS")
for route in ['dictionary','laboratory','radiology','pharmacy','inventory','accounting','reports','settings','users']:
    marker=f'composable("{route}")'
    if marker not in s: raise SystemExit(f"MISSING_ROUTE={route}")
p.write_text(s,encoding="utf-8")
print("FEATURE_NAVIGATION_OVERLAY=PASS")
PY
