package com.example.photosync.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlin.math.abs

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    /** Seconds since epoch (MediaStore). */
    val dateModifiedSeconds: Long,
    val sizeBytes: Long,
    /** 拍摄时间（毫秒），来自 [MediaStore.MediaColumns.DATE_TAKEN]；无则为 0。 */
    val dateTakenMs: Long = 0L,
) {
    fun dedupeKey(): String = "${id}_${dateModifiedSeconds}"

    /** 用于按「拍摄时间」比较与筛选：优先 EXIF 拍摄时间，否则用文件修改时间。 */
    fun captureTimeMsForSort(): Long =
        if (dateTakenMs > 0L) dateTakenMs else dateModifiedSeconds * 1000L
}

class MediaRepository(private val context: Context) {

    private val resolver = context.applicationContext.contentResolver

    fun queryImagesAndVideos(): List<MediaItem> {
        val images = queryCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false)
        val videos = queryCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)
        return (images + videos).sortedByDescending { it.captureTimeMsForSort() }
    }

    /**
     * 拍摄时间不早于 [thresholdCaptureTimeMs] 的全部图片与视频（含时间恰好相等的项）。
     */
    fun queryImagesAndVideosSinceCaptureInclusive(thresholdCaptureTimeMs: Long): List<MediaItem> {
        return queryImagesAndVideos()
            .filter { it.captureTimeMsForSort() >= thresholdCaptureTimeMs }
            .sortedByDescending { it.captureTimeMsForSort() }
    }

    private fun queryCollection(collection: Uri, isVideo: Boolean): List<MediaItem> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.SIZE,
        )
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val items = mutableListOf<MediaItem>()
        resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)
                val dateModified = cursor.getLong(dateCol)
                val size = cursor.getLong(sizeCol)
                val dateTakenMs = if (takenCol >= 0 && !cursor.isNull(takenCol)) {
                    cursor.getLong(takenCol)
                } else {
                    0L
                }
                val uri = ContentUris.withAppendedId(collection, id)
                val label = name?.takeIf { it.isNotBlank() }
                    ?: (if (isVideo) "video_$id.mp4" else "image_$id.jpg")
                items.add(
                    MediaItem(
                        id = id,
                        uri = uri,
                        displayName = label,
                        dateModifiedSeconds = dateModified,
                        sizeBytes = size,
                        dateTakenMs = dateTakenMs,
                    ),
                )
            }
        }
        return items
    }

    /**
     * 将系统相册/选择器返回的 [Uri] 解析为 [MediaItem]；无法查询到元数据时使用 [buildSyntheticMediaItem]。
     */
    fun resolveMediaItem(uri: Uri): MediaItem {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.SIZE,
        )
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val id = if (idCol >= 0) cursor.getLong(idCol) else fallbackId(uri)
                val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                val dateModified = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val dateTakenMs = if (takenCol >= 0 && !cursor.isNull(takenCol)) {
                    cursor.getLong(takenCol)
                } else {
                    0L
                }
                val label = name?.takeIf { it.isNotBlank() } ?: "media_$id"
                return MediaItem(
                    id = id,
                    uri = uri,
                    displayName = label,
                    dateModifiedSeconds = dateModified,
                    sizeBytes = size,
                    dateTakenMs = dateTakenMs,
                )
            }
        }
        return buildSyntheticMediaItem(uri)
    }

    private fun buildSyntheticMediaItem(uri: Uri): MediaItem {
        var displayName: String? = null
        var size = 0L
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0) displayName = c.getString(nIdx)
                if (sIdx >= 0) size = c.getLong(sIdx)
            }
        }
        val id = try {
            ContentUris.parseId(uri)
        } catch (_: Exception) {
            fallbackId(uri)
        }
        return MediaItem(
            id = id,
            uri = uri,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: "upload_$id",
            dateModifiedSeconds = 0L,
            sizeBytes = size,
            dateTakenMs = 0L,
        )
    }

    private fun fallbackId(uri: Uri): Long =
        abs(uri.toString().hashCode().toLong())
}
