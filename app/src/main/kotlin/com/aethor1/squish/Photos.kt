package com.aethor1.squish

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class DayPhoto(val uri: Uri, val attached: File? = null)

enum class PhotoAccess { None, Some, All }

fun photoHours(date: LocalDate): LongRange {
    fun edge(day: LocalDate, offset: Int) = day.atTime(DAY_ENDS_AT_HOUR, 0).toInstant(ZoneOffset.ofHours(offset)).toEpochMilli()
    return edge(date, 14) until edge(date.plusDays(1), -12)
}

private val exifTime = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT)

fun readExifTime(text: String?): LocalDateTime? = try {
    text?.let { LocalDateTime.parse(it.trim(), exifTime) }
} catch (error: DateTimeParseException) {
    null
}

object Photos {
    private val NO_DATE = LocalDateTime.MIN
    private val written = ConcurrentHashMap<Long, LocalDateTime>()

    @Volatile
    private var undated = emptySet<Long>()

    private const val SAVED_SIZE = 2048
    private const val AUTOMATIC = "attach_automatically"
    private const val LOCAL_PICKER = "com.android.providers.media.photopicker"
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    val permissions: Array<String> = when {
        Build.VERSION.SDK_INT >= 34 ->
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun access(context: Context): PhotoAccess {
        fun has(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        return when {
            has(permissions[0]) -> PhotoAccess.All
            Build.VERSION.SDK_INT >= 34 && has(permissions[1]) -> PhotoAccess.Some
            else -> PhotoAccess.None
        }
    }

    private fun folder(context: Context, date: LocalDate) = File(context.filesDir, "photos/$date")

    private fun settings(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun automatic(context: Context) = settings(context).getBoolean(AUTOMATIC, false)

    fun setAutomatic(context: Context, on: Boolean) = settings(context).edit { putBoolean(AUTOMATIC, on) }

    suspend fun on(context: Context, date: LocalDate): List<DayPhoto> = withContext(Dispatchers.IO) {
        val attached = folder(context, date).listFiles { file -> file.extension == "jpg" }.orEmpty()
            .sortedBy { it.lastModified() }
            .map { DayPhoto(Uri.fromFile(it), it) }
        attached + if (automatic(context)) waiting(context, date) else emptyList()
    }

    suspend fun waiting(context: Context, date: LocalDate): List<DayPhoto> = withContext(Dispatchers.IO) {
        if (access(context) == PhotoAccess.None) return@withContext emptyList()
        taken(context, date).filterNot { File(folder(context, date), "${savedName(it.uri)}.jpg").exists() }
    }

    private fun savedName(uri: Uri): String {
        val local = uri.authority == MediaStore.AUTHORITY &&
            (uri.pathSegments.firstOrNull()?.startsWith("picker") != true || LOCAL_PICKER in uri.pathSegments)
        return if (local) "phone-${uri.lastPathSegment}" else UUID.nameUUIDFromBytes("$uri".encodeToByteArray()).toString()
    }

    private fun writtenTime(context: Context, id: Long): LocalDateTime? = written.getOrPut(id) {
        try {
            val stream = context.contentResolver.openInputStream(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id))
            readExifTime(stream?.use { ExifInterface(it).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) }) ?: NO_DATE
        } catch (error: Exception) {
            NO_DATE
        }
    }.takeIf { it != NO_DATE }

    private fun taken(context: Context, date: LocalDate): List<DayPhoto> {
        val hours = photoHours(date)
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val bucket = MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        val moment = MediaStore.Images.Media.DATE_TAKEN
        val filledIn = written.filter { (id, time) -> id in undated && time != NO_DATE }
        return try {
            context.contentResolver.query(
                images,
                arrayOf(MediaStore.Images.Media._ID, bucket, moment),
                "$moment >= ? AND $moment <= ?",
                arrayOf(hours.first.toString(), hours.last.toString()),
                null,
            )?.use { rows ->
                buildMap {
                    while (rows.moveToNext()) {
                        if (rows.getString(1).equals("Screenshots", ignoreCase = true)) continue
                        val here = LocalDateTime.ofInstant(Instant.ofEpochMilli(rows.getLong(2)), ZoneId.systemDefault())
                        put(rows.getLong(0), writtenTime(context, rows.getLong(0)) ?: here)
                    }
                }
            }.orEmpty().plus(filledIn).entries
                .filter { squishDay(it.value) == date }
                .sortedBy { it.value }
                .map { DayPhoto(ContentUris.withAppendedId(images, it.key)) }
        } catch (error: SecurityException) {
            emptyList()
        }
    }

    suspend fun fillInDates(context: Context) = withContext(Dispatchers.IO) {
        if (access(context) == PhotoAccess.None) return@withContext
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val ids = try {
            context.contentResolver.query(
                images,
                arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DATE_TAKEN} IS NULL",
                null,
                null,
            )?.use { rows -> buildList { while (rows.moveToNext()) add(rows.getLong(0)) } }.orEmpty()
        } catch (error: SecurityException) {
            return@withContext
        }
        undated = ids.toSet()
        for (id in ids) {
            ensureActive()
            writtenTime(context, id)
        }
    }

    suspend fun attach(context: Context, date: LocalDate, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        val folder = folder(context, date).apply { mkdirs() }
        uris.count { uri ->
            val name = savedName(uri)
            if (File(folder, "$name.jpg").exists()) return@count true
            val part = File(folder, "$name.part")
            try {
                val bitmap = decode(context, uri, SAVED_SIZE)
                part.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) throw IOException() }
                if (!part.renameTo(File(folder, "$name.jpg"))) throw IOException()
                true
            } catch (error: Exception) {
                part.delete()
                false
            }
        }
    }

    suspend fun remove(photo: DayPhoto) = withContext(Dispatchers.IO) { photo.attached?.delete() }

    suspend fun bitmap(context: Context, photo: DayPhoto, size: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${photo.uri}@$size"
        cache.get(key) ?: try {
            decode(context, photo.uri, size).also { cache.put(key, it) }
        } catch (error: Exception) {
            null
        }
    }

    private fun decode(context: Context, uri: Uri, size: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = size.toFloat() / maxOf(info.size.width, info.size.height)
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        }
        fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException()
        val turn = when (open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(turn) }, true)
    }
}
