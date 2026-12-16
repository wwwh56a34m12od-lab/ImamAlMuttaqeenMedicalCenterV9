package com.imam.muttaqeen.v9.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.imam.muttaqeen.v9.data.local.AppDatabase
import com.imam.muttaqeen.v9.data.local.entity.MedicineBatchEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineEntity
import com.imam.muttaqeen.v9.data.local.entity.PatientEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionItemEntity
import com.imam.muttaqeen.v9.data.local.entity.VisitEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Room tests against a disposable in-memory AppDatabase.
 * These tests are source drafts only; they have NOT been compiled or executed.
 */
@RunWith(AndroidJUnit4::class)
class PharmacyDaoRoomIntegrationTestPart1 {
    private lateinit var db: AppDatabase
    private lateinit var dao: PharmacyDao

    @Before
    fun setUp() {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.pharmacyDao()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) db.close()
    }

    @Test
    fun partialThenCompleteDispense_updatesPrescriptionOnlyWhenAllQuantityDispensed() = runBlocking {
        val f = fixture(prescribed = 10.0, stock = 20.0)

        dao.dispenseItemFromBatch(f.itemId, f.batchId, 4.0, actorId = null)
        assertEquals(4.0, dao.getDispensedQuantity(f.itemId), 0.000001)
        assertEquals("active", dao.getPrescriptionById(f.prescriptionId)?.status)
        assertEquals(16.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)

        dao.dispenseItemFromBatch(f.itemId, f.batchId, 6.0, actorId = null)
        assertEquals(10.0, dao.getDispensedQuantity(f.itemId), 0.000001)
        assertEquals("dispensed", dao.getPrescriptionById(f.prescriptionId)?.status)
        assertEquals(10.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(2L, countRows("dispensing_records"))
        assertEquals(2L, countRows("medicine_movements"))
    }

    @Test
    fun prescriptionRemainsActiveUntilEveryItemIsFullyDispensed() = runBlocking {
        val f = fixture(prescribed = 3.0, stock = 20.0)
        val secondItemId = dao.insertPrescriptionItem(
            PrescriptionItemEntity(
                prescriptionId = f.prescriptionId,
                medicineId = f.medicineId,
                quantity = 2.0,
            )
        )

        dao.dispenseItemFromBatch(f.itemId, f.batchId, 3.0, actorId = null)
        assertEquals("active", dao.getPrescriptionById(f.prescriptionId)?.status)
        assertEquals(1, dao.countItemsWithRemainingQuantity(f.prescriptionId))

        dao.dispenseItemFromBatch(secondItemId, f.batchId, 2.0, actorId = null)
        assertEquals("dispensed", dao.getPrescriptionById(f.prescriptionId)?.status)
        assertEquals(0, dao.countItemsWithRemainingQuantity(f.prescriptionId))
    }

    @Test
    fun rejectsExpiredBatch() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0, expiry = System.currentTimeMillis() - 1L)
        expectRule(PharmacyFailureReason.BATCH_EXPIRED) {
            dao.dispenseItemFromBatch(f.itemId, f.batchId, 1.0, null)
        }
        assertEquals(10.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(0L, countRows("dispensing_records"))
    }

    @Test
    fun rejectsBatchWithUnknownExpiryAndExcludesItFromValidStock() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0, expiry = null)
        assertTrue(dao.getValidBatches(f.medicineId, System.currentTimeMillis()).none { it.id == f.batchId })
        assertEquals(0.0, dao.getAvailableStock(f.medicineId, System.currentTimeMillis()), 0.000001)
        expectRule(PharmacyFailureReason.BATCH_EXPIRY_UNKNOWN) {
            dao.dispenseItemFromBatch(f.itemId, f.batchId, 1.0, null)
        }
        assertEquals(10.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(0L, countRows("dispensing_records"))
    }

    @Test
    fun dispenseMovementUsesPositiveQuantityAndMovementTypeForDirection() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0)
        dao.dispenseItemFromBatch(f.itemId, f.batchId, 2.5, actorId = null)
        db.openHelper.writableDatabase.query(
            "SELECT movementType, quantity FROM medicine_movements WHERE batchId = ?",
            arrayOf(f.batchId.toString()),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("dispense", cursor.getString(0))
            assertEquals(2.5, cursor.getDouble(1), 0.000001)
            assertTrue("Movement quantities are recorded as positive magnitudes", cursor.getDouble(1) > 0.0)
        }
    }

    @Test
    fun auditUsesOperationActorIdAndNeverDoctorIdByAssumption() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0)
        val actorId = 8765L
        dao.dispenseItemFromBatch(f.itemId, f.batchId, 1.0, actorId)
        db.openHelper.writableDatabase.query(
            "SELECT userId FROM audit_logs WHERE action = 'PHARMACY_ITEM_DISPENSED'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(actorId, cursor.getLong(0))
        }
    }

    private suspend fun fixture(
        prescribed: Double,
        stock: Double,
        expiry: Long? = System.currentTimeMillis() + 86_400_000L,
    ): Fixture {
        val patientId = db.patientDao().insertPatient(
            PatientEntity(
                uuid = "patient-test-1",
                fileNumber = "PAT-TEST-1",
                fullName = "مريض اختبار",
                gender = "male",
            )
        )
        val visitId = db.visitDao().insertVisit(
            VisitEntity(uuid = "visit-test-1", patientId = patientId)
        )
        val medicineId = dao.insertMedicine(
            MedicineEntity(code = "MED-TEST", nameAr = "دواء اختبار", nameEn = "Test medicine")
        )
        val batchId = dao.insertBatch(
            MedicineBatchEntity(
                medicineId = medicineId,
                batchNumber = "BATCH-TEST",
                expiryDate = expiry,
                quantity = stock,
            )
        )
        val prescriptionId = dao.insertPrescription(
            PrescriptionEntity(patientId = patientId, visitId = visitId)
        )
        val itemId = dao.insertPrescriptionItem(
            PrescriptionItemEntity(
                prescriptionId = prescriptionId,
                medicineId = medicineId,
                quantity = prescribed,
            )
        )
        return Fixture(prescriptionId, itemId, medicineId, batchId)
    }

    private fun countRows(table: String): Long {
        require(table in setOf("dispensing_records", "medicine_movements", "audit_logs"))
        db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM $table").use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getLong(0)
        }
    }

    private suspend fun expectRule(reason: PharmacyFailureReason, block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertNotNull("Expected PharmacyRuleException($reason)", error)
        assertTrue("Expected PharmacyRuleException but got $error", error is PharmacyRuleException)
        assertEquals(reason, (error as PharmacyRuleException).reason)
    }

    private data class Fixture(
        val prescriptionId: Long,
        val itemId: Long,
        val medicineId: Long,
        val batchId: Long,
    )
}