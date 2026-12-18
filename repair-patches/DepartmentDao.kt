package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.*
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface DepartmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertDepartment(department: DepartmentEntity): Long
    @Query("SELECT * FROM departments WHERE code = :code LIMIT 1") suspend fun getDepartmentByCode(code: String): DepartmentEntity?
    @Transaction
    suspend fun insertDepartmentIfMissing(department: DepartmentEntity): Long =
        getDepartmentByCode(department.code)?.id ?: insertDepartment(department)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDepartmentVisit(dv: DepartmentVisitEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertClinicalRecord(record: ClinicalRecordEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertObservation(observation: ClinicalObservationEntity): Long
    @Query("SELECT * FROM departments ORDER BY nameAr") fun observeDepartments(): Flow<List<DepartmentEntity>>
    @Query("SELECT * FROM departments WHERE id = :id") suspend fun getDepartmentById(id: Long): DepartmentEntity?
    @Query("SELECT * FROM clinical_records WHERE patientId = :patientId ORDER BY createdAt DESC") fun observeClinicalRecords(patientId: Long): Flow<List<ClinicalRecordEntity>>
    @Query("SELECT * FROM clinical_records WHERE visitId = :visitId ORDER BY createdAt DESC") suspend fun getClinicalRecordsForVisit(visitId: Long): List<ClinicalRecordEntity>
    @Query("SELECT * FROM clinical_observations WHERE recordId = :recordId") suspend fun getObservations(recordId: Long): List<ClinicalObservationEntity>
    @Query("SELECT COUNT(*) FROM departments") suspend fun countDepartments(): Int
}
