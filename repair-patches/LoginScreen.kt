package com.imam.muttaqeen.v9.feature.authentication

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.R
import com.imam.muttaqeen.v9.core.designsystem.ErrorMessage
import com.imam.muttaqeen.v9.core.designsystem.LabeledTextField
import com.imam.muttaqeen.v9.core.designsystem.PrimaryButton

@Composable
fun LoginScreen(viewModel: LoginViewModel, onLoginSuccess: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.isLoggedIn) {
        if (state.isLoggedIn) onLoginSuccess()
    }
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_center_logo),
            contentDescription = "شعار مركز إمام المتقين الطبي",
            modifier = Modifier.size(116.dp),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.height(12.dp))
        Text("مركز إمام المتقين الطبي", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
        Text("Imam Al-Muttaqeen Medical Center", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("الإصدار V9", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        Spacer(Modifier.height(32.dp))

        if (!state.mustChangePassword) {
            LabeledTextField(value = state.username, onValueChange = viewModel::onUsernameChange, label = "اسم المستخدم")
            Spacer(Modifier.height(12.dp))
            LabeledTextField(value = state.password, onValueChange = viewModel::onPasswordChange,
                label = "كلمة المرور", keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation())
        } else {
            Text("يجب تعيين كلمة مرور جديدة قبل استخدام النظام.",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            LabeledTextField(value = state.newPassword, onValueChange = viewModel::onNewPasswordChange,
                label = "كلمة المرور الجديدة (8 أحرف على الأقل)", keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(12.dp))
            LabeledTextField(value = state.confirmPassword, onValueChange = viewModel::onConfirmPasswordChange,
                label = "تأكيد كلمة المرور الجديدة", keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation())
        }
        Spacer(Modifier.height(8.dp))
        state.error?.let { ErrorMessage(it) }
        Spacer(Modifier.height(8.dp))
        if (state.isLoading) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (state.mustChangePassword) {
            PrimaryButton(text = "حفظ كلمة المرور والمتابعة", onClick = viewModel::changeInitialPassword)
        } else {
            PrimaryButton(text = "تسجيل الدخول", onClick = viewModel::login)
        }
    }
}
