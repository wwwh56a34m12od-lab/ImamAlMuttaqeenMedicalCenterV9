#!/usr/bin/env bash
set -euo pipefail
PROJECT="$1"
BASE="app/src/main/java/com/imam/muttaqeen/v9"
BEFORE="/tmp/v9-kotlin-before"
mkdir -p "$BEFORE"
for rel in \
  "$BASE/MainActivity.kt" \
  "$BASE/core/navigation/NavRoutes.kt" \
  "$BASE/core/navigation/NavHost.kt" \
  "$BASE/feature/diagnosis/DiagnosisScreen.kt" \
  "$BASE/data/repository/VisitRepository.kt"; do
  mkdir -p "$BEFORE/$(dirname "$rel")"
  cp "$PROJECT/$rel" "$BEFORE/$rel"
done

cat > "$PROJECT/$BASE/MainActivity.kt" <<'KOTLIN'
package com.imam.muttaqeen.v9

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.imam.muttaqeen.v9.core.navigation.AppNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceLocator.init(application as ImamMedicalApp)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    AppNavHost(navController = navController)
                }
            }
        }
    }
}
KOTLIN

cat > "$PROJECT/$BASE/core/navigation/NavRoutes.kt" <<'KOTLIN'
package com.imam.muttaqeen.v9.core.navigation

/** Central, type-safe route patterns and builders for the V9 navigation graph. */
object Routes {
    const val LOGIN = "login"
    const val DASHBOARD = "dashboard"

    const val PATIENTS = "patients"
    const val PATIENT_FORM = "patient_form?patientId={patientId}"
    const val PATIENT_DETAIL = "patient_detail/{patientId}"
    fun patientForm(patientId: Long? = null): String = "patient_form?patientId=" + (patientId ?: 0L)
    fun patientDetail(patientId: Long): String = "patient_detail/$patientId"

    const val VISITS = "visits/{patientId}"
    const val VISIT_FORM = "visit_form/{patientId}"
    fun visits(patientId: Long): String = "visits/$patientId"
    fun visitForm(patientId: Long): String = "visit_form/$patientId"

    const val DIAGNOSIS = "diagnosis/{patientId}/{visitId}"
    fun diagnosis(patientId: Long, visitId: Long): String = "diagnosis/$patientId/$visitId"

    const val LABORATORY = "laboratory"
    const val LAB_ORDER = "lab_order?patientId={patientId}"
    fun labOrder(patientId: Long? = null): String = "lab_order?patientId=" + (patientId ?: 0L)

    const val RADIOLOGY = "radiology"
    const val RADIOLOGY_ORDER = "radiology_order?patientId={patientId}"
    fun radiologyOrder(patientId: Long? = null): String = "radiology_order?patientId=" + (patientId ?: 0L)

    const val PHARMACY = "pharmacy"
    const val PRESCRIPTION = "prescription?patientId={patientId}"
    fun prescription(patientId: Long? = null): String = "prescription?patientId=" + (patientId ?: 0L)

    const val INVENTORY = "inventory"
    const val PURCHASE = "purchase"
    const val ACCOUNTING = "accounting"
    const val INVOICE = "invoice?patientId={patientId}"
    fun invoice(patientId: Long? = null): String = "invoice?patientId=" + (patientId ?: 0L)
    const val EXPENSES = "expenses"

    const val REPORTS = "reports"
    const val USERS = "users"
    const val EMPLOYEES = "employees"
    const val SETTINGS = "settings"
    const val BACKUP = "backup"
    const val MATERNITY = "maternity/{patientId}"
    fun maternity(patientId: Long): String = "maternity/$patientId"
    const val VACCINES = "vaccines/{patientId}"
    fun vaccines(patientId: Long): String = "vaccines/$patientId"
    const val DICTIONARY = "dictionary"
    const val SYNC = "sync"
}
KOTLIN

cat > "$PROJECT/$BASE/core/navigation/NavHost.kt" <<'KOTLIN'
package com.imam.muttaqeen.v9.core.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.NavHostController
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.feature.authentication.LoginScreen
import com.imam.muttaqeen.v9.feature.authentication.LoginViewModel
import com.imam.muttaqeen.v9.feature.dashboard.DashboardScreen
import com.imam.muttaqeen.v9.feature.dashboard.DashboardViewModel
import com.imam.muttaqeen.v9.feature.diagnosis.DiagnosisScreen
import com.imam.muttaqeen.v9.feature.patients.PatientDetailScreen
import com.imam.muttaqeen.v9.feature.patients.PatientFormScreen
import com.imam.muttaqeen.v9.feature.patients.PatientListScreen
import com.imam.muttaqeen.v9.feature.patients.PatientViewModel
import com.imam.muttaqeen.v9.feature.visits.VisitFormScreen
import com.imam.muttaqeen.v9.feature.visits.VisitListScreen
import com.imam.muttaqeen.v9.feature.visits.VisitViewModel

