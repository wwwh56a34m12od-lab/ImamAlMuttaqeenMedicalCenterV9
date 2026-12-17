package com.imam.muttaqeen.v9.core.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.RoomDatabase
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Full offline backup: Room database plus app-private radiology images.
 * Restore validates everything in staging before replacing live files.
 */
object BackupArchiveManager {
    private const val DATABASE_NAME = "imam_v9.db"
    private const val FORMAT_VERSION = "V9_BACKUP_1"

    fun export(context: Context, database: RoomDatabase, output: OutputStream) {
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { }
        val dbFile = context.getDatabasePath(DATABASE_NAME)
        require(dbFile.isFile && dbFile.length() > 0L) { "ملف قاعدة البيانات غير موجود" }
        val imageRoot = File(context.filesDir, "radiology")
        val images = if (imageRoot.isDirectory) imageRoot.walkTopDown().filter { it.isFile }.toList() else emptyList()
        val props = Properties().apply {
            setProperty("format", FORMAT_VERSION)
            setProperty("database.sha256", sha256(dbFile))
            setProperty("images.count", images.size.toString())
        }
        images.forEachIndexed { index, file ->
            val relative = "radiology/" + file.relativeTo(imageRoot).invariantSeparatorsPath
            require(!relative.contains("..")) { "مسار صورة غير آمن" }
            props.setProperty("image.$index.path", relative)
            props.setProperty("image.$index.sha256", sha256(file))
        }
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATABASE_NAME))
            dbFile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            images.forEach { file ->
                val relative = "radiology/" + file.relativeTo(imageRoot).invariantSeparatorsPath
                zip.putNextEntry(ZipEntry(relative))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("manifest.properties"))
            props.store(zip, "Imam Al-Muttaqeen Medical Center V9 backup")
            zip.closeEntry()
            zip.finish()
        }
    }

    /**
     * Restores only after ZIP path/hash checks and SQLite integrity_check pass.
     * The caller must close the app process after success so Room reopens the restored DB.
     */
    fun restore(context: Context, database: RoomDatabase, input: InputStream): Int {
        val stage = File(context.cacheDir, "v9-restore-stage").apply {
            deleteRecursively()
            mkdirs()
        }
        require(stage.isDirectory) { "تعذر إنشاء مساحة الاستعادة المؤقتة" }
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    require(!entry.isDirectory && !name.startsWith("/") && !name.contains("\\") &&
                        name.split("/").none { it == ".." || it.isBlank() }) { "مسار غير آمن داخل النسخة الاحتياطية" }
                    require(name == DATABASE_NAME || name == "manifest.properties" ||
                        (name.startsWith("radiology/") && name.length > "radiology/".length)) {
                        "ملف غير معروف داخل النسخة الاحتياطية: $name"
                    }
                    val target = File(stage, name)
                    require(target.canonicalPath.startsWith(stage.canonicalPath + File.separator)) { "تجاوز مسار الاستعادة" }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                    zip.closeEntry()
                }
            }
            val dbStage = File(stage, DATABASE_NAME)
            val manifest = File(stage, "manifest.properties")
            require(dbStage.isFile && dbStage.length() > 0L && manifest.isFile) { "النسخة لا تحتوي قاعدة البيانات أو بيان الملفات" }
            val props = Properties().apply { manifest.inputStream().use(::load) }
            require(props.getProperty("format") == FORMAT_VERSION) { "إصدار النسخة الاحتياطية غير مدعوم" }
            require(sha256(dbStage) == props.getProperty("database.sha256")) { "فشل التحقق من سلامة قاعدة البيانات" }
            val count = props.getProperty("images.count")?.toIntOrNull() ?: error("عدد الصور غير صالح")
            require(count in 0..10000) { "عدد الصور خارج النطاق المسموح" }
            for (index in 0 until count) {
                val path = props.getProperty("image.$index.path") ?: error("مسار صورة مفقود")
                require(path.startsWith("radiology/") && !path.contains("..") && !path.contains("\\")) { "مسار صورة غير آمن" }
                val image = File(stage, path)
                require(image.isFile && image.length() > 0L && sha256(image) == props.getProperty("image.$index.sha256")) {
                    "الصورة غير مكتملة أو تالفة: $path"
                }
            }
            val sqlite = SQLiteDatabase.openDatabase(dbStage.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                sqlite.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    require(cursor.moveToFirst() && cursor.getString(0).equals("ok", true)) { "قاعدة البيانات في النسخة غير سليمة" }
                }
            } finally { sqlite.close() }

            val liveDb = context.getDatabasePath(DATABASE_NAME)
            val newDb = File(liveDb.parentFile, "$DATABASE_NAME.restore")
            val oldDb = File(liveDb.parentFile, "$DATABASE_NAME.before-restore")
            val liveImages = File(context.filesDir, "radiology")
            val stagedImages = File(stage, "radiology")
            val oldImages = File(context.filesDir, "radiology.before-restore")
            liveDb.parentFile?.mkdirs()
            newDb.delete(); oldDb.delete(); oldImages.deleteRecursively()
            dbStage.copyTo(newDb, overwrite = true)
            val newImages = if (stagedImages.isDirectory) stagedImages else File(stage, "radiology-empty").apply { mkdirs() }

            database.close()
            File(liveDb.absolutePath + "-wal").delete()
            File(liveDb.absolutePath + "-shm").delete()
            var oldDbMoved = false
            var newDbMoved = false
            var oldImagesMoved = false
            var newImagesMoved = false
            try {
                if (liveImages.exists()) {
                    require(liveImages.renameTo(oldImages)) { "تعذر حفظ مجلد الصور الحالي قبل الاستعادة" }
                    oldImagesMoved = true
                }
                require(newImages.renameTo(liveImages)) { "تعذر وضع صور النسخة الاحتياطية" }
                newImagesMoved = true
                if (liveDb.exists()) {
                    require(liveDb.renameTo(oldDb)) { "تعذر حفظ قاعدة البيانات الحالية" }
                    oldDbMoved = true
                }
                require(newDb.renameTo(liveDb)) { "تعذر تفعيل قاعدة البيانات المستعادة" }
                newDbMoved = true
                oldDb.delete()
                oldImages.deleteRecursively()
            } catch (failure: Throwable) {
                if (newDbMoved) liveDb.delete()
                if (oldDbMoved && oldDb.exists()) oldDb.renameTo(liveDb)
                if (newImagesMoved) liveImages.deleteRecursively()
                if (oldImagesMoved && oldImages.exists()) oldImages.renameTo(liveImages)
                throw failure
            }
            require(newDbMoved) { "لم تكتمل عملية الاستعادة" }
            return count
        } finally {
            stage.deleteRecursively()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
