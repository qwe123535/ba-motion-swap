package com.qwe123535.bamotionswap.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import com.qwe123535.bamotionswap.Diagnostics
import com.qwe123535.bamotionswap.engine.LoadedModel
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** GLSurfaceView hosting the [SceneRenderer], plus orbit / pinch / pan touch handling. */
class ViewerGlView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {

    val state = ViewerState()
    private val renderer = SceneRenderer()

    /** Exposed so the export dialog can render frames off screen. */
    val rendererRef: SceneRenderer get() = renderer
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val f = detector.scaleFactor
            if (f > 0f) state.camera.zoom(1f / f)
            return true
        }
    })

    private var lastX = 0f
    private var lastY = 0f
    private var pointerCount = 0

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        preserveEGLContextOnPause = true
        setRenderer(object : GLSurfaceView.Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                try {
                    renderer.setup()
                    Diagnostics.log("gl", "renderer ready: " + GLES30.glGetString(GLES30.GL_VERSION))
                } catch (t: Throwable) {
                    Diagnostics.log("gl-setup", Diagnostics.stackTrace(t))
                }
            }

            override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
                GLES30.glViewport(0, 0, w, h)
            }

            override fun onDrawFrame(gl: GL10?) {
                renderer.draw(state, width, height)
            }
        })
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun submitModel(model: LoadedModel?) {
        queueEvent { renderer.submitModel(model) }
    }

    fun submitStage(stage: com.qwe123535.bamotionswap.interaction.Stage?) {
        queueEvent { renderer.submitStage(stage) }
    }

    fun setStageTime(seconds: Float) {
        queueEvent { renderer.seekStage(seconds) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                pointerCount = 1
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                pointerCount = event.pointerCount
            }
            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    if (event.pointerCount >= 2) {
                        state.camera.pan(dx, dy, height.toFloat())
                    } else {
                        state.camera.orbit(dx, dy)
                    }
                    lastX = event.x
                    lastY = event.y
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pointerCount = 0
                state.camera.endTouch()
            }
        }
        return true
    }
}
