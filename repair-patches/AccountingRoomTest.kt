package com.imam.muttaqeen.v9.data.accounting

import androidx.room.Room
import com.imam.muttaqeen.v9.data.local.AppDatabase
import com.imam.muttaqeen.v9.data.local.entity.CashAccountEntity
import com.imam.muttaqeen.v9.data.local.entity.ExpenseEntity
import com.imam.muttaqeen.v9.data.local.entity.InvoiceItemEntity
import com.imam.muttaqeen.v9.data.local.entity.PatientEntity
import com.imam.muttaqeen.v9.data.repository.AccountingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AccountingRoomTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: AccountingRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = AccountingRepository(database.accountingDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun openingBalance_isPersistedWithoutRounding() = runBlocking {
        val accountId = repository.addAccount(
            CashAccountEntity(name = "الصندوق", type = "cash", openingBalance = 123.4567),
        )

        assertEquals(123.4567, repository.getAccountBalance(accountId), 0.0)
        assertEquals("الصندوق", repository.getAccounts().single().name)
    }

    @Test
    fun invoicePayment_updatesInvoiceAllocationAndTargetAccount() = runBlocking {
        val patientId = insertPatient()
        val accountId = repository.addAccount(
            CashAccountEntity(name = "الصندوق", type = "cash", openingBalance = 25.5),
        )
        val invoiceId = repository.createInvoice(
            patientId = patientId,
            visitId = null,
            items = listOf(
                InvoiceItemEntity(
                    invoiceId = 0,
                    description = "كشف طبي",
                    quantity = 1.0,
                    unitPrice = 100.25,
                    totalPrice = 100.25,
                ),
            ),
            discount = 0.0,
            notes = null,
        )

        repository.recordPayment(
            invoiceId = invoiceId,
            accountId = accountId,
            amount = 100.25,
            method = "cash",
            receivedBy = null,
        )

        val invoice = repository.getInvoiceById(invoiceId)
        assertNotNull(invoice)
        assertEquals(100.25, invoice!!.paidAmount, 0.0)
        assertEquals("paid", invoice.status)
        assertEquals(1, repository.getPaymentsForInvoice(invoiceId).size)
        assertEquals(1, repository.getAccountTransactions(accountId).size)
        assertEquals(125.75, repository.getAccountBalance(accountId), 0.000001)
    }

    @Test
    fun expenseAboveAvailableBalance_isRejectedAndRollsBackAllRows() {
        val accountId = runBlocking {
            repository.addAccount(
                CashAccountEntity(name = "الصندوق", type = "cash", openingBalance = 40.0),
            )
        }

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.addExpense(
                    ExpenseEntity(
                        category = "مشتريات",
                        description = "مصروف يتجاوز الرصيد",
                        amount = 40.01,
                        accountId = accountId,
                    ),
                )
            }
        }

        runBlocking {
            assertEquals(0, database.accountingDao().observeExpenses().first().size)
            assertEquals(0, repository.getAccountTransactions(accountId).size)
            assertEquals(40.0, repository.getAccountBalance(accountId), 0.0)
        }
    }

    @Test
    fun expenseWithinAvailableBalance_isRecordedAndDebitedExactlyOnce() = runBlocking {
        val accountId = repository.addAccount(
            CashAccountEntity(name = "الصندوق", type = "cash", openingBalance = 100.25),
        )

        repository.addExpense(
            ExpenseEntity(
                category = "مشتريات",
                description = "قرطاسية",
                amount = 17.25,
                accountId = accountId,
            ),
        )

        val expenses = database.accountingDao().observeExpenses().first()
        val transactions = repository.getAccountTransactions(accountId)
        assertEquals(1, expenses.size)
        assertEquals(1, transactions.size)
        assertEquals("debit", transactions.single().type)
        assertEquals(17.25, transactions.single().amount, 0.0)
        assertEquals(83.0, repository.getAccountBalance(accountId), 0.000001)
    }

    private suspend fun insertPatient(): Long =
        database.patientDao().insertPatient(
            PatientEntity(
                uuid = "room-accounting-test-patient",
                fileNumber = "PAT-TEST-0001",
                fullName = "مريض اختبار المحاسبة",
                gender = "male",
            ),
        )
}
