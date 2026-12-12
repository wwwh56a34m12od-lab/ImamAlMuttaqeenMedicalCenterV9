package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.AccountingDao
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import kotlin.math.abs

class AccountingRepository(private val dao: AccountingDao) {
    suspend fun createInvoice(
        patientId: Long,
        visitId: Long?,
        items: List<InvoiceItemEntity>,
        discount: Double,
        notes: String?,
    ): Long {
        require(patientId > 0L) { "ملف المريض غير صالح" }
        validateInvoiceItems(items)
        val total = items.sumOf { it.totalPrice }
        require(discount.isFinite() && discount >= 0.0 && discount <= total) { "الخصم غير صالح" }
        val invoice = PatientInvoiceEntity(
            invoiceNumber = "INV-" + UUID.randomUUID().toString().take(8).uppercase(),
            patientId = patientId,
            visitId = visitId,
            totalAmount = total,
            discount = discount,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
        )
        return dao.createInvoiceWithItems(invoice, items)
    }

    suspend fun recordPayment(invoiceId: Long, accountId: Long?, amount: Double, method: String, receivedBy: Long?) {
        require(invoiceId > 0L) { "رقم الفاتورة غير صالح" }
        require(amount.isFinite() && amount > 0.0) { "أدخل مبلغاً صحيحاً أكبر من صفر" }
        require(method.isNotBlank()) { "طريقة السداد مطلوبة" }
        val payment = PaymentEntity(
            invoiceId = invoiceId, accountId = accountId, amount = amount,
            paymentMethod = method.trim(), receivedBy = receivedBy,
        )
        dao.recordPayment(payment, PaymentAllocationEntity(paymentId = 0, invoiceId = invoiceId, amount = amount))
    }

    fun observeInvoicesForPatient(patientId: Long): Flow<List<PatientInvoiceEntity>> = dao.observeInvoicesForPatient(patientId)
    fun observeAllInvoices(): Flow<List<PatientInvoiceEntity>> = dao.observeAllInvoices()
    suspend fun getInvoiceById(id: Long): PatientInvoiceEntity? = dao.getInvoiceById(id)
    suspend fun getInvoiceItems(invoiceId: Long) = dao.getInvoiceItems(invoiceId)
    suspend fun getPaymentsForInvoice(invoiceId: Long) = dao.getPaymentsForInvoice(invoiceId)
    suspend fun getAccounts(): List<CashAccountEntity> = dao.getAccounts()

    suspend fun addAccount(account: CashAccountEntity): Long {
        require(account.name.isNotBlank()) { "اسم الحساب مطلوب" }
        require(account.openingBalance.isFinite() && account.openingBalance >= 0.0) { "الرصيد الافتتاحي غير صالح" }
        require(account.type in setOf("cash", "wallet", "bank", "mobile")) { "نوع الحساب غير معروف" }
        return dao.insertAccount(account.copy(name = account.name.trim()))
    }

    suspend fun getAccountTransactions(accountId: Long) = dao.getAccountTransactions(accountId)
    suspend fun getAccountBalance(accountId: Long): Double = dao.getAccountBalance(accountId)

    suspend fun addExpense(expense: ExpenseEntity): Long {
        require(expense.category.isNotBlank()) { "تصنيف المصروف مطلوب" }
        require(expense.amount.isFinite() && expense.amount > 0.0) { "قيمة المصروف غير صالحة" }
        return dao.recordExpense(expense.copy(category = expense.category.trim()))
    }

    fun observeExpenses(): Flow<List<ExpenseEntity>> = dao.observeExpenses()
    suspend fun getExpensesBetween(from: Long, to: Long) = dao.getExpensesBetween(from, to)
    suspend fun getTotalExpensesBetween(from: Long, to: Long): Double = dao.getTotalExpensesBetween(from, to)

    suspend fun createSale(items: List<SaleItemEntity>, discount: Double, notes: String?): Long {
        require(items.isNotEmpty()) { "أضف بنداً واحداً على الأقل" }
        items.forEachIndexed { index, item ->
            require(item.description.isNotBlank()) { "وصف البند رقم ${index + 1} مطلوب" }
            require(item.quantity.isFinite() && item.quantity > 0.0) { "كمية البند رقم ${index + 1} غير صالحة" }
            require(item.unitPrice.isFinite() && item.unitPrice >= 0.0) { "سعر البند رقم ${index + 1} غير صالح" }
            require(item.totalPrice.isFinite() && item.totalPrice >= 0.0) { "إجمالي البند رقم ${index + 1} غير صالح" }
            require(abs(item.quantity * item.unitPrice - item.totalPrice) < 0.02) { "إجمالي البند رقم ${index + 1} لا يطابق الكمية والسعر" }
        }
        val total = items.sumOf { it.totalPrice }
        require(total.isFinite() && total > 0.0) { "إجمالي البيع غير صالح" }
        require(discount.isFinite() && discount >= 0.0 && discount <= total) { "الخصم غير صالح" }
        val sale = SaleEntity(
            invoiceNumber = "SALE-" + UUID.randomUUID().toString().take(8).uppercase(),
            totalAmount = total, discount = discount,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
        )
        return dao.createSaleWithItems(sale, items)
    }

    fun observeSales(): Flow<List<SaleEntity>> = dao.observeSales()
    suspend fun getSaleById(id: Long): SaleEntity? = dao.getSaleById(id)
    suspend fun getSaleItems(saleId: Long) = dao.getSaleItems(saleId)
    suspend fun addTransaction(transaction: AccountTransactionEntity): Long {
        require(transaction.amount.isFinite() && transaction.amount > 0.0) { "قيمة الحركة غير صالحة" }
        require(transaction.type == "credit" || transaction.type == "debit") { "نوع الحركة غير صالح" }
        return dao.insertTransaction(transaction)
    }
    suspend fun voidTransaction(transactionId: Long, reason: String) {
        require(transactionId > 0L && reason.isNotBlank()) { "سبب الإلغاء مطلوب" }
        dao.voidTransaction(transactionId, reason.trim())
    }

    private fun validateInvoiceItems(items: List<InvoiceItemEntity>) {
        require(items.isNotEmpty()) { "لا يمكن إنشاء فاتورة بلا بنود" }
        items.forEachIndexed { index, item ->
            require(item.description.isNotBlank()) { "وصف البند رقم ${index + 1} مطلوب" }
            require(item.quantity.isFinite() && item.quantity > 0.0) { "كمية البند رقم ${index + 1} غير صالحة" }
            require(item.unitPrice.isFinite() && item.unitPrice >= 0.0) { "سعر البند رقم ${index + 1} غير صالح" }
            require(item.totalPrice.isFinite() && item.totalPrice >= 0.0) { "إجمالي البند رقم ${index + 1} غير صالح" }
            require(abs(item.quantity * item.unitPrice - item.totalPrice) < 0.02) { "إجمالي البند رقم ${index + 1} لا يطابق الكمية والسعر" }
        }
        require(items.sumOf { it.totalPrice }.isFinite()) { "إجمالي الفاتورة غير صالح" }
    }
}
