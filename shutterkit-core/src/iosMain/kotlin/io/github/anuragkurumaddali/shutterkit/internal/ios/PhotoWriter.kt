// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class)

package io.github.anuragkurumaddali.shutterkit.internal.ios

import io.github.anuragkurumaddali.shutterkit.LogLevel
import io.github.anuragkurumaddali.shutterkit.SaveLocation
import io.github.anuragkurumaddali.shutterkit.ShutterKitLogger
import io.github.anuragkurumaddali.shutterkit.internal.backend.BackendException
import io.github.anuragkurumaddali.shutterkit.internal.backend.FailureReason
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSMutableArray
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAccessLevelReadWrite
import platform.Photos.PHAssetCollection
import platform.Photos.PHAssetCollectionChangeRequest
import platform.Photos.PHAssetCollectionSubtypeAlbumRegular
import platform.Photos.PHAssetCollectionTypeAlbum
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Writes finished photos to the Photos library or a directory. */
internal class PhotoWriter(private val logger: ShutterKitLogger) {
    /** Returns a `ph://` asset identifier for the library or a `file://` URI for a directory. */
    suspend fun save(data: NSData, saveTo: SaveLocation): String = when (saveTo) {
        is SaveLocation.Directory -> saveToDirectory(data, saveTo.path)
        is SaveLocation.Gallery -> saveToLibrary(data, saveTo.album)
    }

    private fun saveToDirectory(data: NSData, path: String): String {
        val files = NSFileManager.defaultManager
        if (!files.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)) {
            throw BackendException(FailureReason.STORAGE, "Can't create $path")
        }
        val name = "IMG_" + NSDateFormatter().apply {
            dateFormat = "yyyyMMdd_HHmmss_SSS"
            locale = NSLocale(localeIdentifier = "en_US_POSIX")
        }.stringFromDate(NSDate())
        var file = "$path/$name.jpg"
        var n = 1
        while (files.fileExistsAtPath(file)) file = "$path/${name}_${n++}.jpg"
        if (!data.writeToFile(file, atomically = true)) throw BackendException(FailureReason.STORAGE, "Can't write $file")
        return NSURL.fileURLWithPath(file).absoluteString ?: "file://$file"
    }

    private suspend fun saveToLibrary(data: NSData, album: String?): String {
        // Asking would show a prompt, which is the app's call to make; without access the photo can't be saved.
        if (!granted(PHAccessLevelAddOnly)) {
            throw BackendException(FailureReason.PERMISSION_DENIED, "Saving to Photos needs add-only photo library access")
        }
        // Albums can only be found or made with full access. Without it the photo still goes to the library.
        val useAlbum = album != null && granted(PHAccessLevelReadWrite)
        if (album != null && !useAlbum) logger.log(LogLevel.WARN, "Saving without the album: that needs full photo library access", null)
        var id: String? = null
        suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                {
                    val request = PHAssetCreationRequest.creationRequestForAsset()
                    request.addResourceWithType(PHAssetResourceTypePhoto, data, null)
                    val placeholder = request.placeholderForCreatedAsset
                    id = placeholder?.localIdentifier
                    if (useAlbum && placeholder != null) {
                        val existing = findAlbum(album)
                        val change = if (existing != null) {
                            PHAssetCollectionChangeRequest.changeRequestForAssetCollection(existing)
                        } else {
                            PHAssetCollectionChangeRequest.creationRequestForAssetCollectionWithTitle(album)
                        }
                        change?.addAssets(NSMutableArray().apply { addObject(placeholder) })
                    }
                },
                { success, error ->
                    if (success) {
                        continuation.resume(Unit)
                    } else {
                        val message = error?.localizedDescription ?: "Photos didn't save the photo"
                        continuation.resumeWithException(BackendException(FailureReason.STORAGE, message))
                    }
                },
            )
        }
        return "ph://" + (id ?: throw BackendException(FailureReason.STORAGE, "Photos didn't say where the photo went"))
    }

    private fun granted(level: Long): Boolean {
        val status = PHPhotoLibrary.authorizationStatusForAccessLevel(level)
        return status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited
    }

    private fun findAlbum(title: String): PHAssetCollection? {
        val albums = PHAssetCollection.fetchAssetCollectionsWithType(PHAssetCollectionTypeAlbum, PHAssetCollectionSubtypeAlbumRegular, null)
        return (0uL until albums.count).firstNotNullOfOrNull { i ->
            (albums.objectAtIndex(i) as? PHAssetCollection)?.takeIf { it.localizedTitle == title }
        }
    }
}
