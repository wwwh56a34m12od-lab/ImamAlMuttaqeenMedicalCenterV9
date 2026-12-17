package com.imam.muttaqeen.v9.feature.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.R
import com.imam.muttaqeen.v9.core.designsystem.MedicalCard
import com.imam.muttaqeen.v9.core.designsystem.StatRow
import com.imam.muttaqeen.v9.core.designsystem.SectionHeader
import java.util.Locale

private data class MenuItem(val title: String, val subtitle: String, val icon: ImageVector, val route: String)

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val stats by viewModel.stats.collectAsState()

    val primaryMenu = listOf(
        MenuItem("المرضى", "إدارة الملفات الطبية", Icons.Default.Group, "patients"),
        MenuItem("الزيارات", "اختر المريض ثم افتح سجل زياراته", Icons.Default.Assignment, "patients"),
        MenuItem("القاموس الطبي", "بحث وترجمة المصطلحات", Icons.Default.Description, "dictionary"),
        // Laboratory UI is not yet compatible with the current repository contract; do not expose a dead route.
        MenuItem("الأشعة والسونار", "الفحوص الإشعاعية", Icons.Default.LocalHospital, "radiology"),
        MenuItem("الصيدلية", "الأدوية والوصفات", Icons.Default.LocalPharmacy, "pharmacy"),
        MenuItem("المخزون", "المشتريات والجرد", Icons.Default.Warehouse, "inventory"),
        MenuItem("الحسابات", "الفواتير والمدفوعات", Icons.Default.AttachMoney, "accounting"),
        MenuItem("التقارير", "الإحصائيات والتقارير", Icons.Default.Calculate, "reports"),
        MenuItem("الموظفون", "إدارة الموظفين", Icons.Default.Person, "employees"),
        MenuItem("المستخدمون", "الصلاحيات والأدوار", Icons.Default.Build, "users"),
        MenuItem("الإعدادات", "الإعدادات والنسخ الاحتياطي", Icons.Default.Settings, "settings"),
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_center_logo),
                contentDescription = "شعار مركز إمام المتقين الطبي",
                modifier = Modifier.size(76.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "مركز إمام المتقين الطبي",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "IMAM AL-MUTTAQEEN MEDICAL CENTER",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "بني مطر - عزلة الحدب - قرية الحرف",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.TextButton(onClick = onLogout) {
                Text("خروج", color = MaterialTheme.colorScheme.error)
            }
        }

        Text(
            text = "لوحة التحكم",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )

        StatRow(
            listOf(
                stats.totalPatients.toString() to "المرضى",
                stats.totalVisits.toString() to "الزيارات",
                stats.visitsToday.toString() to "زيارات اليوم",
                stats.newPatientsToday.toString() to "مرضى جدد اليوم",
            )
        )
        Spacer(Modifier.height(12.dp))
        StatRow(
            listOf(
                "%.0f".format(Locale.US, stats.totalInvoicedToday) to "فاتورة اليوم",
                "%.0f".format(Locale.US, stats.totalExpensesToday) to "مصروفات اليوم",
                stats.labOrdersToday.toString() to "فحوص اليوم",
                stats.deliveriesThisMonth.toString() to "ولادات الشهر",
            )
        )

        Spacer(Modifier.height(8.dp))
        SectionHeader("الوحدات الرئيسية")
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            primaryMenu.forEach { item ->
                MedicalCard(title = item.title, subtitle = item.subtitle, icon = item.icon) {
                    onNavigate(item.route)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
