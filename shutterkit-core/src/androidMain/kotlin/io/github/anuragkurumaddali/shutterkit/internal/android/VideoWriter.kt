// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.internal.android

import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.PendingRecording
import androidx.camera.video.Recorder
import io.github.anuragkurumaddali.shutterkit.SaveLocation

/** A recording on [recorder] that writes to [saveTo], not started yet. */
internal fun pendingVideo(context: Context, recorder: Recorder, saveTo: SaveLocation): PendingRecording {
    val name = mediaName("VID_")
    return when (saveTo) {
        is SaveLocation.Gallery -> recorder.prepareRecording(
            context,
            MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                .setContentValues(galleryValues(context, name, "video/mp4", Environment.DIRECTORY_MOVIES, saveTo.album, "mp4"))
                .build(),
        )
        is SaveLocation.Directory ->
            recorder.prepareRecording(context, FileOutputOptions.Builder(newFile(saveTo.path, name, "mp4")).build())
    }
}
