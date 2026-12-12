package com.imam.muttaqeen.v9.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.feature.authentication.LoginScreen
import com.imam.muttaqeen.v9.feature.authentication.LoginViewModel
import com.imam.muttaqeen.v9.feature.dashboard.DashboardScreen
import com.imam.muttaqeen.v9.feature.dashboard.DashboardViewModel
import com.imam.muttaqeen.v9.feature.patients.PatientListScreen
import com.imam.muttaqeen.v9.feature.patients.PatientFormScreen
import com.imam.muttaqeen.v9.feature.patients.PatientDetailScreen
import com.imam.muttaqeen.v9.feature.patients.PatientViewModel
import com.imam.muttaqeen.v9.feature.visits.VisitListScreen
import com.imam.muttaqeen.v9.feature.visits.VisitFormScreen
import com.imam.muttaqeen.v9.feature.visits.VisitViewModel
import com.imam.muttaqeen.v9.feature.diagnosis.DiagnosisScreen

@Composable
fun AppNavHost(navController: NavHostController) {
    val context = LocalContext.current
    val sessionManager = remember(context) { SessionManager(context.applicationContext) }

    NavHost(navController = navController, startDestination = "login") {
        composable("login") {
            val loginViewModel = remember(sessionManager) { LoginViewModel(sessionManager) }
            LoginScreen(viewModel = loginViewModel, onLoginSuccess = {
                navController.navigate("dashboard") {
                    popUpTo("login") { inclusive = true }
                    launchSingleTop = true
                }
            })
        }
        composable("dashboard") {
            val dashboardViewModel: DashboardViewModel = viewModel()
            DashboardScreen(
                viewModel = dashboardViewModel,
                onNavigate = { route -> navController.navigate(route) },
                onLogout = {
                    navController.navigate("login") {
                        popUpTo("dashboard") { inclusive = true }
                    }
                },
            )
        }
        composable("patients") {
            val patientViewModel: PatientViewModel = viewModel()
            PatientListScreen(
                viewModel = patientViewModel,
                onBack = { navController.popBackStack() },
                onAddPatient = { navController.navigate("patients/add") },
                onOpenPatient = { id -> navController.navigate("patients/detail/$id") },
            )
        }
        composable("patients/add") {
            val patientViewModel: PatientViewModel = viewModel()
            PatientFormScreen(
                viewModel = patientViewModel,
                patientId = null,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable("patients/edit/{patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { entry ->
            val patientViewModel: PatientViewModel = viewModel()
            val id = requireNotNull(entry.arguments?.getLong("patientId"))
            PatientFormScreen(patientViewModel, id, onBack = { navController.popBackStack() }, onSaved = { navController.popBackStack() })
        }
        composable("patients/detail/{patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { entry ->
            val id = requireNotNull(entry.arguments?.getLong("patientId"))
            PatientDetailScreen(
                patientId = id,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate("patients/edit/$it") },
                onNavigate = { route -> navController.navigate(route) },
            )
        }
        composable("visits/{patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            VisitListScreen(
                patientId = patientId,
                onBack = { navController.popBackStack() },
                onAddVisit = { navController.navigate("visits/add/$patientId") },
                onOpenVisit = { visitId -> navController.navigate("visits/detail/$patientId/$visitId") },
            )
        }
        composable("visits/add/{patientId}", arguments = listOf(navArgument("patientId") { type = NavType.LongType })) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            val visitViewModel: VisitViewModel = viewModel()
            VisitFormScreen(visitViewModel, patientId, onBack = { navController.popBackStack() }, onVisitSaved = { navController.popBackStack() })
        }
        composable("visits/detail/{patientId}/{visitId}", arguments = listOf(
            navArgument("patientId") { type = NavType.LongType },
            navArgument("visitId") { type = NavType.LongType },
        )) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            val visitViewModel: VisitViewModel = viewModel()
            VisitFormScreen(visitViewModel, patientId, onBack = { navController.popBackStack() }, onVisitSaved = { navController.popBackStack() })
        }
        composable("diagnosis/{patientId}/{visitId}", arguments = listOf(
            navArgument("patientId") { type = NavType.LongType },
            navArgument("visitId") { type = NavType.LongType },
        )) { entry ->
            val patientId = requireNotNull(entry.arguments?.getLong("patientId"))
            val visitId = requireNotNull(entry.arguments?.getLong("visitId"))
            DiagnosisScreen(patientId = patientId, visitId = visitId, onBack = { navController.popBackStack() })
        }
        composable("lab") { androidx.compose.material3.Text("وحدة المختبر") }
        composable("radiology") { androidx.compose.material3.Text("وحدة الأشعة") }
        composable("pharmacy") { androidx.compose.material3.Text("وحدة الصيدلية") }
        composable("vaccines") { androidx.compose.material3.Text("وحدة التطعيمات") }
        composable("nutrition") { androidx.compose.material3.Text("وحدة التغذية") }
        composable("inventory") { androidx.compose.material3.Text("وحدة المخزون") }
        composable("accounting") { androidx.compose.material3.Text("وحدة الحسابات") }
        composable("reports") { androidx.compose.material3.Text("التقارير") }
        composable("settings") { androidx.compose.material3.Text("الإعدادات") }
        composable("employees") { androidx.compose.material3.Text("الموظفون") }
        composable("dictionary") { androidx.compose.material3.Text("القاموس الطبي") }
        composable("users") { androidx.compose.material3.Text("المستخدمون") }
    }
}