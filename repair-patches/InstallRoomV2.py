#!/usr/bin/env python3
"""Install the additive Room V1->V2 upgrade into the extracted Run176 project."""
from pathlib import Path
import hashlib, re, sys

root = Path(sys.argv[1]).resolve()
base = root / "app/src/main/java/com/imam/muttaqeen/v9/data/local"
patient = base / "entity/PatientEntities.kt"
database = base / "AppDatabase.kt"
container = base / "AppContainer.kt"
for path in (patient, database, container):
    if not path.is_file():
        raise SystemExit("REQUIRED_SOURCE_MISSING=" + str(path))

source = patient.read_text(encoding="utf-8")
if "import androidx.room.ColumnInfo" not in source:
    anchor = "import androidx.room.Entity\n"
    if source.count(anchor) != 1:
        raise SystemExit("PATIENT_ENTITY_IMPORT_ANCHOR_MISMATCH")
    source = source.replace(anchor, "import androidx.room.ColumnInfo\n" + anchor, 1)

if "val ageYears: Int" not in source:
    anchor = "    val updatedAt: Long = System.currentTimeMillis(),\n)"
    if source.count(anchor) != 1:
        raise SystemExit("PATIENT_ENTITY_FIELD_ANCHOR_MISMATCH")
    replacement = (
        "    val updatedAt: Long = System.currentTimeMillis(),\n"
        "    @ColumnInfo(defaultValue = \"0\") val ageYears: Int = 0,\n"
        "    @ColumnInfo(defaultValue = \"0\") val ageMonths: Int = 0,\n"
        "    @ColumnInfo(defaultValue = \"0\") val ageDays: Int = 0,\n)"
    )
    source = source.replace(anchor, replacement, 1)

required_fields = [
    '@ColumnInfo(defaultValue = "0") val ageYears: Int = 0',
    '@ColumnInfo(defaultValue = "0") val ageMonths: Int = 0',
    '@ColumnInfo(defaultValue = "0") val ageDays: Int = 0',
    "val dateOfBirth: Long?",
]
if not all(field in source for field in required_fields):
    raise SystemExit("PATIENT_V2_FIELDS_INVALID")
patient.write_text(source, encoding="utf-8")

source = database.read_text(encoding="utf-8")
if re.search(r"\bversion\s*=\s*1\b", source):
    source, count = re.subn(r"\bversion\s*=\s*1\b", "version = 2", source, count=1)
    if count != 1:
        raise SystemExit("APP_DATABASE_VERSION_PATCH_FAILED")
if not re.search(r"\bversion\s*=\s*2\b", source):
    raise SystemExit("APP_DATABASE_VERSION_NOT_2")
database.write_text(source, encoding="utf-8")

source = container.read_text(encoding="utf-8")
migration_import = "import com.imam.muttaqeen.v9.data.local.migration.MIGRATION_1_2"
if migration_import not in source:
    anchor = "import androidx.room.Room\n"
    if source.count(anchor) != 1:
        raise SystemExit("APP_CONTAINER_IMPORT_ANCHOR_MISMATCH")
    source = source.replace(anchor, anchor + migration_import + "\n", 1)
builder_anchor = ").build()"
if "addMigrations(MIGRATION_1_2)" not in source:
    if source.count(builder_anchor) != 1:
        raise SystemExit("APP_CONTAINER_BUILDER_ANCHOR_MISMATCH")
    source = source.replace(builder_anchor, ").addMigrations(MIGRATION_1_2).build()", 1)
if migration_import not in source or "addMigrations(MIGRATION_1_2)" not in source:
    raise SystemExit("APP_CONTAINER_MIGRATION_NOT_REGISTERED")
container.write_text(source, encoding="utf-8")

