package com.imam.muttaqeen.v9.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.NavHostController
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.feature.authentication.LoginScreen
import com.imam.muttaqeen.v9.feature.authentication.LoginViewModel
import com.imam.muttaqeen.v9.feature.dashboard.DashboardScreen
import com.imam.muttaqeen.v9.feature.dashboard.DashboardViewModel
import com.imam.muttaqeen.v9.feature.patients.PatientDetailScreen
import com.imam.muttaqeen.v9.feature.patients.PatientFormScreen
import com.imam.muttaqeen.v9.feature.patients.PatientListScreen
import com.imam.muttaqeen.v9.feature.patients.PatientViewModel
import com.imam.muttaqeen.v9.feature.visits.VisitFormScreen
import com.imam.muttaqeen.v9.feature.visits.VisitListScreen
import com.imam.muttaqeen.v9.feature.visits.VisitViewModel
import com.imam.muttaqeen.v9.feature.diagnosis.DiagnosisScreen

@Composable
fun AppNavHost(navController: NavHostController) {
    val context = LocalContext.current
    val sessionManager = remember(context) { SessionManager(context.applicationContext) }

    NavHost(navController = navController, startDestination = "login") {
        composable("login") {
            val loginViewModel = remember(sessionManager) { LoginViewModel(sessionManager) }
            LoginScreen(
                viewModel = loginViewModel,
                onLoginSuccess = {
                    navController.navigate("dashboard") {
                        popUpTo("login") { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable("dashboard") {
            val dashboardViewModel: DashboardViewModel = viewModel()
            DashboardScreen(
                viewModel = dashboardViewModel,
                onNavigate = { route ->
                    when (route) {
                        "visits", "visits/0" -> navController.navigate("patients")
                        else -> navController.navigate(route)
                    }
                },
                onLogout = {
                    navController.navigate("login") {
                        popUpTo("dashboard") { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable("patients") {
            val patientViewModel: PatientViewModel = viewModel()
            PatientListScreen(
                viewModel = patientViewModel,
                onBack = { navController.popBackStack() },
                onAddPatient = { navController.navigate("patient_form") },
                onOpenPatient = { patientId -> navController.navigate("patient_detail/$patientId") },
            )
        }

        composable("patient_form") {
            val patientViewModel: PatientViewModel = viewModel()
            PatientFormScreen(
                viewModel = patientViewModel,
                patientId = null,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = "patient_edit/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            val patientViewModel: PatientViewModel = viewModel()
            PatientFormScreen(
                viewModel = patientViewModel,
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = "patient_detail/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            PatientDetailScreen(
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onEdit = { id -> navController.navigate("patient_edit/$id") },
                onNavigate = { route -> navController.navigate(route) },
            )
        }

        composable(
            route = "visits/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            VisitListScreen(
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onAddVisit = { navController.navigate("visit_form/$patientId") },
                onOpenVisit = { visitId -> navController.navigate("diagnosis/$patientId/$visitId") },
            )
        }

        composable(
            route = "visit_form/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            val visitViewModel: VisitViewModel = viewModel()
            VisitFormScreen(
                viewModel = visitViewModel,
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onVisitSaved = { visitId -> navController.navigate("diagnosis/$patientId/$visitId") },
            )
        }

        composable(
            route = "diagnosis/{patientId}/{visitId}",
            arguments = listOf(
                navArgument("patientId") { type = NavType.LongType },
                navArgument("visitId") { type = NavType.LongType },
            ),
        ) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            val visitId = requireNotNull(entry.arguments?.getLong("visitId"))
            DiagnosisScreen(
                patientId = patientId,
                visitId = visitId,
                onBack = { navController.popBackStack() },
            )
        }

        composable("dictionary") { androidx.compose.material3.Text("القاموس الطبي") }
        composable("laboratory") { androidx.compose.material3.Text("وحدة المختبر") }
        composable(
            route = "lab_order?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { androidx.compose.material3.Text("طلب فحص مختبري") }
        composable("radiology") { androidx.compose.material3.Text("وحدة الأشعة") }
        composable(
            route = "radiology_order?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { androidx.compose.material3.Text("طلب أشعة أو سونار") }
        composable("pharmacy") { androidx.compose.material3.Text("وحدة الصيدلية") }
        composable(
            route = "prescription?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { androidx.compose.material3.Text("الوصفة الطبية") }
        composable("vaccines") { androidx.compose.material3.Text("وحدة التطعيمات") }
        composable(
            route = "vaccines/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { androidx.compose.material3.Text("سجل تطعيمات المريض") }
        composable(
            route = "maternity/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { androidx.compose.material3.Text("سجل الأمومة والطفولة") }
        composable("nutrition") { androidx.compose.material3.Text("وحدة التغذية") }
        composable("inventory") { androidx.compose.material3.Text("وحدة المخزون") }
        composable("accounting") { androidx.compose.material3.Text("وحدة الحسابات") }
        composable("reports") { androidx.compose.material3.Text("التقارير") }
        composable("employees") { androidx.compose.material3.Text("الموظفون") }
        composable("users") { androidx.compose.material3.Text("المستخدمون") }
        composable("settings") { androidx.compose.material3.Text("الإعدادات") }
    }
}