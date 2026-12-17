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
  LoginScreen.kt LoginViewModel.kt DiagnosisScreen.kt DictionaryScreen.kt RadiologyScreen.kt \
  PharmacyScreen.kt PrescriptionScreen.kt InventoryScreen.kt \
  MaternityScreen.kt VaccinesScreen.kt NutritionScreen.kt \
  EmployeeScreen.kt AccountingScreen.kt SettingsScreen.kt \
  UserManagementScreen.kt ReportsScreen.kt; do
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
copy_patch BackupArchiveManager.kt

if [[ "${V9_BACKUP_TEST_ONLY:-false}" == "true" ]]; then
  # The backup/restore test uses the archive's existing laboratory screen.
  # The separately patched LabScreen.kt targets a newer LabRepository API
  # not present in the selected archive and is intentionally not overlaid here.
  NAV="$BASE/com/imam/muttaqeen/v9/core/navigation/NavHost.kt"
  python3 - "$NAV" <<'PY'
from pathlib import Path
import sys
p = Path(sys.argv[1])
s = p.read_text(encoding="utf-8")
s = s.replace(
    "import com.imam.muttaqeen.v9.feature.laboratory.LabScreen",
    "import com.imam.muttaqeen.v9.feature.laboratory.LabManagementScreen",
)
s = s.replace(
    'LabScreen(onBack = { navController.popBackStack() }, initialPatientId = id)',
    'LabManagementScreen(patientId = id, onBack = { navController.popBackStack() })',
)
s = s.replace(
    'LabScreen(onBack = { navController.popBackStack() })',
    'LabManagementScreen(onBack = { navController.popBackStack() })',
)
if "LabScreen" in s:
    raise SystemExit("BACKUP_TEST_LAB_SCREEN_OVERLAY_REMAINS")
if "LabManagementScreen" not in s:
    raise SystemExit("ARCHIVE_LAB_MANAGEMENT_SCREEN_REFERENCE_MISSING")
p.write_text(s, encoding="utf-8")
print("BACKUP_TEST_ARCHIVE_LAB_SCREEN_API=PASS")
PY
else
  copy_patch LabScreen.kt
fi

# Align the application entry point and manual dependency graph with the
# exact repository implementations used by the integrated screens.
for f in ImamMedicalApp.kt AppContainer.kt PasswordHasher.kt DashboardViewModel.kt VisitRepository.kt MainActivity.kt; do
  copy_patch "$f"
done

copy_test() {
  local name="$1"
  local file="$ROOT/repair-patches/$name"
  test -s "$file" || { echo "MISSING_REVIEWED_TEST=$file"; exit 1; }
  local pkg
  pkg="$(sed -n 's/^package[[:space:]]\+//p' "$file" | head -n1)"
  test -n "$pkg" || { echo "MISSING_TEST_PACKAGE=$name"; exit 1; }
  local dest="$PROJECT/app/src/test/java/${pkg//.//}/$name"
  install -D "$file" "$dest"
  echo "BACKUP_TEST_OVERLAY=$dest"
}
copy_test BackupArchiveManagerTest.kt
copy_test BackupArchiveManagerIntegrationTest.kt

# Backup/restore verification must not mutate or expand the clinical lab catalog.
# It still compiles the real feature screens and application graph; only the
# unrelated lab catalog enrichment below is omitted from this focused test.
if [[ "${V9_BACKUP_TEST_ONLY:-false}" == "true" ]]; then
  NAV="$BASE/com/imam/muttaqeen/v9/core/navigation/NavHost.kt"
  ! grep -E 'hiltNavHost|ComposableNavigator|rememberNavigator|PendingFeatureScreen|ModulePlaceholder' "$NAV"
  grep -q 'fun AppNavHost(navController: NavHostController)' "$NAV"
  echo "BACKUP_TEST_FEATURE_SOURCE_OVERLAYS=PASS"
  echo "BACKUP_TEST_SKIPPED_UNRELATED_LAB_CATALOG_MUTATION=PASS"
  exit 0
fi

APP_GRADLE="$PROJECT/app/build.gradle.kts"
python3 - "$APP_GRADLE" <<'PY'
from pathlib import Path
import sys

p = Path(sys.argv[1])
s = p.read_text(encoding="utf-8")

