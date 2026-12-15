package com.shilapi.xcertplay.aa

import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.util.Log
import android.view.Surface

/**
 * Stage 1.5: proves the path CarPlay video will take. Frames are painted, encoded to H.264, then
 * decoded by MediaCodec straight onto the car surface, as DiPlay's decoder does with the iPhone's
 * stream. Not for production: it only exists to test hardware decoding onto an Android Auto surface.
 * Call every method from one thread.
 */
class AaVideoPipeline private constructor(
    private val encoder: MediaCodec,
    private val decoder: MediaCodec,
    private val input: Surface,
) {
    private val info = MediaCodec.BufferInfo()
    private var released = false

    /** Frames the decoder has rendered to the car surface. */
    var renderedFrames = 0L
        private set

    fun frame(paint: (Canvas) -> Unit) {
        if (released) return
        val canvas = input.lockHardwareCanvas()
        try {
            paint(canvas)
        } finally {
            input.unlockCanvasAndPost(canvas)
        }
        pump()
    }

    private fun pump() {
        while (true) {
            val out = encoder.dequeueOutputBuffer(info, 0)
            if (out < 0) break
            val data = encoder.getOutputBuffer(out)
            if (data != null && info.size > 0) {
                val inIndex = decoder.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val dst = decoder.getInputBuffer(inIndex)!!
                    data.position(info.offset)
                    data.limit(info.offset + info.size)
                    dst.clear()
                    dst.put(data)
                    decoder.queueInputBuffer(inIndex, 0, info.size, info.presentationTimeUs, info.flags)
                }
            }
            encoder.releaseOutputBuffer(out, false)
        }
        val dInfo = MediaCodec.BufferInfo()
        while (true) {
            val out = decoder.dequeueOutputBuffer(dInfo, 0)
            if (out < 0) break
            decoder.releaseOutputBuffer(out, dInfo.size > 0)
            if (dInfo.size > 0) renderedFrames++
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { encoder.stop() }
        runCatching { decoder.stop() }
        runCatching { encoder.release() }
        runCatching { decoder.release() }
        runCatching { input.release() }
    }

    companion object {
        private const val TAG = "DiPlay-AA"
        private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC

        /** Null when the device cannot set the pipeline up; the caller then draws directly. */
        fun create(target: Surface, width: Int, height: Int, fps: Int = 30): AaVideoPipeline? {
            val w = width and 1.inv()
            val h = height and 1.inv()
            var encoder: MediaCodec? = null
            var decoder: MediaCodec? = null
            return try {
                val format = MediaFormat.createVideoFormat(MIME, w, h).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    setInteger(MediaFormat.KEY_LATENCY, 1)
                }
                encoder = MediaCodec.createEncoderByType(MIME).also {
                    it.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                }
                val input = encoder.createInputSurface()
                encoder.start()
                decoder = MediaCodec.createDecoderByType(MIME).also {
                    it.configure(MediaFormat.createVideoFormat(MIME, w, h), target, null, 0)
                    it.start()
                }
                Log.i(TAG, "pipeline ${w}x$h encoder=${encoder.name} decoder=${decoder.name}")
                AaVideoPipeline(encoder, decoder, input)
            } catch (e: Exception) {
                Log.w(TAG, "pipeline unavailable: $e")
                runCatching { encoder?.release() }
                runCatching { decoder?.release() }
                null
            }
        }
    }
}
