package com.qwe123535.bamotionswap.export

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer

/** Encodes a frame sequence to WebM (VP9, falling back to VP8) using MediaCodec + MediaMuxer. */
class WebmEncoder(
    private val width: Int,
    private val height: Int,
    private val fps: Int,
    private val bitRate: Int = 6_000_000,
) {
    fun encode(frames: List<Bitmap>, output: File) {
        val mime = chooseMime()
        val format = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(mime)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface: Surface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val frameDurationUs = 1_000_000L / fps

        try {
            for ((i, bitmap) in frames.withIndex()) {
                drawToSurface(surface, bitmap)
                val presentationTimeUs = i * frameDurationUs
                drain(codec, bufferInfo) { index, info, data ->
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    if (info.size > 0) muxer.writeSampleData(trackIndex, data, info)
                }
                // keep the surface queue moving
                while (true) {
                    val status = codec.dequeueOutputBuffer(bufferInfo, 0)
                    if (status >= 0) {
                        val buf = codec.getOutputBuffer(status)
                        if (buf != null) {
                            buf.position(bufferInfo.offset)
                            buf.limit(bufferInfo.offset + bufferInfo.size)
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                            if (bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                muxer.writeSampleData(trackIndex, buf, bufferInfo)
                            }
                        }
                        codec.releaseOutputBuffer(status, false)
                    } else break
                }
                // pace the encoder by its presentation time
                if (i > 0) {
                    val wait = ((i + 1) * frameDurationUs - System.nanoTime() / 1000)
                    if (wait in 1..20_000) Thread.sleep(wait / 1000)
                }
            }
            codec.signalEndOfInputStream()
            val deadline = System.currentTimeMillis() + 10_000
            var done = false
            while (!done && System.currentTimeMillis() < deadline) {
                val status = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (status >= 0) {
                    val buf = codec.getOutputBuffer(status)
                    if (buf != null) {
                        buf.position(bufferInfo.offset)
                        buf.limit(bufferInfo.offset + bufferInfo.size)
                        if (bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                            muxer.writeSampleData(trackIndex, buf, bufferInfo)
                        }
                    }
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) done = true
                    codec.releaseOutputBuffer(status, false)
                }
            }
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            codec.release()
            surface.release()
            if (muxerStarted) {
                try { muxer.stop() } catch (_: Exception) {}
            }
            try { muxer.release() } catch (_: Exception) {}
        }
    }

    private fun chooseMime(): String {
        val candidates = listOf("video/x-vnd.on2.vp9", "video/x-vnd.on2.vp8")
        for (mime in candidates) {
            try {
                val codec = MediaCodec.createEncoderByType(mime)
                codec.release()
                return mime
            } catch (_: Exception) {
                // try the next one
            }
        }
        throw IllegalStateException("设备不支持 VP8/VP9 编码")
    }

    private fun drawToSurface(surface: Surface, bitmap: Bitmap) {
        val canvas = surface.lockCanvas(null)
        try {
            canvas.drawColor(android.graphics.Color.BLACK)
            val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
            canvas.drawBitmap(scaled, 0f, 0f, null)
            if (scaled !== bitmap) scaled.recycle()
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
    }

    private inline fun drain(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        onOutput: (Int, MediaCodec.BufferInfo, ByteBuffer) -> Unit,
    ) {
        // no-op helper kept for symmetry with the main loop
    }
}
