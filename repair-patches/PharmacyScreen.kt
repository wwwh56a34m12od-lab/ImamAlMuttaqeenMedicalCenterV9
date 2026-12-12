package com.imam.muttaqeen.v9.feature.pharmacy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.*
import com.imam.muttaqeen.v9.data.local.entity.MedicineBatchEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineEntity
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun PharmacyScreen(onBack: () -> Unit) {
    val repo = ServiceLocator.repositories.pharmacyRepository
    val medicines by repo.observeMedicines().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<MedicineEntity?>(null) }
    var code by remember { mutableStateOf("") }
    var ar by remember { mutableStateOf("") }
    var en by remember { mutableStateOf("") }
    var strength by remember { mutableStateOf("") }
    var form by remember { mutableStateOf("") }
    var batchNo by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var batches by remember { mutableStateOf(emptyList<MedicineBatchEntity>()) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(medicines) { if (selected == null && medicines.isNotEmpty()) selected = medicines.first() }
    LaunchedEffect(selected?.id) {
        batches = selected?.let { runCatching { repo.getBatches(it.id) }.getOrDefault(emptyList()) } ?: emptyList()
    }

    MedicalScaffold(title = "الصيدلية والأدوية", onBack = onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("دليل الأدوية", style = MaterialTheme.typography.titleLarge)
            if (medicines.isEmpty()) Text("لا توجد أدوية مسجلة.")
            medicines.forEach { med ->
                MedicalCard(
                    title = "${med.nameAr} — ${med.code}",
                    subtitle = listOfNotNull(med.nameEn, med.strength, med.dosageForm).joinToString(" • "),
                    onClick = { selected = med; message = null },
                )
            }
            Text("إضافة دواء", style = MaterialTheme.typography.titleMedium)
            LabeledTextField(code, { code = it }, "رمز الدواء أو الباركود")
            LabeledTextField(ar, { ar = it }, "اسم الدواء بالعربية")
            LabeledTextField(en, { en = it }, "اسم الدواء بالإنجليزية")
            LabeledTextField(strength, { strength = it }, "التركيز (اختياري)")
            LabeledTextField(form, { form = it }, "الشكل الدوائي (اختياري)")
            PrimaryButton(text = "حفظ الدواء", enabled = !busy && code.isNotBlank() && ar.isNotBlank() && en.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    runCatching { repo.addMedicine(MedicineEntity(code=code.trim(), nameAr=ar.trim(), nameEn=en.trim(), strength=strength.ifBlank { null }, dosageForm=form.ifBlank { null })) }
                        .onSuccess { code=""; ar=""; en=""; strength=""; form=""; message="تم حفظ الدواء." }
                        .onFailure { message="تعذر حفظ الدواء: ${it.message ?: "تحقق من الرمز"}" }
                    busy = false
                }
            })
            selected?.let { med ->
                Text("دفعات الدواء: ${med.nameAr}", style = MaterialTheme.typography.titleMedium)
                val validStock = batches.filter { it.expiryDate == null || it.expiryDate > System.currentTimeMillis() }.sumOf { it.quantity }
                Text("الرصيد الصالح: $validStock")
                batches.forEach { b ->
                    val exp = b.expiryDate?.let { LocalDate.ofEpochDay(it / 86_400_000L).toString() } ?: "بلا تاريخ انتهاء"
                    Text("تشغيلة ${b.batchNumber} | كمية ${b.quantity} | $exp")
                }
                Text("استلام دفعة جديدة", style = MaterialTheme.typography.titleSmall)
                LabeledTextField(batchNo, { batchNo=it }, "رقم التشغيلة")
                LabeledTextField(quantity, { quantity=it }, "الكمية")
                LabeledTextField(expiry, { expiry=it }, "الانتهاء YYYY-MM-DD (اختياري)")
                val expiryValid = expiry.isBlank() || runCatching { LocalDate.parse(expiry) }.isSuccess
                PrimaryButton(text = "استلام الدفعة وتحديث المخزون", enabled = !busy && batchNo.isNotBlank() && (quantity.toDoubleOrNull() ?: 0.0) > 0.0 && expiryValid, onClick = {
                    busy = true
                    scope.launch {
                        runCatching {
                            val expiryMillis = expiry.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
                            repo.addBatch(MedicineBatchEntity(medicineId=med.id, batchNumber=batchNo.trim(), quantity=quantity.toDouble(), expiryDate=expiryMillis))
                        }.onSuccess {
                            batches = repo.getBatches(med.id); batchNo=""; quantity=""; expiry=""; message="تم استلام الدفعة وتحديث رصيد المخزون وسجل الحركة."
                        }.onFailure { message="تعذر استلام الدفعة: ${it.message ?: "راجع البيانات"}" }
                        busy = false
                    }
                })
            }
            message?.let { Text(it, color=MaterialTheme.colorScheme.primary) }
            Text("تنبيه: هذه الوحدة تنفذ تسجيل الأدوية والدفعات. واجهة الوصفات وصرفها للمريض ما زالت تحتاج استكمالاً مستقلاً.", style=MaterialTheme.typography.bodySmall)
        }
    }
}