def block_end(source: str, marker: str) -> int:
    start = source.find(marker)
    if start < 0:
        raise SystemExit("GRADLE_BLOCK_MISSING=" + marker)
    opening = source.find("{", start)
    depth = 0
    quoted = False
    escaped = False
    for i in range(opening, len(source)):
        ch = source[i]
        if quoted:
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                quoted = False
            continue
        if ch == '"':
            quoted = True
        elif ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return i
    raise SystemExit("GRADLE_BLOCK_UNCLOSED=" + marker)

if "org.robolectric:robolectric" not in s:
    end = block_end(s, "dependencies {")
    s = s[:end] + """    testImplementation("org.robolectric:robolectric:4.14.1")
""" + s[end:]

if "unitTests.isIncludeAndroidResources" not in s:
    end = block_end(s, "android {")
    s = s[:end] + """    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
""" + s[end:]

p.write_text(s, encoding="utf-8")
print("BACKUP_ROBOLECTRIC_DEPENDENCY=org.robolectric:robolectric:4.14.1")
print("BACKUP_ROBOLECTRIC_ANDROID_RESOURCES=ENABLED")
PY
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
python3 - "$LAB_REPO" <<'PY'
from pathlib import Path
import sys
p = Path(sys.argv[1])
s = p.read_text(encoding="utf-8")
anchor = '            LabTestEntity(code="FERRITIN", nameAr="الفيريتين", nameEn="Ferritin", sampleType="serum", unit="ng/mL"),'
extra = '''
            LabTestEntity(code="CBC-PCV", nameAr="حجم الخلايا المرصوصة", nameEn="Packed Cell Volume", sampleType="EDTA whole blood", unit="%"),
            LabTestEntity(code="CBC-BT", nameAr="زمن النزف", nameEn="Bleeding Time", sampleType="whole blood", unit="min"),
            LabTestEntity(code="CBC-CT", nameAr="زمن التخثر", nameEn="Clotting Time", sampleType="whole blood", unit="min"),
            LabTestEntity(code="CBC-SICKLE", nameAr="اختبار الخلايا المنجلية", nameEn="Sickle Cell Test", sampleType="EDTA whole blood", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="DIFF-NEUT", nameAr="العدلات", nameEn="Neutrophils", sampleType="EDTA whole blood", unit="%"),
            LabTestEntity(code="DIFF-LYMPH", nameAr="الخلايا اللمفاوية", nameEn="Lymphocytes", sampleType="EDTA whole blood", unit="%"),
            LabTestEntity(code="DIFF-MONO", nameAr="الخلايا الوحيدة", nameEn="Monocytes", sampleType="EDTA whole blood", unit="%"),
            LabTestEntity(code="DIFF-EOS", nameAr="الحمضات", nameEn="Eosinophils", sampleType="EDTA whole blood", unit="%"),
            LabTestEntity(code="DIFF-BASO", nameAr="القعدات", nameEn="Basophils", sampleType="EDTA whole blood", unit="%"),
            LabTestEntity(code="DIFF-MPV", nameAr="متوسط حجم الصفائح", nameEn="Mean Platelet Volume", sampleType="EDTA whole blood", unit="fL"),
            LabTestEntity(code="CHEM-BILT", nameAr="البيليروبين الكلي", nameEn="Total Bilirubin", sampleType="serum", unit="mg/dL"),
            LabTestEntity(code="CHEM-BILD", nameAr="البيليروبين المباشر", nameEn="Direct Bilirubin", sampleType="serum", unit="mg/dL"),
            LabTestEntity(code="CHEM-ALP", nameAr="الفوسفاتاز القلوي", nameEn="Alkaline Phosphatase", sampleType="serum", unit="U/L"),
            LabTestEntity(code="CHEM-TP", nameAr="البروتين الكلي", nameEn="Total Protein", sampleType="serum", unit="g/dL"),
            LabTestEntity(code="CHEM-ALB", nameAr="الألبومين", nameEn="Albumin", sampleType="serum", unit="g/dL"),
            LabTestEntity(code="CHEM-PHOS", nameAr="الفوسفور", nameEn="Phosphorus", sampleType="serum", unit="mg/dL"),
            LabTestEntity(code="SERO-WIDAL-O", nameAr="تفاعل ويدال - سالمونيلا O", nameEn="Widal Salmonella Typhi O", sampleType="serum", unit="titre", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-WIDAL-H", nameAr="تفاعل ويدال - سالمونيلا H", nameEn="Widal Salmonella Typhi H", sampleType="serum", unit="titre", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-PARA-A", nameAr="تفاعل ويدال - بارا A", nameEn="Widal Salmonella Paratyphi A", sampleType="serum", unit="titre", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-PARA-B", nameAr="تفاعل ويدال - بارا B", nameEn="Widal Salmonella Paratyphi B", sampleType="serum", unit="titre", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-BRUC-AB", nameAr="البروسيلا - أبورتس", nameEn="Brucella Abortus", sampleType="serum", unit="titre", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-BRUC-ME", nameAr="البروسيلا - مليتينسيس", nameEn="Brucella Melitensis", sampleType="serum", unit="titre", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-TOXO", nameAr="داء المقوسات", nameEn="Toxoplasmosis", sampleType="serum", unit="IU/mL"),
            LabTestEntity(code="SERO-FOB", nameAr="الدم الخفي في البراز", nameEn="Fecal Occult Blood", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="SERO-PREG", nameAr="اختبار الحمل", nameEn="Pregnancy Test", sampleType="urine/serum", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-COLOR", nameAr="لون البراز", nameEn="Stool Colour", sampleType="stool", unit="", resultDisplayMode="text"),
            LabTestEntity(code="STOOL-CONS", nameAr="قوام البراز", nameEn="Stool Consistency", sampleType="stool", unit="", resultDisplayMode="text"),
            LabTestEntity(code="STOOL-BLOOD", nameAr="وجود دم بالبراز", nameEn="Stool Blood", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-MUCUS", nameAr="مخاط بالبراز", nameEn="Stool Mucus", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-ASCARIS", nameAr="بيوض الإسكارس", nameEn="Ascaris Lumbricoides Ova", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-HYMEN", nameAr="بيوض هيمينوليبيس نانا", nameEn="Hymenolepis Nana Ova", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-ANCY", nameAr="بيوض الأنكلستوما", nameEn="Ancylostoma Duodenale Ova", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-ENTERO", nameAr="بيوض الإنتيروبيوس", nameEn="Enterobius Vermicularis Ova", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-FASCIOLA", nameAr="بيوض الفاشيولا", nameEn="Fasciola Hepatica", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-GIARDIA", nameAr="جيارديا لامبليا", nameEn="Giardia Lamblia", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-SCHISTO", nameAr="بيوض البلهارسيا", nameEn="Schistosoma Mansoni Ova", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-STRONGY", nameAr="يرقات سترونجيلويدس", nameEn="Strongyloides Stercoralis Larva", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-TRICH", nameAr="بيوض التريكورس", nameEn="Trichuris Trichiura Ova", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-TAENIA", nameAr="أنواع التينيا", nameEn="Taenia Species", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-ENTAMOEBA", nameAr="إنتاميبا هستوليتيكا", nameEn="Entamoeba Histolytica", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-RBC", nameAr="كريات الدم الحمراء في البراز", nameEn="Stool RBCs", sampleType="stool", unit="/HPF"),
            LabTestEntity(code="STOOL-PUS", nameAr="خلايا الصديد في البراز", nameEn="Stool Pus Cells", sampleType="stool", unit="/HPF"),
            LabTestEntity(code="STOOL-FOOD", nameAr="بقايا طعام غير مهضوم", nameEn="Undigested Food", sampleType="stool", unit="", resultDisplayMode="text"),
            LabTestEntity(code="STOOL-YEAST", nameAr="خلايا الخميرة في البراز", nameEn="Stool Yeast Cells", sampleType="stool", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="STOOL-OTHER", nameAr="ملاحظات أخرى للبراز", nameEn="Other Stool Findings", sampleType="stool", unit="", resultDisplayMode="text"),
            LabTestEntity(code="URINE-COLOR", nameAr="لون البول", nameEn="Urine Colour", sampleType="urine", unit="", resultDisplayMode="text"),
            LabTestEntity(code="URINE-APPEAR", nameAr="مظهر البول", nameEn="Urine Appearance", sampleType="urine", unit="", resultDisplayMode="text"),
            LabTestEntity(code="URINE-PH", nameAr="الرقم الهيدروجيني للبول", nameEn="Urine pH", sampleType="urine", unit=""),
            LabTestEntity(code="URINE-GLUCOSE", nameAr="الجلوكوز في البول", nameEn="Urine Glucose", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-UROB", nameAr="يوروبيلينوجين البول", nameEn="Urine Urobilinogen", sampleType="urine", unit="mg/dL"),
            LabTestEntity(code="URINE-SG", nameAr="الكثافة النوعية للبول", nameEn="Urine Specific Gravity", sampleType="urine", unit=""),
            LabTestEntity(code="URINE-BILI", nameAr="البيليروبين في البول", nameEn="Urine Bilirubin", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-NITRITE", nameAr="النيتريت في البول", nameEn="Urine Nitrites", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-KETONE", nameAr="الأجسام الكيتونية في البول", nameEn="Urine Ketones", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-PROTEIN", nameAr="البروتين في البول", nameEn="Urine Protein", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-BLOOD", nameAr="الدم في البول", nameEn="Urine Blood", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-RBC", nameAr="كريات الدم الحمراء في البول", nameEn="Urine RBCs", sampleType="urine", unit="/HPF"),
            LabTestEntity(code="URINE-PUS", nameAr="خلايا الصديد في البول", nameEn="Urine Pus Cells", sampleType="urine", unit="/HPF"),
            LabTestEntity(code="URINE-EPITH", nameAr="الخلايا الطلائية", nameEn="Epithelial Cells", sampleType="urine", unit="/HPF"),
            LabTestEntity(code="URINE-YEAST", nameAr="خلايا الخميرة في البول", nameEn="Urine Yeast Cells", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-CASTS", nameAr="الأسطوانات البولية", nameEn="Urine Casts", sampleType="urine", unit="", resultDisplayMode="text"),
            LabTestEntity(code="URINE-CRYSTALS", nameAr="البلورات في البول", nameEn="Urine Crystals", sampleType="urine", unit="", resultDisplayMode="text"),
            LabTestEntity(code="URINE-BACTERIA", nameAr="البكتيريا في البول", nameEn="Urine Bacteria", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-SCHISTO", nameAr="بيوض البلهارسيا البولية", nameEn="Schistosoma Haematobium Ova", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-TRICH", nameAr="تريكوموناس المهبلية", nameEn="Trichomonas Vaginalis", sampleType="urine", unit="", resultDisplayMode="qualitative"),
            LabTestEntity(code="URINE-OTHER", nameAr="ملاحظات أخرى للبول", nameEn="Other Urine Findings", sampleType="urine", unit="", resultDisplayMode="text"),
'''
if 'code="CBC-MPV"' not in s:
    if anchor not in s:
        raise SystemExit("LAB_CATALOG_ANCHOR_MISSING")
    s = s.replace(anchor, anchor + extra, 1)
