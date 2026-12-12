package com.imam.muttaqeen.v9.feature.visits

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.imam.muttaqeen.v9.core.common.DateUtils
import com.imam.muttaqeen.v9.core.designsystem.EmptyState
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.data.local.entity.VisitEntity
import kotlinx.coroutines.flow.first

@Composable
fun VisitListScreen(
    patientId: Long,
    onBack: () -> Unit,
    onAddVisit: () -> Unit,
    onOpenVisit: (Long) -> Unit,
) {
    val repository = com.imam.muttaqeen.v9.ServiceLocator.repositories.visitRepository
    var visits by remember(patientId) { mutableStateOf<List<VisitEntity>>(emptyList()) }
    LaunchedEffect(patientId) {
        visits = repository.observeVisitsForPatient(patientId).first()
    }

    MedicalScaffold(
        title = "الزيارات",
        onBack = onBack,
        actions = {
            IconButton(onClick = onAddVisit) {
                Icon(Icons.Default.Add, contentDescription = "زيارة جديدة", tint = androidx.compose.ui.graphics.Color.White)
            }
        },
    ) {
        if (visits.isEmpty()) {
            EmptyState("لا توجد زيارات لهذا المريض")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visits, key = { it.id }) { visit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenVisit(visit.id) }
                            .padding(8.dp),
                    ) {
                        Text(
                            text = DateUtils.formatDateTime(visit.visitDate),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "النوع: ${visit.visitType} • التصنيف: ${if (visit.patientCategory == "new") "متردد جديد" else "متردد سابق"} • الحالة: ${visit.status}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                        visit.chiefComplaint?.let {
                            Text("الشكوى: $it", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
