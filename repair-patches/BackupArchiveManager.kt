package com.imam.muttaqeen.v9.core.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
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
 * Portable V9 backup for the database and radiology image files.
 * Image records are rebound to the target app-private directory during restore.
 */
object BackupArchiveManager {
    private const val DATABASE_NAME = "imam_v9.db"
    private const val FORMAT_VERSION = "V9_BACKUP_1"
    private const val ROOM_SCHEMA_VERSION = 1

    private data class ImageRecord(val id: Long, val file: File)

    fun export(context: Context, database: RoomDatabase, output: OutputStream) {
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { }
        val dbFile = context.getDatabasePath(DATABASE_NAME)
        require(dbFile.isFile && dbFile.length() > 0L) { "ملف قاعدة البيانات غير موجود" }
        val imageRoot = File(context.filesDir, "radiology").canonicalFile
        val records = mutableListOf<ImageRecord>()
        val sqlite = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            require(schemaVersion(sqlite) == ROOM_SCHEMA_VERSION) { "إصدار قاعدة البيانات غير مطابق لإصدار V9 المعتمد" }
            sqlite.rawQuery("SELECT id, filePath FROM radiology_images ORDER BY id", null).use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow("id")
                val pathColumn = cursor.getColumnIndexOrThrow("filePath")
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    if (cursor.isNull(pathColumn) || cursor.getString(pathColumn).isBlank()) {
                        error("سجل صورة الأشعة $id لا يحتوي مسار ملف داخلياً؛ أوقفنا النسخ لتجنب فقد الصورة")
                    }
                    val file = File(cursor.getString(pathColumn)).canonicalFile
                    require(file.path.startsWith(imageRoot.path + File.separator)) { "مسار صورة الأشعة $id خارج مجلد التطبيق" }
                    require(file.isFile && file.length() > 0L) { "ملف صورة الأشعة $id مفقود أو فارغ" }
                    records += ImageRecord(id, file)
                }
            }
        } finally { sqlite.close() }

        val props = Properties().apply {
            setProperty("format", FORMAT_VERSION)
            setProperty("database.schemaVersion", ROOM_SCHEMA_VERSION.toString())
            setProperty("database.sha256", sha256(dbFile))
            setProperty("images.count", records.size.toString())
        }
        val relativePaths = records.map { "radiology/" + it.file.relativeTo(imageRoot).invariantSeparatorsPath }
        require(relativePaths.distinct().size == relativePaths.size) { "يوجد أكثر من سجل يشير إلى ملف الصورة نفسه" }
        records.forEachIndexed { index, record ->
            val relative = relativePaths[index]
            require(!relative.contains("..")) { "مسار صورة غير آمن" }
            props.setProperty("image.$index.id", record.id.toString())
            props.setProperty("image.$index.path", relative)
            props.setProperty("image.$index.sha256", sha256(record.file))
        }
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATABASE_NAME))
            dbFile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            records.forEach { record ->
                val relative = "radiology/" + record.file.relativeTo(imageRoot).invariantSeparatorsPath
                zip.putNextEntry(ZipEntry(relative))
                record.file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("manifest.properties"))
            props.store(zip, "Imam Al-Muttaqeen Medical Center V9 backup")
            zip.closeEntry()
            zip.finish()
        }
    }

    /**
     * Validates the complete archive, hashes, Room schema version and SQLite integrity
     * before closing Room and swapping files. The host app must restart after any attempt.
     */
    fun restore(context: Context, database: RoomDatabase, input: InputStream): Int {
        val stage = File(context.cacheDir, "v9-restore-stage").apply {
            deleteRecursively()
            mkdirs()
        }
        require(stage.isDirectory) { "تعذر إنشاء مساحة الاستعادة المؤقتة" }
        try {
            val zipNames = mutableSetOf<String>()
            var totalExtractedBytes = 0L
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(zipNames.size < 10002) { "عدد الملفات داخل الأرشيف يتجاوز الحد المسموح" }
                    val name = entry.name
                    require(!entry.isDirectory && !name.startsWith("/") && !name.contains("\\") &&
                        name.split("/").none { it == ".." || it.isBlank() }) { "مسار غير آمن داخل النسخة الاحتياطية" }
                    require(name == DATABASE_NAME || name == "manifest.properties" ||
                        (name.startsWith("radiology/") && name.length > "radiology/".length)) {
                        "ملف غير معروف داخل النسخة الاحتياطية: $name"
                    }
                    require(zipNames.add(name)) { "اسم ملف مكرر داخل النسخة الاحتياطية: $name" }
                    val target = File(stage, name)
                    require(target.canonicalPath.startsWith(stage.canonicalPath + File.separator)) { "تجاوز مسار الاستعادة" }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { sink ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            totalExtractedBytes += read
                            require(totalExtractedBytes <= 1024L * 1024L * 1024L) { "حجم النسخة بعد فك الضغط يتجاوز 1 جيجابايت" }
                            sink.write(buffer, 0, read)
                        }
                    }
                    zip.closeEntry()
                }
            }
            val dbStage = File(stage, DATABASE_NAME)
            val manifest = File(stage, "manifest.properties")
            require(dbStage.isFile && dbStage.length() > 0L && manifest.isFile) { "النسخة لا تحتوي قاعدة البيانات أو بيان الملفات" }
            val props = Properties().apply { manifest.inputStream().use(::load) }
            require(props.getProperty("format") == FORMAT_VERSION) { "إصدار النسخة الاحتياطية غير مدعوم" }
            require(props.getProperty("database.schemaVersion")?.toIntOrNull() == ROOM_SCHEMA_VERSION) {
                "إصدار مخطط قاعدة البيانات داخل النسخة غير مطابق؛ لم يتم استبدال البيانات"
            }
            require(sha256(dbStage) == props.getProperty("database.sha256")) { "فشل التحقق من سلامة قاعدة البيانات" }
            val count = props.getProperty("images.count")?.toIntOrNull() ?: error("عدد الصور غير صالح")
            require(count in 0..10000) { "عدد الصور خارج النطاق المسموح" }
            val imageMappings = mutableMapOf<Long, String>()
            val expectedEntries = mutableSetOf(DATABASE_NAME, "manifest.properties")
            for (index in 0 until count) {
                val id = props.getProperty("image.$index.id")?.toLongOrNull() ?: error("معرف صورة مفقود")
                val path = props.getProperty("image.$index.path") ?: error("مسار صورة مفقود")
                require(id > 0L && path.startsWith("radiology/") && !path.contains("..") && !path.contains("\\")) {
                    "معرف أو مسار صورة غير آمن"
                }
                require(imageMappings.put(id, path) == null) { "معرف صورة مكرر في البيان" }
                expectedEntries += path
                val image = File(stage, path)
                require(image.isFile && image.length() > 0L && sha256(image) == props.getProperty("image.$index.sha256")) {
                    "الصورة غير مكتملة أو تالفة: $path"
                }
            }
            require(zipNames == expectedEntries) { "محتويات الأرشيف لا تطابق بيان الصور" }

            val sqlite = SQLiteDatabase.openDatabase(dbStage.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                require(schemaVersion(sqlite) == ROOM_SCHEMA_VERSION) { "إصدار قاعدة البيانات الفعلي غير مطابق" }
                sqlite.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    require(cursor.moveToFirst() && cursor.getString(0).equals("ok", true)) { "قاعدة البيانات في النسخة غير سليمة" }
                }
                val dbImageIds = mutableSetOf<Long>()
                sqlite.rawQuery("SELECT id FROM radiology_images ORDER BY id", null).use { cursor ->
                    while (cursor.moveToNext()) dbImageIds += cursor.getLong(0)
                }
                require(dbImageIds == imageMappings.keys) { "سجلات الصور في قاعدة البيانات لا تطابق ملفات الصور في النسخة" }

                val targetImageRoot = File(context.filesDir, "radiology").canonicalFile
                imageMappings.forEach { (id, relativePath) ->
                    val stagedFile = File(stage, relativePath)
                    val relativeInsideRadiology = relativePath.removePrefix("radiology/")
                    val targetFile = File(targetImageRoot, relativeInsideRadiology).canonicalFile
                    require(targetFile.path.startsWith(targetImageRoot.path + File.separator)) { "مسار صورة خارج مجلد الأشعة" }
                    val values = android.content.ContentValues().apply {
                        put("filePath", targetFile.absolutePath)
                        put("uri", Uri.fromFile(targetFile).toString())
                    }
                    require(sqlite.update("radiology_images", values, "id = ?", arrayOf(id.toString())) == 1) {
                        "تعذر تحديث مسار صورة الأشعة $id"
                    }
                }
                sqlite.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    require(cursor.moveToFirst() && cursor.getString(0).equals("ok", true)) { "فشل فحص قاعدة البيانات بعد تحديث مسارات الصور" }
                }
            } finally { sqlite.close() }

            val liveDb = context.getDatabasePath(DATABASE_NAME)
            val newDb = File(liveDb.parentFile, "$DATABASE_NAME.restore")
            val oldDb = File(liveDb.parentFile, "$DATABASE_NAME.before-restore")
            val liveImages = File(context.filesDir, "radiology")
            val stagedImages = File(stage, "radiology")
            val oldImages = File(context.filesDir, "radiology.before-restore")
            liveDb.parentFile?.mkdirs()
            require(!oldDb.exists() && !oldImages.exists()) {
                "توجد ملفات استعادة سابقة محفوظة؛ أوقفنا العملية حتى لا نحذف نسخة استرداد قديمة"
            }
            newDb.delete()
            dbStage.copyTo(newDb, overwrite = true)
            val newImages = if (stagedImages.isDirectory) stagedImages else File(stage, "radiology-empty").apply { mkdirs() }

            database.close()
            val walFile = File(liveDb.absolutePath + "-wal")
            val shmFile = File(liveDb.absolutePath + "-shm")
            require(!walFile.exists() || walFile.delete()) { "تعذر إغلاق ملف WAL قبل الاستعادة" }
            require(!shmFile.exists() || shmFile.delete()) { "تعذر إغلاق ملف SHM قبل الاستعادة" }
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

    private fun schemaVersion(database: SQLiteDatabase): Int {
        database.rawQuery("PRAGMA user_version", null).use { cursor ->
            require(cursor.moveToFirst()) { "تعذر قراءة إصدار مخطط SQLite" }
            return cursor.getInt(0)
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
