package com.imam.muttaqeen.v9.feature.laboratory
import com.imam.muttaqeen.v9.data.repository.LabResultDisplayRow
import com.imam.muttaqeen.v9.core.printing.PrintHelper
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.common.DateUtils
import com.imam.muttaqeen.v9.core.designsystem.EmptyState
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.SectionHeader
import com.imam.muttaqeen.v9.data.local.entity.LabOrderItemEntity
import com.imam.muttaqeen.v9.data.local.entity.LabResultEntity
import com.imam.muttaqeen.v9.data.local.entity.LabTestEntity
import kotlinx.coroutines.launch
import java.util.Calendar

private data class LabItemDetails(val item: LabOrderItemEntity, val test: LabTestEntity, val result: LabResultEntity?)


private fun labSectionTitle(code: String): String = when {
    code.startsWith("STOOL-") -> "تحليل البراز / STOOL ANALYSIS"
    code.startsWith("URINE-") -> "تحليل البول / URINE ANALYSIS"
    code.startsWith("SERO-") || code in setOf("CRP", "ASO", "RF", "H.PYLORI", "HCG") -> "السيرولوجي وودال / SEROLOGY & WIDAL"
    code.startsWith("DIFF-") || code.startsWith("CBC") || code in setOf("WBC", "RBC", "HGB", "HCT", "MCV", "PLT", "ESR") -> "أمراض الدم / HAEMATOLOGY"
    code.startsWith("CHEM-") || code in setOf("GLU-FAST", "GLU-RAND", "HBA1C", "UREA", "CREAT", "URIC", "CHOL", "TG", "HDL", "LDL", "ALT", "AST", "TSH", "FT4", "NA", "K", "CL", "CALCIUM", "FERRITIN") -> "الكيمياء / CHEMISTRY"
    else -> "فحوصات أخرى / OTHER TESTS"
}

private fun unitOptionsFor(code: String, defaultUnit: String): List<String> {
    val options = when (code) {
        "WBC", "PLT" -> listOf("10^3/µL", "10^9/L")
        "RBC" -> listOf("10^6/µL", "10^12/L")
        "HGB" -> listOf("g/dL", "g/L")
        "GLU-FAST", "GLU-RAND", "CHOL", "TG", "HDL", "LDL" -> listOf("mg/dL", "mmol/L")
        "UREA" -> listOf("mg/dL", "mmol/L")
        "CREAT", "URIC" -> listOf("mg/dL", "µmol/L")
        "CALCIUM" -> listOf("mg/dL", "mmol/L")
        "BIL-T", "BIL-D" -> listOf("mg/dL", "µmol/L")
        "ALT", "AST", "ALP" -> listOf("U/L", "µkat/L")
        "NA", "K", "CL" -> listOf("mmol/L", "mEq/L")
        "TSH" -> listOf("µIU/mL", "mIU/L")
        "FT4" -> listOf("ng/dL", "pmol/L")
        else -> listOf(defaultUnit)
    }
    return (listOf(defaultUnit) + options).filter { it.isNotBlank() }.distinct()
}

