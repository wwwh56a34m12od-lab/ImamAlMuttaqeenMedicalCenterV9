package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PharmacyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMedicine(medicine: MedicineEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertCategory(category: MedicineCategoryEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBatch(batch: MedicineBatchEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSupplier(supplier: SupplierEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertPrescription(prescription: PrescriptionEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPrescriptionItem(item: PrescriptionItemEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDispensing(record: DispensingRecordEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMovement(movement: MedicineMovementEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertInventory(inventory: InventoryEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertInventoryMovement(movement: InventoryMovementEntity): Long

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
    @Query("SELECT * FROM medicine_batches WHERE medicineId = :medicineId AND (expiryDate IS NULL OR expiryDate > :now) AND quantity > 0 ORDER BY CASE WHEN expiryDate IS NULL THEN 1 ELSE 0 END, expiryDate")
    suspend fun getValidBatches(medicineId: Long, now: Long): List<MedicineBatchEntity>
    @Query("SELECT * FROM prescriptions WHERE patientId = :patientId ORDER BY prescribedAt DESC")
    fun observePrescriptions(patientId: Long): Flow<List<PrescriptionEntity>>
    @Query("SELECT * FROM prescriptions WHERE id = :id")
    suspend fun getPrescriptionById(id: Long): PrescriptionEntity?
    @Query("SELECT * FROM prescription_items WHERE prescriptionId = :prescriptionId")
    suspend fun getPrescriptionItems(prescriptionId: Long): List<PrescriptionItemEntity>
    @Query("SELECT * FROM prescription_items WHERE id = :itemId LIMIT 1")
    suspend fun getPrescriptionItemById(itemId: Long): PrescriptionItemEntity?
    @Query("SELECT * FROM medicine_movements WHERE medicineId = :medicineId ORDER BY timestamp DESC")
    suspend fun getMovements(medicineId: Long): List<MedicineMovementEntity>
    @Query("SELECT * FROM medicine_batches WHERE expiryDate IS NOT NULL AND expiryDate BETWEEN :now AND :soon AND quantity > 0")
    suspend fun getExpiringBatches(now: Long, soon: Long): List<MedicineBatchEntity>
    @Query("SELECT * FROM medicine_batches WHERE expiryDate IS NOT NULL AND expiryDate < :now AND quantity > 0")
    suspend fun getExpiredBatches(now: Long): List<MedicineBatchEntity>
    @Query("SELECT SUM(quantity) FROM medicine_batches WHERE medicineId = :medicineId AND (expiryDate IS NULL OR expiryDate > :now)")
    suspend fun getAvailableStock(medicineId: Long, now: Long): Double?
    @Query("SELECT * FROM medicine_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatchById(batchId: Long): MedicineBatchEntity?
    @Query("SELECT * FROM inventory WHERE medicineId = :medicineId LIMIT 1")
    suspend fun getInventoryForMedicine(medicineId: Long): InventoryEntity?
    @Query("UPDATE inventory SET totalQuantity = :total, availableQuantity = :available, updatedAt = :now WHERE medicineId = :medicineId")
    suspend fun updateInventoryForMedicine(medicineId: Long, total: Double, available: Double, now: Long): Int
    @Query("UPDATE medicine_batches SET quantity = quantity - :quantity WHERE id = :batchId AND medicineId = :medicineId AND quantity >= :quantity AND (expiryDate IS NULL OR expiryDate > :now)")
    suspend fun decrementBatchStock(batchId: Long, medicineId: Long, quantity: Double, now: Long): Int
    @Query("SELECT COALESCE(SUM(quantity), 0) FROM dispensing_records WHERE prescriptionItemId = :itemId")
    suspend fun getDispensedQuantity(itemId: Long): Double
    @Query("SELECT COUNT(*) FROM prescription_items pi WHERE pi.prescriptionId = :prescriptionId AND (SELECT COALESCE(SUM(dr.quantity), 0) FROM dispensing_records dr WHERE dr.prescriptionItemId = pi.id) < pi.quantity")
    suspend fun getUndispensedItemCount(prescriptionId: Long): Int

    @Transaction
    suspend fun dispensePrescriptionItemFromValidBatches(
        prescriptionItemId: Long,
        dispensedBy: Long?,
        now: Long,
    ): Boolean {
        val item = getPrescriptionItemById(prescriptionItemId) ?: return false
        val prescription = getPrescriptionById(item.prescriptionId) ?: return false
        if (prescription.status != "active") return false
        val remaining = item.quantity - getDispensedQuantity(item.id)
        if (!remaining.isFinite() || remaining <= 0.000001) return false
        val batches = getValidBatches(item.medicineId, now)
        if (batches.sumOf { it.quantity } + 0.000001 < remaining) return false
        val inventory = getInventoryForMedicine(item.medicineId) ?: return false
        if (inventory.availableQuantity + 0.000001 < remaining || inventory.totalQuantity + 0.000001 < remaining) return false

        var needed = remaining
        val allocations = mutableListOf<Pair<MedicineBatchEntity, Double>>()
        for (batch in batches) {
            if (needed <= 0.000001) break
            val take = minOf(batch.quantity, needed)
            if (take > 0.0) allocations += batch to take
            needed -= take
        }
        if (needed > 0.000001) return false

        allocations.forEach { (batch, take) ->
            check(decrementBatchStock(batch.id, item.medicineId, take, now) == 1)
            insertDispensing(DispensingRecordEntity(
                prescriptionItemId = item.id,
                batchId = batch.id,
                quantity = take,
                dispensedBy = dispensedBy,
                dispensedAt = now,
            ))
            insertMovement(MedicineMovementEntity(
                medicineId = item.medicineId,
                batchId = batch.id,
                movementType = "dispense",
                quantity = take,
                referenceId = prescription.id,
                timestamp = now,
                notes = "Prescription #${prescription.id}",
            ))
        }
        check(updateInventoryForMedicine(
            item.medicineId,
            inventory.totalQuantity - remaining,
            inventory.availableQuantity - remaining,
            now,
        ) == 1)
        insertInventoryMovement(InventoryMovementEntity(
            medicineId = item.medicineId,
            movementType = "sale",
            quantity = -remaining,
            referenceId = prescription.id,
            timestamp = now,
            notes = "Prescription #${prescription.id} dispensed",
        ))
        if (getUndispensedItemCount(prescription.id) == 0) markPrescriptionDispensed(prescription.id)
        return true
    }
    @Query("UPDATE prescriptions SET status = 'dispensed' WHERE id = :prescriptionId AND status = 'active'")
    suspend fun markPrescriptionDispensed(prescriptionId: Long): Int

    @Transaction
    suspend fun receiveMedicineBatch(batch: MedicineBatchEntity): Long {
        require(batch.quantity.isFinite() && batch.quantity > 0.0) { "Batch quantity must be positive" }
        val batchId = insertBatch(batch)
        val now = System.currentTimeMillis()
        insertMovement(MedicineMovementEntity(medicineId=batch.medicineId, batchId=batchId, movementType="purchase", quantity=batch.quantity, timestamp=now, notes="Batch received: ${batch.batchNumber}"))
        val inv = getInventoryForMedicine(batch.medicineId)
        val total = (inv?.totalQuantity ?: 0.0) + batch.quantity
        val available = (inv?.availableQuantity ?: 0.0) + batch.quantity
        if (inv == null) insertInventory(InventoryEntity(medicineId=batch.medicineId, totalQuantity=total, availableQuantity=available))
        else check(updateInventoryForMedicine(batch.medicineId, total, available, now) == 1)
        insertInventoryMovement(InventoryMovementEntity(medicineId=batch.medicineId, movementType="purchase", quantity=batch.quantity, referenceId=batchId, timestamp=now, notes="Batch ${batch.batchNumber} received"))
        return batchId
    }

    @Transaction
    suspend fun createPrescriptionWithItems(prescription: PrescriptionEntity, items: List<PrescriptionItemEntity>): Long {
        require(items.isNotEmpty() && items.all { it.quantity > 0.0 && it.quantity.isFinite() })
        val id = insertPrescription(prescription)
        items.forEach { insertPrescriptionItem(it.copy(prescriptionId=id)) }
        return id
    }

    @Transaction
    suspend fun dispensePrescriptionItem(prescriptionItemId: Long, batchId: Long, quantity: Double, dispensedBy: Long?, now: Long): Boolean {
        if (!quantity.isFinite() || quantity <= 0.0) return false
        val item = getPrescriptionItemById(prescriptionItemId) ?: return false
        val prescription = getPrescriptionById(item.prescriptionId) ?: return false
        if (prescription.status != "active") return false
        if (getDispensedQuantity(prescriptionItemId) + quantity > item.quantity + 0.000001) return false
        val batch = getBatchById(batchId) ?: return false
        if (batch.medicineId != item.medicineId) return false
        val inventory = getInventoryForMedicine(item.medicineId) ?: return false
        if (inventory.availableQuantity + 0.000001 < quantity || inventory.totalQuantity + 0.000001 < quantity) return false
        if (decrementBatchStock(batchId, item.medicineId, quantity, now) != 1) return false
        check(updateInventoryForMedicine(item.medicineId, inventory.totalQuantity - quantity, inventory.availableQuantity - quantity, now) == 1)
        insertInventoryMovement(InventoryMovementEntity(
            medicineId = item.medicineId,
            movementType = "sale",
            quantity = -quantity,
            referenceId = prescription.id,
            timestamp = now,
            notes = "Prescription #${prescription.id} dispensed",
        ))
        insertDispensing(DispensingRecordEntity(prescriptionItemId=prescriptionItemId, batchId=batchId, quantity=quantity, dispensedBy=dispensedBy, dispensedAt=now))
        insertMovement(MedicineMovementEntity(medicineId=item.medicineId, batchId=batchId, movementType="dispense", quantity=quantity, referenceId=prescription.id, timestamp=now, notes="Prescription #${prescription.id}"))
        if (getUndispensedItemCount(prescription.id) == 0) markPrescriptionDispensed(prescription.id)
        return true
    }
}
