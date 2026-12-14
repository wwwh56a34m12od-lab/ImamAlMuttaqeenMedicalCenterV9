package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountingDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertSale(sale: SaleEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSaleItem(item: SaleItemEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertInvoice(invoice: PatientInvoiceEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertInvoiceItem(item: InvoiceItemEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertPayment(payment: PaymentEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPaymentAllocation(allocation: PaymentAllocationEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertAccount(account: CashAccountEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTransaction(transaction: AccountTransactionEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertExpense(expense: ExpenseEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertParty(party: FinancialPartyEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertCreditor(creditor: CreditorEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDebtor(debtor: DebtorEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertFinancialTransaction(transaction: FinancialTransactionEntity): Long

    @Query("SELECT * FROM patient_invoices WHERE patientId = :patientId ORDER BY invoiceDate DESC")
    fun observeInvoicesForPatient(patientId: Long): Flow<List<PatientInvoiceEntity>>
    @Query("SELECT * FROM patient_invoices ORDER BY invoiceDate DESC")
    fun observeAllInvoices(): Flow<List<PatientInvoiceEntity>>
    @Query("SELECT * FROM patient_invoices WHERE id = :id")
    suspend fun getInvoiceById(id: Long): PatientInvoiceEntity?
    @Query("SELECT * FROM invoice_items WHERE invoiceId = :invoiceId")
    suspend fun getInvoiceItems(invoiceId: Long): List<InvoiceItemEntity>
    @Query("SELECT * FROM payments WHERE invoiceId = :invoiceId ORDER BY paymentDate DESC")
    suspend fun getPaymentsForInvoice(invoiceId: Long): List<PaymentEntity>
    @Query("SELECT * FROM cash_accounts WHERE isActive = 1 ORDER BY name")
    suspend fun getAccounts(): List<CashAccountEntity>
    @Query("SELECT * FROM account_transactions WHERE accountId = :accountId ORDER BY timestamp DESC")
    suspend fun getAccountTransactions(accountId: Long): List<AccountTransactionEntity>
    @Query("""SELECT COALESCE((SELECT openingBalance FROM cash_accounts WHERE id = :accountId), 0) +
        COALESCE((SELECT SUM(CASE WHEN type='credit' THEN amount ELSE -amount END)
        FROM account_transactions WHERE accountId = :accountId AND isVoided = 0), 0)""")
    suspend fun getAccountBalance(accountId: Long): Double
    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>
    @Query("SELECT * FROM expenses WHERE expenseDate BETWEEN :from AND :to ORDER BY expenseDate DESC")
    suspend fun getExpensesBetween(from: Long, to: Long): List<ExpenseEntity>
    @Query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expenseDate BETWEEN :from AND :to")
    suspend fun getTotalExpensesBetween(from: Long, to: Long): Double
    @Query("SELECT * FROM sales ORDER BY saleDate DESC")
    fun observeSales(): Flow<List<SaleEntity>>
    @Query("SELECT * FROM sales WHERE id = :id")
    suspend fun getSaleById(id: Long): SaleEntity?
    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItems(saleId: Long): List<SaleItemEntity>
    @Query("SELECT * FROM financial_parties ORDER BY name")
    suspend fun getParties(): List<FinancialPartyEntity>
    @Query("SELECT * FROM creditors")
    suspend fun getCreditors(): List<CreditorEntity>
    @Query("SELECT * FROM debtors")
    suspend fun getDebtors(): List<DebtorEntity>
    @Query("SELECT * FROM financial_transactions WHERE partyId = :partyId ORDER BY transactionDate DESC")
    suspend fun getPartyTransactions(partyId: Long): List<FinancialTransactionEntity>
    @Query("UPDATE account_transactions SET isVoided = 1, voidReason = :reason WHERE id = :transactionId")
    suspend fun voidTransaction(transactionId: Long, reason: String)
    @Query("UPDATE financial_transactions SET isVoided = 1, voidReason = :reason WHERE id = :transactionId")
    suspend fun voidFinancialTransaction(transactionId: Long, reason: String)
    @Query("UPDATE patient_invoices SET paidAmount = :paidAmount, status = :status WHERE id = :invoiceId")
    suspend fun updateInvoicePaymentState(invoiceId: Long, paidAmount: Double, status: String)

    @Transaction
    suspend fun createInvoiceWithItems(invoice: PatientInvoiceEntity, items: List<InvoiceItemEntity>): Long {
        require(items.isNotEmpty()) { "لا يمكن إنشاء فاتورة بلا بنود" }
        val invoiceId = insertInvoice(invoice)
        items.forEach { insertInvoiceItem(it.copy(invoiceId = invoiceId)) }
        return invoiceId
    }

    @Transaction
    suspend fun createSaleWithItems(sale: SaleEntity, items: List<SaleItemEntity>): Long {
        require(items.isNotEmpty()) { "لا يمكن إنشاء عملية بيع بلا بنود" }
        val saleId = insertSale(sale)
        items.forEach { insertSaleItem(it.copy(saleId = saleId)) }
        return saleId
    }

    @Transaction
    suspend fun recordPayment(payment: PaymentEntity, allocation: PaymentAllocationEntity): Long {
        val invoiceId = allocation.invoiceId
        val invoice = getInvoiceById(invoiceId) ?: error("الفاتورة غير موجودة")
        require(invoice.status != "cancelled") { "لا يمكن السداد على فاتورة ملغاة" }
        require(payment.amount.isFinite() && payment.amount > 0.0) { "مبلغ السداد غير صالح" }
        require(payment.invoiceId == invoiceId) { "رقم الفاتورة في السداد غير متطابق" }
        require(kotlin.math.abs(payment.amount - allocation.amount) < 0.000001) { "قيمة التخصيص لا تطابق مبلغ السداد" }
        val due = (invoice.totalAmount - invoice.discount).coerceAtLeast(0.0)
        val paidBefore = maxOf(invoice.paidAmount, getPaymentsForInvoice(invoiceId).sumOf { it.amount })
        require(paidBefore + payment.amount <= due + 0.000001) { "مبلغ السداد يتجاوز الرصيد المتبقي" }
        val paymentId = insertPayment(payment)
        insertPaymentAllocation(allocation.copy(paymentId = paymentId))
        val paidAfter = (paidBefore + payment.amount).coerceAtMost(due)
        val status = when {
            paidAfter >= due - 0.000001 -> "paid"
            paidAfter > 0.0 -> "partial"
            else -> "unpaid"
        }
        updateInvoicePaymentState(invoiceId, paidAfter, status)
        payment.accountId?.let { accountId ->
            insertTransaction(AccountTransactionEntity(
                accountId = accountId, type = "credit", amount = payment.amount,
                category = "invoice_payment", referenceId = invoiceId,
                description = "دفعة فاتورة ${invoice.invoiceNumber}",
            ))
        }
        return paymentId
    }

    @Transaction
    suspend fun recordExpense(expense: ExpenseEntity): Long {
        require(expense.amount.isFinite() && expense.amount > 0.0) { "قيمة المصروف يجب أن تكون أكبر من صفر" }
        require(expense.category.isNotBlank()) { "تصنيف المصروف مطلوب" }
        expense.accountId?.let { accountId ->
            val availableBalance = getAccountBalance(accountId)
            require(availableBalance + 0.000001 >= expense.amount) {
                "رصيد الحساب غير كافٍ لتسجيل هذا المصروف"
            }
        }
        val expenseId = insertExpense(expense)
        expense.accountId?.let { accountId ->
            insertTransaction(AccountTransactionEntity(
                accountId = accountId, type = "debit", amount = expense.amount,
                category = "expense", referenceId = expenseId,
                description = expense.description?.takeIf { it.isNotBlank() } ?: expense.category,
            ))
        }
        return expenseId
    }
}
