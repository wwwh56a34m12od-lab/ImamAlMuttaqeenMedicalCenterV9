package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.imam.muttaqeen.v9.data.local.entity.DeliveryComplicationEntity
import com.imam.muttaqeen.v9.data.local.entity.DeliveryRecordEntity
import com.imam.muttaqeen.v9.data.local.entity.MaternalFollowupEntity
import com.imam.muttaqeen.v9.data.local.entity.MaternityRecordEntity
import com.imam.muttaqeen.v9.data.local.entity.NewbornRecordEntity
import com.imam.muttaqeen.v9.data.local.entity.PregnancyEntity
import com.imam.muttaqeen.v9.data.local.entity.PregnancyVisitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MaternityDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaternityRecord(record: MaternityRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPregnancy(pregnancy: PregnancyEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPregnancyVisit(visit: PregnancyVisitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDelivery(delivery: DeliveryRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNewborn(newborn: NewbornRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComplication(complication: DeliveryComplicationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFollowup(followup: MaternalFollowupEntity): Long

    @Query("SELECT * FROM maternity_records WHERE patientId = :patientId LIMIT 1")
    suspend fun getMaternityRecord(patientId: Long): MaternityRecordEntity?

    @Query("SELECT * FROM pregnancies WHERE patientId = :patientId ORDER BY startDate DESC")
    fun observePregnancies(patientId: Long): Flow<List<PregnancyEntity>>

    @Query("SELECT * FROM pregnancies WHERE id = :id")
    suspend fun getPregnancyById(id: Long): PregnancyEntity?

    @Query("""
        SELECT pregnancy_visits.*
        FROM pregnancy_visits
        INNER JOIN visits ON visits.id = pregnancy_visits.visitId
        WHERE pregnancy_visits.pregnancyId = :pregnancyId
        ORDER BY visits.visitDate DESC
    """)
    suspend fun getPregnancyVisits(pregnancyId: Long): List<PregnancyVisitEntity>

    @Query("SELECT * FROM delivery_records WHERE patientId = :patientId ORDER BY deliveryDate DESC")
    fun observeDeliveries(patientId: Long): Flow<List<DeliveryRecordEntity>>

    @Query("SELECT * FROM delivery_records WHERE id = :id")
    suspend fun getDeliveryById(id: Long): DeliveryRecordEntity?

    @Query("SELECT * FROM newborn_records WHERE deliveryId = :deliveryId")
    suspend fun getNewborns(deliveryId: Long): List<NewbornRecordEntity>

    @Query("SELECT * FROM delivery_complications WHERE deliveryId = :deliveryId")
    suspend fun getComplications(deliveryId: Long): List<DeliveryComplicationEntity>

    @Query("SELECT * FROM maternal_followups WHERE patientId = :patientId ORDER BY followupDate DESC")
    suspend fun getFollowups(patientId: Long): List<MaternalFollowupEntity>
}