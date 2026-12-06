package com.qwe123535.bamotionswap.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.util.Log
import com.qwe123535.bamotionswap.engine.Aabb
import com.qwe123535.bamotionswap.engine.AnimationPlayer
import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.Mat4
import com.qwe123535.bamotionswap.engine.MeshRole
import com.qwe123535.bamotionswap.interaction.Segment
import com.qwe123535.bamotionswap.interaction.Stage
import com.qwe123535.bamotionswap.swap.MotionSwap
import java.nio.ByteBuffer
import java.nio.ByteOrder

private class GpuPrimitive(
    val vbo: Int,
    val ibo: Int,
    val indexCount: Int,
    val drawMode: Int,
    val hasJoints: Boolean,
    val hasMorph: Boolean,
    val materialIndex: Int,
    val vertexCount: Int,
)

private class GpuMesh(
    val name: String,
    val role: MeshRole,
    val nodeIndex: Int,
    val skinIndex: Int,
    val mouthCode: String?,
    val primitives: List<GpuPrimitive>,
)

private class GpuModel(
    val model: LoadedModel,
    val meshes: List<GpuMesh>,
    val textures: IntArray,
    val boneTextures: IntArray,
    val boneBuffers: Array<FloatArray>,
)

/** One uploaded model placed in the scene, with the timeline that drives it (if any). */
private class GpuActor(
    val gpu: GpuModel,
    val transform: FloatArray,
    val segments: List<Segment>,
    val player: AnimationPlayer,
    val isPrimary: Boolean,
    val motionModel: LoadedModel? = null,
    val propsOnly: Boolean = false,
) {
    var currentClipName: String? = null
    var currentMotionClipName: String? = null
    var loggedMissingClip = false
}

class SceneRenderer {
    private var charProgram = 0
    private var shadowProgram = 0
    private var panoramaProgram = 0
    private var panoramaVao = 0
    private var panoramaTexture = 0
    private var pInvViewProj = -1
    private var pCamPos = -1
    private var pPano = -1
    private val invViewProj = FloatArray(16)

    private var pendingModel: LoadedModel? = null
    private var pendingStage: Stage? = null
    private var actors: List<GpuActor> = emptyList()
    private var stage: Stage? = null
    private var stageTime = 0f

    /** Extra actor drawing only the donor's props (weapon, bag, …) during a motion swap. */
    private var propActor: GpuActor? = null
    private var propActorSource: LoadedModel? = null

    private var uViewProj = -1
    private var uModel = -1
    private var uBones = -1
    private var uSkinned = -1
    private var uMorphWeight = -1
    private var uOutlineWidth = -1
    private var uOutlineDirScale = -1
    private var uBaseTex = -1
    private var uHasTexture = -1
    private var uBaseColor = -1
    private var uLightDir = -1
    private var uCameraPos = -1
    private var uAlphaTest = -1
    private var uOpacity = -1
    private var uToon = -1
    private var uRimStrength = -1
    private var uShadowThreshold = -1
    private var uShadowSharpness = -1
    private var uOutlineColor = -1
    private var uIsOutline = -1
    private var uTint = -1
    private var uSpecular = -1

    private var sViewProj = -1
    private var sCenter = -1
    private var sRadius = -1
    private var sStrength = -1

    private var clearOverride: FloatArray? = null

    private val identity = FloatArray(16).also { Mat4.identity(it) }
    private val lightDir = floatArrayOf(0f, 1f, 0f)

    var lastError: String? = null
        private set

