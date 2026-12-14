package com.imam.muttaqeen.v9.feature.accounting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.imam.muttaqeen.v9.data.local.entity.AccountTransactionEntity
import com.imam.muttaqeen.v9.data.local.entity.CashAccountEntity
import com.imam.muttaqeen.v9.data.local.entity.ExpenseEntity
import com.imam.muttaqeen.v9.data.local.entity.InvoiceItemEntity
import com.imam.muttaqeen.v9.data.local.entity.PatientInvoiceEntity
import com.imam.muttaqeen.v9.data.repository.AccountingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class AccountingUiState(
    val accounts: List<CashAccountEntity> = emptyList(),
    val balances: Map<Long, Double> = emptyMap(),
    val transactions: List<AccountTransactionEntity> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

class AccountingViewModel(
    private val repository: AccountingRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountingUiState(isLoading = true))
    val uiState: StateFlow<AccountingUiState> = _uiState.asStateFlow()

    val invoices: StateFlow<List<PatientInvoiceEntity>> =
        repository.observeAllInvoices().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    val expenses: StateFlow<List<ExpenseEntity>> =
        repository.observeExpenses().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    suspend fun refreshAccounts() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        try {
            val accounts = repository.getAccounts()
            val balances = accounts.associate { it.id to repository.getAccountBalance(it.id) }
            _uiState.update {
                it.copy(accounts = accounts, balances = balances, isLoading = false, errorMessage = null)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _uiState.update {
                it.copy(isLoading = false, errorMessage = error.message ?: "تعذر تحميل الحسابات")
            }
        }
    }

    suspend fun loadTransactions(accountId: Long) {
        try {
            val transactions = repository.getAccountTransactions(accountId)
            _uiState.update { it.copy(transactions = transactions, errorMessage = null) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _uiState.update {
                it.copy(errorMessage = error.message ?: "تعذر تحميل حركات الحساب")
            }
        }
    }

    suspend fun addAccount(account: CashAccountEntity): Long {
        val id = repository.addAccount(account)
        refreshAccounts()
        return id
    }

    suspend fun createInvoice(
        patientId: Long,
        visitId: Long?,
        items: List<InvoiceItemEntity>,
        discount: Double,
        notes: String?,
    ): Long = repository.createInvoice(patientId, visitId, items, discount, notes)

    suspend fun recordPayment(
        invoiceId: Long,
        accountId: Long?,
        amount: Double,
        method: String,
        receivedBy: Long?,
    ) {
        repository.recordPayment(invoiceId, accountId, amount, method, receivedBy)
        refreshAccounts()
        accountId?.let { loadTransactions(it) }
    }

    suspend fun addExpense(expense: ExpenseEntity): Long {
        val id = repository.addExpense(expense)
        refreshAccounts()
        expense.accountId?.let { loadTransactions(it) }
        return id
    }
}

class AccountingViewModelFactory(
    private val repository: AccountingRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(AccountingViewModel::class.java)) {
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        @Suppress("UNCHECKED_CAST")
        return AccountingViewModel(repository) as T
    }
}
