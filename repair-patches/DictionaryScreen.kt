package com.imam.muttaqeen.v9.feature.dictionary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold

@Composable
fun DictionaryScreen(onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val terms by ServiceLocator.repositories.medicalDictionaryRepository
        .searchTerms(query.trim())
        .collectAsState(initial = emptyList())

    MedicalScaffold(title = "القاموس الطبي العربي والإنجليزي", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("ابحث بالعربية أو الإنجليزية أو الاختصار") },
                singleLine = true,
            )
            Text("عدد النتائج: ${terms.size}", style = MaterialTheme.typography.labelMedium)
            if (terms.isEmpty()) {
                Text(
                    if (query.isBlank())
                        "لا توجد مصطلحات طبية مدخلة في قاعدة البيانات بعد. لن نعرض ترجمات تخمينية."
                    else "لا توجد نتيجة مطابقة. جرّب كتابة المصطلح بلغة أخرى.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(terms, key = { it.id }) { term ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(term.termAr, style = MaterialTheme.typography.titleMedium)
                                Text(term.termEn, style = MaterialTheme.typography.bodyLarge)
                                term.abbreviation?.takeIf { it.isNotBlank() }?.let {
                                    Text("الاختصار: $it", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    if (term.isApproved) "ترجمة معتمدة" else "بانتظار المراجعة",
                                    color = if (term.isApproved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
