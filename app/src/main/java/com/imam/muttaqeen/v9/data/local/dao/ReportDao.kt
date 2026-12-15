package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.imam.muttaqeen.v9.data.local.entity.ReportDefinitionEntity
import com.imam.muttaqeen.v9.data.local.entity.SavedReportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDefinition(definition: ReportDefinitionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedReport(report: SavedReportEntity): Long

    @Query("SELECT * FROM report_definitions ORDER BY category, nameAr")
    fun observeDefinitions(): Flow<List<ReportDefinitionEntity>>

    @Query("SELECT * FROM saved_reports ORDER BY generatedAt DESC")
    fun observeSavedReports(): Flow<List<SavedReportEntity>>

    @Query("SELECT * FROM saved_reports WHERE id = :id")
    suspend fun getSavedReportById(id: Long): SavedReportEntity?

    @Query("SELECT COUNT(*) FROM patients WHERE gender = :gender")
    suspend fun countPatientsByGender(gender: String): Int

    @Query("SELECT COUNT(*) FROM patients WHERE createdAt BETWEEN :from AND :to")
    suspend fun countPatientsCreatedBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM visits WHERE visitDate BETWEEN :from AND :to AND departmentId = :departmentId")
    suspend fun countVisitsByDepartment(from: Long, to: Long, departmentId: Long): Int

    @Query("SELECT COUNT(*) FROM visits WHERE visitDate BETWEEN :from AND :to AND patientCategory = :category")
    suspend fun countVisitsByCategory(from: Long, to: Long, category: String): Int

    @Query("SELECT COUNT(*) FROM delivery_records WHERE deliveryDate BETWEEN :from AND :to")
    suspend fun countDeliveriesBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM prescriptions WHERE prescribedAt BETWEEN :from AND :to")
    suspend fun countPrescriptionsBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM lab_orders WHERE requestedAt BETWEEN :from AND :to")
    suspend fun countLabOrdersBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM radiology_orders WHERE requestedAt BETWEEN :from AND :to")
    suspend fun countRadiologyOrdersBetween(from: Long, to: Long): Int

    @Query("SELECT COALESCE(SUM(totalAmount - discount), 0) FROM patient_invoices WHERE invoiceDate BETWEEN :from AND :to")
    suspend fun getTotalInvoicedBetween(from: Long, to: Long): Double

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE paymentDate BETWEEN :from AND :to")
    suspend fun getTotalPaymentsBetween(from: Long, to: Long): Double

    @Query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE expenseDate BETWEEN :from AND :to")
    suspend fun getTotalExpensesBetween(from: Long, to: Long): Double

    @Query("SELECT COUNT(*) FROM employees WHERE isActive = 1")
    suspend fun countActiveEmployees(): Int
}