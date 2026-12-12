package com.imam.muttaqeen.v9.feature.accounting

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.data.local.entity.CashAccountEntity
import com.imam.muttaqeen.v9.data.local.entity.ExpenseEntity
import com.imam.muttaqeen.v9.data.local.entity.InvoiceItemEntity
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AccountingScreen(onBack: () -> Unit) {
    val repositories = ServiceLocator.repositories
    val repo = repositories.accountingRepository
    val patients by repositories.patientRepository.observeAllPatients().collectAsState(initial = emptyList())
    val invoices by repo.observeAllInvoices().collectAsState(initial = emptyList())
    val expenses by repo.observeExpenses().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var accounts by remember { mutableStateOf(emptyList<CashAccountEntity>()) }
    var balances by remember { mutableStateOf(emptyMap<Long, Double>()) }
    var accountName by remember { mutableStateOf("") }
    var accountType by remember { mutableStateOf("cash") }
    var openingBalance by remember { mutableStateOf("0") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var patientSearch by remember { mutableStateOf("") }
    var selectedPatientId by remember { mutableStateOf<Long?>(null) }
    var description by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unitPrice by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("0") }
    var selectedInvoiceId by remember { mutableStateOf<Long?>(null) }
    var paymentAmount by remember { mutableStateOf("") }
    var expenseCategory by remember { mutableStateOf("") }
    var expenseDescription by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun refreshAccounts() {
        accounts = repo.getAccounts()
        balances = accounts.associate { it.id to repo.getAccountBalance(it.id) }
        if (selectedAccountId !in accounts.map { it.id }) selectedAccountId = accounts.firstOrNull()?.id
    }
    LaunchedEffect(Unit) { refreshAccounts() }

    MedicalScaffold(title = "الحسابات والصندوق", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("الصناديق والحسابات", style = MaterialTheme.typography.titleLarge)
            if (accounts.isEmpty()) Text("لا توجد حسابات نقدية بعد. أنشئ حساباً قبل تسجيل المقبوضات والمصروفات.")
            accounts.forEach { account ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedAccountId = account.id },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedAccountId == account.id) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(account.name, style = MaterialTheme.typography.titleMedium)
                        Text("النوع: ${accountTypeLabel(account.type)}")
                        Text("الرصيد الحالي: ${money(balances[account.id] ?: account.openingBalance)}")
                        if (selectedAccountId == account.id) Text("الحساب المحدد", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text("إضافة حساب", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(accountName, { accountName = it }, label = { Text("اسم الحساب (الصندوق / البنك / المحفظة)") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("cash", "bank", "wallet", "mobile").forEach { type ->
                    FilterChip(selected = accountType == type, onClick = { accountType = type }, label = { Text(accountTypeLabel(type)) })
                }
            }
            OutlinedTextField(openingBalance, { openingBalance = it }, label = { Text("الرصيد الافتتاحي") }, modifier = Modifier.fillMaxWidth())
            Button(
                enabled = !busy && accountName.isNotBlank() && (openingBalance.toDoubleOrNull()?.let { it.isFinite() && it >= 0.0 } == true),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        busy = true
                        runCatching {
                            repo.addAccount(CashAccountEntity(name = accountName.trim(), type = accountType, openingBalance = openingBalance.toDouble()))
                            refreshAccounts()
                        }.onSuccess { status = "تم إنشاء الحساب وتسجيل رصيده الافتتاحي." }
                            .onFailure { status = "تعذر إنشاء الحساب: ${it.message}" }
                        busy = false
                    }
                },
            ) { Text("حفظ الحساب") }

            HorizontalDivider()
            Text("إنشاء فاتورة مريض", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(patientSearch, { patientSearch = it; selectedPatientId = null }, label = { Text("ابحث باسم المريض أو رقم الملف") }, modifier = Modifier.fillMaxWidth())
            patients.asSequence()
                .filter { patientSearch.isNotBlank() && (it.fullName.contains(patientSearch, true) || it.fileNumber.contains(patientSearch, true)) }
                .take(5)
                .forEach { patient ->
                    TextButton(onClick = { selectedPatientId = patient.id; patientSearch = "${patient.fullName} — ${patient.fileNumber}" }) {
                        Text("${patient.fullName} — ${patient.fileNumber}")
                    }
                }
            selectedPatientId?.let { id ->
                Text("المريض المحدد: ${patients.firstOrNull { it.id == id }?.fullName.orEmpty()}", color = MaterialTheme.colorScheme.primary)
            }
            OutlinedTextField(description, { description = it }, label = { Text("وصف الخدمة أو البند") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(quantity, { quantity = it }, label = { Text("الكمية") }, modifier = Modifier.weight(1f))
                OutlinedTextField(unitPrice, { unitPrice = it }, label = { Text("سعر الوحدة") }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(discount, { discount = it }, label = { Text("الخصم") }, modifier = Modifier.fillMaxWidth())
            val qty = quantity.toDoubleOrNull()
            val price = unitPrice.toDoubleOrNull()
            val subtotal = if (qty != null && price != null && qty.isFinite() && price.isFinite()) qty * price else 0.0
            Text("الإجمالي قبل الخصم: ${money(subtotal)}")
            Button(
                enabled = !busy && selectedPatientId != null && description.isNotBlank() &&
                    qty != null && qty.isFinite() && qty > 0 && price != null && price.isFinite() && price >= 0 &&
                    subtotal > 0 && discount.toDoubleOrNull()?.let { it.isFinite() && it >= 0 && it <= subtotal } == true,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        busy = true
                        runCatching {
                            repo.createInvoice(
                                patientId = selectedPatientId!!,
                                visitId = null,
                                items = listOf(InvoiceItemEntity(invoiceId = 0, description = description.trim(), quantity = qty!!, unitPrice = price!!, totalPrice = subtotal)),
                                discount = discount.toDouble(),
                                notes = null,
                            )
                        }.onSuccess { id ->
                            selectedInvoiceId = id
                            status = "تم إنشاء الفاتورة رقم $id. اخترها أدناه لتسجيل السداد."
                            description = ""; quantity = "1"; unitPrice = ""; discount = "0"
                        }.onFailure { status = "تعذر إنشاء الفاتورة: ${it.message}" }
                        busy = false
                    }
                },
            ) { Text("إنشاء الفاتورة") }

            Text("الفواتير المسجلة", style = MaterialTheme.typography.titleLarge)
            invoices.take(30).forEach { invoice ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedInvoiceId = invoice.id },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedInvoiceId == invoice.id) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${invoice.invoiceNumber} — ${patients.firstOrNull { it.id == invoice.patientId }?.fullName ?: "ملف #${invoice.patientId}"}", style = MaterialTheme.typography.titleSmall)
                        Text("الإجمالي: ${money(invoice.totalAmount - invoice.discount)} | المدفوع: ${money(invoice.paidAmount)}")
                        Text("الحالة: ${invoiceStatus(invoice.status)}")
                    }
                }
            }
            selectedInvoiceId?.let { id ->
                val invoice = invoices.firstOrNull { it.id == id }
                if (invoice != null) {
                    Text("سداد الفاتورة ${invoice.invoiceNumber}", style = MaterialTheme.typography.titleMedium)
                    Text("المتبقي: ${money((invoice.totalAmount - invoice.discount - invoice.paidAmount).coerceAtLeast(0.0))}")
                    OutlinedTextField(paymentAmount, { paymentAmount = it }, label = { Text("مبلغ السداد") }, modifier = Modifier.fillMaxWidth())
                    Text("اختر حساب القبض:")
                    accounts.forEach { account ->
                        FilterChip(selected = selectedAccountId == account.id, onClick = { selectedAccountId = account.id }, label = { Text(account.name) })
                    }
                    Button(
                        enabled = !busy && selectedAccountId != null && paymentAmount.toDoubleOrNull()?.let { it.isFinite() && it > 0 && it <= (invoice.totalAmount - invoice.discount - invoice.paidAmount + 0.000001) } == true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                busy = true
                                runCatching {
                                    repo.recordPayment(id, selectedAccountId, paymentAmount.toDouble(), "cash", null)
                                    refreshAccounts()
                                }.onSuccess { paymentAmount = ""; status = "تم تسجيل السداد وتحديث رصيد الحساب والرصيد المتبقي." }
                                    .onFailure { status = "رفض تسجيل السداد: ${it.message}" }
                                busy = false
                            }
                        },
                    ) { Text("تسجيل السداد") }
                }
            }

            HorizontalDivider()
            Text("تسجيل مصروف", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(expenseCategory, { expenseCategory = it }, label = { Text("تصنيف المصروف") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(expenseDescription, { expenseDescription = it }, label = { Text("البيان") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(expenseAmount, { expenseAmount = it }, label = { Text("المبلغ") }, modifier = Modifier.fillMaxWidth())
            Text("الحساب الذي صُرف منه:")
            accounts.forEach { account ->
                FilterChip(selected = selectedAccountId == account.id, onClick = { selectedAccountId = account.id }, label = { Text(account.name) })
            }
            Button(
                enabled = !busy && selectedAccountId != null && expenseCategory.isNotBlank() &&
                    expenseAmount.toDoubleOrNull()?.let { it.isFinite() && it > 0.0 && it <= (balances[selectedAccountId] ?: 0.0) } == true,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        busy = true
                        runCatching {
                            repo.addExpense(ExpenseEntity(
                                category = expenseCategory.trim(),
                                description = expenseDescription.trim().ifBlank { null },
                                amount = expenseAmount.toDouble(),
                                accountId = selectedAccountId,
                            ))
                            refreshAccounts()
                        }.onSuccess {
                            expenseCategory = ""; expenseDescription = ""; expenseAmount = ""
                            status = "تم تسجيل المصروف وتسجيل حركة الخصم في الحساب."
                        }.onFailure { status = "تعذر تسجيل المصروف: ${it.message}" }
                        busy = false
                    }
                },
            ) { Text("حفظ المصروف") }

            Text("آخر المصروفات", style = MaterialTheme.typography.titleMedium)
            expenses.take(20).forEach { expense ->
                Text("${expense.category} — ${expense.description.orEmpty()} — ${money(expense.amount)}")
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Text(
                "تنبيه محاسبي: هذه النسخة توفر الحسابات والفواتير والسداد والمصروفات الأساسية. لم تُفعّل بعد إدارة الموردين والديون والمرتجعات والإقفال اليومي والقيود المحاسبية الكاملة.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun money(value: Double): String = String.format(Locale.US, "%.2f", value)
private fun accountTypeLabel(type: String): String = when (type) {
    "cash" -> "صندوق"
    "bank" -> "بنك"
    "wallet" -> "محفظة"
    "mobile" -> "جيب/نقد إلكتروني"
    else -> type
}
private fun invoiceStatus(status: String): String = when (status) {
    "paid" -> "مسددة"
    "partial" -> "مسددة جزئياً"
    "cancelled" -> "ملغاة"
    else -> "غير مسددة"
}
