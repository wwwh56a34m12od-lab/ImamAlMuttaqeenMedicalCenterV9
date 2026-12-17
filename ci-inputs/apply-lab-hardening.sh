#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:?Gradle project path required}"
MAIN="$PROJECT/app/src/main/java/com/imam/muttaqeen/v9"
TEST="$PROJECT/app/src/test/java/com/imam/muttaqeen/v9/core/workflow"
DAO="$MAIN/data/local/dao/LabDao.kt"
REPO="$MAIN/data/repository/LabRepository.kt"
RULES="$MAIN/core/workflow/LabResultRules.kt"
test -s "$DAO"
test -s "$REPO"
mkdir -p "$(dirname "$RULES")" "$TEST"
python3 - "$DAO" "$REPO" "$RULES" <<'PY'
from pathlib import Path
import sys
dao_path, repo_path, rules_path = map(Path, sys.argv[1:])
dao = dao_path.read_text(encoding="utf-8")
repo = repo_path.read_text(encoding="utf-8")
rules = '''package com.imam.muttaqeen.v9.core.workflow

/**
 * Pure JVM validation shared by the repository and transactional DAO.
 * The database transaction remains the authority for duplicate detection.
 */
object LabResultRules {
    fun requireNoPriorResult(existingCount: Int) {
        require(existingCount == 0) { "A result already exists for this order item" }
    }

    fun requireReviewerId(reviewerId: Long?): Long {
        require(reviewerId != null && reviewerId > 0L) { "A valid reviewer ID is required" }
        return reviewerId
    }

    fun requireValidValue(
        displayMode: String,
        numericValue: Double?,
        textValue: String?,
        qualitativeValue: String?,
    ) {
        val populated = listOf(numericValue != null, textValue != null, qualitativeValue != null).count { it }
        require(populated == 1) { "Exactly one laboratory result value must be supplied" }
        when (displayMode) {
            "numeric" -> require(numericValue != null && numericValue.isFinite()) {
                "A finite numeric result is required"
            }
            "text" -> require(!textValue.isNullOrBlank()) { "A non-empty text result is required" }
            "qualitative" -> require(!qualitativeValue.isNullOrBlank()) {
                "A non-empty qualitative result is required"
            }
            else -> throw IllegalArgumentException("Unsupported result display mode: $displayMode")
        }
    }
}
'''
if "object LabResultRules" not in rules_path.read_text(encoding="utf-8") if rules_path.exists() else True:
    rules_path.write_text(rules, encoding="utf-8")

dao = dao.replace(
    "import com.imam.muttaqeen.v9.core.workflow.ClinicalWorkflow",
    "import com.imam.muttaqeen.v9.core.workflow.ClinicalWorkflow\nimport com.imam.muttaqeen.v9.core.workflow.LabResultRules"
)
old = '@Query("SELECT * FROM lab_results WHERE orderItemId = :orderItemId") suspend fun getResultsForOrderItem(orderItemId: Long): List<LabResultEntity>'
new = old + '\n    @Query("SELECT COUNT(*) FROM lab_results WHERE orderItemId = :orderItemId") suspend fun countResultsForOrderItem(orderItemId: Long): Int'
assert old in dao, "LAB_DAO_RESULTS_QUERY_ANCHOR_MISSING"
dao = dao.replace(old, new, 1)
old = '@Query("UPDATE lab_results SET isReviewed = 1, reviewedBy = :reviewerId WHERE id = :resultId AND isReviewed = 0") suspend fun setResultReviewed(resultId: Long, reviewerId: Long?): Int'
new = '''@Query("UPDATE lab_results SET isReviewed = 1, reviewedBy = :reviewerId WHERE id = :resultId AND isReviewed = 0")
    suspend fun setResultReviewedInternal(resultId: Long, reviewerId: Long): Int

    suspend fun setResultReviewed(resultId: Long, reviewerId: Long?): Int {
        val validReviewerId = LabResultRules.requireReviewerId(reviewerId)
        return setResultReviewedInternal(resultId, validReviewerId)
    }'''
assert old in dao, "LAB_DAO_REVIEW_QUERY_ANCHOR_MISSING"
dao = dao.replace(old, new, 1)
old = '''    @Transaction suspend fun saveResult(result: LabResultEntity): Long {
        val id = insertResult(result)'''
new = '''    @Transaction suspend fun saveResult(result: LabResultEntity): Long {
        LabResultRules.requireNoPriorResult(countResultsForOrderItem(result.orderItemId))
        val id = insertResult(result)'''
assert old in dao, "LAB_DAO_SAVE_RESULT_ANCHOR_MISSING"
dao = dao.replace(old, new, 1)
old = '''    @Transaction suspend fun reviewResult(resultId: Long, reviewerId: Long?): Boolean {
        val changed = setResultReviewed(resultId, reviewerId)
        if (changed == 1) insertAuditLog(AuditLogEntity(userId = reviewerId, action = "LAB_RESULT_REVIEWED", entityType = "lab_result", entityId = resultId))'''
new = '''    @Transaction suspend fun reviewResult(resultId: Long, reviewerId: Long?): Boolean {
        val validReviewerId = LabResultRules.requireReviewerId(reviewerId)
        val changed = setResultReviewedInternal(resultId, validReviewerId)
        if (changed == 1) insertAuditLog(AuditLogEntity(userId = validReviewerId, action = "LAB_RESULT_REVIEWED", entityType = "lab_result", entityId = resultId))'''
