package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.AuditLogEntity
import com.imam.muttaqeen.v9.data.local.entity.DispensingRecordEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineBatchEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineCategoryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineMovementEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionItemEntity
import com.imam.muttaqeen.v9.data.local.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

/** Projection used only inside the dispensing transaction; it does not change the Room schema. */
data class PrescriptionDispenseContext(
    val itemId: Long,
    val prescriptionId: Long,
    val medicineId: Long,
    val prescribedQuantity: Double,
    val prescriptionStatus: String,
    val patientId: Long,
)

enum class PharmacyFailureReason {
    INVALID_QUANTITY,
    PRESCRIPTION_ITEM_NOT_FOUND,
    PRESCRIPTION_NOT_ACTIVE,
    QUANTITY_EXCEEDS_REMAINING,
    BATCH_NOT_FOUND,
    BATCH_MEDICINE_MISMATCH,
    BATCH_EXPIRED,
    BATCH_EXPIRY_UNKNOWN,
    INSUFFICIENT_STOCK,
}

class PharmacyRuleException(val reason: PharmacyFailureReason) : IllegalStateException(reason.name)

@Dao
interface PharmacyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedicine(medicine: MedicineEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: MedicineCategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: MedicineBatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPrescription(prescription: PrescriptionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrescriptionItem(item: PrescriptionItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDispensing(record: DispensingRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMovement(movement: MedicineMovementEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AuditLogEntity): Long

    @Query("SELECT * FROM medicines WHERE isActive = 1 ORDER BY nameAr")
    fun observeMedicines(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun getMedicineById(id: Long): MedicineEntity?

    @Query("SELECT * FROM medicines WHERE nameAr LIKE '%' || :query || '%' OR nameEn LIKE '%' || :query || '%' OR code LIKE '%' || :query || '%' ORDER BY nameAr")
    fun searchMedicines(query: String): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicine_categories ORDER BY nameAr")
    suspend fun getCategories(): List<MedicineCategoryEntity>

    @Query("SELECT * FROM suppliers ORDER BY name")
    suspend fun getSuppliers(): List<SupplierEntity>

    @Query("SELECT * FROM medicine_batches WHERE medicineId = :medicineId ORDER BY expiryDate")
    suspend fun getBatches(medicineId: Long): List<MedicineBatchEntity>

    @Query("SELECT * FROM medicine_batches WHERE medicineId = :medicineId AND expiryDate > :now ORDER BY expiryDate")
    suspend fun getValidBatches(medicineId: Long, now: Long): List<MedicineBatchEntity>

    @Query("SELECT * FROM prescriptions WHERE patientId = :patientId ORDER BY prescribedAt DESC")
    fun observePrescriptions(patientId: Long): Flow<List<PrescriptionEntity>>

    @Query("SELECT * FROM prescriptions WHERE status = 'active' ORDER BY prescribedAt DESC")
    fun observeActivePrescriptions(): Flow<List<PrescriptionEntity>>

    @Query("SELECT * FROM prescriptions WHERE id = :id")
    suspend fun getPrescriptionById(id: Long): PrescriptionEntity?

    @Query("SELECT patientId FROM visits WHERE id = :visitId")
    suspend fun getVisitPatientId(visitId: Long): Long?

    @Query("SELECT * FROM prescription_items WHERE prescriptionId = :prescriptionId ORDER BY id")
    suspend fun getPrescriptionItems(prescriptionId: Long): List<PrescriptionItemEntity>

    @Query("SELECT * FROM medicine_movements WHERE medicineId = :medicineId ORDER BY timestamp DESC")
    suspend fun getMovements(medicineId: Long): List<MedicineMovementEntity>

    @Query("SELECT * FROM medicine_batches WHERE expiryDate IS NOT NULL AND expiryDate BETWEEN :now AND :soon ORDER BY expiryDate")
    suspend fun getExpiringBatches(now: Long, soon: Long): List<MedicineBatchEntity>

    @Query("SELECT * FROM medicine_batches WHERE expiryDate IS NOT NULL AND expiryDate < :now ORDER BY expiryDate")
    suspend fun getExpiredBatches(now: Long): List<MedicineBatchEntity>

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM medicine_batches WHERE medicineId = :medicineId AND expiryDate IS NOT NULL AND expiryDate > :now")
    suspend fun getAvailableStock(medicineId: Long, now: Long): Double

    @Query("SELECT * FROM medicine_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatchById(batchId: Long): MedicineBatchEntity?

    @Query("SELECT pi.id AS itemId, pi.prescriptionId AS prescriptionId, pi.medicineId AS medicineId, pi.quantity AS prescribedQuantity, p.status AS prescriptionStatus, p.patientId AS patientId FROM prescription_items pi INNER JOIN prescriptions p ON p.id = pi.prescriptionId WHERE pi.id = :itemId LIMIT 1")
    suspend fun getDispenseContext(itemId: Long): PrescriptionDispenseContext?

    @Query("SELECT COALESCE(SUM(quantity), 0) FROM dispensing_records WHERE prescriptionItemId = :itemId")
    suspend fun getDispensedQuantity(itemId: Long): Double

    @Query("SELECT COUNT(*) FROM prescription_items pi WHERE pi.prescriptionId = :prescriptionId AND COALESCE((SELECT SUM(dr.quantity) FROM dispensing_records dr WHERE dr.prescriptionItemId = pi.id), 0) + 0.000001 < pi.quantity")
    suspend fun countItemsWithRemainingQuantity(prescriptionId: Long): Int

    /** Atomic compare-and-decrement: concurrent requests cannot take the same stock twice. */
    @Query("UPDATE medicine_batches SET quantity = quantity - :quantity WHERE id = :batchId AND medicineId = :medicineId AND quantity >= :quantity AND expiryDate IS NOT NULL AND expiryDate > :now")
    suspend fun decrementBatchStockIfAvailable(batchId: Long, medicineId: Long, quantity: Double, now: Long): Int

    @Query("UPDATE prescriptions SET status = :next WHERE id = :id AND status = :expected")
    suspend fun compareAndSetPrescriptionStatus(id: Long, expected: String, next: String): Int

    @Transaction
    suspend fun createPrescriptionWithItems(
        prescription: PrescriptionEntity,
        items: List<PrescriptionItemEntity>,
        actorId: Long?,
    ): Long {
        require(items.isNotEmpty()) { "Prescription must contain at least one item" }
        require(items.all { it.quantity.isFinite() && it.quantity > 0.0 }) { "Prescription quantities must be positive" }
        if (prescription.visitId != null) {
            require(getVisitPatientId(prescription.visitId) == prescription.patientId) {
                "Visit does not belong to this patient"
            }
        }
        val id = insertPrescription(prescription)
        items.forEach { insertPrescriptionItem(it.copy(prescriptionId = id)) }
        insertAuditLog(
            AuditLogEntity(
                userId = actorId,
                action = "PRESCRIPTION_CREATED",
                entityType = "prescription",
                entityId = id,
            )
        )
        return id
    }

    /**
     * One SQLite transaction covers stock decrement, dispensing record, movement, audit,
     * and automatic prescription completion. Any thrown exception rolls all of them back.
     */
    @Transaction
    suspend fun dispenseItemFromBatch(
        prescriptionItemId: Long,
        batchId: Long,
        quantity: Double,
        actorId: Long?,
    ): Long {
        if (!quantity.isFinite() || quantity <= 0.0) {
            throw PharmacyRuleException(PharmacyFailureReason.INVALID_QUANTITY)
        }
        val context = getDispenseContext(prescriptionItemId)
            ?: throw PharmacyRuleException(PharmacyFailureReason.PRESCRIPTION_ITEM_NOT_FOUND)
        if (context.prescriptionStatus != "active") {
            throw PharmacyRuleException(PharmacyFailureReason.PRESCRIPTION_NOT_ACTIVE)
        }
        val remaining = context.prescribedQuantity - getDispensedQuantity(prescriptionItemId)
        if (quantity > remaining + 0.000001) {
            throw PharmacyRuleException(PharmacyFailureReason.QUANTITY_EXCEEDS_REMAINING)
        }
        val batch = getBatchById(batchId)
            ?: throw PharmacyRuleException(PharmacyFailureReason.BATCH_NOT_FOUND)
        if (batch.medicineId != context.medicineId) {
            throw PharmacyRuleException(PharmacyFailureReason.BATCH_MEDICINE_MISMATCH)
        }
        val now = System.currentTimeMillis()
        val expiryDate = batch.expiryDate
            ?: throw PharmacyRuleException(PharmacyFailureReason.BATCH_EXPIRY_UNKNOWN)
        if (expiryDate <= now) {
            throw PharmacyRuleException(PharmacyFailureReason.BATCH_EXPIRED)
        }
        val changed = decrementBatchStockIfAvailable(batchId, context.medicineId, quantity, now)
        if (changed != 1) {
            throw PharmacyRuleException(PharmacyFailureReason.INSUFFICIENT_STOCK)
        }

        val dispensingId = insertDispensing(
            DispensingRecordEntity(
                prescriptionItemId = prescriptionItemId,
                batchId = batchId,
                quantity = quantity,
                dispensedBy = actorId,
                dispensedAt = now,
            )
        )
        insertMovement(
            MedicineMovementEntity(
                medicineId = context.medicineId,
                batchId = batchId,
                movementType = "dispense",
                quantity = quantity,
                referenceId = dispensingId,
                timestamp = now,
                notes = "prescriptionId=${context.prescriptionId}; itemId=$prescriptionItemId",
            )
        )
        insertAuditLog(
            AuditLogEntity(
                userId = actorId,
                action = "PHARMACY_ITEM_DISPENSED",
                entityType = "dispensing_record",
                entityId = dispensingId,
                details = "prescription=${context.prescriptionId}; item=$prescriptionItemId; medicine=${context.medicineId}; batch=$batchId; quantity=$quantity",
                timestamp = now,
            )
        )

        if (countItemsWithRemainingQuantity(context.prescriptionId) == 0) {
            val statusChanged = compareAndSetPrescriptionStatus(
                context.prescriptionId,
                expected = "active",
                next = "dispensed",
            )
            if (statusChanged != 1) {
                throw PharmacyRuleException(PharmacyFailureReason.PRESCRIPTION_NOT_ACTIVE)
            }
            insertAuditLog(
                AuditLogEntity(
                    userId = actorId,
                    action = "PRESCRIPTION_DISPENSED",
                    entityType = "prescription",
                    entityId = context.prescriptionId,
                    timestamp = now,
                )
            )
        }
        return dispensingId
    }

    @Transaction
    suspend fun transitionPrescription(id: Long, next: String, actorId: Long?): Boolean {
        val current = getPrescriptionById(id) ?: return false
        val allowed = current.status == "active" && next == "cancelled"
        if (!allowed) return false
        val changed = compareAndSetPrescriptionStatus(id, current.status, next)
        if (changed != 1) return false
        insertAuditLog(
            AuditLogEntity(
                userId = actorId,
                action = "PRESCRIPTION_${next.uppercase()}",
                entityType = "prescription",
                entityId = id,
                details = "${current.status}->$next",
            )
        )
        return true
    }
}
