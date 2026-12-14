package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.LabDao
import com.imam.muttaqeen.v9.data.local.entity.LabOrderEntity
import com.imam.muttaqeen.v9.data.local.entity.LabReferenceRangeEntity
import com.imam.muttaqeen.v9.data.local.entity.LabResultAttachmentEntity
import com.imam.muttaqeen.v9.data.local.entity.LabResultEntity
import com.imam.muttaqeen.v9.data.local.entity.LabResultParameterEntity
import com.imam.muttaqeen.v9.data.local.entity.LabTestEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class LabRepository(private val dao: LabDao) {
    suspend fun ensureDefaultTests() {
        val defaults = listOf(
            LabTestEntity(code="CRP", nameAr="بروتين سي التفاعلي", nameEn="C-Reactive Protein", abbreviation="CRP", sampleType="serum", unit="mg/L", resultDisplayMode="numeric"),
            LabTestEntity(code="ASO", nameAr="مضاد الستربتولايسين O", nameEn="Anti-Streptolysin O", abbreviation="ASO", sampleType="serum", unit="IU/mL", resultDisplayMode="numeric"),
            LabTestEntity(code="RF", nameAr="العامل الروماتويدي", nameEn="Rheumatoid Factor", abbreviation="RF", sampleType="serum", unit="IU/mL", resultDisplayMode="numeric"),
            LabTestEntity(code="H.PYLORI", nameAr="هيليكوباكتر بيلوري", nameEn="H. pylori", abbreviation="H. pylori", sampleType="serum", unit="U/mL", resultDisplayMode="numeric"),
            LabTestEntity(code="HCG", nameAr="هرمون الحمل", nameEn="Human Chorionic Gonadotropin", abbreviation="HCG", sampleType="serum", unit="mIU/mL", resultDisplayMode="numeric"),
            LabTestEntity(code="CALCIUM", nameAr="الكالسيوم", nameEn="Calcium", abbreviation="Ca", sampleType="serum", unit="mg/dL", resultDisplayMode="numeric"),
        )
        // Seed each code independently so partially populated databases receive missing tests.
        defaults.forEach { test ->
            if (dao.getTestByCode(test.code) == null) dao.insertTest(test)
        }
    }
    fun observeTests(): Flow<List<LabTestEntity>> = dao.observeTests()
    suspend fun getTestById(id: Long): LabTestEntity? = dao.getTestById(id)
    suspend fun createOrder(patientId: Long, visitId: Long?, requestedBy: Long?, testIds: List<Long>, notes: String?): Long {
        val order = LabOrderEntity(orderNumber="LAB-" + UUID.randomUUID().toString().take(8).uppercase(), patientId=patientId, visitId=visitId, requestedBy=requestedBy, notes=notes)
        return dao.createOrderWithItems(order, testIds)
    }
    fun observeOrdersForPatient(patientId: Long): Flow<List<LabOrderEntity>> = dao.observeOrdersForPatient(patientId)
    fun observeAllOrders(): Flow<List<LabOrderEntity>> = dao.observeAllOrders()
    suspend fun getOrderById(id: Long): LabOrderEntity? = dao.getOrderById(id)
    suspend fun getOrderItems(orderId: Long) = dao.getOrderItems(orderId)
    suspend fun addResult(result: LabResultEntity): Long = dao.insertResult(result)
    suspend fun addResultIfAbsent(result: LabResultEntity): Long? = dao.insertResultIfAbsent(result)
    suspend fun addResultParameter(parameter: LabResultParameterEntity): Long = dao.insertResultParameter(parameter)
    suspend fun getResultParameters(resultId: Long): List<LabResultParameterEntity> = dao.getResultParameters(resultId)
    suspend fun getResultsForOrderItem(orderItemId: Long) = dao.getResultsForOrderItem(orderItemId)
    suspend fun getReferenceRanges(testId: Long): List<LabReferenceRangeEntity> = dao.getReferenceRanges(testId)
    suspend fun addReferenceRange(range: LabReferenceRangeEntity): Long = dao.insertReferenceRange(range)
    suspend fun addResultAttachment(attachment: LabResultAttachmentEntity): Long = dao.insertResultAttachment(attachment)
    suspend fun getResultAttachments(resultId: Long) = dao.getResultAttachments(resultId)
    suspend fun updateOrderStatus(orderId: Long, status: String) = dao.updateOrderStatus(orderId, status)
    suspend fun markResultReviewed(resultId: Long, reviewerId: Long?) = dao.markResultReviewed(resultId, reviewerId)
    suspend fun countOrders(): Int = dao.countOrders()
}