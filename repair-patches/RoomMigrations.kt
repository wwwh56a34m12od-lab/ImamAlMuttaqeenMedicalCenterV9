package com.imam.muttaqeen.v9.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Additive-only database upgrades. Existing patient and clinical records are never dropped. */
object RoomMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V1_TO_V2_SQL.forEach { statement -> db.execSQL(statement) }
        }
    }

    internal val V1_TO_V2_SQL = listOf(
        """
        CREATE TABLE IF NOT EXISTS lab_result_parameters (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            resultId INTEGER NOT NULL,
            parameterCode TEXT NOT NULL,
            nameAr TEXT NOT NULL,
            nameEn TEXT NOT NULL,
            numericValue REAL,
            textValue TEXT,
            qualitativeValue TEXT,
            unit TEXT,
            referenceRangeText TEXT,
            sortOrder INTEGER NOT NULL,
            FOREIGN KEY(resultId) REFERENCES lab_results(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_lab_result_parameters_resultId ON lab_result_parameters (resultId)",
        "CREATE UNIQUE INDEX IF NOT EXISTS index_lab_result_parameters_resultId_parameterCode ON lab_result_parameters (resultId, parameterCode)",
        """
        CREATE TABLE IF NOT EXISTS lab_result_verifications (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            resultId INTEGER NOT NULL,
            reviewerId INTEGER,
            decision TEXT NOT NULL,
            notes TEXT,
            verifiedAt INTEGER NOT NULL,
            FOREIGN KEY(resultId) REFERENCES lab_results(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_lab_result_verifications_resultId ON lab_result_verifications (resultId)",
        "CREATE INDEX IF NOT EXISTS index_lab_result_verifications_verifiedAt ON lab_result_verifications (verifiedAt)",
        """
        CREATE TABLE IF NOT EXISTS clinical_workflow_events (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            patientId INTEGER NOT NULL,
            visitId INTEGER,
            eventType TEXT NOT NULL,
            recordType TEXT NOT NULL,
            recordId INTEGER NOT NULL,
            status TEXT NOT NULL,
            occurredAt INTEGER NOT NULL,
            actorId INTEGER,
            details TEXT,
            FOREIGN KEY(patientId) REFERENCES patients(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(visitId) REFERENCES visits(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_clinical_workflow_events_patientId_occurredAt ON clinical_workflow_events (patientId, occurredAt)",
        "CREATE INDEX IF NOT EXISTS index_clinical_workflow_events_visitId_occurredAt ON clinical_workflow_events (visitId, occurredAt)",
        "CREATE INDEX IF NOT EXISTS index_clinical_workflow_events_eventType ON clinical_workflow_events (eventType)",
        "CREATE INDEX IF NOT EXISTS index_clinical_workflow_events_recordType_recordId ON clinical_workflow_events (recordType, recordId)",
    )
}