migration = base / "migration/DatabaseMigrations.kt"
migration.parent.mkdir(parents=True, exist_ok=True)
migration.write_text("""package com.imam.muttaqeen.v9.data.local.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * V1 -> V2 is additive: it preserves dateOfBirth and all patient rows.
 * Duplicate references are redirected before duplicate parent rows are removed.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE patients ADD COLUMN ageYears INTEGER NOT NULL DEFAULT 0")
        database.execSQL("ALTER TABLE patients ADD COLUMN ageMonths INTEGER NOT NULL DEFAULT 0")
        database.execSQL("ALTER TABLE patients ADD COLUMN ageDays INTEGER NOT NULL DEFAULT 0")

        // Canonical department is the lowest ID for each trimmed, case-insensitive code.
        database.execSQL("CREATE TEMP TABLE _v9_department_merge(oldId INTEGER PRIMARY KEY, newId INTEGER NOT NULL)")
        database.execSQL(\"\"\"
            INSERT INTO _v9_department_merge(oldId, newId)
            SELECT d.id, (SELECT MIN(c.id) FROM departments c
              WHERE LOWER(TRIM(c.code)) = LOWER(TRIM(d.code)))
            FROM departments d
            WHERE d.id <> (SELECT MIN(c.id) FROM departments c
              WHERE LOWER(TRIM(c.code)) = LOWER(TRIM(d.code)))
        \"\"\".trimIndent())
        database.execSQL("UPDATE visits SET departmentId = (SELECT newId FROM _v9_department_merge m WHERE m.oldId = visits.departmentId) WHERE departmentId IN (SELECT oldId FROM _v9_department_merge)")
        database.execSQL("UPDATE department_visits SET departmentId = (SELECT newId FROM _v9_department_merge m WHERE m.oldId = department_visits.departmentId) WHERE departmentId IN (SELECT oldId FROM _v9_department_merge)")
        database.execSQL("UPDATE clinical_records SET departmentId = (SELECT newId FROM _v9_department_merge m WHERE m.oldId = clinical_records.departmentId) WHERE departmentId IN (SELECT oldId FROM _v9_department_merge)")
        database.execSQL("UPDATE employees SET departmentId = (SELECT newId FROM _v9_department_merge m WHERE m.oldId = employees.departmentId) WHERE departmentId IN (SELECT oldId FROM _v9_department_merge)")
        database.execSQL("DELETE FROM departments WHERE id IN (SELECT oldId FROM _v9_department_merge)")
        database.execSQL("DROP TABLE _v9_department_merge")

        // Full term identity includes approval and dictionary version. IS is NULL-safe.
        database.execSQL("CREATE TEMP TABLE _v9_term_merge(oldId INTEGER PRIMARY KEY, newId INTEGER NOT NULL)")
        database.execSQL(\"\"\"
            INSERT INTO _v9_term_merge(oldId, newId)
            SELECT t.id, (
              SELECT MIN(c.id) FROM medical_terms c
              WHERE LOWER(TRIM(c.termAr)) = LOWER(TRIM(t.termAr))
                AND LOWER(TRIM(c.termEn)) = LOWER(TRIM(t.termEn))
                AND c.abbreviation IS t.abbreviation
                AND c.categoryId IS t.categoryId
                AND c.sourceId IS t.sourceId
                AND c.isApproved = t.isApproved
                AND c.dictionaryVersion IS t.dictionaryVersion
            )
            FROM medical_terms t
            WHERE t.id <> (
              SELECT MIN(c.id) FROM medical_terms c
              WHERE LOWER(TRIM(c.termAr)) = LOWER(TRIM(t.termAr))
                AND LOWER(TRIM(c.termEn)) = LOWER(TRIM(t.termEn))
                AND c.abbreviation IS t.abbreviation
                AND c.categoryId IS t.categoryId
                AND c.sourceId IS t.sourceId
                AND c.isApproved = t.isApproved
                AND c.dictionaryVersion IS t.dictionaryVersion
            )
        \"\"\".trimIndent())
        database.execSQL("UPDATE diagnoses SET approvedTermId = (SELECT newId FROM _v9_term_merge m WHERE m.oldId = diagnoses.approvedTermId) WHERE approvedTermId IN (SELECT oldId FROM _v9_term_merge)")
        database.execSQL("UPDATE diagnosis_entries SET termId = (SELECT newId FROM _v9_term_merge m WHERE m.oldId = diagnosis_entries.termId) WHERE termId IN (SELECT oldId FROM _v9_term_merge)")
        database.execSQL("UPDATE medical_term_translations SET termId = (SELECT newId FROM _v9_term_merge m WHERE m.oldId = medical_term_translations.termId) WHERE termId IN (SELECT oldId FROM _v9_term_merge)")
        database.execSQL("UPDATE medical_term_synonyms SET termId = (SELECT newId FROM _v9_term_merge m WHERE m.oldId = medical_term_synonyms.termId) WHERE termId IN (SELECT oldId FROM _v9_term_merge)")
        database.execSQL("DELETE FROM medical_terms WHERE id IN (SELECT oldId FROM _v9_term_merge)")
        database.execSQL("DROP TABLE _v9_term_merge")

        // Expression indexes cover nullable identity parts; unlike ordinary UNIQUE indexes,
        // COALESCE prevents multiple NULL identities from bypassing uniqueness.
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_departments_code_normalized ON departments(LOWER(TRIM(code)))")
        database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_medical_terms_identity_normalized ON medical_terms(LOWER(TRIM(termAr)), LOWER(TRIM(termEn)), COALESCE(abbreviation, ''), COALESCE(categoryId, -1), COALESCE(sourceId, -1), isApproved, COALESCE(dictionaryVersion, ''))")
    }
}
""", encoding="utf-8")

for path in (patient, database, container, migration):
    print("INSTALLED_FILE=" + str(path.relative_to(root)))
    print("SHA256_" + path.name + "=" + hashlib.sha256(path.read_bytes()).hexdigest())
assert all(field in patient.read_text(encoding="utf-8") for field in required_fields)
assert "version = 2" in database.read_text(encoding="utf-8")
assert "addMigrations(MIGRATION_1_2)" in container.read_text(encoding="utf-8")
print("ROOM_V2_INSTALL_ASSERTIONS=PASS")
