package com.qwe123535.bamotionswap.export

import android.graphics.Bitmap
import com.qwe123535.bamotionswap.render.SceneRenderer
import com.qwe123535.bamotionswap.render.ViewerGlView
import java.io.File

enum class ExportFormat(val label: String, val extension: String) {
    PNG("PNG 静帧", "png"),
    GIF("GIF 动图", "gif"),
    APNG("APNG 动图", "apng"),
    WEBM("WebM 视频", "webm"),
}

data class ExportOptions(
    val format: ExportFormat = ExportFormat.PNG,
    val width: Int = 1080,
    val height: Int = 1440,
    val fps: Int = 20,
    val transparent: Boolean = false,
    val startTime: Float = 0f,
    val endTime: Float = 0f,
    val useViewport: Boolean = true,
)

/** Drives off-screen rendering + encoding for the export dialog. */
class ExportManager {

    /**
     * Runs the whole export on the GL thread (capture needs the GL context). [onProgress] is
     * called with 0..1 and [onDone] with the written file, or null plus an error message.
     */
    fun export(
        glView: ViewerGlView,
        options: ExportOptions,
        fileName: String,
        onProgress: (Float) -> Unit,
        onDone: (File?, String?) -> Unit,
    ) {
        glView.queueEvent {
            try {
                val state = glView.state
                val file = File(fileName)
                file.parentFile?.mkdirs()
                val w = options.width
                val h = options.height
                when (options.format) {
                    ExportFormat.PNG -> {
                        val bmp = capture(glView, w, h, options.transparent, options.startTime)
                            ?: throw IllegalStateException("渲染失败")
                        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        bmp.recycle()
                        onProgress(1f)
                        onDone(file, null)
                    }
                    ExportFormat.GIF, ExportFormat.APNG, ExportFormat.WEBM -> {
                        val duration = options.endTime - options.startTime
                        val frames = (duration * options.fps).toInt().coerceIn(1, 600)
                        val delayMs = (1000 / options.fps).coerceAtLeast(20)
                        val gif = if (options.format == ExportFormat.GIF) GifEncoder(w, h) else null
                        val apng = if (options.format == ExportFormat.APNG) ApngEncoder(w, h) else null
                        val webmFrames = if (options.format == ExportFormat.WEBM) ArrayList<Bitmap>() else null
                        for (i in 0 until frames) {
                            val t = options.startTime + i.toFloat() / options.fps
                            val bmp = capture(glView, w, h, options.transparent, t) ?: continue
                            when {
                                gif != null -> {
                                    gif.addFrame(bmp, delayMs, options.transparent)
                                    bmp.recycle()
                                }
                                apng != null -> {
                                    apng.addFrame(bmp, delayMs)
                                    bmp.recycle()
                                }
                                webmFrames != null -> webmFrames.add(bmp)
                            }
                            onProgress((i + 1).toFloat() / frames)
                        }
                        file.outputStream().use { out ->
                            when {
                                gif != null -> gif.finish(out)
                                apng != null -> apng.finish(out)
                            }
                        }
                        if (webmFrames != null && webmFrames.isNotEmpty()) {
                            WebmEncoder(w, h, options.fps).encode(webmFrames, file)
                            webmFrames.forEach { it.recycle() }
                        }
                        onDone(file, null)
                    }
                }
            } catch (t: Throwable) {
                onDone(null, t.message ?: t.toString())
            }
        }
    }

    private fun capture(glView: ViewerGlView, w: Int, h: Int, transparent: Boolean, time: Float): Bitmap? {
        val state = glView.state
        val renderer = glView.rendererRef ?: return null
        return renderer.capture(state, w, h, transparent, time)
    }
}
