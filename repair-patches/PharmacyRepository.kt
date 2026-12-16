package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.PharmacyDao
import com.imam.muttaqeen.v9.data.local.dao.PharmacyFailureReason
import com.imam.muttaqeen.v9.data.local.dao.PharmacyRuleException
import com.imam.muttaqeen.v9.data.local.entity.MedicineBatchEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicineEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionEntity
import com.imam.muttaqeen.v9.data.local.entity.PrescriptionItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

sealed interface PharmacyDispenseResult {
    data class Success(val dispensingRecordId: Long) : PharmacyDispenseResult
    data class Rejected(val reason: PharmacyFailureReason, val message: String) : PharmacyDispenseResult
    data class Failed(val message: String, val cause: Throwable? = null) : PharmacyDispenseResult
}

class PharmacyRepository(private val dao: PharmacyDao) {
    suspend fun addMedicine(medicine: MedicineEntity): Long = dao.insertMedicine(medicine)

    suspend fun updateMedicine(medicine: MedicineEntity): Long = dao.insertMedicine(medicine)

    fun observeMedicines(): Flow<List<MedicineEntity>> = dao.observeMedicines()

    suspend fun getMedicineById(id: Long): MedicineEntity? = dao.getMedicineById(id)

    fun searchMedicines(query: String): Flow<List<MedicineEntity>> = dao.searchMedicines(query)

    suspend fun addBatch(batch: MedicineBatchEntity): Long = dao.insertBatch(batch)

    suspend fun getBatches(medicineId: Long): List<MedicineBatchEntity> = dao.getBatches(medicineId)

    suspend fun getValidBatches(medicineId: Long): List<MedicineBatchEntity> =
        dao.getValidBatches(medicineId, System.currentTimeMillis())

    suspend fun getAvailableStock(medicineId: Long): Double =
        dao.getAvailableStock(medicineId, System.currentTimeMillis())

    suspend fun getExpiringBatches(days: Int = 90): List<MedicineBatchEntity> {
        require(days >= 0) { "days must not be negative" }
        val now = System.currentTimeMillis()
        val soon = now + days * 24L * 60L * 60L * 1000L
        return dao.getExpiringBatches(now, soon)
    }

    suspend fun getExpiredBatches(): List<MedicineBatchEntity> =
        dao.getExpiredBatches(System.currentTimeMillis())

    suspend fun createPrescription(
        patientId: Long,
        visitId: Long?,
        doctorId: Long?,
        items: List<PrescriptionItemEntity>,
        notes: String?,
        actorId: Long? = null,
    ): Long {
        require(patientId > 0L) { "patientId must be positive" }
        require(items.isNotEmpty()) { "Prescription must contain at least one item" }
        require(items.all { it.quantity.isFinite() && it.quantity > 0.0 }) {
            "Every prescription item must have a positive quantity"
        }
        return dao.createPrescriptionWithItems(
            PrescriptionEntity(
                patientId = patientId,
                visitId = visitId,
                doctorId = doctorId,
                notes = notes,
            ),
            items,
            actorId,
        )
    }

    fun observePrescriptions(patientId: Long): Flow<List<PrescriptionEntity>> =
        dao.observePrescriptions(patientId)

    fun observeActivePrescriptions(): Flow<List<PrescriptionEntity>> = dao.observeActivePrescriptions()

    suspend fun getPrescriptionById(id: Long): PrescriptionEntity? = dao.getPrescriptionById(id)

    suspend fun getPrescriptionItems(prescriptionId: Long): List<PrescriptionItemEntity> =
        dao.getPrescriptionItems(prescriptionId)

    suspend fun getDispensedQuantity(prescriptionItemId: Long): Double =
        dao.getDispensedQuantity(prescriptionItemId)

    /**
     * Dispense the remaining prescribed quantity from one unexpired batch with
     * sufficient stock. The DAO validates prescription state, expiry and stock
     * and performs the decrement plus audit insert in one Room transaction.
     */
    suspend fun dispensePrescriptionItemFromValidBatches(
        prescriptionItemId: Long,
        actorId: Long? = null,
    ): Boolean {
        if (prescriptionItemId <= 0L) return false
        val context = dao.getDispenseContext(prescriptionItemId) ?: return false
        val remaining = context.prescribedQuantity - dao.getDispensedQuantity(prescriptionItemId)
        if (!remaining.isFinite() || remaining <= 0.000001) return false
        val now = System.currentTimeMillis()
        val batch = dao.getValidBatches(context.medicineId, now)
            .firstOrNull { it.expiryDate?.let { expiry -> expiry > now } == true && it.quantity + 0.000001 >= remaining }
            ?: return false
        return try {
            dao.dispenseItemFromBatch(prescriptionItemId, batch.id, remaining, actorId)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getMovements(medicineId: Long) = dao.getMovements(medicineId)

    /** Returns a typed outcome; cancellation is never swallowed. The DAO owns the transaction. */
    suspend fun dispense(
        prescriptionItemId: Long,
        batchId: Long,
        quantity: Double,
        actorId: Long?,
    ): PharmacyDispenseResult {
        if (prescriptionItemId <= 0L || batchId <= 0L || !quantity.isFinite() || quantity <= 0.0) {
            return PharmacyDispenseResult.Rejected(
                PharmacyFailureReason.INVALID_QUANTITY,
                "أدخل كمية صحيحة أكبر من صفر وحدد دفعة صالحة.",
            )
        }
        return try {
            PharmacyDispenseResult.Success(
                dao.dispenseItemFromBatch(prescriptionItemId, batchId, quantity, actorId)
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (rule: PharmacyRuleException) {
            PharmacyDispenseResult.Rejected(rule.reason, rule.reason.toArabicMessage())
        } catch (error: Exception) {
            PharmacyDispenseResult.Failed(
                "تعذر إتمام الصرف؛ لم تُعتمد العملية. ${error.message.orEmpty()}",
                error,
            )
        }
    }

    /** Only active -> cancelled is allowed manually. Full dispensing is finalized by the DAO transaction. */
    suspend fun transitionPrescription(
        id: Long,
        status: String,
        actorId: Long? = null,
    ): Boolean {
        if (id <= 0L || status != "cancelled") return false
        return dao.transitionPrescription(id, status, actorId)
    }

    private fun PharmacyFailureReason.toArabicMessage(): String = when (this) {
        PharmacyFailureReason.INVALID_QUANTITY -> "الكمية يجب أن تكون أكبر من صفر."
        PharmacyFailureReason.PRESCRIPTION_ITEM_NOT_FOUND -> "بند الوصفة غير موجود."
        PharmacyFailureReason.PRESCRIPTION_NOT_ACTIVE -> "الوصفة لم تعد نشطة ولا يمكن صرفها."
        PharmacyFailureReason.QUANTITY_EXCEEDS_REMAINING -> "الكمية المطلوبة أكبر من الكمية المتبقية في الوصفة."
        PharmacyFailureReason.BATCH_NOT_FOUND -> "دفعة الدواء غير موجودة."
        PharmacyFailureReason.BATCH_MEDICINE_MISMATCH -> "الدفعة المختارة لا تخص الدواء المطلوب."
        PharmacyFailureReason.BATCH_EXPIRED -> "انتهت صلاحية هذه الدفعة."
        PharmacyFailureReason.BATCH_EXPIRY_UNKNOWN -> "تاريخ صلاحية الدفعة غير محدد؛ لا يمكن صرفها."
        PharmacyFailureReason.INSUFFICIENT_STOCK -> "رصيد الدفعة غير كافٍ؛ ربما صرفت عملية أخرى من الرصيد."
    }
}
