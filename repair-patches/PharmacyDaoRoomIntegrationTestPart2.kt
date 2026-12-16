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
class PharmacyDaoRoomIntegrationTestPart2 {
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
    fun prescriptionCreationAuditDoesNotTreatDoctorIdAsUserId() = runBlocking {
        val patientId = db.patientDao().insertPatient(
            PatientEntity(
                uuid = "patient-audit-test",
                fileNumber = "PAT-AUDIT-1",
                fullName = "مريض التدقيق",
                gender = "male",
            )
        )
        val medicineId = dao.insertMedicine(
            MedicineEntity(code = "MED-AUDIT", nameAr = "دواء التدقيق", nameEn = "Audit medicine")
        )
        dao.createPrescriptionWithItems(
            prescription = PrescriptionEntity(patientId = patientId, doctorId = 777L),
            items = listOf(PrescriptionItemEntity(prescriptionId = 0L, medicineId = medicineId, quantity = 1.0)),
            actorId = null,
        )
        db.openHelper.writableDatabase.query(
            "SELECT userId FROM audit_logs WHERE action = 'PRESCRIPTION_CREATED'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue("Unknown operating user must remain SQL NULL", cursor.isNull(0))
        }
    }

    @Test
    fun rejectsBatchForDifferentMedicine() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0)
        val otherMedicineId = dao.insertMedicine(MedicineEntity(code = "MED-OTHER", nameAr = "دواء آخر", nameEn = "Other medicine"))
        val otherBatchId = dao.insertBatch(
            MedicineBatchEntity(medicineId = otherMedicineId, batchNumber = "OTHER-1", quantity = 10.0)
        )
        expectRule(PharmacyFailureReason.BATCH_MEDICINE_MISMATCH) {
            dao.dispenseItemFromBatch(f.itemId, otherBatchId, 1.0, null)
        }
        assertEquals(10.0, dao.getBatchById(otherBatchId)?.quantity ?: -1.0, 0.000001)
    }

    @Test
    fun rejectsInsufficientStock() = runBlocking {
        val f = fixture(prescribed = 8.0, stock = 3.0)
        expectRule(PharmacyFailureReason.INSUFFICIENT_STOCK) {
            dao.dispenseItemFromBatch(f.itemId, f.batchId, 4.0, null)
        }
        assertEquals(3.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(0L, countRows("dispensing_records"))
    }

    @Test
    fun concurrentRequestsCannotOversellBatch() = runBlocking {
        val f = fixture(prescribed = 20.0, stock = 10.0)
        val first = async(Dispatchers.IO) {
            runCatching { dao.dispenseItemFromBatch(f.itemId, f.batchId, 7.0, null) }
        }
        val second = async(Dispatchers.IO) {
            runCatching { dao.dispenseItemFromBatch(f.itemId, f.batchId, 7.0, null) }
        }
        val outcomes = listOf(first.await(), second.await())
        assertEquals(1, outcomes.count { it.isSuccess })
        assertEquals(1, outcomes.count { it.exceptionOrNull() is PharmacyRuleException })
        assertEquals(3.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(7.0, dao.getDispensedQuantity(f.itemId), 0.000001)
        assertEquals(1L, countRows("dispensing_records"))
    }

    @Test
    fun movementInsertFailureRollsBackStockAndDispensing() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_movement BEFORE INSERT ON medicine_movements " +
                "BEGIN SELECT RAISE(ABORT, 'forced movement failure'); END"
        )
        val result = runCatching { dao.dispenseItemFromBatch(f.itemId, f.batchId, 2.0, null) }
        assertTrue(result.isFailure)
        assertEquals(10.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(0.0, dao.getDispensedQuantity(f.itemId), 0.000001)
        assertEquals(0L, countRows("dispensing_records"))
        assertEquals(0L, countRows("medicine_movements"))
        assertEquals(0L, countRows("audit_logs"))
    }

    @Test
    fun auditInsertFailureRollsBackStockDispensingAndMovement() = runBlocking {
        val f = fixture(prescribed = 5.0, stock = 10.0)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_dispense_audit BEFORE INSERT ON audit_logs " +
                "WHEN NEW.action = 'PHARMACY_ITEM_DISPENSED' " +
                "BEGIN SELECT RAISE(ABORT, 'forced audit failure'); END"
        )
        val result = runCatching { dao.dispenseItemFromBatch(f.itemId, f.batchId, 2.0, actorId = null) }
        assertTrue(result.isFailure)
        assertEquals(10.0, dao.getBatchById(f.batchId)?.quantity ?: -1.0, 0.000001)
        assertEquals(0.0, dao.getDispensedQuantity(f.itemId), 0.000001)
        assertEquals(0L, countRows("dispensing_records"))
        assertEquals(0L, countRows("medicine_movements"))
        assertEquals(0L, countRows("audit_logs"))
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