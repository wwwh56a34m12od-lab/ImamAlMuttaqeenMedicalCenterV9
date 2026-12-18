package com.imam.muttaqeen.v9.data.repository

import com.imam.muttaqeen.v9.data.local.dao.MedicalDictionaryDao
import com.imam.muttaqeen.v9.data.local.entity.DiagnosisEntryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermCategoryEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermEntity
import com.imam.muttaqeen.v9.data.local.entity.MedicalTermSynonymEntity
import kotlinx.coroutines.flow.Flow

/** Offline bilingual dictionary. Only explicitly approved translations are returned. */
class MedicalDictionaryRepository(private val dao: MedicalDictionaryDao) {
    fun searchTerms(query: String): Flow<List<MedicalTermEntity>> = dao.searchTerms(query)
    fun searchBySynonym(query: String, language: String): Flow<List<MedicalTermEntity>> =
        dao.searchBySynonym(query, language)
    suspend fun findExactTerm(text: String) = dao.findExactTerm(text)
    suspend fun getTermById(id: Long): MedicalTermEntity? = dao.getTermById(id)
    suspend fun getTranslations(termId: Long) = dao.getTranslations(termId)
    suspend fun getSynonyms(termId: Long) = dao.getSynonyms(termId)
    suspend fun getCategories(): List<MedicalTermCategoryEntity> = dao.getCategories()
    suspend fun countTerms(): Int = dao.countTerms()
    suspend fun getLatestDictionaryVersion(): String? = dao.getLatestDictionaryVersion()

    suspend fun translate(text: String, from: String, to: String): String? {
        if (text.isBlank() || from == to || from !in setOf("ar", "en") || to !in setOf("ar", "en")) return null
        val term = dao.findExactTermByLanguage(text.trim(), from).firstOrNull() ?: return null
        if (!term.isApproved) return null
        return dao.getTranslations(term.id)
            .firstOrNull { it.language == to && it.isApproved }?.text?.takeIf { it.isNotBlank() }
    }

    suspend fun addTerm(termAr: String, termEn: String, abbreviation: String?, categoryId: Long?, sourceId: Long?, synonyms: List<String> = emptyList()): Long {
        val candidate = MedicalTermEntity(
            termAr = termAr.trim(), termEn = termEn.trim(),
            abbreviation = abbreviation?.trim()?.takeIf { it.isNotEmpty() },
            categoryId = categoryId, sourceId = sourceId, isApproved = false
        )
        val existing = dao.findTermByFullIdentity(
            candidate.termAr, candidate.termEn, candidate.abbreviation,
            candidate.categoryId, candidate.sourceId, candidate.isApproved,
            candidate.dictionaryVersion
        )
        val termId = existing?.id ?: run {
            val inserted = dao.insertTermIgnore(candidate)
            if (inserted != -1L) inserted else dao.findTermByFullIdentity(
                candidate.termAr, candidate.termEn, candidate.abbreviation,
                candidate.categoryId, candidate.sourceId, candidate.isApproved,
                candidate.dictionaryVersion
            )?.id ?: error("Dictionary term insert conflict could not be resolved")
        }
        synonyms.filter { it.isNotBlank() }.forEach {
            dao.insertSynonym(MedicalTermSynonymEntity(termId = termId, language = "ar", synonym = it.trim()))
        }
        return termId
    }

    suspend fun addSynonym(termId: Long, language: String, synonym: String): Long? {
        if (language !in setOf("ar", "en") || synonym.isBlank() || dao.getTermById(termId) == null) return null
        return dao.insertSynonym(MedicalTermSynonymEntity(termId = termId, language = language, synonym = synonym.trim()))
    }

    suspend fun saveDiagnosisEntry(entry: DiagnosisEntryEntity): Long = dao.insertDiagnosisEntry(entry)
    fun observeDiagnosisEntries(patientId: Long): Flow<List<DiagnosisEntryEntity>> = dao.observeDiagnosisEntries(patientId)
    suspend fun getDiagnosisEntriesForVisit(visitId: Long) = dao.getDiagnosisEntriesForVisit(visitId)
}