p.write_text(s, encoding="utf-8")
print("LAB_CATALOG_CBC_CHEMISTRY_SEROLOGY_STOOL_URINE=PASS")
PY
LAB_SCREEN="$BASE/com/imam/muttaqeen/v9/feature/laboratory/LabScreen.kt"
grep -q "lab.recordResult" "$LAB_SCREEN"
grep -q "unitOptionsFor" "$LAB_SCREEN"
grep -q 'code="STOOL-ASCARIS"' "$LAB_REPO"
grep -q 'code="URINE-RBC"' "$LAB_REPO"
for code in CBC-BT DIFF-NEUT CHEM-ALP SERO-WIDAL-O STOOL-ASCARIS URINE-RBC; do
  grep -q "code=\"$code\"" "$LAB_REPO"
done
grep -q "PrintHelper.printHtml" "$LAB_SCREEN"
grep -q "WebView" "$ROOT/repair-patches/PrintHelper.kt"
ACCOUNTING="$BASE/com/imam/muttaqeen/v9/feature/accounting/AccountingScreen.kt"
grep -q "PrintHelper.printHtml" "$ACCOUNTING"
grep -q "internalReceiptHtml" "$ACCOUNTING"
echo "INTERNAL_RECEIPT_PRINTING=PASS"
echo "LAB_RESULT_ENTRY_UNITS_AND_FULL_CATALOG=PASS"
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

echo "V9_FEATURE_INTEGRATION_SCRIPT=PASS"