    fun setup() {
        charProgram = Gl.program(Shaders.CHARACTER_VERTEX, Shaders.CHARACTER_FRAGMENT)
        shadowProgram = Gl.program(Shaders.SHADOW_VERTEX, Shaders.SHADOW_FRAGMENT)
        panoramaProgram = Gl.program(Shaders.PANORAMA_VERTEX, Shaders.PANORAMA_FRAGMENT)
        pInvViewProj = GLES30.glGetUniformLocation(panoramaProgram, "uInvViewProj")
        pCamPos = GLES30.glGetUniformLocation(panoramaProgram, "uCamPos")
        pPano = GLES30.glGetUniformLocation(panoramaProgram, "uPano")
        val panoIds = IntArray(1)
        GLES30.glGenVertexArrays(1, panoIds, 0)
        panoramaVao = panoIds[0]

        uViewProj = GLES30.glGetUniformLocation(charProgram, "uViewProj")
        uModel = GLES30.glGetUniformLocation(charProgram, "uModel")
        uBones = GLES30.glGetUniformLocation(charProgram, "uBones")
        uSkinned = GLES30.glGetUniformLocation(charProgram, "uSkinned")
        uMorphWeight = GLES30.glGetUniformLocation(charProgram, "uMorphWeight")
        uOutlineWidth = GLES30.glGetUniformLocation(charProgram, "uOutlineWidth")
        uOutlineDirScale = GLES30.glGetUniformLocation(charProgram, "uOutlineDirScale")
        uBaseTex = GLES30.glGetUniformLocation(charProgram, "uBaseTex")
        uHasTexture = GLES30.glGetUniformLocation(charProgram, "uHasTexture")
        uBaseColor = GLES30.glGetUniformLocation(charProgram, "uBaseColor")
        uLightDir = GLES30.glGetUniformLocation(charProgram, "uLightDir")
        uCameraPos = GLES30.glGetUniformLocation(charProgram, "uCameraPos")
        uAlphaTest = GLES30.glGetUniformLocation(charProgram, "uAlphaTest")
        uOpacity = GLES30.glGetUniformLocation(charProgram, "uOpacity")
        uToon = GLES30.glGetUniformLocation(charProgram, "uToon")
        uRimStrength = GLES30.glGetUniformLocation(charProgram, "uRimStrength")
        uShadowThreshold = GLES30.glGetUniformLocation(charProgram, "uShadowThreshold")
        uShadowSharpness = GLES30.glGetUniformLocation(charProgram, "uShadowSharpness")
        uOutlineColor = GLES30.glGetUniformLocation(charProgram, "uOutlineColor")
        uIsOutline = GLES30.glGetUniformLocation(charProgram, "uIsOutline")
        uTint = GLES30.glGetUniformLocation(charProgram, "uTint")
        uSpecular = GLES30.glGetUniformLocation(charProgram, "uSpecular")

        sViewProj = GLES30.glGetUniformLocation(shadowProgram, "uViewProj")
        sCenter = GLES30.glGetUniformLocation(shadowProgram, "uCenter")
        sRadius = GLES30.glGetUniformLocation(shadowProgram, "uRadius")
        sStrength = GLES30.glGetUniformLocation(shadowProgram, "uStrength")
    }

    fun submitModel(model: LoadedModel?) {
        pendingStage = null
        pendingModel = model
        if (model == null) releaseAll()
    }

    fun submitStage(newStage: Stage?) {
        pendingModel = null
        pendingStage = newStage
        if (newStage == null) releaseAll()
    }

    private fun releaseAll() {
        for (a in actors) releaseGpu(a.gpu)
        actors = emptyList()
        stage = null
        stageTime = 0f
    }

    private fun releaseGpu(g: GpuModel) {
        for (m in g.meshes) for (p in m.primitives) {
            GLES30.glDeleteBuffers(1, intArrayOf(p.vbo), 0)
            GLES30.glDeleteBuffers(1, intArrayOf(p.ibo), 0)
        }
        for (t in g.textures) GLES30.glDeleteTextures(1, intArrayOf(t), 0)
        for (t in g.boneTextures) GLES30.glDeleteTextures(1, intArrayOf(t), 0)
    }

