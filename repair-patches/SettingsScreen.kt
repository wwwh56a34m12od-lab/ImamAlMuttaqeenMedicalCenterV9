package com.imam.muttaqeen.v9.feature.settings

import android.content.Context
import android.net.Uri
import android.os.Process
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.backup.BackupArchiveManager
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
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var restoreReady by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("تعذر فتح ملف النسخة الاحتياطية")
                    output.use { BackupArchiveManager.export(context, ServiceLocator.database, it) }
                }
            }
            message = result.fold(
                { "تم إنشاء نسخة قاعدة البيانات وصور الأشعة." },
                { "فشل النسخ الاحتياطي: " + (it.message ?: "خطأ غير معروف") },
            )
            busy = false
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? -> pendingRestore = uri }

    if (pendingRestore != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) pendingRestore = null },
            title = { Text("تأكيد استعادة النسخة الاحتياطية") },
            text = { Text("ستُستبدل قاعدة البيانات الحالية وملفات صور الأشعة بمحتويات النسخة. تأكد من حفظ نسخة حديثة من بياناتك الحالية قبل المتابعة.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val uri = pendingRestore ?: return@TextButton
                    scope.launch {
                        busy = true
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                val input = context.contentResolver.openInputStream(uri)
                                    ?: error("تعذر قراءة ملف النسخة")
                                input.use { BackupArchiveManager.restore(context, ServiceLocator.database, it) }
                            }
                        }
                        result.onSuccess { count ->
                            restoreReady = true
                            message = "اكتملت الاستعادة والتحقق من سلامة قاعدة البيانات و${count} ملف صورة. أعد تشغيل التطبيق لإعادة فتح قاعدة البيانات المستعادة."
                        }.onFailure {
                            restoreReady = true
                            message = "فشلت الاستعادة أو لم تكتمل: " + (it.message ?: "خطأ غير معروف") + ". أعد تشغيل التطبيق قبل استخدامه مجدداً، ولا تحذف التطبيق أو بياناته."
                        }
                        busy = false
                        pendingRestore = null
                    }
                }) { Text(if (busy) "جارٍ التحقق والاستعادة..." else "استعادة الآن") }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { pendingRestore = null }) { Text("إلغاء") }
            },
        )
    }

    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("إعدادات المركز", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onBack) { Text("رجوع") }
            }
            Text("بيانات تظهر في ترويسة التقارير والطباعة.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("هاتف المركز") }, singleLine = true)
            OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("العنوان المختصر") }, minLines = 2)
            Button(enabled = !busy, onClick = {
                scope.launch {
                    context.clinicSettingsStore.edit { it[phoneKey] = phone.trim(); it[addressKey] = address.trim() }
                    message = "تم حفظ إعدادات بيانات المركز على هذا الجهاز."
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("حفظ البيانات") }

            Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleMedium)
            Text("تتضمن هذه النسخة قاعدة imam_v9.db وسجلات صور الأشعة وملفاتها، مع إعادة ربط المسارات عند الاستعادة والتحقق من بصمات SHA-256. لا تشمل إعدادات DataStore أو بقية ملفات التطبيق.", style = MaterialTheme.typography.bodySmall)
            Button(enabled = !busy, onClick = { backupLauncher.launch("ImamAlMuttaqeen_V9_Backup.zip") }, modifier = Modifier.fillMaxWidth()) {
                Text("إنشاء نسخة قاعدة البيانات وصور الأشعة")
            }
            Button(enabled = !busy, onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                Text("استعادة قاعدة البيانات وصور الأشعة")
            }
            if (restoreReady) {
                Button(onClick = { Process.killProcess(Process.myPid()) }, modifier = Modifier.fillMaxWidth()) {
                    Text("إغلاق التطبيق لإكمال إعادة التشغيل")
                }
            }
            message?.let { Text(it, color = if (restoreReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
            Text("اسم التطبيق: مركز إمام المتقين الطبي V9", style = MaterialTheme.typography.bodySmall)
            Text("قاعدة البيانات: imam_v9.db — دون تغيير مخططها أو إصدارها", style = MaterialTheme.typography.bodySmall)
        }
    }
}
