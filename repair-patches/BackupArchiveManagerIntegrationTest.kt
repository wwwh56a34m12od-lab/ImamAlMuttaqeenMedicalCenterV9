package com.imam.muttaqeen.v9.core.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import com.imam.muttaqeen.v9.data.local.AppDatabase
import com.imam.muttaqeen.v9.data.local.entity.PatientEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyImageEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyOrderEntity
import com.imam.muttaqeen.v9.data.local.entity.RadiologyReportEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BackupArchiveManagerIntegrationTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        clearTestFiles()
        database = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        runCatching { database.close() }
        clearTestFiles()
    }

    @Test
    fun exportAndRestoreWithImageRebindsPathAndPreservesPreviousFiles() = runBlocking {
        val originalBytes = byteArrayOf(1, 3, 5, 7, 9, 11)
        val imageId = insertRadiologyRecord(withImage = true, imageBytes = originalBytes)
        val archive = ByteArrayOutputStream()
        BackupArchiveManager.export(context, database, archive)

        val liveImage = File(context.filesDir, "radiology/report-image.jpg")
        liveImage.writeBytes(byteArrayOf(99, 98, 97))

        val restoredCount = BackupArchiveManager.restore(
            context, database, ByteArrayInputStream(archive.toByteArray())
        )

        assertEquals(1, restoredCount)
        assertArrayEquals(originalBytes, liveImage.readBytes())
        val restoredDb = SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        )
        try {
            restoredDb.rawQuery(
                "SELECT filePath, uri FROM radiology_images WHERE id = ?",
                arrayOf(imageId.toString()),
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
        val oldImages = File(context.filesDir, "radiology.before-restore/report-image.jpg")
        assertTrue(oldDb.isFile)
        assertArrayEquals(byteArrayOf(99, 98, 97), oldImages.readBytes())
    }

    @Test
    fun exportAndRestoreWithoutImagesCreatesValidEmptyRadiologyDirectory() = runBlocking {
        insertRadiologyRecord(withImage = false)
        val archive = ByteArrayOutputStream()
        BackupArchiveManager.export(context, database, archive)

        val restoredCount = BackupArchiveManager.restore(
            context, database, ByteArrayInputStream(archive.toByteArray())
        )

        assertEquals(0, restoredCount)
        assertTrue(File(context.filesDir, "radiology").isDirectory)
        val restoredDb = SQLiteDatabase.openDatabase(
            context.getDatabasePath(AppDatabase.DATABASE_NAME).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        )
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

    @Test
    fun tamperedImageArchiveIsRejectedBeforeRoomDatabaseIsClosed() = runBlocking {
        val originalBytes = byteArrayOf(2, 4, 6, 8)
        insertRadiologyRecord(withImage = true, imageBytes = originalBytes)
        val archive = ByteArrayOutputStream()
        BackupArchiveManager.export(context, database, archive)
        val corrupted = replaceRadiologyEntry(archive.toByteArray(), byteArrayOf(88, 77, 66))

        assertThrows(IllegalArgumentException::class.java) {
            BackupArchiveManager.restore(context, database, ByteArrayInputStream(corrupted))
        }

        assertEquals(1, database.patientDao().countPatients())
        assertArrayEquals(originalBytes, File(context.filesDir, "radiology/report-image.jpg").readBytes())
        assertTrue(context.getDatabasePath(AppDatabase.DATABASE_NAME).isFile)
        assertFalse(File(context.filesDir, "radiology.before-restore").exists())
    }

    private suspend fun insertRadiologyRecord(
        withImage: Boolean,
        imageBytes: ByteArray = byteArrayOf(),
    ): Long {
        val patientId = database.patientDao().insertPatient(
            PatientEntity(
                uuid = "backup-test-${System.nanoTime()}",
                fileNumber = "PAT-${(System.nanoTime() % 900000).toString().padStart(6, '0')}",
                fullName = "مريض اختبار النسخ",
                gender = "male",
            )
        )
        val orderId = database.radiologyDao().insertOrder(
            RadiologyOrderEntity(
                orderNumber = "RAD-${System.nanoTime()}",
                patientId = patientId,
            )
        )
        val reportId = database.radiologyDao().insertReport(
            RadiologyReportEntity(orderId = orderId, findings = "integration test")
        )
        if (!withImage) return 0L
        val image = File(context.filesDir, "radiology/report-image.jpg")
        image.parentFile?.mkdirs()
        image.writeBytes(imageBytes)
        return database.radiologyDao().insertImage(
            RadiologyImageEntity(
                reportId = reportId,
                uri = Uri.fromFile(image).toString(),
                filePath = image.absolutePath,
                mimeType = "image/jpeg",
            )
        )
    }

    private fun replaceRadiologyEntry(archive: ByteArray, replacement: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(archive)).use { input ->
            ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    zip.putNextEntry(ZipEntry(entry.name))
                    if (entry.name.startsWith("radiology/")) {
                        zip.write(replacement)
                    } else {
                        input.copyTo(zip)
                    }
                    zip.closeEntry()
                    input.closeEntry()
                }
            }
        }
        return output.toByteArray()
    }

    private fun clearTestFiles() {
        runCatching { context.deleteDatabase(AppDatabase.DATABASE_NAME) }
        File(context.filesDir, "radiology").deleteRecursively()
        File(context.filesDir, "radiology.before-restore").deleteRecursively()
        val db = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        File(db.parentFile, AppDatabase.DATABASE_NAME + ".before-restore").delete()
        File(db.parentFile, AppDatabase.DATABASE_NAME + ".restore").delete()
        File(db.absolutePath + "-wal").delete()
        File(db.absolutePath + "-shm").delete()
    }
}