    private fun uploadGpu(model: LoadedModel): GpuModel {
        val meshes = ArrayList<GpuMesh>()
        for (mesh in model.meshes) {
            val prims = ArrayList<GpuPrimitive>()
            for (p in mesh.primitives) {
                val hasMorph = p.morphPositions.isNotEmpty()
                val stride = 19
                val fb = ByteBuffer.allocateDirect(p.vertexCount * stride * 4)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer()
                val morph = p.morphPositions.firstOrNull()
                for (v in 0 until p.vertexCount) {
                    val v3 = v * 3
                    fb.put(p.positions[v3]); fb.put(p.positions[v3 + 1]); fb.put(p.positions[v3 + 2])
                    val n = p.normals
                    if (n != null) { fb.put(n[v3]); fb.put(n[v3 + 1]); fb.put(n[v3 + 2]) } else { fb.put(0f); fb.put(0f); fb.put(1f) }
                    val uv = p.uvs
                    if (uv != null) { fb.put(uv[v * 2]); fb.put(uv[v * 2 + 1]) } else { fb.put(0f); fb.put(0f) }
                    val j = p.joints
                    val w = p.weights
                    if (j != null && w != null) {
                        fb.put(j[v * 4].toFloat()); fb.put(j[v * 4 + 1].toFloat())
                        fb.put(j[v * 4 + 2].toFloat()); fb.put(j[v * 4 + 3].toFloat())
                        fb.put(w[v * 4]); fb.put(w[v * 4 + 1]); fb.put(w[v * 4 + 2]); fb.put(w[v * 4 + 3])
                    } else {
                        fb.put(0f); fb.put(0f); fb.put(0f); fb.put(0f)
                        fb.put(1f); fb.put(0f); fb.put(0f); fb.put(0f)
                    }
                    if (morph != null) { fb.put(morph[v3]); fb.put(morph[v3 + 1]); fb.put(morph[v3 + 2]) } else { fb.put(0f); fb.put(0f); fb.put(0f) }
                }
                fb.position(0)
                val ids = IntArray(2)
                GLES30.glGenBuffers(2, ids, 0)
                val vbo = ids[0]
                val ibo = ids[1]
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
                GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, p.vertexCount * stride * 4, fb, GLES30.GL_STATIC_DRAW)

                val idx = p.indices
                val ib = ByteBuffer.allocateDirect(idx.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
                ib.put(idx).position(0)
                GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
                GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 4, ib, GLES30.GL_STATIC_DRAW)
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
                GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

                prims.add(
                    GpuPrimitive(
                        vbo = vbo, ibo = ibo, indexCount = idx.size, drawMode = GLES30.GL_TRIANGLES,
                        hasJoints = p.joints != null, hasMorph = hasMorph,
                        materialIndex = p.materialIndex, vertexCount = p.vertexCount,
                    )
                )
            }
            meshes.add(GpuMesh(mesh.name, mesh.role, mesh.nodeIndex, mesh.skinIndex, mesh.mouthCode, prims))
        }

        val textures = IntArray(model.textureImages.size)
        for (i in model.textureImages.indices) textures[i] = createTexture(model.textureImages[i])

