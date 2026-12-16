package com.imam.muttaqeen.v9.feature.settings
import com.imam.muttaqeen.v9.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.imam.muttaqeen.v9.ServiceLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Context.clinicSettingsStore by preferencesDataStore(name = "clinic_settings")
private val phoneKey = stringPreferencesKey("center_phone")
private val addressKey = stringPreferencesKey("center_address")

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsFlow = remember(context) { context.clinicSettingsStore.data.map { it[phoneKey].orEmpty() to it[addressKey].orEmpty() } }
    val settings by settingsFlow.collectAsState(initial = "" to "")
    var phone by remember(settings.first) { mutableStateOf(settings.first) }
    var address by remember(settings.second) { mutableStateOf(settings.second) }
    var message by remember { mutableStateOf<String?>(null) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val db = ServiceLocator.database
                    db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { }
                    val source = context.getDatabasePath("imam_v9.db")
                    require(source.exists()) { "ملف قاعدة البيانات غير موجود" }
                    context.contentResolver.openOutputStream(uri)?.use { output -> source.inputStream().use { input -> input.copyTo(output) } }
                        ?: error("تعذر فتح ملف النسخة الاحتياطية")
                }
            }
            message = result.fold({ "تم تصدير نسخة احتياطية من قاعدة بيانات المركز." }, { "فشل النسخ الاحتياطي: ${it.message}" })
        }
    }
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_center_logo),
                    contentDescription = "شعار مركز إمام المتقين الطبي",
                    modifier = Modifier.size(44.dp),
                    contentScale = ContentScale.Fit,
                )
                Text("إعدادات المركز", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onBack) { Text("رجوع") }
            }
            Text("بيانات تظهر في ترويسة التقارير والطباعة.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("هاتف المركز") }, singleLine = true)
            OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("العنوان المختصر") }, minLines = 2)
            Button(onClick = {
                scope.launch {
                    context.clinicSettingsStore.edit { it[phoneKey] = phone.trim(); it[addressKey] = address.trim() }
                    message = "تم حفظ إعدادات بيانات المركز على هذا الجهاز."
                }
            }, Modifier.fillMaxWidth()) { Text("حفظ البيانات") }
            Text("النسخ الاحتياطي المحلي", style = MaterialTheme.typography.titleMedium)
            Text("يُصدّر ملف قاعدة البيانات imam_v9.db. احفظ النسخة في مكان آمن، ولا تشاركها لأنها تحتوي على بيانات مرضى.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { backupLauncher.launch("ImamAlMuttaqeen_V9_Backup.db") }, Modifier.fillMaxWidth()) { Text("تصدير نسخة احتياطية") }
            Text("ملاحظة: هذه النسخة تشمل قاعدة البيانات فقط؛ ولا تشمل ملفات صور خارجية إن وجدت. الاستعادة التلقائية غير مفعلة حتى لا تُستبدل بيانات قائمة بالخطأ.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Text("اسم التطبيق: مركز إمام المتقين الطبي V9", style = MaterialTheme.typography.bodySmall)
            Text("قاعدة البيانات: imam_v9.db", style = MaterialTheme.typography.bodySmall)
        }
    }
}
