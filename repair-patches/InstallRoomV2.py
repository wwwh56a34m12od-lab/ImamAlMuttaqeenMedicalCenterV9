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

/** Additive V1 -> V2 migration. Existing dateOfBirth and patient rows are preserved. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE patients ADD COLUMN ageYears INTEGER NOT NULL DEFAULT 0")
        database.execSQL("ALTER TABLE patients ADD COLUMN ageMonths INTEGER NOT NULL DEFAULT 0")
        database.execSQL("ALTER TABLE patients ADD COLUMN ageDays INTEGER NOT NULL DEFAULT 0")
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
