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
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DayPhoto(val uri: Uri, val attached: File? = null)

enum class PhotoAccess { None, Some, All }

fun photoHours(date: LocalDate, zone: ZoneId): LongRange {
    fun edge(day: LocalDate) = day.atTime(DAY_ENDS_AT_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
    return edge(date) until edge(date.plusDays(1))
}

object Photos {
    private const val SAVED_SIZE = 2048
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

    suspend fun on(context: Context, date: LocalDate): List<DayPhoto> = withContext(Dispatchers.IO) {
        val attached = folder(context, date).listFiles { file -> file.extension == "jpg" }.orEmpty()
            .sortedBy { it.lastModified() }
            .map { DayPhoto(Uri.fromFile(it), it) }
        attached + if (access(context) == PhotoAccess.None) emptyList() else taken(context, date)
    }

    private fun taken(context: Context, date: LocalDate): List<DayPhoto> {
        val hours = photoHours(date, ZoneId.systemDefault())
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val bucket = MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        val moment = MediaStore.Images.Media.DATE_TAKEN
        return try {
            context.contentResolver.query(
                images,
                arrayOf(MediaStore.Images.Media._ID, bucket),
                "$moment >= ? AND $moment <= ?",
                arrayOf(hours.first.toString(), hours.last.toString()),
                "$moment ASC",
            )?.use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        if (rows.getString(1).equals("Screenshots", ignoreCase = true)) continue
                        add(DayPhoto(ContentUris.withAppendedId(images, rows.getLong(0))))
                    }
                }
            }.orEmpty()
        } catch (error: SecurityException) {
            emptyList()
        }
    }

    suspend fun attach(context: Context, date: LocalDate, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        val folder = folder(context, date).apply { mkdirs() }
        uris.count { uri ->
            val name = UUID.randomUUID().toString()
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
