package com.imam.muttaqeen.v9.feature.accounting
import com.imam.muttaqeen.v9.core.printing.PrintHelper
import com.imam.muttaqeen.v9.core.common.DateUtils
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.imam.muttaqeen.v9.ServiceLocator
import com.imam.muttaqeen.v9.core.designsystem.MedicalScaffold
import com.imam.muttaqeen.v9.data.local.entity.CashAccountEntity
import com.imam.muttaqeen.v9.data.local.entity.ExpenseEntity
import com.imam.muttaqeen.v9.data.local.entity.InvoiceItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AccountingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repositories = ServiceLocator.repositories
    val repository = repositories.accountingRepository
    val viewModel: AccountingViewModel = viewModel(
        factory = remember(repository) { AccountingViewModelFactory(repository) },
    )
    val uiState by viewModel.uiState.collectAsState()
    val patients by repositories.patientRepository.observeAllPatients().collectAsState(initial = emptyList())
    val invoices by viewModel.invoices.collectAsState()
    val expenses by viewModel.expenses.collectAsState()
    val scope = rememberCoroutineScope()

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
    var lastReceiptInvoiceId by remember { mutableStateOf<Long?>(null) }
    var lastReceiptAmount by remember { mutableStateOf<Double?>(null) }
    var lastReceiptAccountName by remember { mutableStateOf("") }

    val accounts = uiState.accounts
    val balances = uiState.balances
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val collectedTotal = invoices.sumOf { it.paidAmount }
    val expensesTotal = expenses.sumOf { it.amount }

    LaunchedEffect(Unit) {
        viewModel.refreshAccounts()
    }
    LaunchedEffect(accounts) {
        if (selectedAccountId == null || accounts.none { it.id == selectedAccountId }) {
            selectedAccountId = accounts.firstOrNull()?.id
        }
    }
    LaunchedEffect(selectedAccountId) {
        selectedAccountId?.let { viewModel.loadTransactions(it) }
    }

    MedicalScaffold(title = "الحسابات والصندوق", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("ملخص الحسابات", style = MaterialTheme.typography.titleLarge)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("المقبوضات: ${money(collectedTotal)}")
                    Text("المصروفات: ${money(expensesTotal)}")
                    Text(
                        "الصافي النقدي: ${money(collectedTotal - expensesTotal)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (collectedTotal - expensesTotal >= 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (uiState.isLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            uiState.errorMessage?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { scope.launch { viewModel.refreshAccounts() } }) {
                    Text("إعادة تحميل الحسابات")
                }
            }

            Text("الصناديق والحسابات", style = MaterialTheme.typography.titleLarge)
            if (accounts.isEmpty() && !uiState.isLoading) {
                Text("لا توجد حسابات نقدية بعد. أنشئ حساباً قبل تسجيل المقبوضات والمصروفات.")
            }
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
                        try {
                            viewModel.addAccount(
                                CashAccountEntity(
                                    name = accountName.trim(),
                                    type = accountType,
                                    openingBalance = openingBalance.toDouble(),
                                )
                            )
                            accountName = ""
                            status = "تم إنشاء الحساب وتسجيل رصيده الافتتاحي."
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            status = "تعذر إنشاء الحساب: ${error.message}"
                        } finally {
                            busy = false
                        }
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
                        try {
                            val patientId = selectedPatientId ?: error("اختر المريض أولاً")
                            val invoiceId = viewModel.createInvoice(
                                patientId = patientId,
                                visitId = null,
                                items = listOf(
                                    InvoiceItemEntity(
                                        invoiceId = 0,
                                        description = description.trim(),
                                        quantity = qty ?: error("الكمية غير صالحة"),
                                        unitPrice = price ?: error("السعر غير صالح"),
                                        totalPrice = subtotal,
                                    )
                                ),
                                discount = discount.toDouble(),
                                notes = null,
                            )
                            selectedInvoiceId = invoiceId
                            status = "تم إنشاء الفاتورة رقم $invoiceId. اخترها أدناه لتسجيل السداد."
                            description = ""
                            quantity = "1"
                            unitPrice = ""
                            discount = "0"
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            status = "تعذر إنشاء الفاتورة: ${error.message}"
                        } finally {
                            busy = false
                        }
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
                    Button(
                        enabled = invoice.paidAmount > 0.0,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val patient = patients.firstOrNull { it.id == invoice.patientId }
                            val amount = if (lastReceiptInvoiceId == id) lastReceiptAmount ?: invoice.paidAmount else invoice.paidAmount
                            val account = if (lastReceiptInvoiceId == id) lastReceiptAccountName else "—"
                            val html = internalReceiptHtml(
                                receiptNumber = invoice.invoiceNumber,
                                date = DateUtils.formatDate(System.currentTimeMillis()),
                                patientName = patient?.fullName.orEmpty(),
                                fileNumber = patient?.fileNumber.orEmpty(),
                                amountLabel = if (lastReceiptInvoiceId == id) "المبلغ المستلم في هذه العملية" else "إجمالي المبلغ المدفوع",
                                amount = amount,
                                accountName = account,
                                notes = "إيصال داخلي مرتبط بالفاتورة رقم ${invoice.invoiceNumber}",
                            )
                            PrintHelper.printHtml(
                                context,
                                "إيصال استلام داخلي - ${invoice.invoiceNumber}",
                                PrintHelper.letterheadHtml("", html),
                            )
                        },
                    ) { Text("طباعة إيصال الاستلام الداخلي") }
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
                                try {
                                    val account = accounts.firstOrNull { it.id == selectedAccountId }
                                        ?: error("اختر حساب القبض")
                                    val method = when (account.type) {
                                        "bank" -> "bank_transfer"
                                        "wallet" -> "wallet"
                                        "mobile" -> "mobile"
                                        else -> "cash"
                                    }
                                    val amountPaidNow = paymentAmount.toDouble()
                                    viewModel.recordPayment(id, account.id, amountPaidNow, method, null)
                                    lastReceiptInvoiceId = id
                                    lastReceiptAmount = amountPaidNow
                                    lastReceiptAccountName = account.name
                                    paymentAmount = ""
                                    status = "تم تسجيل السداد وتحديث رصيد الحساب والرصيد المتبقي."
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    status = "رفض تسجيل السداد: ${error.message}"
                                } finally {
                                    busy = false
                                }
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
                        try {
                            val accountId = selectedAccountId ?: error("اختر حساب الصرف")
                            viewModel.addExpense(
                                ExpenseEntity(
                                    category = expenseCategory.trim(),
                                    description = expenseDescription.trim().ifBlank { null },
                                    amount = expenseAmount.toDouble(),
                                    accountId = accountId,
                                )
                            )
                            expenseCategory = ""
                            expenseDescription = ""
                            expenseAmount = ""
                            status = "تم تسجيل المصروف وتسجيل حركة الخصم في الحساب."
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            status = "تعذر تسجيل المصروف: ${error.message}"
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("حفظ المصروف") }

            Text("آخر المصروفات", style = MaterialTheme.typography.titleMedium)
            expenses.take(20).forEach { expense ->
                Text("${expense.category} — ${expense.description.orEmpty()} — ${money(expense.amount)}")
            }

            Text("حركات الحساب المحدد", style = MaterialTheme.typography.titleMedium)
            if (uiState.transactions.isEmpty()) {
                Text("لا توجد حركات مسجلة لهذا الحساب.")
            } else {
                uiState.transactions.take(15).forEach { transaction ->
                    val direction = if (transaction.type == "credit") "وارد" else "صادر"
                    Text("$direction — ${transaction.category} — ${money(transaction.amount)} — ${transaction.description.orEmpty()}")
                }
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Text(
                "تنبيه محاسبي: هذه النسخة توفر الحسابات والفواتير والسداد والمصروفات الأساسية. لم تُفعّل بعد إدارة الموردين والديون والمرتجعات والإقفال اليومي والقيود المحاسبية الكاملة.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun htmlEscape(value: String): String = value
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")

private fun internalReceiptHtml(
    receiptNumber: String,
    date: String,
    patientName: String,
    fileNumber: String,
    amountLabel: String,
    amount: Double,
    accountName: String,
    notes: String,
): String = """
    <div style="border:2px solid #16799a;border-radius:10px;padding:12px"><h2 style="text-align:center;margin:8px 0">إيصال استلام داخلي - Internal Receipt</h2>
    <p style="text-align:center;border-bottom:1px solid #347b91;padding-bottom:8px">رقم الإيصال: <b>#${htmlEscape(receiptNumber)}</b> &nbsp; | &nbsp; التاريخ: <b>${htmlEscape(date)}</b></p>
    <table>
      <tr><th>اسم المريض</th><td>${htmlEscape(patientName)}</td></tr>
      <tr><th>رقم الملف</th><td>${htmlEscape(fileNumber)}</td></tr>
      <tr><th>${htmlEscape(amountLabel)}</th><td><b>${money(amount)} ريال</b></td></tr>
      <tr><th>مقابل</th><td>خدمات طبية مسجلة في الفاتورة</td></tr>
      <tr><th>استلم في حساب</th><td>${htmlEscape(accountName)}</td></tr>
      <tr><th>ملاحظات</th><td>${htmlEscape(notes).ifBlank { "—" }}</td></tr>
    </table>
    <table style="margin-top:28px">
      <tr><td style="height:62px;text-align:center">توقيع المستلم<br>________________________</td>
          <td style="text-align:center">توقيع المحاسب<br>________________________</td></tr>
    </table>
    <p style="text-align:center;font-size:9pt;background:#e5f0f5;padding:7px;margin-top:14px">هذا إيصال داخلي غير رسمي - للاستخدام الإداري فقط</p></div>
""".trimIndent()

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
