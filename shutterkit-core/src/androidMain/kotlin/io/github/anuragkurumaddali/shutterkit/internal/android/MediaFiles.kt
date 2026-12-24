// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Stamped with the time, so files sort in the order they were taken. */
internal fun mediaName(prefix: String): String = prefix + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())

/** A file in the directory at [path] that doesn't exist yet. */
internal fun newFile(path: String, name: String, extension: String): File {
    val dir = File(path)
    if (!dir.isDirectory && !dir.mkdirs()) throw BackendException(FailureReason.STORAGE, "Can't create ${dir.path}")
    var file = File(dir, "$name.$extension")
    var n = 1
    while (file.exists()) file = File(dir, "${name}_${n++}.$extension")
    return file
}

/** MediaStore columns for a new item in the shared [collection] directory, inside [album] if there is one. */
internal fun galleryValues(
    context: Context,
    name: String,
    mimeType: String,
    collection: String,
    album: String?,
    extension: String,
): ContentValues {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
    }
    val folder = listOfNotNull(collection, album).joinToString("/")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
    } else {
        if (context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            throw BackendException(
                FailureReason.PERMISSION_DENIED,
                "Saving to the gallery before Android 10 needs WRITE_EXTERNAL_STORAGE",
            )
        }
        // Before scoped storage MediaStore has no relative path, so the album has to be a real directory.
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStorageDirectory(), folder).apply { mkdirs() }
        @Suppress("DEPRECATION")
        values.put(MediaStore.MediaColumns.DATA, File(dir, "$name.$extension").path)
    }
    return values
}

internal fun deleteMedia(context: Context, uri: Uri) {
    runCatching {
        if (uri.scheme == "file") uri.path?.let { File(it).delete() } else context.contentResolver.delete(uri, null, null)
    }
}
