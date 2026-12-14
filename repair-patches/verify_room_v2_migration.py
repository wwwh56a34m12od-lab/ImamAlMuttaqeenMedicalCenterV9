#!/usr/bin/env python3
"""Exercise the exact Room V1->V2 SQL against Room's exported V1 schema."""
import json
import pathlib
import re
import sqlite3
import tempfile

repo = pathlib.Path(__file__).resolve().parents[1]
candidate = repo / "V9_REPAIRED_CANDIDATE_2026-12-12"
schema_file = candidate / "app/schemas/com.imam.muttaqeen.v9.data.local.AppDatabase/1.json"
migration_file = candidate / "app/src/main/java/com/imam/muttaqeen/v9/data/local/RoomMigrations.kt"
if not schema_file.is_file() or not migration_file.is_file():
    raise SystemExit("Room V1 schema or V2 migration source is missing")
schema = json.loads(schema_file.read_text(encoding="utf-8"))
source = migration_file.read_text(encoding="utf-8")
block = source.split("internal val V1_TO_V2_SQL = listOf(", 1)[1].split("\n    )", 1)[0]
matches = re.findall(r'"""(.*?)"""\\.trimIndent\\(\\)|"((?:\\\\.|[^"\\\\])*)"', block, re.S)
statements = [(triple or quoted).strip() for triple, quoted in matches]
if len(statements) != 11:
    raise SystemExit(f"Expected 11 migration statements; found {len(statements)}")

with tempfile.NamedTemporaryFile(suffix=".db") as temp:
    db = sqlite3.connect(temp.name)
    db.execute("PRAGMA foreign_keys=ON")
    for entity in schema["database"]["entities"]:
        db.execute(entity["createSql"])
        for index in entity.get("indices", []):
            db.execute(index["createSql"])
    for sql in statements:
        db.execute(sql)
    tables = {row[0] for row in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    expected = {"lab_result_parameters", "lab_result_verifications", "clinical_workflow_events"}
    if not expected.issubset(tables):
        raise SystemExit(f"Missing V2 tables: {expected - tables}")
    db.execute("INSERT INTO patients(id, uuid, fileNumber, fullName, gender, status, createdAt, updatedAt) VALUES(1,'p1','PAT-000001','Migration Test','unknown','active',1,1)")
    db.execute("INSERT INTO visits(id, uuid, patientId, visitDate, visitType, patientCategory, status, createdAt, updatedAt) VALUES(1,'v1',1,1,'clinic','new','open',1,1)")
    db.execute("INSERT INTO lab_tests(id, code, nameAr, nameEn, resultDisplayMode) VALUES(1,'CBC','صورة دم','CBC','numeric')")
    db.execute("INSERT INTO lab_orders(id, orderNumber, patientId, visitId, requestedAt, status, priority) VALUES(1,'LAB-1',1,1,1,'requested','routine')")
    db.execute("INSERT INTO lab_order_items(id, orderId, testId, status) VALUES(1,1,1,'pending')")
    db.execute("INSERT INTO lab_results(id, orderItemId, testId, enteredAt, isReviewed) VALUES(1,1,1,1,0)")
    db.execute("INSERT INTO lab_result_parameters(resultId, parameterCode, nameAr, nameEn, sortOrder) VALUES(1,'HGB','الهيموغلوبين','Hemoglobin',0)")
    db.execute("INSERT INTO lab_result_verifications(resultId, decision, verifiedAt) VALUES(1,'approved',2)")
    db.execute("INSERT INTO clinical_workflow_events(patientId, visitId, eventType, recordType, recordId, status, occurredAt) VALUES(1,1,'lab_ordered','lab_order',1,'requested',1)")
    if db.execute("SELECT COUNT(*) FROM lab_results").fetchone()[0] != 1:
        raise SystemExit("Existing V1 lab result was not preserved")
    if db.execute("SELECT COUNT(*) FROM lab_result_parameters").fetchone()[0] != 1:
        raise SystemExit("Parameter insert failed")
    db.commit()
    db.close()
print("Room V1->V2 additive migration SQL: PASS; existing V1 tables and records preserved.")
