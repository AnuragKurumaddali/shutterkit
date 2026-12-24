// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.exifinterface.media.ExifInterface
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.SaveLocation
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import io.github.anuragkurumaddali.shutterkit.internal.backend.PhotoRequest
import java.io.IOException

/** Where CameraX should write a photo, and the tidying up once it has. */
internal class PhotoWriter(private val context: Context) {
    class Target(val options: ImageCapture.OutputFileOptions, val fileUri: Uri?)

    fun target(request: PhotoRequest): Target {
        val name = mediaName("IMG_")
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = request.mirror }
        return when (val saveTo = request.saveTo) {
            is SaveLocation.Gallery -> {
                val values = galleryValues(context, name, "image/jpeg", Environment.DIRECTORY_PICTURES, saveTo.album, "jpg")
                val options = ImageCapture.OutputFileOptions.Builder(
                    context.contentResolver,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values,
                )
                Target(options.setMetadata(metadata).build(), null)
            }
            is SaveLocation.Directory -> {
                val file = newFile(saveTo.path, name, "jpg")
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
