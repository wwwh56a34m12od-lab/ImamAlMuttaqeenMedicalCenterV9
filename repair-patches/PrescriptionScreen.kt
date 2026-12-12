package com.imam.muttaqeen.v9.feature.pharmacy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.*
import com.imam.muttaqeen.v9.core.printing.PrintHelper
import com.imam.muttaqeen.v9.data.local.entity.PrintJobEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionItemEntity
import kotlinx.coroutines.launch

@Composable
fun PrescriptionScreen(patientId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val repositories = ServiceLocator.repositories
    val pharmacy = repositories.pharmacyRepository
    val medicines by pharmacy.observeMedicines().collectAsState(initial = emptyList())
    val prescriptions by pharmacy.observePrescriptions(patientId).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var patientName by remember { mutableStateOf("") }
    var patientFileNumber by remember { mutableStateOf("") }
    var selectedMedicineId by remember { mutableStateOf<Long?>(null) }
    var selectedPrescriptionId by remember { mutableStateOf<Long?>(null) }
    var selectedItems by remember { mutableStateOf(emptyList<PrescriptionItemEntity>()) }
    var dispensedByItem by remember { mutableStateOf<Map<Long, Double>>(emptyMap()) }
    var draftItems by remember { mutableStateOf(emptyList<PrescriptionItemEntity>()) }
    var dosage by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(patientId) {
        repositories.patientRepository.getPatientById(patientId)?.let { patient ->
            patientName = patient.fullName
            patientFileNumber = patient.fileNumber
        }
    }
    LaunchedEffect(selectedPrescriptionId) {
        val id = selectedPrescriptionId
        if (id == null) {
            selectedItems = emptyList()
            dispensedByItem = emptyMap()
        } else {
            val items = pharmacy.getPrescriptionItems(id)
            selectedItems = items
            dispensedByItem = items.associate { it.id to pharmacy.getDispensedQuantity(it.id) }
        }
    }

    MedicalScaffold(title="الوصفات والصرف", onBack=onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Text("المريض: $patientName — رقم الملف: $patientId", style=MaterialTheme.typography.titleMedium)
            Text("إنشاء وصفة جديدة", style=MaterialTheme.typography.titleLarge)
            Text("اختر الدواء", style=MaterialTheme.typography.titleSmall)
            medicines.forEach { med ->
                MedicalCard(
                    title="${med.nameAr} — ${med.nameEn}",
                    subtitle=listOfNotNull(med.strength, med.dosageForm).joinToString(" • "),
                    onClick={ selectedMedicineId=med.id; message=null },
                )
            }
            Text(medicines.firstOrNull { it.id == selectedMedicineId }?.nameAr ?: "لم يتم اختيار دواء")
            LabeledTextField(dosage, { dosage=it }, "الجرعة")
            LabeledTextField(frequency, { frequency=it }, "عدد المرات / التكرار")
            LabeledTextField(duration, { duration=it }, "المدة")
            LabeledTextField(instructions, { instructions=it }, "تعليمات للمريض", singleLine=false)
            LabeledTextField(quantity, { quantity=it }, "الكمية المطلوبة")
            PrimaryButton(
                text="إضافة الدواء إلى مسودة الوصفة",
                enabled=selectedMedicineId != null && (quantity.toDoubleOrNull() ?: 0.0) > 0.0 &&
                    draftItems.none { it.medicineId == selectedMedicineId },
                onClick={
                    val medId = selectedMedicineId ?: return@PrimaryButton
                    draftItems = draftItems + PrescriptionItemEntity(
                        prescriptionId=0L, medicineId=medId, dosage=dosage.ifBlank { null },
                        frequency=frequency.ifBlank { null }, duration=duration.ifBlank { null },
                        instructions=instructions.ifBlank { null }, quantity=quantity.toDouble(),
                    )
                    selectedMedicineId=null; dosage=""; frequency=""; duration=""; instructions=""; quantity="1"
                },
            )
            draftItems.forEach { item ->
                val med = medicines.firstOrNull { it.id == item.medicineId }
                Text("• ${med?.nameAr ?: item.medicineId} — كمية ${item.quantity} — ${item.dosage.orEmpty()} ${item.frequency.orEmpty()}")
            }
            LabeledTextField(notes, { notes=it }, "ملاحظات الوصفة", singleLine=false)
            PrimaryButton(
                text=if (busy) "جارٍ الحفظ..." else "حفظ الوصفة للمريض",
                enabled=!busy && draftItems.isNotEmpty(),
                onClick={
                    busy=true
                    scope.launch {
                        runCatching { pharmacy.createPrescription(patientId, null, null, draftItems, notes.ifBlank { null }) }
                            .onSuccess { id ->
                                draftItems=emptyList(); notes=""; message="تم حفظ الوصفة رقم $id وربطها بملف المريض."
                            }
                            .onFailure { message="تعذر حفظ الوصفة: ${it.message ?: "راجع البيانات"}" }
                        busy=false
                    }
                },
            )
            Text("الوصفات السابقة", style=MaterialTheme.typography.titleLarge)
            if (prescriptions.isEmpty()) Text("لا توجد وصفات سابقة لهذا المريض.")
            prescriptions.forEach { prescription ->
                MedicalCard(
                    title="وصفة رقم ${prescription.id}",
                    subtitle="الحالة: ${prescription.status} — ${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(prescription.prescribedAt))}",
                    onClick={ selectedPrescriptionId=prescription.id; message=null },
                )
            }
            selectedPrescriptionId?.let { id ->
                Text("تفاصيل الوصفة رقم $id", style=MaterialTheme.typography.titleMedium)
                val selectedPrescription = prescriptions.firstOrNull { it.id == id }
                PrimaryButton(
                    text = "طباعة الوصفة",
                    enabled = selectedItems.isNotEmpty(),
                    onClick = {
                        fun escapeHtml(value: String): String = value
                            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                        val rows = selectedItems.joinToString("") { item ->
                            val med = medicines.firstOrNull { it.id == item.medicineId }
                            "<p><b>${escapeHtml(med?.nameAr ?: "دواء #${item.medicineId}")}</b>" +
                                " — ${escapeHtml(med?.nameEn.orEmpty())}" +
                                "<br>الجرعة: ${escapeHtml(item.dosage.orEmpty())}" +
                                " | التكرار: ${escapeHtml(item.frequency.orEmpty())}" +
                                " | المدة: ${escapeHtml(item.duration.orEmpty())}" +
                                "<br>الكمية: ${item.quantity}" +
                                "<br>التعليمات: ${escapeHtml(item.instructions.orEmpty())}</p>"
                        }
                        val date = selectedPrescription?.prescribedAt?.let {
                            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(it))
                        }.orEmpty()
                        val body = "<h2>وصفة طبية</h2>" +
                            "<p>اسم المريض: ${escapeHtml(patientName)}</p>" +
                            "<p>رقم الملف: ${escapeHtml(patientFileNumber)} | رقم الوصفة: $id | التاريخ: $date</p>" +
                            rows +
                            "<p>ملاحظات: ${escapeHtml(selectedPrescription?.notes.orEmpty())}</p>" +
                            "<p>توقيع الطبيب: ____________________</p>"
                        val phone = context.getString(com.imam.muttaqeen.v9.R.string.center_phone)
                        PrintHelper.printHtml(context, "وصفة طبية - $patientName", PrintHelper.letterheadHtml(phone, body))
                        scope.launch {
                            runCatching { repositories.printRepository.recordJob(PrintJobEntity(recordType = "prescription", recordId = id)) }
                                .onSuccess { message = "تم إرسال الوصفة إلى خدمة الطباعة وتسجيل عملية الطباعة." }
                                .onFailure { message = "أُرسلت الوصفة للطباعة، لكن تعذر تسجيل سجل الطباعة: ${it.message ?: "خطأ"}" }
                        }
                    },
                )
                selectedItems.forEach { item ->
                    val med = medicines.firstOrNull { it.id == item.medicineId }
                    val dispensed = dispensedByItem[item.id] ?: 0.0
                    val remaining = (item.quantity - dispensed).coerceAtLeast(0.0)
                    Text("${med?.nameAr ?: "دواء #${item.medicineId}"} — المطلوب ${item.quantity} — المصروف $dispensed — المتبقي $remaining")
                    if (remaining > 0.000001) {
                        PrimaryButton(
                            text="صرف المتبقي من الدفعات الصالحة (الأقرب انتهاءً أولاً)",
                            enabled=!busy,
                            onClick={
                                busy=true
                                scope.launch {
                                    val ok = runCatching { pharmacy.dispensePrescriptionItemFromValidBatches(item.id) }.getOrDefault(false)
                                    if (ok) {
                                        dispensedByItem = dispensedByItem + (item.id to pharmacy.getDispensedQuantity(item.id))
                                        message="تم صرف الدواء من الدفعات الصالحة وتحديث الرصيد وسجل الصرف."
                                    } else {
                                        message="لم يتم الصرف: تحقق من الرصيد والدفعات الصالحة وتاريخ الانتهاء والكمية المتبقية."
                                    }
                                    busy=false
                                }
                            },
                        )
                    }
                }
            }
            message?.let { Text(it, color=MaterialTheme.colorScheme.primary) }
            Text("تسجل الوصفة على ملف المريض. ربط الوصفة بمعرّف زيارة محدد وإضافة طباعة الوصفة يحتاجان مرحلة ربط لاحقة.", style=MaterialTheme.typography.bodySmall)
        }
    }
}
