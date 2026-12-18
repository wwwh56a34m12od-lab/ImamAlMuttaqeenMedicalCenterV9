package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.DepartmentDao
import com.imam.muttaqeen.v9.data.local.entity.*
import kotlinx.coroutines.flow.Flow

/** Stable department codes are the cross-device identity; names are display labels only. */
class DepartmentRepository(private val dao: DepartmentDao) {
    suspend fun ensureDefaultDepartments() {
        val canonical = listOf(
            DepartmentEntity(code="DEPT_MED_GI", nameAr="الباطنة والقلب والصدر والجهاز الهضمي", nameEn="Internal Medicine, Cardiology, Pulmonology & Gastroenterology"),
            DepartmentEntity(code="DEPT_PEDS_NEO", nameAr="الأطفال وحديثي الولادة", nameEn="Pediatrics & Neonatology"),
            DepartmentEntity(code="DEPT_OB_GYN", nameAr="النساء والولادة والحمل", nameEn="Obstetrics, Gynecology & Pregnancy"),
            DepartmentEntity(code="DEPT_ID_DERM_URO", nameAr="الأمراض المعدية والجلدية والمسالك البولية", nameEn="Infectious Diseases, Dermatology & Urology"),
            DepartmentEntity(code="DEPT_LAB_RAD", nameAr="التحاليل المخبرية والأشعة", nameEn="Laboratory & Radiology"),
            DepartmentEntity(code="DEPT_SYM_DX_RX", nameAr="الأعراض والعلامات والتشخيصات والأمراض والأدوية", nameEn="Symptoms, Signs, Diagnoses, Diseases & Medications"),
        )
        canonical.forEach { dao.insertDepartmentIfMissing(it) }
    }
    fun observeDepartments(): Flow<List<DepartmentEntity>> = dao.observeDepartments()
    suspend fun getDepartmentById(id: Long): DepartmentEntity? = dao.getDepartmentById(id)
    suspend fun addDepartmentVisit(dv: DepartmentVisitEntity): Long = dao.insertDepartmentVisit(dv)
    suspend fun addClinicalRecord(record: ClinicalRecordEntity): Long = dao.insertClinicalRecord(record)
    suspend fun addObservation(observation: ClinicalObservationEntity): Long = dao.insertObservation(observation)
    fun observeClinicalRecords(patientId: Long): Flow<List<ClinicalRecordEntity>> = dao.observeClinicalRecords(patientId)
    suspend fun getClinicalRecordsForVisit(visitId: Long) = dao.getClinicalRecordsForVisit(visitId)
    suspend fun getObservations(recordId: Long) = dao.getObservations(recordId)
}
