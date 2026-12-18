package com.imam.muttaqeen.v9.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.imam.muttaqeen.v9.data.local.entity.DiagnosisEntryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalDictionarySourceEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermCategoryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermSynonymEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermTranslationEntity
import com.imam.muttaqeen.v9.data.local.entity.DictionaryUpdateLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicalDictionaryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTermIgnore(term: MedicalTermEntity): Long

    @Query("""
        SELECT * FROM medical_terms
        WHERE LOWER(TRIM(termAr)) = LOWER(TRIM(:termAr))
          AND LOWER(TRIM(termEn)) = LOWER(TRIM(:termEn))
          AND abbreviation IS :abbreviation
          AND categoryId IS :categoryId
          AND sourceId IS :sourceId
          AND isApproved = :isApproved
          AND dictionaryVersion IS :dictionaryVersion
        ORDER BY id ASC LIMIT 1
    """)
    suspend fun findTermByFullIdentity(
        termAr: String, termEn: String, abbreviation: String?,
        categoryId: Long?, sourceId: Long?, isApproved: Boolean,
        dictionaryVersion: String?
    ): MedicalTermEntity?

    /** Serialized null-safe insert; never replaces a term or cascaded child rows. */
    @Transaction
    suspend fun insertTermIfMissing(term: MedicalTermEntity): Long {
        val normalizedAbbreviation = term.abbreviation?.trim()?.takeIf { it.isNotEmpty() }
        val existing = findTermByFullIdentity(
            term.termAr.trim(), term.termEn.trim(), normalizedAbbreviation,
            term.categoryId, term.sourceId, term.isApproved, term.dictionaryVersion
        )
        if (existing != null) return existing.id
        val inserted = insertTermIgnore(term)
        if (inserted != -1L) return inserted
        return findTermByFullIdentity(
            term.termAr.trim(), term.termEn.trim(), normalizedAbbreviation,
            term.categoryId, term.sourceId, term.isApproved, term.dictionaryVersion
        )?.id ?: -1L
    }
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTranslation(translation: MedicalTermTranslationEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSynonym(synonym: MedicalTermSynonymEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertCategory(category: MedicalTermCategoryEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSource(source: MedicalDictionarySourceEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertUpdateLog(log: DictionaryUpdateLogEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertDiagnosisEntry(entry: DiagnosisEntryEntity): Long

    @Query("SELECT * FROM medical_terms WHERE termAr LIKE '%' || :query || '%' OR termEn LIKE '%' || :query || '%' OR abbreviation LIKE '%' || :query || '%' ORDER BY termAr LIMIT 100")
    fun searchTerms(query: String): Flow<List<MedicalTermEntity>>
    @Query("SELECT * FROM medical_terms WHERE termAr = :text OR termEn = :text LIMIT 10")
    suspend fun findExactTerm(text: String): List<MedicalTermEntity>
    @Query("SELECT * FROM medical_terms WHERE (:language = 'ar' AND termAr = :text) OR (:language = 'en' AND termEn = :text) LIMIT 10")
    suspend fun findExactTermByLanguage(text: String, language: String): List<MedicalTermEntity>
    @Query("SELECT DISTINCT t.* FROM medical_terms t INNER JOIN medical_term_synonyms s ON s.termId = t.id WHERE s.language = :language AND s.synonym LIKE '%' || :query || '%' LIMIT 50")
    fun searchBySynonym(query: String, language: String): Flow<List<MedicalTermEntity>>
    @Query("SELECT * FROM medical_terms WHERE id = :id") suspend fun getTermById(id: Long): MedicalTermEntity?
    @Query("SELECT * FROM medical_term_translations WHERE termId = :termId") suspend fun getTranslations(termId: Long): List<MedicalTermTranslationEntity>
    @Query("SELECT * FROM medical_term_synonyms WHERE termId = :termId") suspend fun getSynonyms(termId: Long): List<MedicalTermSynonymEntity>
    @Query("SELECT * FROM medical_term_categories ORDER BY nameAr") suspend fun getCategories(): List<MedicalTermCategoryEntity>
    @Query("SELECT * FROM medical_dictionary_sources") suspend fun getSources(): List<MedicalDictionarySourceEntity>
    @Query("SELECT * FROM diagnosis_entries WHERE patientId = :patientId ORDER BY createdAt DESC") fun observeDiagnosisEntries(patientId: Long): Flow<List<DiagnosisEntryEntity>>
    @Query("SELECT * FROM diagnosis_entries WHERE visitId = :visitId ORDER BY createdAt DESC") suspend fun getDiagnosisEntriesForVisit(visitId: Long): List<DiagnosisEntryEntity>
    @Query("SELECT COUNT(*) FROM medical_terms") suspend fun countTerms(): Int
    @Query("SELECT MAX(version) FROM dictionary_update_logs") suspend fun getLatestDictionaryVersion(): String?
}
