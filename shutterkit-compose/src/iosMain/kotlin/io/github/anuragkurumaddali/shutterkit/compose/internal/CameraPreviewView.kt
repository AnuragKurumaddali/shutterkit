// Copyright 2026 Anurag Kurumaddali
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalForeignApi::class)

package io.github.anuragkurumaddali.shutterkit.compose.internal

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIView
import platform.darwin.NSObjectProtocol

/** Hosts the preview layer, keeping it the size of the view and upright for the screen. */
internal class CameraPreviewView : UIView(frame = CGRectZero.readValue()) {
    val previewLayer = AVCaptureVideoPreviewLayer()
    private var rotationObserver: NSObjectProtocol? = null

    init {
        // Compose cuts a hole for the view, so without a colour of its own the window shows through before the first frame.
        backgroundColor = UIColor.blackColor
        layer.addSublayer(previewLayer)
    }

    /** How far the screen is turned, counted like the session's device rotation. */
    fun interfaceRotationDegrees(): Int = when (window?.windowScene?.interfaceOrientation) {
        UIInterfaceOrientationLandscapeRight -> 90
        UIInterfaceOrientationPortraitUpsideDown -> 180
        UIInterfaceOrientationLandscapeLeft -> 270
        else -> 0
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        // No implicit animation, or the preview slides into place after every rotation.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        previewLayer.frame = bounds
        CATransaction.commit()
        val connection = previewLayer.connection ?: return
        // Interface and capture orientations share their raw values.
        val orientation = window?.windowScene?.interfaceOrientation ?: return
        if (connection.supportsVideoOrientation) connection.videoOrientation = orientation
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        rotationObserver?.let(NSNotificationCenter.defaultCenter::removeObserver)
        rotationObserver = null
        if (window == null) return
        // Turning straight from one landscape side to the other keeps the size, so nothing lays the view out again.
        // UIKit turns the screen in its own handler for the same notification, hence the hop to the next turn.
        rotationObserver = NSNotificationCenter.defaultCenter.addObserverForName(UIDeviceOrientationDidChangeNotification, null, NSOperationQueue.mainQueue) { _ ->
            NSOperationQueue.mainQueue.addOperationWithBlock { setNeedsLayout() }
        }
    }
}
