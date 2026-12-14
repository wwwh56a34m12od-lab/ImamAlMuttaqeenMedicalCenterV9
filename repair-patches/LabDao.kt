package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface LabDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrder(order: LabOrderEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrderItem(item: LabOrderItemEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTest(test: LabTestEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResult(result: LabResultEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReferenceRange(range: LabReferenceRangeEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResultAttachment(attachment: LabResultAttachmentEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertResultParameter(parameter: LabResultParameterEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVerification(verification: LabResultVerificationEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkflowEvent(event: ClinicalWorkflowEventEntity): Long

    @Query("SELECT * FROM lab_tests ORDER BY nameAr")
    fun observeTests(): Flow<List<LabTestEntity>>
    @Query("SELECT * FROM lab_tests WHERE id = :id")
    suspend fun getTestById(id: Long): LabTestEntity?
    @Query("SELECT * FROM lab_tests WHERE code = :code LIMIT 1")
    suspend fun getTestByCode(code: String): LabTestEntity?
    @Query("SELECT * FROM lab_orders WHERE patientId = :patientId ORDER BY requestedAt DESC")
    fun observeOrdersForPatient(patientId: Long): Flow<List<LabOrderEntity>>
    @Query("SELECT * FROM lab_orders ORDER BY requestedAt DESC")
    fun observeAllOrders(): Flow<List<LabOrderEntity>>
    @Query("SELECT * FROM lab_orders WHERE id = :id")
    suspend fun getOrderById(id: Long): LabOrderEntity?
    @Query("SELECT o.* FROM lab_orders o INNER JOIN lab_order_items i ON i.orderId = o.id WHERE i.id = :itemId LIMIT 1")
    suspend fun getOrderForItem(itemId: Long): LabOrderEntity?
    @Query("SELECT * FROM lab_results WHERE id = :resultId LIMIT 1")
    suspend fun getResultById(resultId: Long): LabResultEntity?
    @Query("SELECT * FROM lab_order_items WHERE orderId = :orderId")
    suspend fun getOrderItems(orderId: Long): List<LabOrderItemEntity>
    @Query("SELECT * FROM lab_results WHERE orderItemId = :orderItemId")
    suspend fun getResultsForOrderItem(orderItemId: Long): List<LabResultEntity>
    @Query("SELECT * FROM lab_result_parameters WHERE resultId = :resultId ORDER BY sortOrder, id")
    suspend fun getResultParameters(resultId: Long): List<LabResultParameterEntity>
    @Query("SELECT * FROM lab_reference_ranges WHERE testId = :testId")
    suspend fun getReferenceRanges(testId: Long): List<LabReferenceRangeEntity>
    @Query("SELECT * FROM lab_result_attachments WHERE resultId = :resultId")
    suspend fun getResultAttachments(resultId: Long): List<LabResultAttachmentEntity>
    @Query("UPDATE lab_orders SET status = :status WHERE id = :orderId")
    suspend fun updateOrderStatus(orderId: Long, status: String)
    @Query("UPDATE lab_order_items SET status = :status WHERE id = :itemId")
    suspend fun updateOrderItemStatus(itemId: Long, status: String)
    @Query("UPDATE lab_results SET isReviewed = 1, reviewedBy = :reviewerId WHERE id = :resultId")
    suspend fun updateResultReviewed(resultId: Long, reviewerId: Long?)

    @Transaction
    suspend fun markResultReviewed(resultId: Long, reviewerId: Long?) {
        val result = getResultById(resultId) ?: return
        updateResultReviewed(resultId, reviewerId)
        insertVerification(LabResultVerificationEntity(
            resultId = resultId,
            reviewerId = reviewerId,
            decision = "approved",
        ))
        val order = getOrderForItem(result.orderItemId)
        if (order != null) {
            insertWorkflowEvent(ClinicalWorkflowEventEntity(
                patientId = order.patientId,
                visitId = order.visitId,
                eventType = "lab_result_verified",
                recordType = "lab_result",
                recordId = resultId,
                status = "approved",
                actorId = reviewerId,
            ))
        }
    }

    @Transaction
    suspend fun insertResultIfAbsent(result: LabResultEntity): Long? {
        if (getResultsForOrderItem(result.orderItemId).isNotEmpty()) return null
        val resultId = insertResult(result)
        updateOrderItemStatus(result.orderItemId, "completed")
        val order = getOrderForItem(result.orderItemId)
        if (order != null) {
            insertWorkflowEvent(ClinicalWorkflowEventEntity(
                patientId = order.patientId,
                visitId = order.visitId,
                eventType = "lab_result_entered",
                recordType = "lab_result",
                recordId = resultId,
                status = "awaiting_review",
                actorId = result.enteredBy,
            ))
        }
        return resultId
    }

    @Query("SELECT COUNT(*) FROM lab_orders")
    suspend fun countOrders(): Int
    @Query("SELECT COUNT(*) FROM lab_tests")
    suspend fun countTests(): Int

    @Transaction
    suspend fun createOrderWithItems(order: LabOrderEntity, testIds: List<Long>): Long {
        require(testIds.isNotEmpty()) { "At least one laboratory test is required" }
        val orderId = insertOrder(order)
        testIds.distinct().forEach { testId ->
            insertOrderItem(LabOrderItemEntity(orderId = orderId, testId = testId))
        }
        insertWorkflowEvent(ClinicalWorkflowEventEntity(
            patientId = order.patientId,
            visitId = order.visitId,
            eventType = "lab_order_created",
            recordType = "lab_order",
            recordId = orderId,
            status = "requested",
            actorId = order.requestedBy,
        ))
        return orderId
    }
}