@Composable
fun AppNavHost(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Routes.LOGIN) {
        composable(Routes.LOGIN) {
            val appContext = LocalContext.current.applicationContext
            val loginViewModel = remember(appContext) { LoginViewModel(SessionManager(appContext)) }
            LoginScreen(
                viewModel = loginViewModel,
                onLoginSuccess = {
                    navController.navigate(Routes.DASHBOARD) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(Routes.DASHBOARD) {
            DashboardScreen(
                viewModel = viewModel<DashboardViewModel>(),
                onNavigate = { route -> navController.navigate(route) },
                onLogout = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.DASHBOARD) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(Routes.PATIENTS) {
            PatientListScreen(
                viewModel = viewModel<PatientViewModel>(),
                onBack = { navController.popBackStack() },
                onAddPatient = { navController.navigate(Routes.patientForm()) },
                onOpenPatient = { id -> navController.navigate(Routes.patientDetail(id)) },
            )
        }

        composable(
            route = Routes.PATIENT_FORM,
            arguments = listOf(navArgument("patientId") {
                type = NavType.LongType
                defaultValue = 0L
            }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId")?.takeIf { it > 0L }
            PatientFormScreen(
                viewModel = viewModel<PatientViewModel>(),
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.PATIENT_DETAIL,
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            PatientDetailScreen(
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onEdit = { id -> navController.navigate(Routes.patientForm(id)) },
                onNavigate = { route -> navController.navigate(route) },
            )
        }

        composable(
            route = Routes.VISITS,
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: 0L
            if (patientId <= 0L) {
                PatientListScreen(
                    viewModel = viewModel<PatientViewModel>(),
                    onBack = { navController.popBackStack() },
                    onAddPatient = { navController.navigate(Routes.patientForm()) },
                    onOpenPatient = { id -> navController.navigate(Routes.visits(id)) },
                )
            } else {
                VisitListScreen(
                    patientId = patientId,
                    onBack = { navController.popBackStack() },
                    onAddVisit = { navController.navigate(Routes.visitForm(patientId)) },
                    onOpenVisit = { visitId -> navController.navigate(Routes.diagnosis(patientId, visitId)) },
                )
            }
        }

        composable(
            route = Routes.VISIT_FORM,
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            VisitFormScreen(
                viewModel = viewModel<VisitViewModel>(),
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onVisitSaved = { visitId ->
                    navController.navigate(Routes.diagnosis(patientId, visitId)) {
                        popUpTo(Routes.visits(patientId)) { inclusive = false }
                    }
                },
            )
        }

        composable(
            route = Routes.DIAGNOSIS,
            arguments = listOf(
                navArgument("patientId") { type = NavType.LongType },
                navArgument("visitId") { type = NavType.LongType },
            ),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            val visitId = entry.arguments?.getLong("visitId") ?: return@composable
            DiagnosisScreen(
                patientId = patientId,
                visitId = visitId,
                onBack = { navController.popBackStack() },
            )
        }

        // The source archive does not yet contain feature screens for these modules.
        // Keep dashboard and patient-detail destinations resolvable without Hilt APIs.
        composable("dictionary") { ModulePlaceholder("القاموس الطبي") { navController.popBackStack() } }
        composable("laboratory") { ModulePlaceholder("وحدة المختبر") { navController.popBackStack() } }
        composable("lab_order?patientId={patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = 0L })) { ModulePlaceholder("طلب فحص مخبري") { navController.popBackStack() } }
        composable("radiology") { ModulePlaceholder("وحدة الأشعة والسونار") { navController.popBackStack() } }
        composable("radiology_order?patientId={patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = 0L })) { ModulePlaceholder("طلب أشعة") { navController.popBackStack() } }
        composable("pharmacy") { ModulePlaceholder("وحدة الصيدلية") { navController.popBackStack() } }
        composable("prescription?patientId={patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = 0L })) { ModulePlaceholder("الوصفة الطبية") { navController.popBackStack() } }
        composable("inventory") { ModulePlaceholder("إدارة المخزون") { navController.popBackStack() } }
        composable("accounting") { ModulePlaceholder("الحسابات والفواتير") { navController.popBackStack() } }
        composable("invoice?patientId={patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = 0L })) { ModulePlaceholder("فاتورة المريض") { navController.popBackStack() } }
        composable("reports") { ModulePlaceholder("التقارير") { navController.popBackStack() } }
        composable("employees") { ModulePlaceholder("الموظفون") { navController.popBackStack() } }
        composable("users") { ModulePlaceholder("المستخدمون والصلاحيات") { navController.popBackStack() } }
        composable("settings") { ModulePlaceholder("الإعدادات") { navController.popBackStack() } }
        composable("maternity/{patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { ModulePlaceholder("رعاية الأمومة") { navController.popBackStack() } }
        composable("vaccines/{patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { ModulePlaceholder("التطعيمات") { navController.popBackStack() } }
    }
}

@Composable
private fun ModulePlaceholder(title: String, onBack: () -> Unit) {
    MedicalScaffold(title = title, onBack = onBack) {
        Text("هذه الشاشة لم تُنفّذ بعد في مصدر V9 الحالي.")
    }
}
KOTLIN

python3 - "$PROJECT/$BASE/feature/diagnosis/DiagnosisScreen.kt" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1])
s=p.read_text(encoding="utf-8")
if "import androidx.compose.foundation.layout.Row" not in s:
    s=s.replace("import androidx.compose.foundation.layout.Column\n", "import androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.Row\n")
if "import androidx.compose.material3.RadioButton" not in s:
    s=s.replace("import androidx.compose.material3.Text\n", "import androidx.compose.material3.Text\nimport androidx.compose.material3.RadioButton\n")
s=s.replace("androidx.compose.material3.Row", "Row")
p.write_text(s, encoding="utf-8")
PY

python3 - "$PROJECT/$BASE/data/repository/VisitRepository.kt" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1])
s=p.read_text(encoding="utf-8")
needle="    suspend fun countVisits(): Int = dao.countVisits()\n"
addition=needle+"\n    suspend fun countVisitsBetween(from: Long, to: Long): Int = dao.countVisitsBetween(from, to)\n"
if "suspend fun countVisitsBetween(from: Long, to: Long)" not in s:
    if needle not in s:
        raise SystemExit("VISIT_REPOSITORY_INSERT_ANCHOR_MISSING")
    s=s.replace(needle, addition, 1)
p.write_text(s, encoding="utf-8")
PY

python3 - "$PROJECT" "$BEFORE" <<'PY'
from pathlib import Path
import difflib, sys
project=Path(sys.argv[1]); before=Path(sys.argv[2])
base="app/src/main/java/com/imam/muttaqeen/v9/"
rels=[
"MainActivity.kt",
"core/navigation/NavRoutes.kt",
"core/navigation/NavHost.kt",
"feature/diagnosis/DiagnosisScreen.kt",
"data/repository/VisitRepository.kt",
]
chunks=[]
for rel in rels:
    a=(before/(base+rel)).read_text(encoding="utf-8").splitlines(True)
    b=(project/(base+rel)).read_text(encoding="utf-8").splitlines(True)
    chunks.extend(difflib.unified_diff(a,b,fromfile="a/"+base+rel,tofile="b/"+base+rel))
Path("kotlin-source-repair.diff").write_text("".join(chunks),encoding="utf-8")
PY

! grep -E 'hiltNavHost|ComposableNavigator|rememberNavigator|androidx.hilt' "$PROJECT/$BASE/MainActivity.kt" "$PROJECT/$BASE/core/navigation/NavHost.kt"
grep -q 'rememberNavController()' "$PROJECT/$BASE/MainActivity.kt"
grep -q 'fun AppNavHost(navController: NavHostController)' "$PROJECT/$BASE/core/navigation/NavHost.kt"
grep -q 'LoginViewModel(SessionManager(appContext))' "$PROJECT/$BASE/core/navigation/NavHost.kt"
grep -q 'fun countVisitsBetween(from: Long, to: Long)' "$PROJECT/$BASE/data/repository/VisitRepository.kt"
grep -q 'import androidx.compose.foundation.layout.Row' "$PROJECT/$BASE/feature/diagnosis/DiagnosisScreen.kt"
echo "KOTLIN_SOURCE_REPAIR_ASSERTIONS=PASS"
