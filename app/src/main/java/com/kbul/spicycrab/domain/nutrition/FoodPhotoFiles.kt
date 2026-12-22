package com.kbul.spicycrab.domain.nutrition

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object FoodPhotoFiles {
    /** Copies a picked image into the capture cache, so [deleteCapture] owns it like a camera shot. */
    suspend fun importCapture(context: Context, uri: Uri): File {
        val target = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        try {
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openInputStream(uri)) { "Cannot open $uri" }
                    .use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        } catch (t: Throwable) {
            // Includes cancellation: nobody will ever receive the file, so it must not survive.
            target.delete()
            throw t
        }
        return target
    }

    fun deleteOwned(context: Context, path: String?) {
        if (path == null) return
        val filesDir = runCatching { context.filesDir.canonicalFile }.getOrNull() ?: return
        val target = runCatching { File(path).canonicalFile }.getOrNull() ?: return
        if (target.parentFile == filesDir && target.name.startsWith("food_")) {
            runCatching { target.delete() }
        }
    }

    fun deleteCapture(context: Context, file: File?) {
        if (file == null) return
        val cacheDir = runCatching { context.cacheDir.canonicalFile }.getOrNull() ?: return
        val target = runCatching { file.canonicalFile }.getOrNull() ?: return
        if (target.parentFile == cacheDir && target.name.startsWith("capture_")) {
            runCatching { target.delete() }
        }
    }
}
