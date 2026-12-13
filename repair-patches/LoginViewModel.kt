package com.imam.muttaqeen.v9.feature.authentication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.security.SessionManager
import com.imam.muttaqeen.v9.data.repository.AuthResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val mustChangePassword: Boolean = false,
    val pendingUserId: Long? = null,
    val isLoggedIn: Boolean = false,
)

class LoginViewModel(private val sessionManager: SessionManager) : ViewModel() {
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState

    fun onUsernameChange(value: String) { _uiState.value = _uiState.value.copy(username = value, error = null) }
    fun onPasswordChange(value: String) { _uiState.value = _uiState.value.copy(password = value, error = null) }
    fun onNewPasswordChange(value: String) { _uiState.value = _uiState.value.copy(newPassword = value, error = null) }
    fun onConfirmPasswordChange(value: String) { _uiState.value = _uiState.value.copy(confirmPassword = value, error = null) }

    fun login() {
        val state = _uiState.value
        if (state.username.isBlank() || state.password.isBlank()) {
            _uiState.value = state.copy(error = "أدخل اسم المستخدم وكلمة المرور")
            return
        }
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            try {
                // Prevent a fast login tap from racing the asynchronous Room seed.
                ServiceLocator.app.awaitReady()
                when (val result = ServiceLocator.repositories.userRepository.login(state.username, state.password)) {
                    is AuthResult.Success -> {
                        if (result.user.mustChangePassword) {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                mustChangePassword = true,
                                pendingUserId = result.user.id,
                                password = "",
                                newPassword = "",
                                confirmPassword = "",
                                error = null,
                            )
                        } else {
                            sessionManager.saveSession(result.session.token, result.user.id, result.user.username)
                            _uiState.value = _uiState.value.copy(isLoading = false, isLoggedIn = true, error = null)
                        }
                    }
                    is AuthResult.Failure -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, error = result.message)
                    }
                }
            } catch (failure: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "تعذرت تهيئة قاعدة البيانات والبيانات الأساسية. أعد فتح التطبيق، وإذا تكررت المشكلة أرسل تقرير التشخيص للدعم.",
                )
            }
        }
    }

    fun changeInitialPassword() {
        val state = _uiState.value
        val userId = state.pendingUserId
        when {
            userId == null -> { _uiState.value = state.copy(error = "انتهت جلسة تغيير كلمة المرور. أعد تسجيل الدخول."); return }
            state.newPassword.length < 8 -> { _uiState.value = state.copy(error = "كلمة المرور الجديدة يجب ألا تقل عن 8 أحرف"); return }
            state.newPassword != state.confirmPassword -> { _uiState.value = state.copy(error = "تأكيد كلمة المرور غير مطابق"); return }
        }
        _uiState.value = state.copy(isLoading = true, error = null)
        viewModelScope.launch {
            runCatching {
                ServiceLocator.app.awaitReady()
                ServiceLocator.repositories.userRepository.changePassword(userId, state.newPassword)
                ServiceLocator.repositories.userRepository.login(state.username, state.newPassword)
            }.onSuccess { result ->
                when (result) {
                    is AuthResult.Success -> {
                        sessionManager.saveSession(result.session.token, result.user.id, result.user.username)
                        _uiState.value = _uiState.value.copy(isLoading = false, mustChangePassword = false,
                            pendingUserId = null, newPassword = "", confirmPassword = "", password = "",
                            isLoggedIn = true, error = null)
                    }
                    is AuthResult.Failure -> _uiState.value = _uiState.value.copy(isLoading = false,
                        error = "تم تحديث كلمة المرور، لكن تعذر إنشاء جلسة الدخول: ${result.message}. سجّل الدخول بكلمة المرور الجديدة.",
                        mustChangePassword = false, pendingUserId = null)
                }
            }.onFailure {
                _uiState.value = _uiState.value.copy(isLoading = false,
                    error = "تعذر حفظ كلمة المرور أو تهيئة قاعدة البيانات. حاول مرة أخرى.")
            }
        }
    }
}
