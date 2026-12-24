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
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSMutableArray
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAccessLevelReadWrite
import platform.Photos.PHAssetCollection
import platform.Photos.PHAssetCollectionChangeRequest
import platform.Photos.PHAssetCollectionSubtypeAlbumRegular
import platform.Photos.PHAssetCollectionTypeAlbum
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAssetResourceTypeVideo
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Writes finished photos and videos to the Photos library or a directory. */
internal class MediaWriter(private val logger: ShutterKitLogger) {
    /** Returns a `ph://` asset identifier for the library or a `file://` URI for a directory. */
    suspend fun savePhoto(data: NSData, saveTo: SaveLocation): String = when (saveTo) {
        is SaveLocation.Directory -> {
            val file = newFile(saveTo.path, "IMG_", "jpg")
            if (!data.writeToFile(file, atomically = true)) throw BackendException(FailureReason.STORAGE, "Can't write $file")
            fileUri(file)
        }
        is SaveLocation.Gallery -> saveToLibrary(saveTo.album, "photo") { addResourceWithType(PHAssetResourceTypePhoto, data, null) }
    }

    /**
     * The file a recording for [saveTo] is written to: its final place in a directory, or a temporary file that
     * [saveVideo] moves into the library. Library access is checked here so a long recording isn't lost at the end.
     */
    fun videoFile(saveTo: SaveLocation): NSURL = when (saveTo) {
        is SaveLocation.Directory -> NSURL.fileURLWithPath(newFile(saveTo.path, "VID_", "mov"))
        is SaveLocation.Gallery -> {
            requireLibraryAccess()
            NSURL.fileURLWithPath(newFile(NSTemporaryDirectory().trimEnd('/'), "VID_", "mov"))
        }
    }

    /** Finishes a recording written to [file] by [videoFile]; returns the same kinds of URI as [savePhoto]. */
    suspend fun saveVideo(file: NSURL, saveTo: SaveLocation): String = when (saveTo) {
        is SaveLocation.Directory -> file.absoluteString ?: "file://${file.path}"
        is SaveLocation.Gallery -> try {
            saveToLibrary(saveTo.album, "video") {
                addResourceWithType(PHAssetResourceTypeVideo, file, PHAssetResourceCreationOptions().apply { shouldMoveFile = true })
            }
        } finally {
            // Moved into the library on success; on failure it's a temporary file nobody can reach.
            delete(file)
        }
    }

    fun delete(file: NSURL) {
        NSFileManager.defaultManager.removeItemAtURL(file, null)
    }

    private fun newFile(path: String, prefix: String, extension: String): String {
        val files = NSFileManager.defaultManager
        if (!files.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)) {
            throw BackendException(FailureReason.STORAGE, "Can't create $path")
        }
        val name = prefix + NSDateFormatter().apply {
            dateFormat = "yyyyMMdd_HHmmss_SSS"
            locale = NSLocale(localeIdentifier = "en_US_POSIX")
        }.stringFromDate(NSDate())
        var file = "$path/$name.$extension"
        var n = 1
        while (files.fileExistsAtPath(file)) file = "$path/${name}_${n++}.$extension"
        return file
    }

    private fun fileUri(path: String): String = NSURL.fileURLWithPath(path).absoluteString ?: "file://$path"

    private fun requireLibraryAccess() {
        // Asking would show a prompt, which is the app's call to make; without access nothing can be saved.
        if (!granted(PHAccessLevelAddOnly)) {
            throw BackendException(FailureReason.PERMISSION_DENIED, "Saving to Photos needs add-only photo library access")
        }
    }

    private suspend fun saveToLibrary(album: String?, kind: String, addResource: PHAssetCreationRequest.() -> Unit): String {
        requireLibraryAccess()
        // Albums can only be found or made with full access. Without it the item still goes to the library.
        val useAlbum = album != null && granted(PHAccessLevelReadWrite)
        if (album != null && !useAlbum) logger.log(LogLevel.WARN, "Saving without the album: that needs full photo library access", null)
        var id: String? = null
        suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                {
                    val request = PHAssetCreationRequest.creationRequestForAsset()
                    request.addResource()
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
                        val message = error?.localizedDescription ?: "Photos didn't save the $kind"
                        continuation.resumeWithException(BackendException(FailureReason.STORAGE, message))
                    }
                },
            )
        }
        return "ph://" + (id ?: throw BackendException(FailureReason.STORAGE, "Photos didn't say where the $kind went"))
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
