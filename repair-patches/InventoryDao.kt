package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertPurchase(purchase: PurchaseEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPurchaseItem(item: PurchaseItemEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertInventory(inventory: InventoryEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMovement(movement: InventoryMovementEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMedicineMovement(movement: MedicineMovementEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMedicineBatch(batch: MedicineBatchEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAdjustment(adjustment: StockAdjustmentEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertLocation(location: StockLocationEntity): Long
    @Query("SELECT * FROM inventory ORDER BY medicineId") fun observeInventory(): Flow<List<InventoryEntity>>
    @Query("SELECT * FROM inventory WHERE medicineId = :medicineId") suspend fun getInventory(medicineId: Long): InventoryEntity?
    @Query("SELECT * FROM purchases ORDER BY purchaseDate DESC") fun observePurchases(): Flow<List<PurchaseEntity>>
    @Query("SELECT * FROM purchases WHERE id = :id") suspend fun getPurchaseById(id: Long): PurchaseEntity?
    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId") suspend fun getPurchaseItems(purchaseId: Long): List<PurchaseItemEntity>
    @Query("SELECT * FROM inventory_movements WHERE medicineId = :medicineId ORDER BY timestamp DESC") suspend fun getMovements(medicineId: Long): List<InventoryMovementEntity>
    @Query("SELECT * FROM stock_locations ORDER BY name") suspend fun getLocations(): List<StockLocationEntity>
    @Query("SELECT * FROM medicine_batches WHERE medicineId = :medicineId AND quantity > 0 ORDER BY CASE WHEN expiryDate IS NULL THEN 1 ELSE 0 END, expiryDate") suspend fun getBatchesForAdjustment(medicineId: Long): List<MedicineBatchEntity>
    @Query("UPDATE medicine_batches SET quantity = quantity - :quantity WHERE id = :batchId AND quantity >= :quantity") suspend fun decrementBatchForAdjustment(batchId: Long, quantity: Double): Int
    @Query("UPDATE inventory SET totalQuantity = :total, availableQuantity = :available, updatedAt = :now WHERE medicineId = :medicineId")
    suspend fun updateInventoryQuantities(medicineId: Long, total: Double, available: Double, now: Long): Int

    @Transaction
    suspend fun receivePurchase(purchase: PurchaseEntity, items: List<PurchaseItemEntity>): Long {
        require(items.isNotEmpty() && items.all { it.quantity > 0.0 && it.quantity.isFinite() && it.totalPrice >= 0.0 })
        val purchaseId = insertPurchase(purchase)
        items.forEach { item ->
            insertPurchaseItem(item.copy(purchaseId=purchaseId))
            val batchId = insertMedicineBatch(MedicineBatchEntity(
                medicineId=item.medicineId,
                batchNumber=item.batchNumber?.takeIf { it.isNotBlank() } ?: "PUR-$purchaseId-${item.medicineId}",
                supplierId=purchase.supplierId, expiryDate=item.expiryDate, quantity=item.quantity, purchasePrice=item.unitPrice,
            ))
            insertMedicineMovement(MedicineMovementEntity(medicineId=item.medicineId, batchId=batchId, movementType="purchase", quantity=item.quantity, referenceId=purchaseId, notes="Purchase ${purchase.invoiceNumber}"))
            insertMovement(InventoryMovementEntity(medicineId=item.medicineId, movementType="purchase", quantity=item.quantity, referenceId=purchaseId, notes="Purchase ${purchase.invoiceNumber}"))
            val inv = getInventory(item.medicineId)
            val total = (inv?.totalQuantity ?: 0.0) + item.quantity
            val available = (inv?.availableQuantity ?: 0.0) + item.quantity
            if (inv == null) insertInventory(InventoryEntity(medicineId=item.medicineId, totalQuantity=total, availableQuantity=available))
            else check(updateInventoryQuantities(item.medicineId, total, available, System.currentTimeMillis()) == 1)
        }
        return purchaseId
    }

    /** Negative corrections are allocated to real batches; positive stock must enter with a batch. */
    @Transaction
    suspend fun applyStockAdjustment(adjustment: StockAdjustmentEntity): Long? {
        val delta = adjustment.quantityDelta
        if (!delta.isFinite() || delta >= 0.0 || adjustment.reason.isBlank()) return null
        val current = getInventory(adjustment.medicineId) ?: return null
        val amount = -delta
        if (current.totalQuantity + delta < -0.000001 || current.availableQuantity + delta < -0.000001) return null
        val batches = getBatchesForAdjustment(adjustment.medicineId)
        if (batches.sumOf { it.quantity } + 0.000001 < amount) return null
        var remaining = amount
        val allocations = mutableListOf<Pair<Long, Double>>()
        for (batch in batches) {
            if (remaining <= 0.000001) break
            val take = minOf(batch.quantity, remaining)
            if (take > 0.0) allocations += batch.id to take
            remaining -= take
        }
        if (remaining > 0.000001) return null
        val now = System.currentTimeMillis()
        allocations.forEach { (batchId, take) ->
            check(decrementBatchForAdjustment(batchId, take) == 1)
            insertMedicineMovement(MedicineMovementEntity(medicineId=adjustment.medicineId, batchId=batchId, movementType="adjustment", quantity=-take, timestamp=now, notes=adjustment.reason))
        }
        check(updateInventoryQuantities(adjustment.medicineId, (current.totalQuantity+delta).coerceAtLeast(0.0), (current.availableQuantity+delta).coerceAtLeast(0.0), now) == 1)
        val id = insertAdjustment(adjustment)
        insertMovement(InventoryMovementEntity(medicineId=adjustment.medicineId, movementType="adjustment", quantity=delta, referenceId=id, timestamp=adjustment.adjustedAt, notes=adjustment.reason + (adjustment.notes?.let { " — $it" } ?: "")))
        return id
    }
}
