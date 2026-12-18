#!/usr/bin/env python3
"""Align V2 Room indices with the migration and fix the generated Kotlin terminator."""
from pathlib import Path
import re, shutil, sys

root = Path(sys.argv[1]).resolve()
base = root / "app/src/main/java/com/imam/muttaqeen/v9"
entity_dir = base / "data/local/entity"

# Use the reviewed user entities that include the missing child-side FK indices.
user_target = entity_dir / "UserEntities.kt"
user_source = Path(__file__).with_name("UserEntities.kt")
if not user_source.is_file() or not user_target.is_file():
    raise SystemExit("USER_ENTITY_SOURCE_OR_TARGET_MISSING")
reviewed_users = user_source.read_text(encoding="utf-8")
for required in ('Index(value = ["permissionId"])', 'Index(value = ["roleId"])'):
    if required not in reviewed_users:
        raise SystemExit("REVIEWED_USER_ENTITY_INDEX_MISSING=" + required)
user_target.write_text(reviewed_users, encoding="utf-8")

# Departments.code is the stable logical key and must be enforced by SQLite.
candidates = [p for p in entity_dir.glob("*.kt") if "data class DepartmentEntity" in p.read_text(encoding="utf-8")]
if len(candidates) != 1:
    raise SystemExit("EXPECTED_ONE_DEPARTMENT_ENTITY_FILE; found=" + str(len(candidates)))
department_file = candidates[0]
text = department_file.read_text(encoding="utf-8")
if 'Index(value = ["code"], unique = true)' not in text:
    if "import androidx.room.Index" not in text:
        anchor = "import androidx.room.Entity\n"
        if text.count(anchor) != 1:
            raise SystemExit("DEPARTMENT_ENTITY_IMPORT_ANCHOR_MISMATCH")
        text = text.replace(anchor, anchor + "import androidx.room.Index\n", 1)
    pattern = re.compile(r'@Entity\((?=[^)]*tableName\s*=\s*"departments")[^)]*\)')
    match = pattern.search(text)
    if not match:
        raise SystemExit("DEPARTMENT_ENTITY_ANNOTATION_NOT_FOUND")
    annotation = match.group(0)
    if "indices" in annotation:
        raise SystemExit("DEPARTMENT_ENTITY_ALREADY_HAS_UNREVIEWED_INDICES")
    replacement = annotation[:-1] + ', indices = [Index(value = ["code"], unique = true)])'
    text = text[:match.start()] + replacement + text[match.end():]
department_file.write_text(text, encoding="utf-8")

migration = base / "data/local/migration/DatabaseMigrations.kt"
text = migration.read_text(encoding="utf-8")
# Fix the literal backslash-n accidentally emitted by the migration generator.
text = text.replace(r"\\n    }", "\n    }")
department_anchor = 'database.execSQL("DROP TABLE _v9_department_merge")'
department_index = 'database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_departments_code` ON `departments` (`code`)")'
if department_index not in text:
    if text.count(department_anchor) != 1:
        raise SystemExit("DEPARTMENT_MERGE_ANCHOR_MISMATCH")
    text = text.replace(department_anchor, department_anchor + "\n        " + department_index, 1)
term_anchor = 'database.execSQL("DROP TABLE _v9_term_merge")'
user_indices = [
    'database.execSQL("CREATE INDEX IF NOT EXISTS `index_role_permissions_permissionId` ON `role_permissions` (`permissionId`)")',
    'database.execSQL("CREATE INDEX IF NOT EXISTS `index_user_roles_roleId` ON `user_roles` (`roleId`)")',
]
if not all(item in text for item in user_indices):
    if text.count(term_anchor) != 1:
        raise SystemExit("TERM_MERGE_ANCHOR_MISMATCH")
    text = text.replace(term_anchor, term_anchor + "\n        " + "\n        ".join(user_indices), 1)
if r"\\n    }" in text:
    raise SystemExit("MIGRATION_LITERAL_NEWLINE_REMAINS")
migration.write_text(text, encoding="utf-8")

# Verify entity declarations and the SQL that the V1->V2 migration must apply.
assert 'Index(value = ["code"], unique = true)' in department_file.read_text(encoding="utf-8")
assert 'Index(value = ["permissionId"])' in user_target.read_text(encoding="utf-8")
assert 'Index(value = ["roleId"])' in user_target.read_text(encoding="utf-8")
for item in [department_index] + user_indices:
    assert item in migration.read_text(encoding="utf-8")
print("DEPARTMENT_UNIQUE_INDEX=INSTALLED")
print("USER_CHILD_FOREIGN_KEY_INDEXES=2_INSTALLED")
print("MIGRATION_INDEX_SQL=INSTALLED")
print("MIGRATION_KOTLIN_TERMINATOR=CHECKED")