        val boneTextures = IntArray(model.skeletons.size)
        val boneBuffers = Array(model.skeletons.size) { FloatArray(model.skeletons[it].jointCount * 16) }
        for (i in model.skeletons.indices) {
            val count = model.skeletons[i].jointCount
            val width = maxOf(4, count * 4)
            val data = ByteBuffer.allocateDirect(width * 16).order(ByteOrder.nativeOrder()).asFloatBuffer()
            data.position(0)
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA32F, width, 1, 0,
                GLES30.GL_RGBA, GLES30.GL_FLOAT, data
            )
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            boneTextures[i] = ids[0]
        }

        model.releaseCpuGeometry()
        return GpuModel(model, meshes, textures, boneTextures, boneBuffers)
    }

    private fun createTexture(bytes: ByteArray?): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        if (bytes == null) return ids[0]
        val opts = BitmapFactory.Options()
        opts.inPremultiplied = false
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return ids[0]
        val buf = ByteBuffer.allocateDirect(bmp.width * bmp.height * 4).order(ByteOrder.nativeOrder())
        bmp.copyPixelsToBuffer(buf)
        buf.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, bmp.width, bmp.height, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        bmp.recycle()
        return ids[0]
    }

    private fun createTextureFromBitmap(bmp: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val buf = ByteBuffer.allocateDirect(bmp.width * bmp.height * 4).order(ByteOrder.nativeOrder())
        bmp.copyPixelsToBuffer(buf)
        buf.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, bmp.width, bmp.height, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun updateBones(actor: GpuActor) {
        val model = actor.gpu.model
        for (s in model.skeletons.indices) {
            val skeleton = model.skeletons[s]
            val buf = actor.gpu.boneBuffers[s]
            skeleton.writeBoneMatrices(model.scene, buf)
            val width = maxOf(4, skeleton.jointCount * 4)
            val data = ByteBuffer.allocateDirect(buf.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            data.put(buf).position(0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, actor.gpu.boneTextures[s])
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D, 0, 0, 0, width, 1,
                GLES30.GL_RGBA, GLES30.GL_FLOAT, data
            )
        }
    }

    private fun uploadPending(state: ViewerState) {
        val single = pendingModel
        if (single != null) {
            pendingModel = null
            releaseAll()
            val g = uploadGpu(single)
            actors = listOf(GpuActor(g, identity.copyOf(), emptyList(), state.player, true))
            stage = null
            state.camera.frame(single.bounds)
            return
        }
        val newStage = pendingStage
        if (newStage != null) {
            pendingStage = null
            releaseAll()
            val list = ArrayList<GpuActor>()
            for ((i, a) in newStage.actors.withIndex()) {
                val g = try {
                    uploadGpu(a.model)
                } catch (t: Throwable) {
                    lastError = "upload failed for " + a.model.name + ": " + t.message
                    com.qwe123535.bamotionswap.Diagnostics.log("upload-fail", com.qwe123535.bamotionswap.Diagnostics.stackTrace(t))
                    continue
                }
                list.add(GpuActor(g, a.transform.copyOf(), a.segments, a.player, i == 0, a.motionModel))
            }
            actors = list
            stage = newStage
            stageTime = 0f

            // Frame on the participants: furniture models are often far bigger than a student,
            // and framing the union would shrink the characters to a speck.
            val studentBounds = Aabb()
            for ((i, a) in newStage.actors.withIndex()) {
                if (i == 0 && a.segments.isEmpty() && newStage.actors.size > 1) continue
                val b = a.model.bounds
                if (!b.isValid) continue
                studentBounds.add(a.transform[12] + b.minX, a.transform[13] + b.minY, a.transform[14] + b.minZ)
                studentBounds.add(a.transform[12] + b.maxX, a.transform[13] + b.maxY, a.transform[14] + b.maxZ)
            }
            val bounds = if (studentBounds.isValid) studentBounds else Aabb().also { out ->
                for (a in newStage.actors) out.addAll(a.model.bounds)
            }
            if (newStage.actors.size > 1) {
                bounds.add(bounds.minX - 1.2f, bounds.minY, bounds.minZ - 0.8f)
                bounds.add(bounds.maxX + 1.2f, bounds.maxY, bounds.maxZ + 0.8f)
            }
            com.qwe123535.bamotionswap.Diagnostics.log(
                "stage-frame",
                "actors=" + newStage.actors.size + " studentBox=" +
                    (if (studentBounds.isValid) "${studentBounds.minX},${studentBounds.minY},${studentBounds.minZ} .. ${studentBounds.maxX},${studentBounds.maxY},${studentBounds.maxZ}" else "none") +
                    " furnitureBox=" + (newStage.actors.firstOrNull()?.model?.bounds?.let { "${it.minX},${it.minY},${it.minZ} .. ${it.maxX},${it.maxY},${it.maxZ}" } ?: "-")
            )
            state.camera.frame(bounds)
        }
    }

    private fun drawPanorama(state: ViewerState) {
        val bitmap = state.panoramaBitmap
        if (bitmap != null) {
            state.panoramaBitmap = null
            if (panoramaTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(panoramaTexture), 0)
            panoramaTexture = createTextureFromBitmap(bitmap, repeat = true)
            bitmap.recycle()
        }
        if (!state.panoramaEnabled || panoramaTexture == 0) return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(panoramaProgram)
        Mat4.invert(invViewProj, state.camera.viewProj)
        GLES30.glUniformMatrix4fv(pInvViewProj, 1, false, invViewProj, 0)
        GLES30.glUniform3fv(pCamPos, 1, state.camera.eye, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, panoramaTexture)
        GLES30.glUniform1i(pPano, 0)
        GLES30.glBindVertexArray(panoramaVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    fun draw(state: ViewerState, width: Int, height: Int) {
        try {
            uploadPending(state)
        } catch (t: Throwable) {
            lastError = "加载模型失败: " + (t.message ?: t.toString())
            com.qwe123535.bamotionswap.Diagnostics.log("gl-upload-fail", com.qwe123535.bamotionswap.Diagnostics.stackTrace(t))
            actors = emptyList()
            stage = null
        }

        val bgc = clearOverride ?: state.backgroundColor
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glClearColor(bgc[0], bgc[1], bgc[2], if (clearOverride != null) 0f else 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val dt = 1f / 60f
        try {
            poseAndDraw(state, width, height, dt)
        } catch (t: Throwable) {
            lastError = "渲染失败: " + (t.message ?: t.toString())
            com.qwe123535.bamotionswap.Diagnostics.log("gl-draw-fail", com.qwe123535.bamotionswap.Diagnostics.stackTrace(t))
        }
    }

    private fun poseAndDraw(state: ViewerState, width: Int, height: Int, dt: Float) {
        val currentStage = stage
        if (currentStage != null && currentStage.duration > 0f) {
            if (state.player.playing) stageTime = currentStage.advance(dt, state.player.speed)
            for (a in actors) {
                poseActor(a, stageTime, dt, state)
                updateBones(a)
            }
        } else {
            val donor = state.motionModel
            val primary = actors.firstOrNull()
            if (primary != null) {
                if (state.motionSwap && donor != null && MotionSwap.canSwap(primary.gpu.model) && MotionSwap.canSwap(donor)) {
                    state.motionPlayer.advance(dt)
                    donor.scene.resetPose()
                    state.motionPlayer.apply(donor.scene)
                    donor.scene.updateWorldTransforms()
                    MotionSwap.apply(primary.gpu.model, donor)
                    ensurePropActor(donor)
                    propActor?.let { updateBones(it) }
                } else {
                    if (propActor != null) dropPropActor()
                    state.player.advance(dt)
                    primary.gpu.model.scene.resetPose()
                    state.player.apply(primary.gpu.model.scene)
                    state.player.applyCrossfade(primary.gpu.model.scene, dt)
                    applyBoneOverrides(primary.gpu.model, state)
                    primary.gpu.model.scene.updateWorldTransforms()
                }
                updateBones(primary)
            }
            for (a in actors) if (!a.isPrimary) { poseActor(a, stageTime, dt, state); updateBones(a) }
        }

        val aspect = if (height > 0) width.toFloat() / height.toFloat() else 1f
        state.camera.update(aspect)

        drawPanorama(state)

        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(charProgram)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, state.camera.viewProj, 0)
        GLES30.glUniform3fv(uCameraPos, 1, state.camera.eye, 0)
        val angle = state.lightAngle
        lightDir[0] = Math.sin(angle.toDouble()).toFloat() * 0.6f
        lightDir[1] = state.lightHeight
        lightDir[2] = Math.cos(angle.toDouble()).toFloat() * 0.6f
        val ll = Math.sqrt((lightDir[0] * lightDir[0] + lightDir[1] * lightDir[1] + lightDir[2] * lightDir[2]).toDouble()).toFloat()
        lightDir[0] /= ll; lightDir[1] /= ll; lightDir[2] /= ll
        GLES30.glUniform3fv(uLightDir, 1, lightDir, 0)
        GLES30.glUniform1i(uToon, if (state.toonShading) 1 else 0)
        GLES30.glUniform1f(uRimStrength, state.rimStrength)
        GLES30.glUniform1f(uShadowThreshold, state.shadowThreshold)
        GLES30.glUniform1f(uShadowSharpness, state.shadowSharpness)
        GLES30.glUniform1i(uBaseTex, 0)
        GLES30.glUniform3f(uTint, 1f, 1f, 1f)

        val drawList = ArrayList<GpuActor>(actors.size + 1)
        drawList.addAll(actors)
        propActor?.let { drawList.add(it) }

        if (state.outlines) {
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glCullFace(GLES30.GL_FRONT)
            for (a in drawList) for (m in a.gpu.meshes) {
                if (a.propsOnly && m.role != MeshRole.PROP) continue
                if (shouldDraw(m, a.gpu.model, state)) drawMesh(a, m, state, true)
            }
            GLES30.glDisable(GLES30.GL_CULL_FACE)
        }
        for (a in drawList) for (m in a.gpu.meshes) {
            if (a.propsOnly && m.role != MeshRole.PROP) continue
            if (shouldDraw(m, a.gpu.model, state)) drawMesh(a, m, state, false)
        }
    }

    private fun applyBoneOverrides(model: LoadedModel, state: ViewerState) {
        val overrides = state.boneOverrides
        if (overrides.isEmpty()) return
        val out = FloatArray(4)
        for ((name, q) in overrides) {
            val node = model.scene.nodeByName(name) ?: continue
            com.qwe123535.bamotionswap.engine.Quat.multiply(out, node.rotation, q)
            com.qwe123535.bamotionswap.engine.Quat.normalize(out, out)
            System.arraycopy(out, 0, node.rotation, 0, 4)
        }
    }

    private fun ensurePropActor(donor: LoadedModel) {
        if (propActorSource === donor && propActor != null) return
        propActor?.let { releaseGpu(it.gpu) }
        propActor = null
        propActorSource = null
        if (donor.meshes.none { it.role == MeshRole.PROP }) return
        val gpu = try {
            uploadGpu(donor)
        } catch (t: Throwable) {
            com.qwe123535.bamotionswap.Diagnostics.log("props-fail", com.qwe123535.bamotionswap.Diagnostics.stackTrace(t))
            return
        }
        propActor = GpuActor(gpu, identity.copyOf(), emptyList(), AnimationPlayer(), false, null, true)
        propActorSource = donor
        com.qwe123535.bamotionswap.Diagnostics.log("props", "donor prop actor ready: " + donor.name)
    }

    private fun dropPropActor() {
        propActor?.let { releaseGpu(it.gpu) }
        propActor = null
        propActorSource = null
    }

    private fun poseActor(actor: GpuActor, globalTime: Float, dt: Float, state: ViewerState) {
        val model = actor.gpu.model
        val motionSource = actor.motionModel

        if (actor.segments.isEmpty()) {
            actor.player.advance(dt)
            model.scene.resetPose()
            actor.player.apply(model.scene)
            actor.player.applyCrossfade(model.scene, dt)
            model.scene.updateWorldTransforms()
            return
        }

        var seg = actor.segments.firstOrNull { globalTime >= it.start && globalTime < it.end }
        if (seg == null) seg = actor.segments.lastOrNull { it.start <= globalTime } ?: actor.segments.firstOrNull()
        if (seg == null) return

        // Interaction clips live in the animation-only motion file, not in the student model,
        // so look them up on whichever model actually carries them.
        val source = motionSource ?: model
        val clip = source.clips.firstOrNull { it.name == seg.clip }
            ?: source.clips.firstOrNull { it.name.endsWith(seg.clip, ignoreCase = true) }
            ?: model.clips.firstOrNull { it.name == seg.clip }
        if (clip == null) {
            if (!actor.loggedMissingClip) {
                actor.loggedMissingClip = true
                com.qwe123535.bamotionswap.Diagnostics.log(
                    "stage-clip",
                    "no clip for [" + seg.clip + "] on " + source.name + " (has " + source.clips.size + " clips)"
                )
            }
            return
        }

        if (actor.currentClipName != clip.name) {
            actor.player.setClip(clip)
            actor.currentClipName = clip.name
        }
        actor.player.scrubTime = seg.clipIn + (globalTime - seg.start).coerceAtLeast(0f) * seg.timeScale

        if (motionSource != null) {
            motionSource.scene.resetPose()
            actor.player.apply(motionSource.scene)
            motionSource.scene.updateWorldTransforms()
            MotionSwap.apply(model, motionSource)
            return
        }

        model.scene.resetPose()
        actor.player.apply(model.scene)
        model.scene.updateWorldTransforms()
    }
    fun capture(state: ViewerState, width: Int, height: Int, transparent: Boolean, time: Float?): Bitmap? {
        val ids = IntArray(1)
        GLES30.glGenFramebuffers(1, ids, 0)
        val fbo = ids[0]
        GLES30.glGenTextures(1, ids, 0)
        val tex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0)
        GLES30.glGenRenderbuffers(1, ids, 0)
        val depth = ids[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, depth)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, width, height)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, depth)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
            GLES30.glDeleteRenderbuffers(1, intArrayOf(depth), 0)
            lastError = "FBO incomplete: 0x" + Integer.toHexString(status)
            return null
        }
        val prevViewport = IntArray(4)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, prevViewport, 0)
        GLES30.glViewport(0, 0, width, height)
        clearOverride = if (transparent) floatArrayOf(0f, 0f, 0f, 0f) else state.backgroundColor
        val savedScrub = state.player.scrubTime
        if (time != null) state.player.scrubTime = time
        try {
            draw(state, width, height)
        } finally {
            state.player.scrubTime = savedScrub
            clearOverride = null
        }
        val buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
        buffer.position(0)
        val rowBytes = width * 4
        val flipped = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        val row = ByteArray(rowBytes)
        for (y in height - 1 downTo 0) {
            buffer.position(y * rowBytes)
            buffer.get(row)
            flipped.put(row)
        }
        flipped.position(0)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(flipped)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
        GLES30.glDeleteRenderbuffers(1, intArrayOf(depth), 0)
        GLES30.glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3])
        return bitmap
    }

    private fun drawMesh(actor: GpuActor, mesh: GpuMesh, state: ViewerState, outline: Boolean) {
        val model = actor.gpu.model
        val node = model.scene.nodes[mesh.nodeIndex]
        val skinned = mesh.skinIndex >= 0 && mesh.skinIndex < actor.gpu.boneTextures.size
        if (skinned) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + 1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, actor.gpu.boneTextures[mesh.skinIndex])
            GLES30.glUniform1i(uBones, 1)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        }
        GLES30.glUniform1i(uSkinned, if (skinned) 1 else 0)
        if (skinned) {
            GLES30.glUniformMatrix4fv(uModel, 1, false, actor.transform, 0)
        } else {
            val m = FloatArray(16)
            Mat4.multiply(m, actor.transform, node.world)
            GLES30.glUniformMatrix4fv(uModel, 1, false, m, 0)
        }

        for (p in mesh.primitives) {
            val mat = if (p.materialIndex in model.materials.indices) model.materials[p.materialIndex] else null
            GLES30.glUniform1f(uOutlineWidth, if (outline) 0.0035f * state.outlineScale else 0f)
            GLES30.glUniform3f(uOutlineDirScale, 1f, 1f, 1f)
            GLES30.glUniform1i(uIsOutline, if (outline) 1 else 0)
            if (outline) {
                GLES30.glUniform3f(uOutlineColor, 0.07f, 0.06f, 0.10f)
                GLES30.glUniform4fv(uBaseColor, 1, mat?.baseColorFactor ?: floatArrayOf(1f, 1f, 1f, 1f), 0)
                val texIndex = mat?.imageIndex ?: -1
                val hasTex = texIndex >= 0 && texIndex < actor.gpu.textures.size && actor.gpu.textures[texIndex] != 0
                if (hasTex) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, actor.gpu.textures[texIndex])
                }
                GLES30.glUniform1i(uHasTexture, if (hasTex) 1 else 0)
                GLES30.glUniform1f(uAlphaTest, 0f)
            } else {
                GLES30.glUniform4fv(uBaseColor, 1, mat?.baseColorFactor ?: floatArrayOf(1f, 1f, 1f, 1f), 0)
                val texIndex = mat?.imageIndex ?: -1
                val hasTex = texIndex >= 0 && texIndex < actor.gpu.textures.size && actor.gpu.textures[texIndex] != 0
                if (hasTex) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, actor.gpu.textures[texIndex])
                }
                GLES30.glUniform1i(uHasTexture, if (hasTex) 1 else 0)
                val alphaTest = if (mat != null && mat.alphaMode == "MASK") mat.alphaCutoff else 0f
                GLES30.glUniform1f(uAlphaTest, alphaTest)
                GLES30.glUniform1f(uOpacity, 1f)
                GLES30.glUniform1f(uMorphWeight, if (mesh.role == MeshRole.MOUTH) mouthWeight(model, mesh, state) else 0f)
                val matName = (mat?.name ?: "") + " " + mesh.name
                GLES30.glUniform1f(
                    uSpecular,
                    when {
                        matName.contains("hair", true) -> 0.55f
                        matName.contains("halo", true) -> 0.8f
                        else -> 0.12f
                    }
                )
            }
            if (outline) GLES30.glUniform1f(uMorphWeight, 0f)

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, p.vbo)
            val stride = 19 * 4
            var offset = 0
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, offset); offset += 12
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, offset); offset += 12
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, offset); offset += 8
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, offset); offset += 16
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 4, GLES30.GL_FLOAT, false, stride, offset); offset += 16
            GLES30.glEnableVertexAttribArray(5)
            GLES30.glVertexAttribPointer(5, 3, GLES30.GL_FLOAT, false, stride, offset)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, p.ibo)
            GLES30.glDrawElements(p.drawMode, p.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }
    }

    private fun mouthWeight(model: LoadedModel, mesh: GpuMesh, state: ViewerState): Float {
        if (!state.mouthEnabled) return 0f
        val node = model.scene.nodes[mesh.nodeIndex]
        if (node.morphWeights.isEmpty()) return 0f
        return node.morphWeights[0].coerceIn(0f, 1f)
    }

    private fun shouldDraw(mesh: GpuMesh, model: LoadedModel, state: ViewerState): Boolean {
        val node = model.scene.nodes[mesh.nodeIndex]
        return when (mesh.role) {
            MeshRole.MOUTH -> {
                if (!state.mouthEnabled) return false
                val forced = state.forcedMouth
                if (forced != null) mesh.mouthCode == forced
                else node.morphWeights.isNotEmpty() && node.morphWeights[0] > 0.5f
            }
            MeshRole.HALO -> state.haloMode != 2
            MeshRole.HEADGEAR -> state.headgearMode != 2
            MeshRole.PROP -> state.propsMode != 2
            else -> true
        }
    }

    fun seekStage(seconds: Float) {
        val s = stage ?: return
        stageTime = seconds.coerceIn(0f, s.duration)
        s.time = stageTime
    }

    /** Replaces one uploaded actor in place (index 0 is the furniture, participants follow). */
    fun replaceActor(index: Int, model: LoadedModel, segments: List<Segment>) {
        if (index !in actors.indices) return
        val old = actors[index]
        val gpu = try {
            uploadGpu(model)
        } catch (t: Throwable) {
            lastError = "替换失败: " + (t.message ?: t.toString())
            com.qwe123535.bamotionswap.Diagnostics.log("upload-fail", com.qwe123535.bamotionswap.Diagnostics.stackTrace(t))
            return
        }
        releaseGpu(old.gpu)
        val replacement = GpuActor(gpu, old.transform.copyOf(), segments, old.player, old.isPrimary, old.motionModel)
        actors = actors.toMutableList().also { it[index] = replacement }
        com.qwe123535.bamotionswap.Diagnostics.log("stage", "replaced actor " + index + " with " + model.name)
    }

    fun stageDuration(): Float = stage?.duration ?: 0f

    fun stageTime(): Float = stageTime
}
