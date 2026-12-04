package com.scd.android

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object CoverExport {
    suspend fun save(context: Context, track: Track): Boolean = withContext(Dispatchers.IO) {
        if (!Downloads.saveTrackCover(track)) return@withContext false
        val source = Downloads.artPathOrNull(track.urn)?.let(::File)?.takeIf { it.isFile } ?: return@withContext false
        val appContext = context.applicationContext
        val artist = track.user?.username.orEmpty()
        val suffix = track.urn.substringAfterLast(':').takeLast(8)
        val rawName = listOf(artist, track.title).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { track.urn } + " [$suffix]"
        val name = rawName.map { if (it.isISOControl() || it in "\\\\/:*?\"<>|") '_' else it }
            .joinToString("").trim().trim('.').take(110).ifBlank { "SoundClit cover" } + ".jpg"

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val parent = appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return@withContext false
            val folder = File(parent, "SoundClit").apply { if (!exists() && !mkdirs()) return@withContext false }
            val output = File(folder, name)
            runCatching { source.copyTo(output, overwrite = true) }.getOrElse { return@withContext false }
            android.media.MediaScannerConnection.scanFile(appContext, arrayOf(output.absolutePath), arrayOf("image/jpeg"), null)
            return@withContext true
        }

        val resolver = appContext.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relative = Environment.DIRECTORY_PICTURES + "/SoundClit"
        val exists = runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?",
                arrayOf(name, "$relative/"),
                null,
            )?.use { it.moveToFirst() } ?: false
        }.getOrDefault(false)
        if (exists) return@withContext true

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, relative)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return@withContext false
        try {
            val output = resolver.openOutputStream(uri) ?: throw java.io.IOException("No image output stream")
            output.use { sink -> source.inputStream().use { it.copyTo(sink) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            Logs.add("artwork", "cover export failed: ${e.javaClass.simpleName}")
            false
        }
    }
}
