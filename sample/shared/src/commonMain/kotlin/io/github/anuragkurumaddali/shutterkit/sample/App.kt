// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

package io.github.anuragkurumaddali.shutterkit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anuragkurumaddali.shutterkit.CameraError
import io.github.anuragkurumaddali.shutterkit.CameraState
import io.github.anuragkurumaddali.shutterkit.FlashMode
import io.github.anuragkurumaddali.shutterkit.Lens
import io.github.anuragkurumaddali.shutterkit.PhotoResult
import io.github.anuragkurumaddali.shutterkit.Recording
import io.github.anuragkurumaddali.shutterkit.VideoOptions
import io.github.anuragkurumaddali.shutterkit.VideoResult
import io.github.anuragkurumaddali.shutterkit.compose.CameraPreview
import io.github.anuragkurumaddali.shutterkit.compose.rememberCameraSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val label = TextStyle(color = Color.White, fontSize = 14.sp)

@Composable
fun App() {
    val session = rememberCameraSession()
    val state by session.state.collectAsState()
    val ready = state as? CameraState.Ready
    val mode by session.mode.collectAsState()
    var flash by remember { mutableStateOf(FlashMode.OFF) }
    var zoom by remember { mutableStateOf(1f) }
    var message by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var sound by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val notRecording = remember { MutableStateFlow(0L) }
    val recordedMs by (recording?.elapsedMs ?: notRecording).collectAsState()
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(session, Modifier.fillMaxSize(), onTap = { session.setFocusPoint(it) })

        // The preview runs edge to edge; the controls keep clear of notches, rounded corners and system bars.
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            BasicText(
                text = when (val s = state) {
                    is CameraState.Failed -> describe(s.error)
                    CameraState.Opening -> "Opening camera..."
                    CameraState.Closed -> "Camera closed"
                    is CameraState.Ready -> if (recording != null) "● Recording ${recordedMs / 1000} s" else message
                },
                style = label,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp, start = 16.dp, end = 16.dp),
            )

            if (ready != null) {
                val caps = ready.capabilities
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Up to five modes don't fit across a narrow phone.
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        caps.captureModes.forEach { option ->
                            Chip(option.name.lowercase(), selected = mode == option) { session.setMode(option) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f, 1f, 2f, 5f).filter { it in caps.zoomRange }.forEach { ratio ->
                            Chip(zoomLabel(ratio), selected = zoom == ratio) {
                                zoom = ratio
                                session.setZoom(ratio)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Sound ${if (sound) "on" else "off"}", selected = sound, enabled = recording == null) { sound = !sound }
                        Chip(if (recording == null) "Record" else "Stop ${recordedMs / 1000}s", selected = recording != null) {
                            val active = recording
                            if (active == null) {
                                recording = session.startRecording(VideoOptions(withAudio = sound))
                            } else {
                                recording = null
                                scope.launch {
                                    message = when (val result = active.stop()) {
                                        is VideoResult.Saved -> "Saved a ${result.durationMs / 1000} s video"
                                        is VideoResult.Failed -> "Video failed: ${result.error}"
                                    }
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Chip(lensName(ready.lens)) {
                            val lenses = caps.lenses
                            session.setLens(lenses[(lenses.indexOf(ready.lens) + 1) % lenses.size])
                            zoom = 1f
                        }
                        Box(
                            Modifier
                                .size(76.dp)
                                .border(4.dp, Color.White, CircleShape)
                                .padding(8.dp)
                                .background(if (saving) Color.Gray else Color.White, CircleShape)
                                .semantics { contentDescription = "Take photo" }
                                .clickable(enabled = !saving, role = Role.Button) {
                                    saving = true
                                    scope.launch {
                                        message = when (val result = session.takePhoto()) {
                                            is PhotoResult.Saved -> "Saved ${result.width} x ${result.height}"
                                            is PhotoResult.Failed -> "Photo failed: ${result.error}"
                                        }
                                        saving = false
                                    }
                                },
                        )
                        Chip("Flash ${flash.name.lowercase()}", enabled = caps.flashModes.size > 1) {
                            val modes = caps.flashModes.toList()
                            flash = modes[(modes.indexOf(flash) + 1) % modes.size]
                            session.setFlash(flash)
                        }
                    }
                }
        }
        }
    }
}

@Composable
fun PermissionNeeded(onAsk: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Chip("Allow camera access", onClick = onAsk)
    }
}

@Composable
private fun Chip(text: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val background = if (selected) Color.White.copy(alpha = 0.4f) else Color.Black.copy(alpha = 0.5f)
    Box(
        Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .background(background, RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = text, style = label.copy(color = if (enabled) Color.White else Color.Gray))
    }
}

private fun describe(error: CameraError) = when (error) {
    CameraError.NoCamera -> "This device has no camera the sample can use."
    CameraError.PermissionDenied -> "Camera access is off. Turn it on in Settings."
    CameraError.CameraInUse -> "Another app is using the camera."
    else -> "Camera failed: $error"
}

private fun zoomLabel(ratio: Float) = if (ratio % 1f == 0f) "${ratio.toInt()}x" else "${ratio}x"

private fun lensName(lens: Lens) = "${lens.facing.name.lowercase()} ${lens.type.name.lowercase().replace('_', '-')}"
