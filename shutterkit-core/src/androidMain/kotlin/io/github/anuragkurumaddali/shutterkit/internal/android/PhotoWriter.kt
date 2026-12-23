// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.exifinterface.media.ExifInterface
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.SaveLocation
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import io.github.anuragkurumaddali.shutterkit.internal.backend.PhotoRequest
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where CameraX should write a photo, and the tidying up once it has. */
internal class PhotoWriter(private val context: Context) {
    class Target(val options: ImageCapture.OutputFileOptions, val fileUri: Uri?)

    fun target(request: PhotoRequest): Target {
        val name = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = request.mirror }
        return when (val saveTo = request.saveTo) {
            is SaveLocation.Gallery -> Target(galleryOptions(name, saveTo.album).setMetadata(metadata).build(), null)
            is SaveLocation.Directory -> {
                val dir = File(saveTo.path)
                if (!dir.isDirectory && !dir.mkdirs()) throw BackendException(FailureReason.STORAGE, "Can't create ${dir.path}")
                var file = File(dir, "$name.jpg")
                var n = 1
                while (file.exists()) file = File(dir, "${name}_${n++}.jpg")
                Target(ImageCapture.OutputFileOptions.Builder(file).setMetadata(metadata).build(), Uri.fromFile(file))
            }
        }
    }

    /** Strips metadata if asked and reads the upright size. */
    fun finish(uri: Uri, keepMetadata: Boolean): PhotoResult.Saved = try {
        if (!keepMetadata) stripMetadata(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val turned = open(uri).use { ExifInterface(it).rotationDegrees % 180 == 90 }
        val width = if (turned) bounds.outHeight else bounds.outWidth
        val height = if (turned) bounds.outWidth else bounds.outHeight
        PhotoResult.Saved(uri.toString(), width, height)
    } catch (e: IOException) {
        throw BackendException(FailureReason.STORAGE, e.message ?: "Couldn't read the saved photo", e)
    }

    fun delete(uri: Uri) {
        runCatching {
            if (uri.scheme == "file") uri.path?.let { File(it).delete() } else context.contentResolver.delete(uri, null, null)
        }
    }

    private fun galleryOptions(name: String, album: String?): ImageCapture.OutputFileOptions.Builder {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        }
        val folder = listOfNotNull(Environment.DIRECTORY_PICTURES, album).joinToString("/")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, folder)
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
            values.put(MediaStore.Images.Media.DATA, File(dir, "$name.jpg").path)
        }
        return ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        )
    }

    private fun stripMetadata(uri: Uri) {
        val exif = if (uri.scheme == "file") {
            ExifInterface(checkNotNull(uri.path))
        } else {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "rw") ?: throw IOException("Can't open $uri")
            return descriptor.use { pfd ->
                ExifInterface(pfd.fileDescriptor).also(::clearPersonalTags).saveAttributes()
            }
        }
        clearPersonalTags(exif)
        exif.saveAttributes()
    }

    private fun clearPersonalTags(exif: ExifInterface) {
        for (tag in PERSONAL_TAGS) exif.setAttribute(tag, null)
    }

    private fun open(uri: Uri) = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")

    private companion object {
        // Everything that says when, where, or with what a photo was taken. Orientation and size stay.
        val PERSONAL_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_USER_COMMENT,
            ExifInterface.TAG_IMAGE_UNIQUE_ID,
            ExifInterface.TAG_CAMERA_OWNER_NAME,
            ExifInterface.TAG_BODY_SERIAL_NUMBER,
            ExifInterface.TAG_LENS_MAKE,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_LENS_SERIAL_NUMBER,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
        )
    }
}
