package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.imam.muttaqeen.v9.data.local.entity.ClinicalWorkflowEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ClinicalWorkflowDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun appendEvent(event: ClinicalWorkflowEventEntity): Long

    @Query("SELECT * FROM clinical_workflow_events WHERE patientId = :patientId ORDER BY occurredAt DESC, id DESC")
    fun observePatientTimeline(patientId: Long): Flow<List<ClinicalWorkflowEventEntity>>

    @Query("SELECT * FROM clinical_workflow_events WHERE visitId = :visitId ORDER BY occurredAt DESC, id DESC")
    fun observeVisitTimeline(visitId: Long): Flow<List<ClinicalWorkflowEventEntity>>

    @Query("SELECT COUNT(*) FROM clinical_workflow_events WHERE patientId = :patientId")
    suspend fun countPatientEvents(patientId: Long): Int
}
