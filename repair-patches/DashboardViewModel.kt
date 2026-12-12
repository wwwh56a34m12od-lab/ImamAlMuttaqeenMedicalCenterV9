package com.imam.muttaqeen.v9.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.common.DateUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

data class DashboardStats(
    val totalPatients: Int = 0,
    val totalVisits: Int = 0,
    val newPatientsToday: Int = 0,
    val visitsToday: Int = 0,
    val totalInvoicedToday: Double = 0.0,
    val totalExpensesToday: Double = 0.0,
    val labOrdersToday: Int = 0,
    val radiologyOrdersToday: Int = 0,
    val prescriptionsToday: Int = 0,
    val deliveriesThisMonth: Int = 0,
    val activeEmployees: Int = 0,
    val username: String = "",
)

// Calendar-based month boundary keeps compatibility with minSdk 24.
class DashboardViewModel : ViewModel() {
    private val _stats = MutableStateFlow(DashboardStats())
    val stats: StateFlow<DashboardStats> = _stats

    init { loadStats() }

    fun loadStats() {
        viewModelScope.launch {
            val repo = ServiceLocator.repositories
            val now = System.currentTimeMillis()
            val startToday = DateUtils.startOfDay(now)
            val endToday = DateUtils.endOfDay(now)
            val monthCalendar = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val startMonth = DateUtils.startOfDay(monthCalendar.timeInMillis)
            val endMonth = endToday
            _stats.value = DashboardStats(
                totalPatients = repo.patientRepository.countPatients(),
                totalVisits = repo.visitRepository.countVisits(),
                newPatientsToday = repo.reportRepository.countPatientsCreatedBetween(startToday, endToday),
                visitsToday = repo.visitRepository.countVisitsBetween(startToday, endToday),
                totalInvoicedToday = repo.reportRepository.getTotalInvoicedBetween(startToday, endToday),
                totalExpensesToday = repo.reportRepository.getTotalExpensesBetween(startToday, endToday),
                labOrdersToday = repo.reportRepository.countLabOrdersBetween(startToday, endToday),
                radiologyOrdersToday = repo.reportRepository.countRadiologyOrdersBetween(startToday, endToday),
                prescriptionsToday = repo.reportRepository.countPrescriptionsBetween(startToday, endToday),
                deliveriesThisMonth = repo.reportRepository.countDeliveriesBetween(startMonth, endMonth),
                activeEmployees = repo.reportRepository.countActiveEmployees(),
            )
        }
    }
}
