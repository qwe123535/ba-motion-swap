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

    private var activePointerId = -1
    private var lastX = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var panning = false
    private var lastTapTime = 0L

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

    fun replaceActor(index: Int, model: LoadedModel, segments: List<com.qwe123535.bamotionswap.interaction.Segment>) {
        queueEvent { renderer.replaceActor(index, model, segments) }
    }

    fun setStageTime(seconds: Float) {
        queueEvent { renderer.seekStage(seconds) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastX = event.x
                lastY = event.y
                downX = event.x
                downY = event.y
                downTime = event.eventTime
                panning = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                panning = event.pointerCount >= 2
            }
            MotionEvent.ACTION_MOVE -> {
                if (scaleDetector.isInProgress) return true
                val index = event.findPointerIndex(activePointerId)
                if (index < 0) return true
                val x = event.getX(index)
                val y = event.getY(index)
                val dx = x - lastX
                val dy = y - lastY
                if (panning || event.pointerCount >= 2) {
                    state.camera.pan(dx, dy, height.toFloat())
                } else {
                    state.camera.orbit(dx, dy)
                }
                lastX = x
                lastY = y
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // keep the camera anchored to a finger that is still down, so lifting one
                // finger of a pinch does not make the model jump
                val liftedIndex = event.actionIndex
                val liftedId = event.getPointerId(liftedIndex)
                if (liftedId == activePointerId) {
                    val nextIndex = if (liftedIndex == 0) 1 else 0
                    if (nextIndex < event.pointerCount) {
                        activePointerId = event.getPointerId(nextIndex)
                        lastX = event.getX(nextIndex)
                        lastY = event.getY(nextIndex)
                    }
                }
                panning = event.pointerCount - 1 >= 2
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dt = event.eventTime - downTime
                val moved = kotlin.math.hypot((event.x - downX).toDouble(), (event.y - downY).toDouble())
                if (event.actionMasked == MotionEvent.ACTION_UP && dt < 250 && moved < 24.0) {
                    // double tap resets the framing
                    if (System.currentTimeMillis() - lastTapTime < 320) {
                        state.camera.frame(state.model?.bounds ?: return true)
                        lastTapTime = 0
                    } else {
                        lastTapTime = System.currentTimeMillis()
                    }
                }
                activePointerId = -1
                panning = false
                state.camera.endTouch()
            }
        }
        return true
    }
}
