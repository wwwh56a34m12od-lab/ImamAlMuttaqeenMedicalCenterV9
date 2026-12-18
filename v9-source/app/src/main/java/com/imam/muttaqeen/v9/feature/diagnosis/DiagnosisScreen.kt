package com.imam.muttaqeen.v9.feature.diagnosis

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.LabeledTextField
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.core.designsystem.PrimaryButton
import com.imam.muttaqeen.v9.data.local.entity.DiagnosisEntryEntity
import kotlinx.coroutines.launch

/**
 * Diagnosis entry screen with offline bilingual translation.
 * Suggested translations are never saved as approved without explicit confirmation.
 */
@Composable
fun DiagnosisScreen(
    patientId: Long,
    visitId: Long,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dictionary = ServiceLocator.repositories.medicalDictionaryRepository
    val visitRepository = ServiceLocator.repositories.visitRepository

    var originalText by remember { mutableStateOf("") }
    var originalLanguage by remember { mutableStateOf("ar") }
    var translation by remember { mutableStateOf<String?>(null) }
    var translatedTermId by remember { mutableStateOf<Long?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    MedicalScaffold(title = "التشخيص والترجمة الطبية", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                text = "اكتب التشخيص بالعربية أو الإنجليزية وسيقترح القاموس المصطلح المقابل (يعمل دون إنترنت).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(12.dp))
            LabeledTextField(
                value = originalText,
                onValueChange = { originalText = it; translation = null; translatedTermId = null },
                label = "نص التشخيص",
                singleLine = false,
            )
            Spacer(Modifier.height(8.dp))
            Row {
                listOf("ar" to "عربية", "en" to "English").forEach { (lang, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        RadioButton(
                            selected = originalLanguage == lang,
                            onClick = {
                                originalLanguage = lang
                                translation = null
                                translatedTermId = null
                            },
                        )
                        Text(label)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = "ترجمة",
                onClick = {
                    scope.launch {
                        if (originalText.isBlank()) {
                            message = "أدخل نص التشخيص أولاً"
                            return@launch
                        }
                        val target = if (originalLanguage == "ar") "en" else "ar"
                        val result = dictionary.translate(originalText.trim(), originalLanguage, target)
                        translation = result
                        translatedTermId = if (result != null) dictionary.findExactTerm(originalText.trim()).firstOrNull()?.id else null
                        message = if (result != null) "تم العثور على ترجمة معتمدة" else "لا توجد ترجمة معتمدة مطابقة في القاموس"
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            translation?.let { translated ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("المصطلح المقابل", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(translated, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            PrimaryButton(
                text = "حفظ التشخيص",
                onClick = {
                    scope.launch {
                        if (originalText.isBlank()) {
                            message = "أدخل نص التشخيص"
                            return@launch
                        }
                        val cleanText = originalText.trim()
                        val entry = DiagnosisEntryEntity(
                            patientId = patientId,
                            visitId = visitId,
                            doctorId = null,
                            originalText = cleanText,
                            originalLanguage = originalLanguage,
                            translation = translation,
                            termId = translatedTermId,
                            isApproved = false,
                        )
                        dictionary.saveDiagnosisEntry(entry)
                        visitRepository.addDiagnosis(
                            com.imam.muttaqeen.v9.data.local.entity.DiagnosisEntity(
                                patientId = patientId,
                                visitId = visitId,
                                originalText = cleanText,
                                originalLanguage = originalLanguage,
                                translation = translation,
                                approvedTermId = translatedTermId,
                                isApproved = false,
                            )
                        )
                        message = "تم حفظ التشخيص"
                        originalText = ""
                        translation = null
                        translatedTermId = null
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            message?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
