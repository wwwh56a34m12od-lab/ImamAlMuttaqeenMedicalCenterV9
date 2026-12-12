package com.imam.muttaqeen.v9.feature.laboratory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.common.DateUtils
import com.imam.muttaqeen.v9.core.designsystem.EmptyState
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.SectionHeader
import kotlinx.coroutines.launch

/** Functional offline laboratory order entry. Result entry/review is a separate unfinished workflow. */
@Composable
fun LabScreen(
    onBack: () -> Unit,
    initialPatientId: Long? = null,
) {
    val labRepository = ServiceLocator.repositories.labRepository
    val patientRepository = ServiceLocator.repositories.patientRepository
    val tests by labRepository.observeTests().collectAsState(initial = emptyList())
    val patients by patientRepository.observeAllPatients().collectAsState(initial = emptyList())
    val allOrders by labRepository.observeAllOrders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var selectedPatientId by remember(initialPatientId) { mutableStateOf(initialPatientId) }
    var selectedTestIds by remember { mutableStateOf(setOf<Long>()) }
    var notes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { labRepository.ensureDefaultTests() }
            .onFailure { message = "تعذر تجهيز قائمة الفحوص: ${it.message ?: "خطأ غير معروف"}" }
    }

    val selectedPatient = patients.firstOrNull { it.id == selectedPatientId }
    val visibleOrders = if (selectedPatientId == null) allOrders
        else allOrders.filter { it.patientId == selectedPatientId }

    MedicalScaffold(title = "المختبر والفحوص", onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            if (selectedPatientId == null) {
                SectionHeader("اختر المريض لفتح طلب فحص")
                if (patients.isEmpty()) {
                    EmptyState("لا توجد ملفات مرضى. أضف مريضاً أولاً ثم أنشئ طلب الفحص.")
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(patients, key = { it.id }) { patient ->
                            Card(modifier = Modifier.fillMaxWidth().clickable {
                                selectedPatientId = patient.id
                                selectedTestIds = emptySet()
                                message = null
                            }) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(patient.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text("${patient.fileNumber} • ${patient.phone.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            } else if (selectedPatient == null) {
                EmptyState("ملف المريض المحدد غير موجود.")
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedPatient.fullName, style = MaterialTheme.typography.titleMedium)
                        Text(selectedPatient.fileNumber, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = {
                        selectedPatientId = null
                        selectedTestIds = emptySet()
                    }) { Text("تغيير المريض") }
                }
                SectionHeader("الفحوص المتاحة")
                if (tests.isEmpty()) {
                    Text("لا توجد فحوص مسجلة في قاعدة البيانات.")
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(tests, key = { it.id }) { test ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    selectedTestIds = if (test.id in selectedTestIds) selectedTestIds - test.id else selectedTestIds + test.id
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = test.id in selectedTestIds, onCheckedChange = { checked ->
                                    selectedTestIds = if (checked) selectedTestIds + test.id else selectedTestIds - test.id
                                })
                                Column {
                                    Text(test.nameAr, style = MaterialTheme.typography.bodyLarge)
                                    Text("${test.nameEn} • ${test.abbreviation.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات الطلب (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    enabled = selectedTestIds.isNotEmpty() && !saving,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val patientId = selectedPatientId ?: return@Button
                        saving = true
                        message = null
                        scope.launch {
                            runCatching {
                                labRepository.createOrder(
                                    patientId = patientId,
                                    visitId = null,
                                    requestedBy = null,
                                    testIds = selectedTestIds.toList(),
                                    notes = notes.trim().ifBlank { null },
                                )
                            }.onSuccess { orderId ->
                                message = "تم حفظ طلب المختبر رقم $orderId"
                                selectedTestIds = emptySet()
                                notes = ""
                            }.onFailure { error ->
                                message = "فشل حفظ الطلب: ${error.message ?: "يرجى المحاولة"}"
                            }
                            saving = false
                        }
                    },
                ) { Text(if (saving) "جارٍ الحفظ..." else "حفظ طلب الفحوص (${selectedTestIds.size})") }
                message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
                SectionHeader("طلبات هذا المريض")
                if (visibleOrders.isEmpty()) {
                    Text("لا توجد طلبات مختبر سابقة لهذا المريض.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(modifier = Modifier.weight(0.8f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(visibleOrders, key = { it.id }) { order ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(order.orderNumber, style = MaterialTheme.typography.titleSmall)
                                    Text("${DateUtils.formatDate(order.requestedAt)} • ${order.status}", style = MaterialTheme.typography.bodySmall)
                                    order.notes?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
