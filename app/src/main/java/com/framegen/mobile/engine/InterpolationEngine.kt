package com.framegen.mobile.engine

import android.media.Image

/**
 * Placeholder boundary for a future frame-processing backend.
 *
 * No intermediate frames are generated here. MediaProjection Images are owned
 * by the capture callback and must not be retained after that callback closes
 * them. A real implementation will need a GPU-backed pipeline and a legal,
 * supported presentation target; it cannot inject frames into BGMI.
 */
class InterpolationEngine {
    private var previousTimestampNs: Long = 0L

    fun onCapturedFrame(image: Image, timestampNs: Long) {
        // Keep only timing metadata. The Image is closed by the caller.
        previousTimestampNs = timestampNs
    }

    fun reset() {
        previousTimestampNs = 0L
    }
}
