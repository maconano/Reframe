package com.reframe.player.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.reframe.player.data.model.VideoItem
import com.reframe.player.data.model.VideoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Owns the library: bundled demo clips (copied into app storage on first launch), user-imported
 * files (via the system file picker) and, when permission is granted, videos indexed by MediaStore.
 */
class VideoLibraryRepository(
    private val context: Context,
    private val sampler: VideoFrameSampler,
) {
    private val samplesDir: File get() = File(context.filesDir, "samples").apply { mkdirs() }
    private val importsDir: File get() = File(context.filesDir, "imports").apply { mkdirs() }

    suspend fun loadLibrary(includeDeviceVideos: Boolean): List<VideoItem> = withContext(Dispatchers.IO) {
        val samples = loadSamples()
        val imports = loadImports()
        val device = if (includeDeviceVideos) queryDeviceVideos() else emptyList()

        // Newest user content first; bundled demos (dateAdded = 0) keep their catalogue order at the end.
        (device + imports).sortedByDescending { it.dateAddedMs } + samples
    }

    suspend fun importVideo(uri: Uri): VideoItem? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(uri)
        val extension = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            .takeIf { it in ALLOWED_EXTENSIONS } ?: "mp4"
        val baseName = displayName.substringBeforeLast('.').ifBlank { "Imported video" }
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .take(80)
            .ifBlank { "Imported video" }

        var target = File(importsDir, "$baseName.$extension")
        var suffix = 2
        while (target.exists()) {
            target = File(importsDir, "$baseName ($suffix).$extension")
            suffix++
        }
        val temp = File(importsDir, ".import-${System.nanoTime()}.part")
        try {
            val input = resolver.openInputStream(uri) ?: return@withContext null
            input.use { source ->
                temp.outputStream().use { sink -> source.copyTo(sink, DEFAULT_BUFFER_SIZE) }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (_: Throwable) {
            temp.delete()
            target.delete()
            return@withContext null
        }
        val metadata = sampler.readLocalMetadata(target.absolutePath)
        VideoItem(
            key = localKey(target),
            uri = Uri.fromFile(target),
            path = target.absolutePath,
            title = baseName,
            durationMs = metadata?.durationMs ?: 0L,
            width = metadata?.width ?: 0,
            height = metadata?.height ?: 0,
            sizeBytes = target.length(),
            dateAddedMs = target.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
            bucket = "Imported",
            source = VideoSource.IMPORTED,
        )
    }

    // ---------------------------------------------------------------------------------------------

    private fun loadSamples(): List<VideoItem> {
        val result = ArrayList<VideoItem>(SampleCatalog.specs.size)
        for (spec in SampleCatalog.specs) {
            val dest = File(samplesDir, spec.fileName)
            if (!dest.exists() || dest.length() == 0L) {
                val copied = runCatching {
                    context.assets.open(spec.assetPath).use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    true
                }.getOrDefault(false)
                if (!copied) {
                    dest.delete()
                    continue
                }
            }
            val metadata = sampler.readLocalMetadata(dest.absolutePath)
            result += VideoItem(
                key = "sample:${spec.fileName}",
                uri = Uri.fromFile(dest),
                path = dest.absolutePath,
                title = spec.title,
                durationMs = metadata?.durationMs ?: 0L,
                width = metadata?.width ?: 0,
                height = metadata?.height ?: 0,
                sizeBytes = dest.length(),
                dateAddedMs = 0L,
                bucket = "Demo clips",
                source = VideoSource.SAMPLE,
                note = spec.blurb,
            )
        }
        return result
    }

    private fun loadImports(): List<VideoItem> {
        val files = importsDir.listFiles { file ->
            file.isFile && !file.name.startsWith(".") && file.extension.lowercase(Locale.US) in ALLOWED_EXTENSIONS
        } ?: return emptyList()
        return files.mapNotNull { file ->
            val metadata = sampler.readLocalMetadata(file.absolutePath)
            VideoItem(
                key = localKey(file),
                uri = Uri.fromFile(file),
                path = file.absolutePath,
                title = file.nameWithoutExtension,
                durationMs = metadata?.durationMs ?: 0L,
                width = metadata?.width ?: 0,
                height = metadata?.height ?: 0,
                sizeBytes = file.length(),
                dateAddedMs = file.lastModified().takeIf { it > 0L } ?: 0L,
                bucket = "Imported",
                source = VideoSource.IMPORTED,
            )
        }
    }

    private fun queryDeviceVideos(): List<VideoItem> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
            "bucket_display_name",
        )
        val selection = "${MediaStore.Video.Media.SIZE} > 0"
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        val items = ArrayList<VideoItem>()
        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(collection, projection, selection, null, sortOrder)
            if (cursor == null) return emptyList()
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val widthIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val dateAddedIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val dateModifiedIndex = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val bucketIndex = cursor.getColumnIndex("bucket_display_name")

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val displayName = cursor.getString(nameIndex) ?: "Untitled video"
                val size = cursor.getLong(sizeIndex)
                val dateAdded = cursor.getLong(dateAddedIndex) * 1000L
                val dateModified = cursor.getLong(dateModifiedIndex) * 1000L
                val bucket = if (bucketIndex >= 0) cursor.getString(bucketIndex) else null
                val title = displayName.substringBeforeLast('.', displayName).ifBlank { "Untitled video" }
                items += VideoItem(
                    key = "ms:$id:$dateModified:$size",
                    uri = Uri.withAppendedPath(collection, id.toString()),
                    path = null,
                    title = title,
                    durationMs = cursor.getLong(durationIndex).coerceAtLeast(0L),
                    width = cursor.getInt(widthIndex).coerceAtLeast(0),
                    height = cursor.getInt(heightIndex).coerceAtLeast(0),
                    sizeBytes = size,
                    dateAddedMs = dateAdded,
                    bucket = bucket?.takeIf { it.isNotBlank() } ?: "Videos",
                    source = VideoSource.DEVICE,
                )
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Throwable) {
            return items
        } finally {
            runCatching { cursor?.close() }
        }
        return items
    }

    private fun queryDisplayName(uri: Uri): String {
        var cursor: Cursor? = null
        return try {
            cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "Imported video"
            } else {
                uri.lastPathSegment?.substringAfterLast('/') ?: "Imported video"
            }
        } catch (_: Throwable) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Imported video"
        } finally {
            runCatching { cursor?.close() }
        }
    }

    private fun localKey(file: File): String = "file:${file.absolutePath}:${file.length()}:${file.lastModified()}"

    companion object {
        private val ALLOWED_EXTENSIONS = setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp", "ts", "avi")
    }
}
