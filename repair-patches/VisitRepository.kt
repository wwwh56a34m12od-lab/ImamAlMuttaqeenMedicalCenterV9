package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.VisitDao
import com.imam.muttaqeen.v9.data.local.entity.DiagnosisEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalHistoryEntity
import com.imam.muttaqeen.v9.data.local.entity.PatientAllergyEntity
import com.imam.muttaqeen.v9.data.local.entity.TreatmentPlanEntity
import com.imam.muttaqeen.v9.data.local.entity.VisitEntity
import com.imam.muttaqeen.v9.data.local.entity.VisitNoteEntity
import com.imam.muttaqeen.v9.data.local.entity.VisitVitalsEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class VisitRepository(private val dao: VisitDao) {

    suspend fun createVisit(
        patientId: Long,
        doctorId: Long?,
        departmentId: Long?,
        visitType: String,
        patientCategory: String,
        chiefComplaint: String?,
        vitals: VisitVitalsEntity? = null,
    ): Long {
        val visit = VisitEntity(
            uuid = UUID.randomUUID().toString(),
            patientId = patientId,
            doctorId = doctorId,
            departmentId = departmentId,
            visitType = visitType,
            patientCategory = patientCategory,
            chiefComplaint = chiefComplaint,
        )
        return dao.createFullVisit(visit, vitals)
    }

    suspend fun updateVisit(visit: VisitEntity) = dao.updateVisit(visit.copy(updatedAt = System.currentTimeMillis()))
    suspend fun getVisitById(id: Long): VisitEntity? = dao.getVisitById(id)
    fun observeVisitsForPatient(patientId: Long): Flow<List<VisitEntity>> = dao.observeVisitsForPatient(patientId)
    fun observeAllVisits(): Flow<List<VisitEntity>> = dao.observeAllVisits()
    fun observeVisitsBetween(from: Long, to: Long): Flow<List<VisitEntity>> = dao.observeVisitsBetween(from, to)
    suspend fun getVitals(visitId: Long): VisitVitalsEntity? = dao.getVitals(visitId)
    suspend fun addNote(note: VisitNoteEntity): Long = dao.insertNote(note)
    suspend fun getNotes(visitId: Long) = dao.getNotes(visitId)
    suspend fun addDiagnosis(diagnosis: DiagnosisEntity): Long = dao.insertDiagnosis(diagnosis)
    suspend fun getDiagnosesForVisit(visitId: Long) = dao.getDiagnosesForVisit(visitId)
    fun observeDiagnosesForPatient(patientId: Long): Flow<List<DiagnosisEntity>> = dao.observeDiagnosesForPatient(patientId)
    suspend fun addAllergy(allergy: PatientAllergyEntity): Long = dao.insertAllergy(allergy)
    suspend fun getAllergies(patientId: Long) = dao.getAllergies(patientId)
    suspend fun addMedicalHistory(history: MedicalHistoryEntity): Long = dao.insertMedicalHistory(history)
    suspend fun getMedicalHistory(patientId: Long) = dao.getMedicalHistory(patientId)
    suspend fun addTreatmentPlan(plan: TreatmentPlanEntity): Long = dao.insertTreatmentPlan(plan)
    suspend fun getTreatmentPlans(patientId: Long) = dao.getTreatmentPlans(patientId)
    suspend fun countVisits(): Int = dao.countVisits()
    suspend fun countVisitsBetween(from: Long, to: Long): Int = dao.countVisitsBetween(from, to)
    suspend fun countNewPatients(): Int = dao.countNewPatients()
    suspend fun countReturningPatients(): Int = dao.countReturningPatients()
}
