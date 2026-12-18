package com.framegen.mobile.engine

import android.media.Image

/**
 * Stage-1 contract for the future interpolation engine.
 * This scaffold does not generate intermediate frames yet.
 */
class InterpolationEngine {
    private var previousTimestampNs: Long = 0L
    fun onCapturedFrame(image: Image, timestampNs: Long) {
        // The Image is valid only until the caller closes it; never retain it.
        previousTimestampNs = timestampNs
    }
    fun reset() { previousTimestampNs = 0L }
}
