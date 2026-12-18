#!/usr/bin/env python3
"""Apply narrowly scoped Room KSP corrections to the extracted Run 176 source."""
from pathlib import Path
import sys

root = Path(sys.argv[1])
base = root / "app/src/main/java/com/imam/muttaqeen/v9"
converters = base / "data/local/TypeConverters.kt"
text = converters.read_text(encoding="utf-8")
old = """    @TypeConverter
    fun fromTimestamp(value: Long?): Long? = value

    @TypeConverter
    fun toTimestamp(value: Long?): Long? = value

"""
if old not in text:
    raise SystemExit("EXPECTED_IDENTITY_TIMESTAMP_CONVERTERS_NOT_FOUND")
converters.write_text(text.replace(old, "", 1), encoding="utf-8")

maternity = base / "data/local/dao/MaternityDao.kt"
text = maternity.read_text(encoding="utf-8")
old = '@Query("SELECT * FROM pregnancy_visits WHERE pregnancyId = :pregnancyId ORDER BY visitDate DESC")'
new = '@Query("SELECT pv.* FROM pregnancy_visits AS pv INNER JOIN visits AS v ON v.id = pv.visitId WHERE pv.pregnancyId = :pregnancyId ORDER BY v.visitDate DESC")'
if old not in text:
    raise SystemExit("EXPECTED_PREGNANCY_VISITS_QUERY_NOT_FOUND")
maternity.write_text(text.replace(old, new, 1), encoding="utf-8")

report = base / "data/local/dao/ReportDao.kt"
text = report.read_text(encoding="utf-8")
old = '@Query("SELECT COUNT(*) FROM deliveries WHERE deliveryDate BETWEEN :from AND :to")'
new = '@Query("SELECT COUNT(*) FROM delivery_records WHERE deliveryDate BETWEEN :from AND :to")'
if old not in text:
    raise SystemExit("EXPECTED_DELIVERIES_QUERY_NOT_FOUND")
report.write_text(text.replace(old, new, 1), encoding="utf-8")

print("ROOM_KSP_CORRECTIONS=3")
print("IDENTITY_CONVERTERS_REMOVED=2")
print("PREGNANCY_VISITS_QUERY=JOIN visits.visitDate")
print("DELIVERIES_QUERY_TABLE=delivery_records")
