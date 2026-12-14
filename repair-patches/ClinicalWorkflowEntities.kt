package com.imam.muttaqeen.v9.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "lab_result_parameters", foreignKeys = [ForeignKey(entity = LabResultEntity::class, parentColumns = ["id"], childColumns = ["resultId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["resultId"]), Index(value = ["resultId", "parameterCode"], unique = true)])
data class LabResultParameterEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val resultId: Long, val parameterCode: String, val nameAr: String, val nameEn: String, val numericValue: Double? = null, val textValue: String? = null, val qualitativeValue: String? = null, val unit: String? = null, val referenceRangeText: String? = null, val sortOrder: Int = 0)

@Entity(tableName = "lab_result_verifications", foreignKeys = [ForeignKey(entity = LabResultEntity::class, parentColumns = ["id"], childColumns = ["resultId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["resultId"]), Index(value = ["verifiedAt"])])
data class LabResultVerificationEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val resultId: Long, val reviewerId: Long? = null, val decision: String, val notes: String? = null, val verifiedAt: Long = System.currentTimeMillis())

@Entity(tableName = "clinical_workflow_events", foreignKeys = [ForeignKey(entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patientId"], onDelete = ForeignKey.RESTRICT), ForeignKey(entity = VisitEntity::class, parentColumns = ["id"], childColumns = ["visitId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["patientId", "occurredAt"]), Index(value = ["visitId", "occurredAt"]), Index(value = ["eventType"]), Index(value = ["recordType", "recordId"])])
data class ClinicalWorkflowEventEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val patientId: Long, val visitId: Long? = null, val eventType: String, val recordType: String, val recordId: Long, val status: String, val occurredAt: Long = System.currentTimeMillis(), val actorId: Long? = null, val details: String? = null)
