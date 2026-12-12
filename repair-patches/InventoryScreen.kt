package com.imam.muttaqeen.v9.feature.inventory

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
import com.imam.muttaqeen.v9.data.local.entity.StockAdjustmentEntity
import kotlinx.coroutines.launch

@Composable
fun InventoryScreen(onBack: () -> Unit) {
    val invRepo = ServiceLocator.repositories.inventoryRepository
    val pharmacyRepo = ServiceLocator.repositories.pharmacyRepository
    val inventory by invRepo.observeInventory().collectAsState(initial = emptyList())
    val medicines by pharmacyRepo.observeMedicines().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var delta by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    MedicalScaffold(title="المخزون والتسويات", onBack=onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Text("الأرصدة", style=MaterialTheme.typography.titleLarge)
            if (inventory.isEmpty()) Text("لا توجد أرصدة. استلم دفعة دواء من شاشة الصيدلية أولاً.")
            inventory.forEach { row ->
                val med = medicines.firstOrNull { it.id == row.medicineId }
                MedicalCard(
                    title=med?.nameAr ?: "دواء #${row.medicineId}",
                    subtitle="الإجمالي ${row.totalQuantity} | المتاح ${row.availableQuantity} | المحجوز ${row.reservedQuantity}",
                    onClick={selectedId=row.medicineId; message=null},
                )
            }
            Text("تسوية نقص أو تلف", style=MaterialTheme.typography.titleMedium)
            Text("اختر صنفاً من الأرصدة. أدخل فرقاً سالباً فقط. الزيادة تسجل باستلام دفعة جديدة من الصيدلية، حتى يبقى رقم التشغيلة وتاريخ الانتهاء محفوظين.", style=MaterialTheme.typography.bodySmall)
            Text(medicines.firstOrNull { it.id == selectedId }?.nameAr ?: "لم يتم تحديد صنف")
            LabeledTextField(delta, { delta=it }, "فرق الكمية السالب")
            LabeledTextField(reason, { reason=it }, "سبب النقص أو التلف")
            LabeledTextField(notes, { notes=it }, "ملاحظات (اختياري)", singleLine=false)
            PrimaryButton(text="تطبيق التسوية وتسجيل الحركة", enabled=!busy && selectedId != null && (delta.toDoubleOrNull() ?: 0.0) < 0.0 && reason.isNotBlank(), onClick = {
                val id = selectedId ?: return@PrimaryButton
                busy=true
                scope.launch {
                    runCatching { invRepo.addAdjustment(StockAdjustmentEntity(medicineId=id, reason=reason.trim(), quantityDelta=delta.toDouble(), notes=notes.ifBlank { null })) }
                        .onSuccess { result ->
                            if (result == null) message="رفضت التسوية: تحقق من الرصيد والدفعات؛ لا يسمح برصيد سالب."
                            else { message="تم خصم الكمية من الدفعات وتحديث الرصيد وتسجيل الحركة رقم $result."; delta=""; reason=""; notes="" }
                        }
                        .onFailure { message="تعذر تنفيذ التسوية: ${it.message ?: "خطأ غير معروف"}" }
                    busy=false
                })
            }
            message?.let { Text(it, color=MaterialTheme.colorScheme.primary) }
        }
    }
}
