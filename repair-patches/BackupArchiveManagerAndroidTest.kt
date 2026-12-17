package com.imam.muttaqeen.v9.core.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.imam.muttaqeen.v9.data.local.AppDatabase
import com.imam.muttaqeen.v9.data.local.entity.PatientEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyImageEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyOrderEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyReportEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupArchiveManagerAndroidTest {
    private lateinit var context: Context
    private var database: AppDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearTestFiles()
        database = openDatabase()
    }

    @After
    fun tearDown() {
        runCatching { database?.close() }
        clearTestFiles()
    }

    // Runs only against the emulator's disposable app-private database and synthetic records.
    @Test
    fun emulatorRoundTripRestoresDatabaseAndImageAndProtectsPreviousRecoveryPoint() = runBlocking {
        val expectedImage = byteArrayOf(10, 20, 30, 40, 50)
        insertRadiologyRecord(expectedImage)
        val archive = ByteArrayOutputStream()
        BackupArchiveManager.export(context, requireNotNull(database), archive)

        val liveImage = File(context.filesDir, "radiology/report-image.jpg")
        liveImage.writeBytes(byteArrayOf(99, 98, 97))
        assertEquals(1, BackupArchiveManager.restore(
            context, requireNotNull(database), ByteArrayInputStream(archive.toByteArray())
        ))
        database = null

        assertArrayEquals(expectedImage, liveImage.readBytes())
        val restoredDb = openReadOnlyDatabase()
        try {
            restoredDb.rawQuery(
                "SELECT filePath, uri FROM radiology_images",
                null,
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(liveImage.canonicalPath, cursor.getString(0))
                assertEquals(Uri.fromFile(liveImage.canonicalFile).toString(), cursor.getString(1))
            }
            restoredDb.rawQuery("PRAGMA user_version", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            restoredDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            restoredDb.close()
        }

        val oldDb = File(context.getDatabasePath(AppDatabase.DATABASE_NAME).parentFile,
            AppDatabase.DATABASE_NAME + ".before-restore")
        val oldImage = File(context.filesDir, "radiology.before-restore/report-image.jpg")
        assertTrue(oldDb.isFile)
        assertArrayEquals(byteArrayOf(99, 98, 97), oldImage.readBytes())

        // A second restore must refuse to overwrite the preserved recovery point.
        database = openDatabase()
        val secondRestoreFailure = assertThrows(IllegalArgumentException::class.java) {
            BackupArchiveManager.restore(
                context, requireNotNull(database), ByteArrayInputStream(archive.toByteArray())
            )
        }
        assertTrue(secondRestoreFailure.message.orEmpty().contains("استعادة سابقة"))
        assertEquals(1, runBlocking { requireNotNull(database).patientDao().countPatients() })
        assertArrayEquals(expectedImage, liveImage.readBytes())
        assertTrue(oldDb.isFile)
        assertArrayEquals(byteArrayOf(99, 98, 97), oldImage.readBytes())
    }

    @Test
    fun emulatorRoundTripWithNoRadiologyImagesRestoresValidDatabase() = runBlocking {
        insertRadiologyRecord(null)
        val archive = ByteArrayOutputStream()
        BackupArchiveManager.export(context, requireNotNull(database), archive)

        assertEquals(0, BackupArchiveManager.restore(
            context, requireNotNull(database), ByteArrayInputStream(archive.toByteArray())
        ))
        database = null
        assertTrue(File(context.filesDir, "radiology").isDirectory)

        val restoredDb = openReadOnlyDatabase()
        try {
            restoredDb.rawQuery("SELECT COUNT(*) FROM radiology_images", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            restoredDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("ok", cursor.getString(0))
            }
        } finally {
            restoredDb.close()
        }
    }

    private fun openDatabase(): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
            .allowMainThreadQueries()
            .build()

    private fun openReadOnlyDatabase(): SQLiteDatabase =
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        )

    private suspend fun insertRadiologyRecord(imageBytes: ByteArray?): Long {
        val db = requireNotNull(database)
        val patientId = db.patientDao().insertPatient(
            PatientEntity(
                uuid = "backup-emulator-${System.nanoTime()}",
                fileNumber = "PAT-000001",
                fullName = "مريض اختبار المحاكي",
                gender = "male",
            )
        )
        val orderId = db.radiologyDao().insertOrder(
            RadiologyOrderEntity(orderNumber = "RAD-${System.nanoTime()}", patientId = patientId)
        )
        val reportId = db.radiologyDao().insertReport(
            RadiologyReportEntity(orderId = orderId, findings = "synthetic emulator test")
        )
        if (imageBytes == null) return 0L

        val image = File(context.filesDir, "radiology/report-image.jpg")
        image.parentFile?.mkdirs()
        image.writeBytes(imageBytes)
        return db.radiologyDao().insertImage(
            RadiologyImageEntity(
                reportId = reportId,
                uri = Uri.fromFile(image).toString(),
                filePath = image.absolutePath,
                mimeType = "image/jpeg",
            )
        )
    }

    private fun clearTestFiles() {
        runCatching { context.deleteDatabase(AppDatabase.DATABASE_NAME) }
        File(context.filesDir, "radiology").deleteRecursively()
        File(context.filesDir, "radiology.before-restore").deleteRecursively()
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        File(dbFile.parentFile, AppDatabase.DATABASE_NAME + ".before-restore").delete()
        File(dbFile.parentFile, AppDatabase.DATABASE_NAME + ".restore").delete()
        File(dbFile.absolutePath + "-wal").delete()
        File(dbFile.absolutePath + "-shm").delete()
    }
}
