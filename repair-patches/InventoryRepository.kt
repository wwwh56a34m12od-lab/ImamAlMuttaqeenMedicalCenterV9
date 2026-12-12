package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.InventoryDao
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class InventoryRepository(private val dao: InventoryDao) {
    suspend fun receivePurchase(supplierId: Long?, items: List<PurchaseItemEntity>, notes: String?): Long {
        require(items.isNotEmpty())
        val total = items.sumOf { it.totalPrice }
        require(total.isFinite() && total >= 0.0)
        val purchase = PurchaseEntity(invoiceNumber="PUR-" + UUID.randomUUID().toString().take(8).uppercase(), supplierId=supplierId, totalAmount=total, notes=notes)
        return dao.receivePurchase(purchase, items)
    }
    fun observeInventory(): Flow<List<InventoryEntity>> = dao.observeInventory()
    suspend fun getInventory(medicineId: Long): InventoryEntity? = dao.getInventory(medicineId)
    fun observePurchases(): Flow<List<PurchaseEntity>> = dao.observePurchases()
    suspend fun getPurchaseById(id: Long) = dao.getPurchaseById(id)
    suspend fun getPurchaseItems(purchaseId: Long) = dao.getPurchaseItems(purchaseId)
    suspend fun getMovements(medicineId: Long) = dao.getMovements(medicineId)
    suspend fun addAdjustment(adjustment: StockAdjustmentEntity): Long? = dao.applyStockAdjustment(adjustment)
    suspend fun getLocations(): List<StockLocationEntity> = dao.getLocations()
    suspend fun addLocation(location: StockLocationEntity): Long = dao.insertLocation(location)
}
