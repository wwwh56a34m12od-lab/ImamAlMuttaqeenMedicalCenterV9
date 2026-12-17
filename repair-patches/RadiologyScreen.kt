package com.imam.muttaqeen.v9.feature.radiology

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import android.graphics.BitmapFactory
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
import com.imam.muttaqeen.v9.core.common.DateUtils
import com.imam.muttaqeen.v9.core.designsystem.EmptyState
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.SectionHeader
import com.imam.muttaqeen.v9.data.local.entity.RadiologyReportEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyImageEntity
import com.imam.muttaqeen.v9.core.printing.PrintHelper
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Offline radiology workflow with private image attachments and A4 report printing. */
@Composable
fun RadiologyScreen(onBack: () -> Unit, initialPatientId: Long? = null) {
    val context = LocalContext.current
    val repository = ServiceLocator.repositories.radiologyRepository
    val patientRepository = ServiceLocator.repositories.patientRepository
    val patients by patientRepository.observeAllPatients().collectAsState(initial = emptyList())
    val allOrders by repository.observeAllOrders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var patientId by remember(initialPatientId) { mutableStateOf(initialPatientId) }
    var examType by remember { mutableStateOf("سونار") }
    var bodyPart by remember { mutableStateOf("") }
    var orderNotes by remember { mutableStateOf("") }
    var selectedOrderId by remember { mutableStateOf<Long?>(null) }
    var report by remember { mutableStateOf<RadiologyReportEntity?>(null) }
    var images by remember { mutableStateOf<List<RadiologyImageEntity>>(emptyList()) }
    var reportLoaded by remember { mutableStateOf(false) }
    var reportLoadFailed by remember { mutableStateOf(false) }
    var findings by remember { mutableStateOf("") }
    var impression by remember { mutableStateOf("") }
    var conclusion by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val selectedPatient = patients.firstOrNull { it.id == patientId }
    val visibleOrders = if (patientId == null) allOrders else allOrders.filter { it.patientId == patientId }
    val selectedOrder = visibleOrders.firstOrNull { it.id == selectedOrderId }

    LaunchedEffect(selectedOrderId) {
        val id = selectedOrderId
        if (id == null) {
            report = null
            reportLoaded = false
            reportLoadFailed = false
            findings = ""
            impression = ""
            conclusion = ""
        } else {
            reportLoaded = false
            reportLoadFailed = false
            runCatching { repository.getReport(id) }
                .onSuccess { existing ->
                    report = existing
                    findings = existing?.findings.orEmpty()
                    impression = existing?.impression.orEmpty()
                    conclusion = existing?.conclusion.orEmpty()
                }
                .onFailure {
                    reportLoadFailed = true
                    message = "تعذر تحميل تقرير هذا الطلب: ${it.message ?: "خطأ غير معروف"}"
                }
            reportLoaded = true
        }
    }

    LaunchedEffect(report?.id) {
        val reportId = report?.id
        images = if (reportId == null) emptyList() else runCatching {
            repository.getImages(reportId)
        }.getOrElse {
            message = "تعذر تحميل صور التقرير: " + (it.message ?: "خطأ غير معروف")
            emptyList()
        }
    }


    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val tempFile = pendingCameraFile
        pendingCameraFile = null
        val reportId = report?.id
        if (captured && tempFile != null && reportId != null) {
            scope.launch {
                busy = true
                runCatching {
                    withContext(Dispatchers.IO) {
                        require(tempFile.isFile && tempFile.length() > 0L) { "ملف الكاميرا فارغ" }
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
                        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "الصورة الملتقطة تالفة" }
                        val directory = File(context.filesDir, "radiology").apply { mkdirs() }
                        check(directory.isDirectory) { "تعذر إنشاء مجلد صور الأشعة" }
                        val destination = File(directory, "report_" + reportId + "_" + UUID.randomUUID() + ".jpg")
                        try {
                            tempFile.inputStream().use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
                            val verify = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(destination.absolutePath, verify)
                            require(destination.length() > 0L && verify.outWidth > 0 && verify.outHeight > 0) { "فشل التحقق من الصورة المحفوظة" }
                            repository.addImage(RadiologyImageEntity(reportId = reportId, uri = android.net.Uri.fromFile(destination).toString(), filePath = destination.absolutePath, mimeType = "image/jpeg"))
                            repository.getImages(reportId)
                        } catch (failure: Throwable) {
                            destination.delete()
                            throw failure
                        } finally {
                            tempFile.delete()
                        }
                    }
                }.onSuccess { images = it; message = "تم التقاط الصورة وحفظها داخل التطبيق" }
                    .onFailure { tempFile?.delete(); message = "تعذر حفظ صورة الكاميرا: " + (it.message ?: "خطأ غير معروف") }
                busy = false
            }
        } else {
            tempFile?.delete()
            if (!captured) message = "تم إلغاء التصوير"
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { selectedUri ->
        val reportId = report?.id
        if (selectedUri != null && reportId != null) {
            scope.launch {
                busy = true
                runCatching {
                    withContext(Dispatchers.IO) {
                    val directory = File(context.filesDir, "radiology").apply { mkdirs() }
                    check(directory.isDirectory) { "تعذر إنشاء مجلد صور الأشعة" }
                    val mime = context.contentResolver.getType(selectedUri)
                        ?: error("تعذر تحديد نوع الصورة")
                    require(mime.startsWith("image/")) { "الملف المحدد ليس صورة مدعومة" }
                    val extension = mime.substringAfter('/').takeIf {
                        it.matches(Regex("[A-Za-z0-9]+"))
                    } ?: "img"
                    val destination = File(directory, "report_" + reportId + "_" + UUID.randomUUID() + "." + extension)
                    try {
                        val input = context.contentResolver.openInputStream(selectedUri)
                            ?: error("تعذر قراءة الصورة المحددة")
                        input.use { source ->
                            destination.outputStream().use { sink -> source.copyTo(sink) }
                        }
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(destination.absolutePath, bounds)
                        require(destination.length() > 0L && bounds.outWidth > 0 && bounds.outHeight > 0) {
                            "الملف المحدد ليس صورة سليمة أو أنه تالف"
                        }
                        repository.addImage(
                            RadiologyImageEntity(
                                reportId = reportId,
                                uri = android.net.Uri.fromFile(destination).toString(),
                                filePath = destination.absolutePath,
                                mimeType = mime,
                            ),
                        )
                        repository.getImages(reportId)
                    } catch (failure: Throwable) {
                        destination.delete()
                        throw failure
                    }
                    }
                }.onSuccess {
                    images = it
                    message = "تم إرفاق الصورة وحفظ نسخة داخل بيانات التطبيق"
                }.onFailure {
                    message = "تعذر إرفاق الصورة: " + (it.message ?: "خطأ غير معروف")
                }
                busy = false
            }
        }
    }

    MedicalScaffold(title = "الأشعة والسونار", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (patientId == null) {
                SectionHeader("اختيار المريض")
                if (patients.isEmpty()) {
                    EmptyState("لا توجد ملفات مرضى. أضف مريضاً أولاً.")
                } else {
                    patients.forEach { patient ->
                        Card(Modifier.fillMaxWidth().clickable {
                            patientId = patient.id
                            selectedOrderId = null
                            message = null
                        }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(patient.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(patient.fileNumber, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else if (selectedPatient == null) {
                EmptyState("ملف المريض غير موجود.")
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(selectedPatient.fullName, style = MaterialTheme.typography.titleMedium)
                        Text(selectedPatient.fileNumber, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { patientId = null; selectedOrderId = null }) { Text("تغيير المريض") }
                }
                SectionHeader("إنشاء طلب أشعة")
                Text("نوع الفحص")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(listOf("سونار", "أشعة سينية", "CT"), listOf("MRI", "دوبلر")).forEach { rowOptions ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            rowOptions.forEach { option ->
                                Button(onClick = { examType = option }, modifier = Modifier.weight(1f)) {
                                    Text(if (examType == option) "✓ $option" else option)
                                }
                            }
                            if (rowOptions.size == 2) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                OutlinedTextField(
                    value = bodyPart,
                    onValueChange = { bodyPart = it },
                    label = { Text("العضو أو المنطقة المطلوب فحصها") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = orderNotes,
                    onValueChange = { orderNotes = it },
                    label = { Text("سبب الفحص / ملاحظات") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                Button(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val id = patientId ?: return@Button
                        busy = true
                        scope.launch {
                            runCatching {
                                repository.createOrder(
                                    patientId = id,
                                    visitId = null,
                                    requestedBy = null,
                                    examinationType = examType,
                                    bodyPart = bodyPart.trim().ifBlank { null },
                                    notes = orderNotes.trim().ifBlank { null },
                                )
                            }.onSuccess { orderId ->
                                message = "تم حفظ طلب الأشعة رقم $orderId"
                                bodyPart = ""
                                orderNotes = ""
                                selectedOrderId = orderId
                            }.onFailure { message = "فشل حفظ الطلب: ${it.message ?: "خطأ غير معروف"}" }
                            busy = false
                        }
                    },
                ) { Text(if (busy) "جارٍ الحفظ..." else "حفظ طلب الأشعة") }

                message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                SectionHeader("طلبات الأشعة السابقة")
                if (visibleOrders.isEmpty()) {
                    Text("لا توجد طلبات أشعة لهذا المريض.", style = MaterialTheme.typography.bodySmall)
                } else {
                    visibleOrders.forEach { order ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { selectedOrderId = order.id }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(order.orderNumber, style = MaterialTheme.typography.titleSmall)
                                Text("${DateUtils.formatDate(order.requestedAt)} • ${order.status}", style = MaterialTheme.typography.bodySmall)
                                order.notes?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }

                selectedOrder?.let { order ->
                    SectionHeader("تقرير الفحص — ${order.orderNumber}")
                    when {
                        !reportLoaded -> Text("جارٍ تحميل التقرير...")
                        reportLoadFailed -> Text("تعذر التأكد من وجود تقرير محفوظ؛ تم إيقاف الحفظ لتجنب إنشاء تقرير مكرر.")
                        report != null -> {
                            Text("النتائج: ${report?.findings.orEmpty()}")
                            Text("الانطباع: ${report?.impression.orEmpty()}")
                            Text("الخلاصة: ${report?.conclusion.orEmpty()}")
                            Text("يوجد تقرير محفوظ لهذا الطلب.")
                            SectionHeader("صور الأشعة المرفقة")
                            if (images.isEmpty()) {
                                Text("لا توجد صور مرفقة حتى الآن.")
                            } else {
                                images.forEachIndexed { index, image ->
                                    Text("الصورة " + (index + 1) + ": " + (image.filePath?.substringAfterLast('/') ?: image.uri))
                                }
                            }
                            Button(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { imagePicker.launch("image/*") },
                            ) { Text("إرفاق صورة من الهاتف") }
                            Button(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    runCatching {
                                        val tempDir = File(context.cacheDir, "radiology-camera").apply { mkdirs() }
                                        check(tempDir.isDirectory) { "تعذر إنشاء ملف التصوير المؤقت" }
                                        val staleBefore = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                                        tempDir.listFiles()?.filter { it.isFile && it.lastModified() < staleBefore }?.forEach { it.delete() }
                                        val temp = File.createTempFile("radiology_", ".jpg", tempDir)
                                        val contentUri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", temp)
                                        pendingCameraFile = temp
                                        cameraLauncher.launch(contentUri)
                                    }.onFailure {
                                        pendingCameraFile?.delete()
                                        pendingCameraFile = null
                                        message = "تعذر بدء الكاميرا: " + (it.message ?: "خطأ غير معروف")
                                    }
                                },
                            ) { Text("التقاط صورة بالكاميرا") }
                            Button(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    fun escapeHtml(value: String): String = value
                                        .replace("&", "&amp;")
                                        .replace("<", "&lt;")
                                        .replace(">", "&gt;")
                                    val body = buildString {
                                        append("<h2>تقرير الأشعة والسونار</h2>")
                                        append("<p><b>رقم الطلب:</b> " + escapeHtml(order.orderNumber) + "</p>")
                                        append("<div class='section-title'>النتائج</div><p>" + escapeHtml(report?.findings.orEmpty()) + "</p>")
                                        append("<div class='section-title'>الانطباع الطبي</div><p>" + escapeHtml(report?.impression.orEmpty()) + "</p>")
                                        append("<div class='section-title'>الخلاصة</div><p>" + escapeHtml(report?.conclusion.orEmpty()) + "</p>")
                                        if (images.isNotEmpty()) {
                                            append("<div class='section-title'>الصور المرفقة</div>")
                                            images.forEach { image ->
                                                val imagePath = image.filePath
                                                if (!imagePath.isNullOrBlank() && File(imagePath).isFile) {
                                                    append("<div style='page-break-inside:avoid;margin:8px 0'><img src=\"file://" + escapeHtml(imagePath) + "\" style='max-width:100%;max-height:650px;object-fit:contain'/></div>")
                                                }
                                            }
                                        }
                                    }
                                    PrintHelper.printHtml(
                                        context,
                                        "تقرير الأشعة " + order.orderNumber,
                                        PrintHelper.letterheadHtml("", body),
                                    )
                                },
                            ) { Text("طباعة التقرير والصور") }
                        }
                        else -> {
                            OutlinedTextField(
                                value = findings,
                                onValueChange = { findings = it },
                                label = { Text("النتائج / الوصف") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                            )
                            OutlinedTextField(
                                value = impression,
                                onValueChange = { impression = it },
                                label = { Text("الانطباع الطبي") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                            )
                            OutlinedTextField(
                                value = conclusion,
                                onValueChange = { conclusion = it },
                                label = { Text("الخلاصة") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                            )
                            Button(
                                enabled = !busy && (findings.isNotBlank() || impression.isNotBlank() || conclusion.isNotBlank()),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    busy = true
                                    scope.launch {
                                        runCatching {
                                            val item = RadiologyReportEntity(
                                                orderId = order.id,
                                                findings = findings.trim().ifBlank { null },
                                                impression = impression.trim().ifBlank { null },
                                                conclusion = conclusion.trim().ifBlank { null },
                                                reportedAt = System.currentTimeMillis(),
                                            )
                                            val newId = repository.saveReport(item)
                                            item.copy(id = newId)
                                        }.onSuccess {
                                            report = it
                                            message = "تم حفظ تقرير الأشعة"
                                        }.onFailure { message = "فشل حفظ التقرير: ${it.message ?: "خطأ غير معروف"}" }
                                        busy = false
                                    }
                                },
                            ) { Text("حفظ التقرير") }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
