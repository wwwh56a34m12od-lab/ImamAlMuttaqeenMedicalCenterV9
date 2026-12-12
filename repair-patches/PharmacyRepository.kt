package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.PharmacyDao
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

class PharmacyRepository(private val dao: PharmacyDao) {
    suspend fun addMedicine(medicine: MedicineEntity): Long = dao.insertMedicine(medicine)
    suspend fun updateMedicine(medicine: MedicineEntity) = dao.insertMedicine(medicine)
    fun observeMedicines(): Flow<List<MedicineEntity>> = dao.observeMedicines()
    suspend fun getMedicineById(id: Long): MedicineEntity? = dao.getMedicineById(id)
    fun searchMedicines(query: String): Flow<List<MedicineEntity>> = dao.searchMedicines(query)
    suspend fun addBatch(batch: MedicineBatchEntity): Long = dao.receiveMedicineBatch(batch)
    suspend fun getBatches(medicineId: Long) = dao.getBatches(medicineId)
    suspend fun getValidBatches(medicineId: Long) = dao.getValidBatches(medicineId, System.currentTimeMillis())
    suspend fun getAvailableStock(medicineId: Long): Double? = dao.getAvailableStock(medicineId, System.currentTimeMillis())
    suspend fun getExpiringBatches(days: Int = 90): List<MedicineBatchEntity> {
        val now = System.currentTimeMillis()
        return dao.getExpiringBatches(now, now + days * 24L * 60 * 60 * 1000)
    }
    suspend fun getExpiredBatches(): List<MedicineBatchEntity> = dao.getExpiredBatches(System.currentTimeMillis())
    suspend fun createPrescription(patientId: Long, visitId: Long?, doctorId: Long?, items: List<PrescriptionItemEntity>, notes: String?): Long {
        require(patientId > 0L && items.isNotEmpty())
        return dao.createPrescriptionWithItems(PrescriptionEntity(patientId=patientId, visitId=visitId, doctorId=doctorId, notes=notes), items)
    }
    fun observePrescriptions(patientId: Long): Flow<List<PrescriptionEntity>> = dao.observePrescriptions(patientId)
    suspend fun getPrescriptionById(id: Long): PrescriptionEntity? = dao.getPrescriptionById(id)
    suspend fun getPrescriptionItems(prescriptionId: Long) = dao.getPrescriptionItems(prescriptionId)
    suspend fun getMovements(medicineId: Long) = dao.getMovements(medicineId)
    suspend fun dispensePrescriptionItem(prescriptionItemId: Long, batchId: Long, quantity: Double, dispensedBy: Long? = null): Boolean =
        dao.dispensePrescriptionItem(prescriptionItemId, batchId, quantity, dispensedBy, System.currentTimeMillis())

    suspend fun getDispensedQuantity(prescriptionItemId: Long): Double = dao.getDispensedQuantity(prescriptionItemId)
    suspend fun dispensePrescriptionItemFromValidBatches(prescriptionItemId: Long, dispensedBy: Long? = null): Boolean =
        dao.dispensePrescriptionItemFromValidBatches(prescriptionItemId, dispensedBy, System.currentTimeMillis())
}
