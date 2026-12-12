package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.MedicalDictionaryDao
import com.imam.muttaqeen.v9.data.local.entity.DiagnosisEntryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermCategoryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermSynonymEntity
import kotlinx.coroutines.flow.Flow

/**
 * Offline bilingual medical dictionary. All searches are local (Room) and
 * require no network. Only approved terms can be returned as translations.
 */
class MedicalDictionaryRepository(private val dao: MedicalDictionaryDao) {
    fun searchTerms(query: String): Flow<List<MedicalTermEntity>> = dao.searchTerms(query)
    fun searchBySynonym(query: String): Flow<List<MedicalTermEntity>> = dao.searchBySynonym(query)
    suspend fun findExactTerm(text: String) = dao.findExactTerm(text)
    suspend fun getTermById(id: Long): MedicalTermEntity? = dao.getTermById(id)
    suspend fun getTranslations(termId: Long) = dao.getTranslations(termId)
    suspend fun getSynonyms(termId: Long) = dao.getSynonyms(termId)
    suspend fun getCategories(): List<MedicalTermCategoryEntity> = dao.getCategories()
    suspend fun countTerms(): Int = dao.countTerms()
    suspend fun getLatestDictionaryVersion(): String? = dao.getLatestDictionaryVersion()

    suspend fun translate(text: String, from: String, to: String): String? {
        if (from == to || text.isBlank()) return null
        val term = dao.findExactTerm(text.trim()).firstOrNull() ?: return null
        val approvedTranslation = dao.getTranslations(term.id)
            .firstOrNull { it.language == to && it.isApproved }?.text
        if (!approvedTranslation.isNullOrBlank()) return approvedTranslation
        if (!term.isApproved) return null
        return when (to) {
            "en" -> term.termEn.takeIf { it.isNotBlank() }
            "ar" -> term.termAr.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    suspend fun addTerm(
        termAr: String,
        termEn: String,
        abbreviation: String?,
        categoryId: Long?,
        sourceId: Long?,
        synonyms: List<String> = emptyList(),
    ): Long {
        val termId = dao.insertTerm(
            MedicalTermEntity(
                termAr = termAr,
                termEn = termEn,
                abbreviation = abbreviation,
                categoryId = categoryId,
                sourceId = sourceId,
                isApproved = false,
            )
        )
        synonyms.filter { it.isNotBlank() }.forEach { synonym ->
            dao.insertSynonym(
                MedicalTermSynonymEntity(termId = termId, language = "ar", synonym = synonym.trim())
            )
        }
        return termId
    }

    suspend fun saveDiagnosisEntry(entry: DiagnosisEntryEntity): Long = dao.insertDiagnosisEntry(entry)
    fun observeDiagnosisEntries(patientId: Long): Flow<List<DiagnosisEntryEntity>> =
        dao.observeDiagnosisEntries(patientId)
    suspend fun getDiagnosisEntriesForVisit(visitId: Long) = dao.getDiagnosisEntriesForVisit(visitId)
}
