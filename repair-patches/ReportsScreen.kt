package com.imam.muttaqeen.v9.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.common.DateUtils
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.SectionHeader
import com.imam.muttaqeen.v9.core.designsystem.StatRow
import com.imam.muttaqeen.v9.core.printing.PrintHelper
import com.imam.muttaqeen.v9.data.local.entity.PrintJobEntity
import com.imam.muttaqeen.v9.data.local.entity.SavedReportEntity
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private enum class ReportPeriod(val title: String) {
    WEEK("أسبوع"),
    MONTH("شهر"),
    YEAR("سنة"),
}

private data class ReportSnapshot(
    val patients: Int = 0,
    val male: Int = 0,
    val female: Int = 0,
    val newPatients: Int = 0,
    val visits: Int = 0,
    val labOrders: Int = 0,
    val radiologyOrders: Int = 0,
    val prescriptions: Int = 0,
    val deliveries: Int = 0,
    val invoiced: Double = 0.0,
    val paid: Double = 0.0,
    val expenses: Double = 0.0,
    val ageGroups: Map<String, Int> = emptyMap(),
    val from: Long = 0,
    val to: Long = 0,
)

@Composable
fun ReportsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repositories = ServiceLocator.repositories
    val patients by repositories.patientRepository.observeAllPatients().collectAsState(initial = emptyList())
    var period by remember { mutableStateOf(ReportPeriod.MONTH) }
    var snapshot by remember { mutableStateOf(ReportSnapshot()) }
    var status by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(period, patients) {
        val today = LocalDate.now()
        val fromDate = when (period) {
            ReportPeriod.WEEK -> today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            ReportPeriod.MONTH -> today.withDayOfMonth(1)
            ReportPeriod.YEAR -> today.withDayOfYear(1)
        }
        val from = DateUtils.fromLocalDate(fromDate)
        val to = DateUtils.endOfDay(DateUtils.fromLocalDate(today))
        val report = repositories.reportRepository
        val ageLabels = listOf("0-2 أشهر", "2 أشهر-2 سنوات", "2-5 سنوات", "6-14 سنة", "15-45 سنة", "أكبر من 45 سنة")
        val ageCounts = ageLabels.associateWith { 0 }.toMutableMap()
        patients.forEach { patient ->
            patient.dateOfBirth?.let { dob ->
                val category = DateUtils.ageCategory(dob)
                ageCounts[category] = (ageCounts[category] ?: 0) + 1
            }
        }
        snapshot = ReportSnapshot(
            patients = patients.size,
            male = report.countPatientsByGender("male"),
            female = report.countPatientsByGender("female"),
            newPatients = report.countPatientsCreatedBetween(from, to),
            visits = repositories.visitRepository.countVisitsBetween(from, to),
            labOrders = report.countLabOrdersBetween(from, to),
            radiologyOrders = report.countRadiologyOrdersBetween(from, to),
            prescriptions = report.countPrescriptionsBetween(from, to),
            deliveries = report.countDeliveriesBetween(from, to),
            invoiced = report.getTotalInvoicedBetween(from, to),
            paid = report.getTotalPaymentsBetween(from, to),
            expenses = report.getTotalExpensesBetween(from, to),
            ageGroups = ageCounts,
            from = from,
            to = to,
        )
    }

    fun summaryText(s: ReportSnapshot): String = buildString {
        appendLine("الفترة: ${DateUtils.formatDate(s.from)} - ${DateUtils.formatDate(s.to)}")
        appendLine("إجمالي ملفات المرضى: ${s.patients}")
        appendLine("ذكور: ${s.male} | إناث: ${s.female}")
        appendLine("مرضى جدد خلال الفترة: ${s.newPatients}")
        appendLine("الزيارات: ${s.visits}")
        appendLine("طلبات المختبر: ${s.labOrders}")
        appendLine("طلبات الأشعة: ${s.radiologyOrders}")
        appendLine("الوصفات: ${s.prescriptions}")
        appendLine("الولادات: ${s.deliveries}")
        appendLine("إجمالي الفواتير: ${"%.2f".format(Locale.US, s.invoiced)}")
        appendLine("المدفوعات: ${"%.2f".format(Locale.US, s.paid)}")
        appendLine("المصروفات: ${"%.2f".format(Locale.US, s.expenses)}")
        s.ageGroups.forEach { (label, count) -> appendLine("$label: $count") }
    }

    MedicalScaffold(title = "التقارير والإحصائيات", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("اختر الفترة الزمنية", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportPeriod.values().forEach { option ->
                    if (period == option) {
                        Button(onClick = { period = option }) { Text(option.title) }
                    } else {
                        OutlinedButton(onClick = { period = option }) { Text(option.title) }
                    }
                }
            }
            Text(
                "من ${DateUtils.formatDate(snapshot.from)} إلى ${DateUtils.formatDate(snapshot.to)}",
                style = MaterialTheme.typography.bodySmall,
            )
            SectionHeader("ملخص المرضى")
            StatRow(listOf(snapshot.patients.toString() to "إجمالي المرضى", snapshot.male.toString() to "ذكور", snapshot.female.toString() to "إناث"))
            StatRow(listOf(snapshot.newPatients.toString() to "مرضى جدد", snapshot.visits.toString() to "الزيارات"))
            SectionHeader("الخدمات الطبية")
            StatRow(listOf(snapshot.labOrders.toString() to "المختبر", snapshot.radiologyOrders.toString() to "الأشعة", snapshot.prescriptions.toString() to "الوصفات"))
            StatRow(listOf(snapshot.deliveries.toString() to "الولادات"))
            SectionHeader("التوزيع العمري للمرضى الحاليين")
            Text("يشمل هذا التوزيع جميع ملفات المرضى المسجلة حالياً، وليس فقط المرضى الجدد خلال الفترة المختارة.", style = MaterialTheme.typography.bodySmall)
            snapshot.ageGroups.forEach { (label, count) ->
                Text("$label: $count", style = MaterialTheme.typography.bodyLarge)
            }
            SectionHeader("الملخص المالي")
            StatRow(listOf("%.0f".format(Locale.US, snapshot.invoiced) to "الفواتير", "%.0f".format(Locale.US, snapshot.paid) to "المدفوعات", "%.0f".format(Locale.US, snapshot.expenses) to "المصروفات"))
            Spacer(Modifier.height(8.dp))
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        val text = summaryText(snapshot)
                        repositories.reportRepository.saveReport(
                            SavedReportEntity(
                                title = "تقرير ${period.title} - ${DateUtils.formatDate(snapshot.to)}",
                                fromDate = snapshot.from,
                                toDate = snapshot.to,
                                data = text,
                            )
                        )
                        status = "تم حفظ التقرير في قاعدة البيانات"
                    }
                },
            ) { Text("حفظ التقرير") }
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val s = snapshot
                    val body = summaryText(s).lines().joinToString("") { line ->
                        "<p>${line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")}</p>"
                    }
                    val phone = context.getString(com.imam.muttaqeen.v9.R.string.center_phone)
                    val html = PrintHelper.letterheadHtml(phone, "<h2>تقرير إحصائي</h2>$body")
                    PrintHelper.printHtml(context, "تقرير مركز إمام المتقين", html)
                    scope.launch {
                        repositories.printRepository.recordJob(
                            PrintJobEntity(recordType = "admin_report", recordId = 0L)
                        )
                        status = "تم إرسال التقرير إلى خدمة الطباعة في أندرويد"
                    }
                },
            ) { Text("طباعة التقرير") }
            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
    }
}
