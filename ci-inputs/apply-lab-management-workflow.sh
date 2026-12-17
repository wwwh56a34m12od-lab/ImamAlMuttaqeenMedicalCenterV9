#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:?Gradle project path required}"
TARGET="$PROJECT/app/src/main/java/com/imam/muttaqeen/v9/feature/laboratory/LabManagementScreen.kt"
test -s "$TARGET"
cat > "$TARGET" <<'KOTLIN'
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
import androidx.compose.material3.Card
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.PrimaryButton
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.data.local.entity.LabOrderItemEntity
import com.imam.muttaqeen.v9.data.local.entity.LabResultEntity
import com.imam.muttaqeen.v9.data.local.entity.LabTestEntity
import kotlinx.coroutines.launch

private data class LabWorkItem(val item: LabOrderItemEntity, val test: LabTestEntity)

@Composable
fun LabManagementScreen(patientId: Long? = null, onBack: () -> Unit) {
    val repository = remember { ServiceLocator.repositories.labRepository }
    val users = remember { ServiceLocator.repositories.userRepository }
    val sessionManager = remember { SessionManager(ServiceLocator.app) }
    val tests by repository.observeTests().collectAsState(initial = emptyList())
    val orders by repository.observeAllOrders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editingId by remember { mutableStateOf(0L) }
    var code by remember { mutableStateOf("") }
    var nameAr by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var sample by remember { mutableStateOf("serum") }
    var unit by remember { mutableStateOf("") }
    var testIds by remember { mutableStateOf("") }
    var visitId by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedOrder by remember { mutableStateOf<Long?>(null) }
    var workItems by remember { mutableStateOf<List<LabWorkItem>>(emptyList()) }
    var selectedItemId by remember { mutableStateOf<Long?>(null) }
    var results by remember { mutableStateOf<List<LabResultEntity>>(emptyList()) }
    var numericValue by remember { mutableStateOf("") }
    var textValue by remember { mutableStateOf("") }
    var qualitativeValue by remember { mutableStateOf("") }
    var ageMonths by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("") }
    var currentUserId by remember { mutableStateOf<Long?>(null) }
    var canView by remember { mutableStateOf(false) }
    var canCreate by remember { mutableStateOf(false) }
    var canReview by remember { mutableStateOf(false) }

    suspend fun refreshPermissions() {
        val userId = sessionManager.getSession().second?.takeIf { it > 0L }
        currentUserId = userId
        canView = userId != null && users.hasPermission(userId, "lab.view")
        canCreate = userId != null && users.hasPermission(userId, "lab.create")
        canReview = userId != null && users.hasPermission(userId, "lab.review")
    }
    suspend fun refreshOrder(orderId: Long) {
        val loaded = repository.getOrderItems(orderId)
        workItems = loaded.mapNotNull { item -> repository.getTestById(item.testId)?.let { LabWorkItem(item, it) } }
        results = loaded.flatMap { repository.getResultsForOrderItem(it.id) }
    }

    LaunchedEffect(Unit) {
        refreshPermissions()
        if (canView) repository.ensureDefaultTests()
    }

    MedicalScaffold(title = "المختبر والطلبات", onBack = onBack) {
        if (!canView) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("لا توجد جلسة مستخدم صالحة أو لا تملك صلاحية عرض المختبر.")
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text("كتالوج الفحوصات", style = MaterialTheme.typography.titleMedium)
                    if (canCreate) {
                        OutlinedTextField(code, { code = it }, label = { Text("رمز الفحص") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(nameAr, { nameAr = it }, label = { Text("اسم الفحص بالعربية") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(nameEn, { nameEn = it }, label = { Text("اسم الفحص بالإنجليزية") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(sample, { sample = it }, label = { Text("نوع العينة") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(unit, { unit = it }, label = { Text("الوحدة") }, modifier = Modifier.fillMaxWidth())
                        PrimaryButton(text = if (editingId == 0L) "إضافة الفحص" else "حفظ تعديل الفحص", onClick = {
                            scope.launch {
                                runCatching { repository.saveTest(LabTestEntity(id=editingId, code=code.trim(), nameAr=nameAr.trim(), nameEn=nameEn.trim(), sampleType=sample.trim(), unit=unit.trim())) }
                                    .onSuccess { message = "تم حفظ الفحص"; editingId=0; code=""; nameAr=""; nameEn=""; unit="" }
                                    .onFailure { message = "تعذر الحفظ: ${it.message}" }
                            }
                        }, enabled = code.isNotBlank() && nameAr.isNotBlank() && nameEn.isNotBlank())
                    }
                    message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
                items(tests, key = { "test-${it.id}" }) { test ->
                    Card(Modifier.fillMaxWidth().clickable { editingId=test.id; code=test.code; nameAr=test.nameAr; nameEn=test.nameEn; sample=test.sampleType.orEmpty(); unit=test.unit.orEmpty() }) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${test.nameAr} / ${test.nameEn}")
                            Text("${test.code} • ${test.resultDisplayMode} • ${test.unit.orEmpty()}")
                        }
                    }
                }
                if (patientId != null && patientId > 0L && canCreate) item {
                    Text("إنشاء طلب للمريض رقم $patientId", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(visitId, { visitId=it }, label = { Text("رقم الزيارة المرتبطة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(testIds, { testIds=it }, label = { Text("معرّفات الفحوصات مفصولة بفواصل") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("إنشاء طلب المختبر", onClick = {
                        scope.launch {
                            val actor = currentUserId
                            runCatching {
                                require(actor != null && users.hasPermission(actor, "lab.create")) { "صلاحية إنشاء طلب المختبر غير متاحة" }
                                repository.createOrder(patientId, visitId.toLongOrNull(), actor, testIds.split(',').mapNotNull { it.trim().toLongOrNull() }.distinct(), "طلب من ملف المريض")
                            }.onSuccess { message="تم إنشاء طلب المختبر رقم $it"; testIds="" }
                                .onFailure { message="تعذر إنشاء الطلب: ${it.message}" }
                        }
                    }, enabled = testIds.split(',').any { it.trim().toLongOrNull() != null })
                }
                item { Text("طلبات المختبر", style = MaterialTheme.typography.titleMedium) }
                items(orders, key = { "order-${it.id}" }) { order ->
                    Card(Modifier.fillMaxWidth().clickable {
                        selectedOrder = order.id
                        scope.launch { runCatching { refreshOrder(order.id) }.onFailure { message=it.message } }
                    }) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${order.orderNumber} • مريض ${order.patientId} • زيارة ${order.visitId ?: "—"}")
                            Text("الحالة: ${order.status}")
                            val next = when (order.status) { "requested" -> "received"; "received" -> "in_progress"; "in_progress" -> "completed"; "completed" -> "reviewed"; else -> null }
                            if (next != null && order.status != "in_progress") {
                                Text("تغيير الحالة إلى $next", color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { scope.launch {
                                        runCatching {
                                            val actor = currentUserId
                                            require(actor != null && users.hasPermission(actor, if (next == "reviewed") "lab.review" else "lab.create")) { "الصلاحية غير متاحة" }
                                            repository.transitionOrder(order.id, next, actor)
                                            refreshOrder(order.id)
                                        }.onFailure { message=it.message }
                                    } })
                            }
                        }
                    }
                }
                if (selectedOrder != null) {
                    item { Text("عناصر الطلب وإدخال النتائج", style = MaterialTheme.typography.titleMedium) }
                    items(workItems, key = { "item-${it.item.id}" }) { work ->
                        Card(Modifier.fillMaxWidth().clickable {
                            selectedItemId = work.item.id
                            numericValue = ""; textValue = ""; qualitativeValue = ""
                        }) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${work.test.nameAr} / ${work.test.nameEn}")
                                Text("orderItemId=${work.item.id} • النمط: ${work.test.resultDisplayMode} • الحالة: ${work.item.status}")
                            }
                        }
                    }
                    val selected = workItems.firstOrNull { it.item.id == selectedItemId }
                    if (selected != null && canCreate) item {
                        Text("تسجيل نتيجة: ${selected.test.nameAr}", style = MaterialTheme.typography.titleSmall)
                        when (selected.test.resultDisplayMode) {
                            "numeric" -> OutlinedTextField(numericValue, { numericValue=it }, label = { Text("القيمة الرقمية") }, modifier = Modifier.fillMaxWidth())
                            "text" -> OutlinedTextField(textValue, { textValue=it }, label = { Text("النتيجة النصية") }, modifier = Modifier.fillMaxWidth())
                            "qualitative" -> OutlinedTextField(qualitativeValue, { qualitativeValue=it }, label = { Text("النتيجة النوعية (مثل موجب/سالب)") }, modifier = Modifier.fillMaxWidth())
                            else -> Text("نمط عرض غير مدعوم")
                        }
                        OutlinedTextField(ageMonths, { ageMonths=it }, label = { Text("عمر المريض بالأشهر") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(gender, { gender=it }, label = { Text("الجنس كما هو مسجل (اختياري)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(method, { method=it }, label = { Text("طريقة الفحص (اختياري)") }, modifier = Modifier.fillMaxWidth())
                        PrimaryButton("حفظ النتيجة", onClick = {
                            scope.launch {
                                runCatching {
                                    val actor = sessionManager.getSession().second?.takeIf { it > 0L }
                                    require(actor != null && users.hasPermission(actor, "lab.create")) { "لا تملك صلاحية إدخال النتائج" }
                                    val result = LabResultEntity(
                                        orderItemId=selected.item.id, testId=selected.test.id,
                                        numericValue=numericValue.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull(),
                                        textValue=textValue.takeIf { it.isNotBlank() },
                                        qualitativeValue=qualitativeValue.takeIf { it.isNotBlank() },
                                        enteredBy=actor
                                    )
                                    repository.recordResult(result, ageMonths.toIntOrNull() ?: throw IllegalArgumentException("أدخل العمر بالأشهر"), gender.trim().ifBlank { null }, method.trim().ifBlank { null })
                                    refreshOrder(selectedOrder!!)
                                    message="تم حفظ النتيجة وتسجيلها في سجل التدقيق"
                                }.onFailure { message="تعذر حفظ النتيجة: ${it.message}" }
                            }
                        }, enabled = ageMonths.toIntOrNull()?.let { it >= 0 } == true &&
                            when (selected.test.resultDisplayMode) {
                                "numeric" -> numericValue.toDoubleOrNull()?.isFinite() == true
                                "text" -> textValue.isNotBlank()
                                "qualitative" -> qualitativeValue.isNotBlank()
                                else -> false
                            })
                    }
                    if (results.isNotEmpty()) item { Text("النتائج المسجلة واعتمادها", style = MaterialTheme.typography.titleMedium) }
                    items(results, key = { "result-${it.id}" }) { result ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(result.numericValue?.toString() ?: result.textValue ?: result.qualitativeValue.orEmpty())
                                Text(if (result.isReviewed) "معتمدة" else "بانتظار الاعتماد")
                                if (!result.isReviewed && canReview) {
                                    PrimaryButton("اعتماد النتيجة", onClick = {
                                        scope.launch {
                                            runCatching {
                                                val reviewer = sessionManager.getSession().second?.takeIf { it > 0L }
                                                require(reviewer != null && users.hasPermission(reviewer, "lab.review")) { "لا تملك صلاحية اعتماد النتائج" }
                                                require(repository.markResultReviewed(result.id, reviewer)) { "تعذر اعتماد النتيجة أو سبق اعتمادها" }
                                                refreshOrder(selectedOrder!!)
                                                message="تم اعتماد النتيجة وتسجيل المراجع"
                                            }.onFailure { message="تعذر الاعتماد: ${it.message}" }
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}
KOTLIN
grep -q 'repository.recordResult(result' "$TARGET"
grep -q 'repository.markResultReviewed(result.id, reviewer)' "$TARGET"
grep -q 'SessionManager(ServiceLocator.app)' "$TARGET"
grep -q 'users.hasPermission(actor, "lab.create")' "$TARGET"
grep -q 'users.hasPermission(reviewer, "lab.review")' "$TARGET"
grep -q 'orderItemId=selected.item.id' "$TARGET"
echo "LAB_MANAGEMENT_SESSION_PERMISSION_RESULT_FLOW=PASS"