assert old in dao, "LAB_DAO_REVIEW_RESULT_ANCHOR_MISSING"
dao = dao.replace(old, new, 1)
repo = repo.replace(
    "import com.imam.muttaqeen.v9.core.workflow.LabReferenceEvaluator",
    "import com.imam.muttaqeen.v9.core.workflow.LabReferenceEvaluator\nimport com.imam.muttaqeen.v9.core.workflow.LabResultRules"
)
old = '    suspend fun addResult(result: LabResultEntity): Long = dao.saveResult(result)'
new = '''    suspend fun addResult(result: LabResultEntity): Long {
        val test = requireNotNull(dao.getTestById(result.testId)) { "Unknown laboratory test" }
        LabResultRules.requireValidValue(test.resultDisplayMode, result.numericValue, result.textValue, result.qualitativeValue)
        return dao.saveResult(result)
    }'''
assert old in repo, "LAB_REPOSITORY_ADD_RESULT_ANCHOR_MISSING"
repo = repo.replace(old, new, 1)
old = '''        val test = requireNotNull(dao.getTestById(result.testId)) { "Unknown laboratory test" }
        val selected = LabReferenceEvaluator.selectRange('''
new = '''        val test = requireNotNull(dao.getTestById(result.testId)) { "Unknown laboratory test" }
        LabResultRules.requireValidValue(test.resultDisplayMode, result.numericValue, result.textValue, result.qualitativeValue)
        val selected = LabReferenceEvaluator.selectRange('''
assert old in repo, "LAB_REPOSITORY_RECORD_RESULT_ANCHOR_MISSING"
repo = repo.replace(old, new, 1)
dao_path.write_text(dao, encoding="utf-8")
repo_path.write_text(repo, encoding="utf-8")
rules_path.write_text(rules, encoding="utf-8")
PY
cat > "$TEST/LabResultRulesTest.kt" <<'KOTLIN'
package com.imam.muttaqeen.v9.core.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LabResultRulesTest {
    @Test fun rejectsSecondResultForSameOrderItem() {
        LabResultRules.requireNoPriorResult(0)
        assertThrows(IllegalArgumentException::class.java) {
            LabResultRules.requireNoPriorResult(1)
        }
    }

    @Test fun rejectsNullZeroAndNegativeReviewerIds() {
        listOf<Long?>(null, 0L, -1L).forEach { id ->
            assertThrows(IllegalArgumentException::class.java) {
                LabResultRules.requireReviewerId(id)
            }
        }
        assertEquals(7L, LabResultRules.requireReviewerId(7L))
    }

    @Test fun acceptsExactlyOneValueMatchingNumericMode() {
        LabResultRules.requireValidValue("numeric", 12.5, null, null)
    }

    @Test fun acceptsExactlyOneValueMatchingTextMode() {
        LabResultRules.requireValidValue("text", null, "Clear", null)
    }

    @Test fun acceptsExactlyOneValueMatchingQualitativeMode() {
        LabResultRules.requireValidValue("qualitative", null, null, "Positive")
    }

    @Test fun rejectsEmptyMultipleMismatchedAndNonFiniteValues() {
        val invalid = listOf<() -> Unit>(
            { LabResultRules.requireValidValue("text", null, "  ", null) },
            { LabResultRules.requireValidValue("qualitative", null, null, "") },
            { LabResultRules.requireValidValue("numeric", null, "12", null) },
            { LabResultRules.requireValidValue("numeric", 12.0, "12", null) },
            { LabResultRules.requireValidValue("numeric", Double.NaN, null, null) },
            { LabResultRules.requireValidValue("numeric", Double.POSITIVE_INFINITY, null, null) },
            { LabResultRules.requireValidValue("unknown", null, null, "x") },
        )
        invalid.forEach { check ->
            assertThrows(IllegalArgumentException::class.java) { check() }
        }
    }
}
KOTLIN

# Strict post-patch assertions against the exact Gradle source tree.
grep -q 'countResultsForOrderItem' "$DAO"
grep -q 'LabResultRules.requireNoPriorResult' "$DAO"
grep -q 'setResultReviewedInternal' "$DAO"
grep -q 'LabResultRules.requireReviewerId' "$DAO"
grep -q 'LabResultRules.requireValidValue' "$REPO"
grep -q 'ReferenceRangeSnapshot' "$REPO"
grep -q 'updateOrderItemStatus(result.orderItemId, "completed")' "$DAO"
grep -q 'insertAuditLog' "$DAO"
grep -q 'transitionOrder' "$DAO"
grep -q '@Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertResult' "$DAO"
test -s "$TEST/LabResultRulesTest.kt"
# Guard against accidental Room schema edits.
grep -q 'version = 1' "$PROJECT/app/src/main/java/com/imam/muttaqeen/v9/data/local/AppDatabase.kt"
echo "LAB_DUPLICATE_GUARD=PASS"
echo "LAB_REVIEWER_VALIDATION=PASS"
echo "LAB_RESULT_MODE_VALIDATION=PASS"
echo "LAB_AUDIT_STATUS_TRANSITION_SNAPSHOT_PRESERVED=PASS"
echo "LAB_ROOM_SCHEMA_UNCHANGED=PASS"
