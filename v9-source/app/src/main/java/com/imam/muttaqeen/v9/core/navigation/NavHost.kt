package com.imam.muttaqeen.v9.core.navigation
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.feature.authentication.LoginScreen
import com.imam.muttaqeen.v9.feature.authentication.LoginViewModel
import com.imam.muttaqeen.v9.feature.dashboard.DashboardScreen
import com.imam.muttaqeen.v9.feature.dashboard.DashboardViewModel
import com.imam.muttaqeen.v9.feature.diagnosis.DiagnosisScreen
import com.imam.muttaqeen.v9.feature.patients.*
import com.imam.muttaqeen.v9.feature.visits.*

@Composable
fun AppNavHost() {
 val navController = rememberNavController()
 val app = ServiceLocator.app
 val patientVm = PatientViewModel()
 val visitVm = VisitViewModel()
 val dashboardVm = DashboardViewModel()
 val loginVm = LoginViewModel(SessionManager(app))
 NavHost(navController, startDestination = Routes.LOGIN) {
  composable(Routes.LOGIN) { LoginScreen(loginVm) { navController.navigate(Routes.DASHBOARD) { popUpTo(Routes.LOGIN) { inclusive = true } } } }
  composable(Routes.DASHBOARD) { DashboardScreen(dashboardVm, { navController.navigate(it) }, { navController.navigate(Routes.LOGIN) { popUpTo(0) } }) }
  composable(Routes.PATIENTS) { PatientListScreen(patientVm, { navController.popBackStack() }, { navController.navigate(Routes.patientForm()) }, { navController.navigate(Routes.patientDetail(it)) }) }
  composable(Routes.PATIENT_FORM, arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = -1L })) { e ->
   val patientId = e.arguments?.getLong("patientId")?.takeIf { it > 0L }
   PatientFormScreen(patientVm, patientId, { navController.popBackStack() }, { navController.popBackStack() })
  }
  composable(Routes.PATIENT_DETAIL, arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { e ->
   val id = e.arguments?.getLong("patientId") ?: return@composable
   PatientDetailScreen(id, { navController.popBackStack() }, { navController.navigate(Routes.patientForm(it)) }, { navController.navigate(it) })
  }
  composable(Routes.VISITS, arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { e ->
   val id = e.arguments?.getLong("patientId") ?: return@composable
   VisitListScreen(id, { navController.popBackStack() }, { navController.navigate(Routes.visitForm(id)) }, { navController.navigate(Routes.visitForm(id, it)) })
  }
  composable(Routes.VISIT_FORM, arguments = listOf(navArgument("patientId") { type = NavType.LongType }, navArgument("visitId") { type = NavType.LongType; defaultValue = -1L })) { e ->
   val id = e.arguments?.getLong("patientId") ?: return@composable
   VisitFormScreen(visitVm, id, { navController.popBackStack() }, { navController.popBackStack() })
  }
  composable(Routes.DIAGNOSIS, arguments = listOf(navArgument("patientId") { type = NavType.LongType }, navArgument("visitId") { type = NavType.LongType })) { e ->
   val patientId = e.arguments?.getLong("patientId") ?: return@composable
   val visitId = e.arguments?.getLong("visitId") ?: return@composable
   DiagnosisScreen(patientId, visitId) { navController.popBackStack() }
  }
  composable(Routes.LABORATORY) { androidx.compose.material3.Text("وحدة المختبر") }
  composable(Routes.RADIOLOGY) { androidx.compose.material3.Text("وحدة الأشعة") }
  composable(Routes.PHARMACY) { androidx.compose.material3.Text("وحدة الصيدلية") }
  composable(Routes.INVENTORY) { androidx.compose.material3.Text("المخزون") }
  composable(Routes.ACCOUNTING) { androidx.compose.material3.Text("الحسابات") }
  composable(Routes.REPORTS) { androidx.compose.material3.Text("التقارير") }
  composable(Routes.EMPLOYEES) { androidx.compose.material3.Text("الموظفون") }
  composable(Routes.SETTINGS) { androidx.compose.material3.Text("الإعدادات") }
 }
}
