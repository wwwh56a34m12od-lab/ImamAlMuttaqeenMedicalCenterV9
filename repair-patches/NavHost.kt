package com.imam.muttaqeen.v9.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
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
import com.imam.muttaqeen.v9.feature.patients.PatientDetailScreen
import com.imam.muttaqeen.v9.feature.patients.PatientFormScreen
import com.imam.muttaqeen.v9.feature.patients.PatientListScreen
import com.imam.muttaqeen.v9.feature.patients.PatientViewModel
import com.imam.muttaqeen.v9.feature.visits.VisitFormScreen
import com.imam.muttaqeen.v9.feature.visits.VisitListScreen
import com.imam.muttaqeen.v9.feature.visits.VisitViewModel
import com.imam.muttaqeen.v9.feature.diagnosis.DiagnosisScreen
import com.imam.muttaqeen.v9.feature.reports.ReportsScreen
import com.imam.muttaqeen.v9.feature.dictionary.DictionaryScreen
import com.imam.muttaqeen.v9.feature.laboratory.LabScreen
import com.imam.muttaqeen.v9.feature.radiology.RadiologyScreen
import com.imam.muttaqeen.v9.feature.pharmacy.PharmacyScreen
import com.imam.muttaqeen.v9.feature.pharmacy.PrescriptionScreen
import com.imam.muttaqeen.v9.feature.inventory.InventoryScreen
import com.imam.muttaqeen.v9.feature.maternity.MaternityScreen
import com.imam.muttaqeen.v9.feature.vaccines.VaccinesScreen
import com.imam.muttaqeen.v9.feature.nutrition.NutritionScreen
import com.imam.muttaqeen.v9.feature.employees.EmployeeScreen
import com.imam.muttaqeen.v9.feature.accounting.AccountingScreen
import com.imam.muttaqeen.v9.feature.users.UserManagementScreen
import com.imam.muttaqeen.v9.feature.settings.SettingsScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavHost(navController: NavHostController) {
    val context = LocalContext.current
    val sessionManager = remember(context) { SessionManager(context.applicationContext) }
    val scope = rememberCoroutineScope()

    NavHost(navController = navController, startDestination = "login") {
        composable("login") {
            val viewModel = remember(sessionManager) { LoginViewModel(sessionManager) }
            LoginScreen(viewModel = viewModel) {
                navController.navigate("dashboard") {
                    popUpTo("login") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        composable("dashboard") {
            val viewModel = remember { DashboardViewModel() }
            DashboardScreen(
                viewModel = viewModel,
                onNavigate = { route -> navController.navigate(route) },
                onLogout = {
                    scope.launch { sessionManager.clearSession() }
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable("patients") {
            val viewModel = remember { PatientViewModel() }
            PatientListScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onAddPatient = { navController.navigate("patient_form") },
                onOpenPatient = { id -> navController.navigate("patient_detail/$id") },
            )
        }
        composable(
            route = "patient_form?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = -1L }),
        ) { entry ->
            val viewModel = remember { PatientViewModel() }
            val id = entry.arguments?.getLong("patientId")?.takeIf { it > 0L }
            PatientFormScreen(
                viewModel = viewModel,
                patientId = id,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable(
            route = "patient_detail/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("patientId") ?: return@composable
            PatientDetailScreen(
                patientId = id,
                onBack = { navController.popBackStack() },
                onEdit = { patientId -> navController.navigate("patient_form?patientId=$patientId") },
                onNavigate = { route -> navController.navigate(route) },
            )
        }
        composable(
            route = "visits/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            if (patientId > 0L) {
                VisitListScreen(
                    patientId = patientId,
                    onBack = { navController.popBackStack() },
                    onAddVisit = { navController.navigate("visit_form/$patientId") },
                    onOpenVisit = { visitId -> navController.navigate("diagnosis/$patientId/$visitId") },
                )
            } else {
                LaunchedEffect(Unit) {
                    navController.navigate("patients") {
                        popUpTo("dashboard") { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
        }
        composable(
            route = "visit_form/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            val viewModel = remember { VisitViewModel() }
            VisitFormScreen(
                viewModel = viewModel,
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
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            val visitId = entry.arguments?.getLong("visitId") ?: return@composable
            DiagnosisScreen(patientId = patientId, visitId = visitId, onBack = { navController.popBackStack() })
        }

        composable(
            route = "lab_order?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = -1L }),
        ) { entry ->
            val id = entry.arguments?.getLong("patientId")?.takeIf { it > 0L }
            LabScreen(onBack = { navController.popBackStack() }, initialPatientId = id)
        }
        composable(
            route = "radiology_order?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = -1L }),
        ) { entry ->
            val id = entry.arguments?.getLong("patientId")?.takeIf { it > 0L }
            RadiologyScreen(onBack = { navController.popBackStack() }, initialPatientId = id)
        }
        composable(
            route = "prescription?patientId={patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType; defaultValue = -1L }),
        ) { entry ->
            val id = entry.arguments?.getLong("patientId") ?: -1L
            if (id > 0L) {
                PrescriptionScreen(patientId = id, onBack = { navController.popBackStack() })
            } else {
                LaunchedEffect(Unit) {
                    navController.navigate("patients") {
                        popUpTo("dashboard") { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
        }
        composable(
            route = "maternity/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            MaternityScreen(patientId = entry.arguments?.getLong("patientId") ?: return@composable, onBack = { navController.popBackStack() })
        }
        composable(
            route = "vaccines/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            VaccinesScreen(patientId = entry.arguments?.getLong("patientId") ?: return@composable, onBack = { navController.popBackStack() })
        }

        composable(
            route = "nutrition/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.LongType }),
        ) { entry ->
            val patientId = entry.arguments?.getLong("patientId") ?: return@composable
            NutritionScreen(patientId = patientId, onBack = { navController.popBackStack() })
        }

        composable("employees") { EmployeeScreen(onBack = { navController.popBackStack() }) }

        composable("reports") { ReportsScreen(onBack = { navController.popBackStack() }) }
        composable("dictionary") { DictionaryScreen(onBack = { navController.popBackStack() }) }

        composable("laboratory") {
            LabScreen(onBack = { navController.popBackStack() })
        }

        composable("radiology") {
            RadiologyScreen(onBack = { navController.popBackStack() })
        }
        composable("pharmacy") { PharmacyScreen(onBack = { navController.popBackStack() }) }
        composable("inventory") { InventoryScreen(onBack = { navController.popBackStack() }) }

        composable("accounting") { AccountingScreen(onBack = { navController.popBackStack() }) }

        composable("settings") { SettingsScreen(onBack = { navController.popBackStack() }) }
        composable("users") { UserManagementScreen(onBack = { navController.popBackStack() }) }
    }
}

