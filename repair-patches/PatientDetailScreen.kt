package com.imam.muttaqeen.v9.feature.patients

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.PregnantWoman
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.common.DateUtils
import com.imam.muttaqeen.v9.core.designsystem.MedicalCard
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.SectionHeader
import com.imam.muttaqeen.v9.data.local.entity.PatientEntity

@Composable
fun PatientDetailScreen(
    patientId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onNavigate: (String) -> Unit,
) {
    var patient by remember(patientId) { mutableStateOf<PatientEntity?>(null) }
    LaunchedEffect(patientId) {
        patient = ServiceLocator.repositories.patientRepository.getPatientById(patientId)
    }

    MedicalScaffold(
        title = "الملف الطبي",
        onBack = onBack,
        actions = {
            androidx.compose.material3.IconButton(onClick = { onEdit(patientId) }) {
                androidx.compose.material3.Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = androidx.compose.ui.graphics.Color.White)
            }
        },
    ) {
        patient?.let { p ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(p.fullName, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text("رقم الملف: ${p.fileNumber}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("الجنس: ${if (p.gender == "female") "أنثى" else "ذكر"}")
                        p.dateOfBirth?.let { Text("تاريخ الميلاد: ${DateUtils.formatDate(it)} (${DateUtils.formatAge(it)})") }
                        p.phone?.let { Text("الهاتف: $it") }
                        p.guardianName?.let { Text("ولي الأمر: $it") }
                        p.notes?.let { Text("ملاحظات: $it") }
                    }
                }

                Spacer(Modifier.height(16.dp))
                SectionHeader("الخدمات الطبية")
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MedicalCard("الزيارات", "تسجيل وعرض الزيارات", Icons.Default.Assignment) {
                        onNavigate("visits/$patientId")
                    }
                    MedicalCard("التشخيص والترجمة", "كتابة التشخيص مع الترجمة", Icons.Default.Description) {
                        onNavigate("visits/$patientId")
                    }
                    MedicalCard("المختبر", "طلبات الفحوص", Icons.Default.Science) {
                        onNavigate("laboratory?patientId=$patientId")
                    }
                    MedicalCard("الأشعة والسونار", "طلبات الفحوص الإشعاعية", Icons.Default.LocalHospital) {
                        onNavigate("radiology_order?patientId=$patientId")
                    }
                    MedicalCard("الصيدلية", "وصفات طبية", Icons.Default.LocalPharmacy) {
                        onNavigate("prescription?patientId=$patientId")
                    }
                    MedicalCard("الأمومة والولادة", "سجلات الحمل والولادة", Icons.Default.PregnantWoman) {
                        onNavigate("maternity/$patientId")
                    }
                    MedicalCard("التطعيمات", "سجل التطعيمات والنمو", Icons.Default.Assignment) {
                        onNavigate("vaccines/$patientId")
                    }
                    MedicalCard("التغذية والإرشاد", "التقييم التغذوي والخطط وجلسات الإرشاد", Icons.Default.Assignment) {
                        onNavigate("nutrition/$patientId")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
