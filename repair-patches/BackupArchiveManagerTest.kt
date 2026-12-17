package com.imam.muttaqeen.v9.core.backup

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupArchiveManagerTest {
    @Test fun emptyImageSetIsValid() {
        assertEquals(0, BackupArchiveManager.validateImageMappings(emptyList()))
    }

    @Test fun multipleDistinctImagesAreValid() {
        assertEquals(2, BackupArchiveManager.validateImageMappings(
            listOf(1L to "radiology/one.jpg", 2L to "radiology/nested/two.jpg")
        ))
    }

    @Test fun duplicatePathAcrossDifferentImageIdsIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupArchiveManager.validateImageMappings(
                listOf(11L to "radiology/shared.jpg", 12L to "radiology/shared.jpg")
            )
        }
    }

    @Test fun duplicateImageIdIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupArchiveManager.validateImageMappings(
                listOf(11L to "radiology/one.jpg", 11L to "radiology/two.jpg")
            )
        }
    }

    @Test fun traversalAndMalformedPathsAreRejected() {
        listOf(
            "radiology/../outside.jpg",
            "radiology/./image.jpg",
            "radiology//image.jpg",
            "radiology/",
            """radiology\outside.jpg""",
            "/radiology/image.jpg"
        ).forEach { path ->
            assertThrows(IllegalArgumentException::class.java) {
                BackupArchiveManager.validateImagePath(path)
            }
        }
    }

    @Test fun duplicateZipEntryIsRejected() {
        val names = mutableSetOf("imam_v9.db")
        assertThrows(IllegalArgumentException::class.java) {
            BackupArchiveManager.addUniqueZipEntry(names, "imam_v9.db")
        }
    }

    @Test fun sha256RejectsTamperedAndMalformedDigests() {
        val dir = Files.createTempDirectory("v9-backup-hash").toFile()
        try {
            val file = File(dir, "image.jpg").apply { writeText("original-image-bytes") }
            val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
            assertTrue(BackupArchiveManager.matchesSha256(file, digest))
            file.writeText("tampered-image-bytes")
            assertFalse(BackupArchiveManager.matchesSha256(file, digest))
            assertFalse(BackupArchiveManager.matchesSha256(file, "0".repeat(64)))
            assertFalse(BackupArchiveManager.matchesSha256(file, "invalid"))
            assertFalse(BackupArchiveManager.matchesSha256(file, null))
        } finally { dir.deleteRecursively() }
    }

    @Test fun successfulSwapPreservesPreviousFilesAsRecoveryPoint() {
        val dir = Files.createTempDirectory("v9-backup-swap-ok").toFile()
        try {
            val liveDb = File(dir, "imam_v9.db").apply { writeText("old-db") }
            val newDb = File(dir, "imam_v9.db.restore").apply { writeText("new-db") }
            val oldDb = File(dir, "imam_v9.db.before-restore")
            val liveImages = File(dir, "radiology").apply {
                mkdirs(); File(this, "old.jpg").writeText("old-image")
            }
            val newImages = File(dir, "stage-radiology").apply {
                mkdirs(); File(this, "new.jpg").writeText("new-image")
            }
            val oldImages = File(dir, "radiology.before-restore")
            BackupArchiveManager.swapRestoreFiles(liveDb, newDb, oldDb, liveImages, newImages, oldImages)
            assertEquals("new-db", liveDb.readText())
            assertEquals("old-db", oldDb.readText())
            assertEquals("new-image", File(liveImages, "new.jpg").readText())
            assertEquals("old-image", File(oldImages, "old.jpg").readText())
        } finally { dir.deleteRecursively() }
    }

    @Test fun rollbackContinuesRestoringImagesWhenDatabaseRollbackAlsoFails() {
        val dir = Files.createTempDirectory("v9-backup-rollback-secondary-failure").toFile()
        try {
            val liveDb = File(dir, "imam_v9.db").apply { writeText("old-db") }
            val newDb = File(dir, "imam_v9.db.restore").apply { writeText("new-db") }
            val oldDb = File(dir, "imam_v9.db.before-restore")
            val liveImages = File(dir, "radiology").apply {
                mkdirs(); File(this, "old.jpg").writeText("old-image")
            }
            val newImages = File(dir, "stage-radiology").apply {
                mkdirs(); File(this, "new.jpg").writeText("new-image")
            }
            val oldImages = File(dir, "radiology.before-restore")
            val failure = assertThrows(IllegalArgumentException::class.java) {
                BackupArchiveManager.swapRestoreFiles(
                    liveDb, newDb, oldDb, liveImages, newImages, oldImages
                ) { from, to ->
                    if ((from == newDb && to == liveDb) || (from == oldDb && to == liveDb)) {
                        false
                    } else {
                        from.renameTo(to)
                    }
                }
            }
            assertTrue(failure.suppressed.isNotEmpty())
            assertFalse(liveDb.exists())
            assertTrue(oldDb.exists())
            assertEquals("old-image", File(liveImages, "old.jpg").readText())
            assertFalse(oldImages.exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun failedDatabaseActivationRollsBackBothDatabaseAndImages() {
        val dir = Files.createTempDirectory("v9-backup-swap-rollback").toFile()
        try {
            val liveDb = File(dir, "imam_v9.db").apply { writeText("old-db") }
            val newDb = File(dir, "imam_v9.db.restore").apply { writeText("new-db") }
            val oldDb = File(dir, "imam_v9.db.before-restore")
            val liveImages = File(dir, "radiology").apply {
                mkdirs(); File(this, "old.jpg").writeText("old-image")
            }
            val newImages = File(dir, "stage-radiology").apply {
                mkdirs(); File(this, "new.jpg").writeText("new-image")
            }
            val oldImages = File(dir, "radiology.before-restore")
            assertThrows(IllegalArgumentException::class.java) {
                BackupArchiveManager.swapRestoreFiles(
                    liveDb, newDb, oldDb, liveImages, newImages, oldImages
                ) { from, to ->
                    if (from == newDb && to == liveDb) false else from.renameTo(to)
                }
            }
            assertEquals("old-db", liveDb.readText())
            assertFalse(oldDb.exists())
            assertEquals("old-image", File(liveImages, "old.jpg").readText())
            assertFalse(oldImages.exists())
            assertTrue(newDb.exists())
        } finally { dir.deleteRecursively() }
    }
}