private fun htmlEscape(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")

private fun buildLabReportHtml(
    patient: com.imam.muttaqeen.v9.data.local.entity.PatientEntity,
    orderNumber: String,
    details: List<LabItemDetails>,
    rows: List<LabResultDisplayRow>,
): String {
    val byName = rows.associateBy { it.testName }
    val age = ageMonthsFromBirth(patient.dateOfBirth)
    val ageText = if (patient.dateOfBirth == null) "غير محدد" else "${age / 12} سنة و ${age % 12} شهر"
    val groups = details.groupBy { labSectionTitle(it.test.code) }
    return buildString {
        append("<h2 style='text-align:center'>نتائج الفحوصات المخبرية / Laboratory Results</h2>")
        append("<table><tr><th>اسم المريض</th><td>${htmlEscape(patient.fullName)}</td><th>رقم الملف</th><td>${htmlEscape(patient.fileNumber)}</td></tr>")
        append("<tr><th>العمر</th><td>${htmlEscape(ageText)}</td><th>الجنس</th><td>${if (patient.gender == "male") "ذكر" else "أنثى"}</td></tr>")
        append("<tr><th>رقم الطلب</th><td>${htmlEscape(orderNumber)}</td><th>التاريخ</th><td>${htmlEscape(DateUtils.formatDate(System.currentTimeMillis()))}</td></tr></table>")
        groups.forEach { (section, tests) ->
            append("<div class='section-title'>${htmlEscape(section)}</div>")
            append("<table><thead><tr><th>الفحص / Test</th><th>النتيجة / Result</th><th>الوحدة / Unit</th><th>المدى المرجعي / Reference</th><th>الحالة</th></tr></thead><tbody>")
            tests.forEach { item ->
                val result = item.result
                val value = result?.numericValue?.toString() ?: result?.textValue ?: result?.qualitativeValue ?: "—"
                val unit = result?.unit ?: item.test.unit.orEmpty()
                val ref = byName[item.test.nameAr]
                val range = ref?.range?.takeIf { it != "لقطة المعدل غير متاحة" } ?: "غير محدد"
                val flag = ref?.flag ?: "غير مصنف"
                val status = when { result == null -> "لم تسجل"; result.isReviewed -> "تمت المراجعة"; else -> "بانتظار المراجعة" }
                append("<tr><td>${htmlEscape(item.test.nameAr)}<div class='small'>${htmlEscape(item.test.nameEn)}</div></td>")
                append("<td>${htmlEscape(value)}</td><td>${htmlEscape(unit)}</td><td>${htmlEscape(range)}</td><td>${htmlEscape(flag)} • ${htmlEscape(status)}</td></tr>")
            }
            append("</tbody></table>")
        }
        append("<table style='margin-top:24px'><tr><td style='height:55px'>توقيع فني المختبر: __________________</td><td>اعتماد الطبيب: __________________</td></tr></table>")
    }
}

private fun ageMonthsFromBirth(dateOfBirth: Long?): Int {
    if (dateOfBirth == null) return 0
    val birth = Calendar.getInstance().apply { timeInMillis = dateOfBirth }
    val today = Calendar.getInstance()
    var months = (today.get(Calendar.YEAR) - birth.get(Calendar.YEAR)) * 12 +
        today.get(Calendar.MONTH) - birth.get(Calendar.MONTH)
    if (today.get(Calendar.DAY_OF_MONTH) < birth.get(Calendar.DAY_OF_MONTH)) months--
    return months.coerceAtLeast(0)
}

/** Offline lab requests, result entry, and explicit review. */
@Composable
fun LabScreen(onBack: () -> Unit, initialPatientId: Long? = null) {
    val context = LocalContext.current
    val lab = ServiceLocator.repositories.labRepository
    val patientsRepo = ServiceLocator.repositories.patientRepository
    val tests by lab.observeTests().collectAsState(initial = emptyList())
    val patients by patientsRepo.observeAllPatients().collectAsState(initial = emptyList())
    val orders by lab.observeAllOrders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var patientId by remember(initialPatientId) { mutableStateOf(initialPatientId) }
    var checkedTests by remember { mutableStateOf(setOf<Long>()) }
    var orderNotes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var orderId by remember { mutableStateOf<Long?>(null) }
    var details by remember { mutableStateOf<List<LabItemDetails>>(emptyList()) }
    var itemId by remember { mutableStateOf<Long?>(null) }
    var value by remember { mutableStateOf("") }
    var resultNotes by remember { mutableStateOf("") }
    var resultUnit by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        runCatching { lab.ensureDefaultTests() }.onFailure { message = "تعذر تجهيز الفحوص: ${it.message ?: "خطأ"}" }
    }
    LaunchedEffect(orderId) {
        val id = orderId
        if (id == null) {
            details = emptyList(); itemId = null
        } else runCatching {
            lab.getOrderItems(id).map { item ->
                val test = lab.getTestById(item.testId) ?: error("تعريف الفحص غير موجود")
                LabItemDetails(item, test, lab.getResultsForOrderItem(item.id).firstOrNull())
            }
        }.onSuccess { rows ->
            details = rows
            itemId = rows.firstOrNull { it.result == null }?.item?.id ?: rows.firstOrNull()?.item?.id
            val r = rows.firstOrNull { it.item.id == itemId }?.result
            value = r?.numericValue?.toString() ?: r?.textValue ?: r?.qualitativeValue.orEmpty()
            resultNotes = r?.notes.orEmpty()
            resultUnit = r?.unit ?: rows.firstOrNull { it.item.id == itemId }?.test?.unit.orEmpty()
        }.onFailure { message = "تعذر تحميل الطلب: ${it.message ?: "خطأ"}" }
    }
    val patient = patients.firstOrNull { it.id == patientId }
    val selected = details.firstOrNull { it.item.id == itemId }
    val patientOrders = if (patientId == null) emptyList() else orders.filter { it.patientId == patientId }

    MedicalScaffold(title = "المختبر ونتائج الفحوص", onBack = onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            if (patientId == null) {
                SectionHeader("اختر المريض")
                if (patients.isEmpty()) EmptyState("لا توجد ملفات مرضى. أضف مريضاً أولاً.")
                else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(patients, key = { it.id }) { p ->
                        Card(Modifier.fillMaxWidth().clickable { patientId = p.id; orderId = null }) {
                            Column(Modifier.padding(12.dp)) { Text(p.fullName, style = MaterialTheme.typography.titleMedium); Text(p.fileNumber) }
                        }
                    }
                }
            } else if (patient == null) EmptyState("ملف المريض المحدد غير موجود.")
            else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(patient.fullName, style = MaterialTheme.typography.titleMedium); Text(patient.fileNumber) }
                    TextButton(onClick = { patientId = null; orderId = null }) { Text("تغيير المريض") }
                }
                SectionHeader("طلب فحوص جديد")
                LazyColumn(Modifier.weight(0.8f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    tests.groupBy { labSectionTitle(it.code) }.forEach { (section, sectionTests) ->
                        item(key = "lab-section-$section") { SectionHeader(section) }
                        items(sectionTests, key = { it.id }) { t ->
                            Row(Modifier.fillMaxWidth().clickable { checkedTests = if (t.id in checkedTests) checkedTests - t.id else checkedTests + t.id }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(t.id in checkedTests, onCheckedChange = { checkedTests = if (it) checkedTests + t.id else checkedTests - t.id })
                                Column { Text(t.nameAr); Text("${t.nameEn} • ${t.abbreviation.orEmpty()}", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
                OutlinedTextField(orderNotes, { orderNotes = it }, label = { Text("ملاحظات الطلب") }, modifier = Modifier.fillMaxWidth(), minLines = 1)
                Button(enabled = checkedTests.isNotEmpty() && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        runCatching { lab.createOrder(patient.id, null, null, checkedTests.toList(), orderNotes.trim().ifBlank { null }) }
                            .onSuccess { message = "تم إنشاء طلب المختبر رقم $it"; checkedTests = emptySet(); orderNotes = "" }
                            .onFailure { message = "فشل حفظ الطلب: ${it.message ?: "خطأ"}" }
                        busy = false
                    }
                }) { Text("حفظ الطلب (${checkedTests.size})") }
                SectionHeader("طلبات المختبر السابقة")
                if (patientOrders.isEmpty()) Text("لا توجد طلبات لهذا المريض.")
                else LazyColumn(Modifier.weight(0.7f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(patientOrders, key = { it.id }) { o ->
                        Card(Modifier.fillMaxWidth().clickable { orderId = o.id; message = null }) {
                            Column(Modifier.padding(9.dp)) { Text(o.orderNumber, style = MaterialTheme.typography.titleSmall); Text("${DateUtils.formatDate(o.requestedAt)} • ${o.status}", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                if (orderId != null) {
                    SectionHeader("نتائج الطلب")
                    details.groupBy { labSectionTitle(it.test.code) }.forEach { (section, sectionDetails) ->
                        SectionHeader(section)
                        sectionDetails.forEach { d ->
                            Card(Modifier.fillMaxWidth().padding(bottom = 4.dp).clickable {
                                itemId = d.item.id
                                value = d.result?.numericValue?.toString() ?: d.result?.textValue ?: d.result?.qualitativeValue.orEmpty()
                                resultNotes = d.result?.notes.orEmpty()
                                resultUnit = d.result?.unit ?: d.test.unit.orEmpty()
                            }) {
                                Column(Modifier.padding(9.dp)) {
                                    Text(d.test.nameAr, style = MaterialTheme.typography.titleSmall)
                                    Text(when {
                                        d.result == null -> "بانتظار إدخال النتيجة"
                                        d.result.isReviewed -> "النتيجة: ${d.result.numericValue ?: d.result.textValue ?: d.result.qualitativeValue} • تمت المراجعة"
                                        else -> "النتيجة: ${d.result.numericValue ?: d.result.textValue ?: d.result.qualitativeValue} • بانتظار المراجعة"
                                    }, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    if (selected != null) {
                        Text("الفحص المحدد: ${selected.test.nameAr}", style = MaterialTheme.typography.titleSmall)
                        if (selected.result == null) {
                            val unitChoices = unitOptionsFor(selected.test.code, selected.test.unit.orEmpty())
                            if (selected.test.resultDisplayMode == "numeric" && unitChoices.size > 1) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("الوحدة:", style = MaterialTheme.typography.bodySmall)
                                    unitChoices.forEach { option ->
                                        TextButton(onClick = { resultUnit = option }) {
                                            Text(if (resultUnit == option) "✓ $option" else option)
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(value, { value = it }, label = { Text(if (selected.test.resultDisplayMode == "numeric") "النتيجة الرقمية $resultUnit" else "النتيجة النصية") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(resultNotes, { resultNotes = it }, label = { Text("ملاحظات النتيجة") }, modifier = Modifier.fillMaxWidth())
                            Button(enabled = value.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                                val number = if (selected.test.resultDisplayMode == "numeric") value.trim().toDoubleOrNull() else null
                                if (selected.test.resultDisplayMode == "numeric" && number == null) message = "أدخل قيمة رقمية صحيحة."
                                else {
                                    busy = true
                                    scope.launch {
                                        val r = LabResultEntity(
                                            orderItemId = selected.item.id, testId = selected.test.id, numericValue = number,
                                            textValue = if (selected.test.resultDisplayMode == "text") value.trim() else null,
                                            qualitativeValue = if (selected.test.resultDisplayMode == "qualitative") value.trim() else null,
                                            unit = resultUnit.ifBlank { selected.test.unit }, notes = resultNotes.trim().ifBlank { null },
                                        )
                                        runCatching {
                                            val currentStatus = orders.firstOrNull { it.id == orderId }?.status
                                            if (currentStatus == "requested") lab.transitionOrder(orderId!!, "received")
                                            if (currentStatus == "requested" || currentStatus == "received") lab.transitionOrder(orderId!!, "in_progress")
                                            lab.recordResult(r, ageMonthsFromBirth(patient.dateOfBirth), patient.gender, null)
                                        }.onSuccess { id ->
                                            details = details.map { d -> if (d.item.id == selected.item.id) d.copy(result = r.copy(id = id)) else d }
                                            message = "حُفظت النتيجة مع لقطة مرجعها وتنتظر المراجعة."; value = ""; resultNotes = ""
                                            if (details.all { it.result != null }) lab.transitionOrder(orderId!!, "completed")
                                        }.onFailure { message = "تعذر حفظ النتيجة: ${it.message ?: "خطأ"}" }
                                        busy = false
                                    }
                                }
                            }) { Text("حفظ النتيجة") }
                        } else if (!selected.result.isReviewed) {
                            Text("لا تُعرض حدود مرجعية غير موثقة. راجع النتيجة وفق مرجع المختبر المعتمد.", style = MaterialTheme.typography.bodySmall)
                            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                                busy = true
                                scope.launch {
                                    runCatching { lab.markResultReviewed(selected.result.id, null) }.onSuccess {
                                        details = details.map { d -> if (d.item.id == selected.item.id) d.copy(result = selected.result.copy(isReviewed = true)) else d }
                                        message = "تم تسجيل مراجعة النتيجة."
                                        if (details.all { it.result?.isReviewed == true }) lab.transitionOrder(orderId!!, "reviewed")
                                    }.onFailure { message = "تعذرت المراجعة: ${it.message ?: "خطأ"}" }
                                    busy = false
                                }
                            }) { Text("اعتماد مراجعة النتيجة") }
                        } else Text("تمت مراجعة هذه النتيجة واعتمادها.")
                    }
                }
                if (orderId != null && details.isNotEmpty()) {
                    Button(
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val number = orders.firstOrNull { it.id == orderId }?.orderNumber.orEmpty()
                                    val rows = lab.getOrderResultRows(orderId!!)
                                    val report = buildLabReportHtml(patient, number, details, rows)
                                    PrintHelper.printHtml(context, "نتائج المختبر - ${patient.fileNumber}", PrintHelper.letterheadHtml("", report))
                                }.onFailure { message = "تعذرت طباعة النتائج: ${it.message ?: "خطأ"}" }
                            }
                        },
                    ) { Text("طباعة تقرير نتائج المختبر") }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
    }
}