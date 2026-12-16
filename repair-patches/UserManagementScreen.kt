package com.imam.muttaqeen.v9.feature.users
import com.imam.muttaqeen.v9.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image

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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.security.PasswordHasher
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.data.local.entity.PermissionEntity
import com.imam.muttaqeen.v9.data.local.entity.RoleEntity
import com.imam.muttaqeen.v9.data.local.entity.RolePermissionEntity
import com.imam.muttaqeen.v9.data.local.entity.UserEntity
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun UserManagementScreen(onBack: () -> Unit) {
    val repository = ServiceLocator.repositories.userRepository
    val users by repository.observeUsers().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var currentUserId by remember { mutableStateOf<Long?>(null) }
    var username by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var resetTarget by remember { mutableStateOf<UserEntity?>(null) }
    var resetPassword by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        currentUserId = SessionManager(ServiceLocator.app).getSession().second
    }

    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_center_logo),
                    contentDescription = "شعار مركز إمام المتقين الطبي",
                    modifier = Modifier.size(44.dp),
                    contentScale = ContentScale.Fit,
                )
                Text("إدارة المستخدمين", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onBack) { Text("رجوع") }
            }
            Text("إنشاء حساب موظف بصلاحيات أساسية محدودة. لا يتم منح صلاحيات المدير للحساب الجديد.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth(), label = { Text("اسم المستخدم") }, singleLine = true)
            OutlinedTextField(fullName, { fullName = it }, Modifier.fillMaxWidth(), label = { Text("الاسم الكامل") }, singleLine = true)
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("كلمة مرور مؤقتة (8 أحرف على الأقل)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            Button(onClick = {
                scope.launch {
                    error = null
                    notice = null
                    val cleanUsername = username.trim()
                    val cleanName = fullName.trim()
                    if (cleanUsername.length < 3 || cleanName.isBlank() || password.length < 8) {
                        error = "أدخل اسم مستخدم من 3 أحرف والاسم الكامل وكلمة مرور من 8 أحرف على الأقل."
                        return@launch
                    }
                    runCatching {
                        val dao = ServiceLocator.database.userDao()
                        val roles = dao.getRoles()
                        val staffRoleId = roles.firstOrNull { it.name == "STAFF_BASIC" }?.id
                            ?: dao.insertRole(RoleEntity(name = "STAFF_BASIC", description = "موظف بصلاحيات أساسية محدودة"))
                        val basicCodes = listOf("dashboard.view", "patients.view", "patients.create", "visits.view", "visits.create", "diagnosis.view", "diagnosis.create", "dictionary.view", "lab.view", "radiology.view", "reports.view")
                        var permissions = dao.getPermissions()
                        basicCodes.forEach { code ->
                            if (permissions.none { it.code == code }) {
                                dao.insertPermission(PermissionEntity(code = code, nameAr = code, nameEn = code))
                            }
                        }
                        permissions = dao.getPermissions()
                        basicCodes.forEach { code ->
                            val permission = permissions.first { it.code == code }
                            dao.insertRolePermission(RolePermissionEntity(staffRoleId, permission.id))
                        }
                        repository.createUser(
                            UserEntity(
                                uuid = UUID.randomUUID().toString(),
                                username = cleanUsername,
                                passwordHash = PasswordHasher.hash(password),
                                fullName = cleanName,
                                roleId = staffRoleId,
                                isActive = true,
                                mustChangePassword = true,
                            ),
                            listOf(staffRoleId),
                        )
                    }.onSuccess {
                        username = ""; fullName = ""; password = ""
                        notice = "تم إنشاء الحساب. سيُطلب من الموظف تغيير كلمة المرور عند أول دخول."
                    }.onFailure { error = if (it.message?.contains("UNIQUE", true) == true) "اسم المستخدم مستخدم مسبقاً." else (it.message ?: "تعذر إنشاء الحساب") }
                }
            }, Modifier.fillMaxWidth()) { Text("إنشاء حساب موظف") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Text("الحسابات النشطة", style = MaterialTheme.typography.titleMedium)
            users.forEach { user ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(user.fullName, style = MaterialTheme.typography.titleMedium)
                        Text("${user.username}  •  ${if (user.username == "admin") "مدير النظام" else "موظف"}")
                        Text(if (user.isActive) "الحالة: نشط" else "الحالة: موقوف")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { resetTarget = user; resetPassword = "" }) { Text("تغيير كلمة المرور") }
                            if (user.username != "admin" && user.id != currentUserId) {
                                TextButton(onClick = {
                                    scope.launch {
                                        repository.setUserActive(user.id, !user.isActive)
                                        repository.log(currentUserId, if (user.isActive) "USER_DISABLED" else "USER_ENABLED", "User", user.id, "تغيير حالة حساب ${user.username}")
                                    }
                                }) { Text(if (user.isActive) "إيقاف الحساب" else "تفعيل الحساب") }
                            }
                        }
                    }
                }
            }
        }
    }
    resetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { resetTarget = null },
            title = { Text("تغيير كلمة مرور ${target.username}") },
            text = { OutlinedTextField(resetPassword, { resetPassword = it }, label = { Text("كلمة المرور الجديدة") }, visualTransformation = PasswordVisualTransformation()) },
            confirmButton = { TextButton(onClick = {
                if (resetPassword.length >= 8) scope.launch {
                    repository.changePassword(target.id, resetPassword)
                    repository.log(currentUserId, "USER_PASSWORD_RESET", "User", target.id, "إعادة تعيين كلمة المرور")
                    resetTarget = null
                    notice = "تم تحديث كلمة المرور."
                } else error = "كلمة المرور يجب أن تكون 8 أحرف على الأقل."
            }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { resetTarget = null }) { Text("إلغاء") } },
        )
    }
}
