package com.imam.muttaqeen.v9

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.imam.muttaqeen.v9.data.local.AppDatabase
import com.imam.muttaqeen.v9.data.local.migration.MIGRATION_1_2
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Executes the production Room migration against a real exported V1 schema on Android SQLite. */
@RunWith(AndroidJUnit4::class)
class RoomV1ToV2MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun mergesNullSafeDuplicatesAndPreservesEveryDependentRow() {
        val dbName = "v9-room-v1-to-v2-migration-test"
        val trackedTables = listOf(
            "patients", "departments", "visits", "department_visits",
            "clinical_records", "employees", "medical_terms", "diagnoses",
            "diagnosis_entries", "medical_term_translations", "medical_term_synonyms"
        )
        val expectedBefore = mapOf(
            "patients" to 1, "departments" to 2, "visits" to 1,
            "department_visits" to 1, "clinical_records" to 1, "employees" to 2,
            "medical_terms" to 3, "diagnoses" to 1, "diagnosis_entries" to 1,
            "medical_term_translations" to 1, "medical_term_synonyms" to 1
        )
        val expectedAfter = mapOf(
            "patients" to 1, "departments" to 1, "visits" to 1,
            "department_visits" to 1, "clinical_records" to 1, "employees" to 2,
            "medical_terms" to 2, "diagnoses" to 1, "diagnosis_entries" to 1,
            "medical_term_translations" to 1, "medical_term_synonyms" to 1
        )
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO patients(id,uuid,fileNumber,fullName,gender,status,createdAt,updatedAt) VALUES(1,'p-1','PAT-000001','Migration Test','other','active',1,1)")
            execSQL("INSERT INTO departments(id,code,nameAr,nameEn) VALUES(1,'DEPT_TEST','قسم اختبار','Test Department')")
            execSQL("INSERT INTO departments(id,code,nameAr,nameEn) VALUES(2,'DEPT_TEST','قسم اختبار مكرر','Duplicate Test Department')")
            execSQL("INSERT INTO visits(id,uuid,patientId,departmentId,visitDate,visitType,patientCategory,status,createdAt,updatedAt) VALUES(1,'v-1',1,2,1,'new','adult','open',1,1)")
            execSQL("INSERT INTO department_visits(id,departmentId,visitId,createdAt) VALUES(1,2,1,1)")
            execSQL("INSERT INTO clinical_records(id,patientId,visitId,departmentId,recordType,content,createdAt) VALUES(1,1,1,2,'note','preserve',1)")
            execSQL("INSERT INTO employees(id,employeeCode,fullName,departmentId,isActive) VALUES(1,'EMP-1','Test Employee',2,1)")
            // A second dependent row points to the same duplicate department parent.
            execSQL("INSERT INTO employees(id,employeeCode,fullName,departmentId,isActive) VALUES(2,'EMP-2','Second Test Employee',2,1)")

            // All nullable identity components are NULL: duplicate detection must be NULL-safe.
            execSQL("INSERT INTO medical_terms(id,termAr,termEn,abbreviation,categoryId,sourceId,isApproved,dictionaryVersion,createdAt) VALUES(10,'اختبار','test',NULL,NULL,NULL,0,NULL,1)")
            execSQL("INSERT INTO medical_terms(id,termAr,termEn,abbreviation,categoryId,sourceId,isApproved,dictionaryVersion,createdAt) VALUES(11,'اختبار','test',NULL,NULL,NULL,0,NULL,2)")
            // ID 12 differs only in dictionaryVersion: a partial identity conflict, not a duplicate.
            execSQL("INSERT INTO medical_terms(id,termAr,termEn,abbreviation,categoryId,sourceId,isApproved,dictionaryVersion,createdAt) VALUES(12,'اختبار','test',NULL,NULL,NULL,0,'v2',3)")
            execSQL("INSERT INTO diagnoses(id,patientId,visitId,originalText,originalLanguage,approvedTermId,isApproved,isPrimary,createdAt) VALUES(1,1,1,'اختبار','ar',11,0,1,1)")
            execSQL("INSERT INTO diagnosis_entries(id,patientId,visitId,originalText,originalLanguage,termId,isApproved,createdAt) VALUES(1,1,1,'اختبار','ar',11,0,1)")
            execSQL("INSERT INTO medical_term_translations(id,termId,language,text,isApproved) VALUES(1,11,'en','test translation',0)")
            execSQL("INSERT INTO medical_term_synonyms(id,termId,language,synonym) VALUES(1,11,'ar','مرادف اختبار')")
            fun countRows(table: String): Int =
                query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }
            trackedTables.forEach { table ->
                val actual = countRows(table)
                Log.i("V9_MIGRATION_EVIDENCE", "ROW_COUNT_BEFORE table=$table count=$actual")
                assertEquals("Unexpected V1 row count for $table", expectedBefore.getValue(table), actual)
            }
            close()
        }

        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).close()

        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val room = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2)
            .build()
        try {
            val db = room.openHelper.writableDatabase
            fun countRows(table: String): Int =
                db.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

            Log.i("V9_MIGRATION_EVIDENCE", "V2_DATABASE_OPENED=PASS")
            trackedTables.forEach { table ->
                val actual = countRows(table)
                Log.i("V9_MIGRATION_EVIDENCE", "ROW_COUNT_AFTER table=$table count=$actual")
                assertEquals("Unexpected V2 row count for $table", expectedAfter.getValue(table), actual)
            }
            assertEquals(1, db.query("SELECT departmentId FROM visits WHERE id=1").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(1, db.query("SELECT departmentId FROM department_visits WHERE id=1").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(1, db.query("SELECT departmentId FROM clinical_records WHERE id=1").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(1, db.query("SELECT departmentId FROM employees WHERE id=1").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(1, db.query("SELECT departmentId FROM employees WHERE id=2").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(10, db.query("SELECT approvedTermId FROM diagnoses WHERE id=1").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(10, db.query("SELECT termId FROM diagnosis_entries WHERE id=1").use { it.moveToFirst(); it.getLong(0) })
            assertEquals(1, db.query("SELECT COUNT(*) FROM medical_term_translations WHERE termId=10").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, db.query("SELECT COUNT(*) FROM medical_term_synonyms WHERE termId=10").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(1, db.query("SELECT COUNT(*) FROM medical_terms WHERE id=12 AND dictionaryVersion='v2'").use { it.moveToFirst(); it.getInt(0) })

            db.query("PRAGMA foreign_key_check").use { violations ->
                var violationCount = 0
                while (violations.moveToNext()) {
                    violationCount++
                    val detail = (0 until violations.columnCount).joinToString(",") { index ->
                        "${violations.getString(index)}"
                    }
                    Log.e("V9_MIGRATION_EVIDENCE", "FOREIGN_KEY_VIOLATION=$detail")
                }
                Log.i("V9_MIGRATION_EVIDENCE", "PRAGMA_FOREIGN_KEY_CHECK violations=$violationCount")
                assertEquals("PRAGMA foreign_key_check returned orphan rows", 0, violationCount)
            }
            assertEquals(1, db.query("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_departments_code'").use { it.moveToFirst(); it.getInt(0) })
        } finally {
            room.close()
            context.deleteDatabase(dbName)
        }
    }
}
