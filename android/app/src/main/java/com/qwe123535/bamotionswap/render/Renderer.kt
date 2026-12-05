package com.qwe123535.bamotionswap.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.util.Log
import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.MeshRole
import com.qwe123535.bamotionswap.swap.MotionSwap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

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

class SceneRenderer {
    private var charProgram = 0
    private var shadowProgram = 0
    private var panoramaProgram = 0
    private var panoramaVao = 0
    private var panoramaTexture = 0
    private var panoramaVersion = -1
    private var pInvViewProj = -1
    private var pCamPos = -1
    private var pPano = -1
    private val invViewProj = FloatArray(16)
    private var shadowVao = 0
    private var shadowVbo = 0

    private var pendingModel: LoadedModel? = null
    private var gpu: GpuModel? = null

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

    private var sViewProj = -1
    private var sCenter = -1
    private var sRadius = -1
    private var sStrength = -1

    /** Overrides the clear colour while rendering an export (transparent background). */
    private var clearOverride: FloatArray? = null

    private val identity = FloatArray(16).also { com.qwe123535.bamotionswap.engine.Mat4.identity(it) }
    private val lightDir = floatArrayOf(0f, 1f, 0f)
    private val tmp4 = FloatArray(4)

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

        sViewProj = GLES30.glGetUniformLocation(shadowProgram, "uViewProj")
        sCenter = GLES30.glGetUniformLocation(shadowProgram, "uCenter")
        sRadius = GLES30.glGetUniformLocation(shadowProgram, "uRadius")
        sStrength = GLES30.glGetUniformLocation(shadowProgram, "uStrength")

        val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val ids = IntArray(1)
        GLES30.glGenVertexArrays(1, ids, 0)
        shadowVao = ids[0]
        GLES30.glGenBuffers(1, ids, 0)
        shadowVbo = ids[0]
        GLES30.glBindVertexArray(shadowVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, shadowVbo)
        val fb = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(quad).position(0)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glBindVertexArray(0)
    }

    fun submitModel(model: LoadedModel?) {
        pendingModel = model
        if (model == null) releaseModel()
    }

    private fun releaseModel() {
        val g = gpu ?: return
        for (m in g.meshes) for (p in m.primitives) {
            GLES30.glDeleteBuffers(1, intArrayOf(p.vbo), 0)
            GLES30.glDeleteBuffers(1, intArrayOf(p.ibo), 0)
        }
        for (t in g.textures) GLES30.glDeleteTextures(1, intArrayOf(t), 0)
        for (t in g.boneTextures) GLES30.glDeleteTextures(1, intArrayOf(t), 0)
        gpu = null
    }

    private fun upload(model: LoadedModel) {
        releaseModel()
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

        gpu = GpuModel(model, meshes, textures, boneTextures, boneBuffers)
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

    private fun updateBones(g: GpuModel) {
        val model = g.model
        for (s in model.skeletons.indices) {
            val skeleton = model.skeletons[s]
            val buf = g.boneBuffers[s]
            skeleton.writeBoneMatrices(model.scene, buf)
            val width = maxOf(4, skeleton.jointCount * 4)
            val data = ByteBuffer.allocateDirect(buf.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            data.put(buf).position(0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, g.boneTextures[s])
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D, 0, 0, 0, width, 1,
                GLES30.GL_RGBA, GLES30.GL_FLOAT, data
            )
        }
    }

    fun draw(state: ViewerState, width: Int, height: Int) {
        val pending = pendingModel
        if (pending != null) {
            pendingModel = null
            try {
                upload(pending)
                state.camera.frame(pending.bounds)
            } catch (t: Throwable) {
                lastError = t.message
                Log.e("SceneRenderer", "upload failed", t)
            }
        }
        val g = gpu
        if (g == null) {
            val bgc = state.backgroundColor
            GLES30.glClearColor(bgc[0], bgc[1], bgc[2], 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            return
        }
        val model = g.model

        // advance animation and pose
        val dt = 1f / 60f
        val donor = state.motionModel
        if (state.motionSwap && donor != null && MotionSwap.canSwap(model) && MotionSwap.canSwap(donor)) {
            state.motionPlayer.advance(dt)
            donor.scene.resetPose()
            state.motionPlayer.apply(donor.scene)
            donor.scene.updateWorldTransforms()
            MotionSwap.apply(model, donor)
        } else {
            state.player.advance(dt)
            model.scene.resetPose()
            state.player.apply(model.scene)
            model.scene.updateWorldTransforms()
        }
        updateBones(g)

        val aspect = if (height > 0) width.toFloat() / height.toFloat() else 1f
        state.camera.update(aspect)

        val bg = clearOverride ?: state.backgroundColor
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glClearColor(bg[0], bg[1], bg[2], 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        drawPanorama(state)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // (the old ground shadow blob was removed: it read as a floor plane)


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

        val meshes = g.meshes.filter { shouldDraw(it, model, state) }

        // outlines first (expanded hull, front faces culled)
        if (state.outlines) {
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glCullFace(GLES30.GL_FRONT)
            for (m in meshes) drawMesh(g, m, state, outline = true)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
        }

        for (m in meshes) drawMesh(g, m, state, outline = false)
    }

    private fun drawPanorama(state: ViewerState) {
        val bitmap = state.panoramaBitmap
        if (bitmap != null) {
            state.panoramaBitmap = null
            if (panoramaTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(panoramaTexture), 0)
            panoramaTexture = createTextureFromBitmap(bitmap, repeat = true)
            panoramaVersion = state.panoramaVersion
            bitmap.recycle()
        }
        if (!state.panoramaEnabled || panoramaTexture == 0) return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glUseProgram(panoramaProgram)
        com.qwe123535.bamotionswap.engine.Mat4.invert(invViewProj, state.camera.viewProj)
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

    private fun drawShadow(state: ViewerState, model: LoadedModel) {
        val b = model.bounds
        if (!b.isValid) return
        GLES30.glUseProgram(shadowProgram)
        GLES30.glUniformMatrix4fv(sViewProj, 1, false, state.camera.viewProj, 0)
        GLES30.glUniform3f(sCenter, b.centerX, b.minY + 0.002f, b.centerZ)
        GLES30.glUniform1f(sRadius, maxOf(b.sizeX, b.sizeZ) * 0.75f)
        GLES30.glUniform1f(sStrength, 0.35f)
        GLES30.glBindVertexArray(shadowVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    private fun drawMesh(g: GpuModel, mesh: GpuMesh, state: ViewerState, outline: Boolean) {
        val model = g.model
        val node = model.scene.nodes[mesh.nodeIndex]
        val skinned = mesh.skinIndex >= 0 && mesh.skinIndex < g.boneTextures.size
        if (skinned) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + 1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, g.boneTextures[mesh.skinIndex])
            GLES30.glUniform1i(uBones, 1)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        }
        GLES30.glUniform1i(uSkinned, if (skinned) 1 else 0)
        if (skinned) GLES30.glUniformMatrix4fv(uModel, 1, false, identity, 0)
        else GLES30.glUniformMatrix4fv(uModel, 1, false, node.world, 0)

        for (p in mesh.primitives) {
            val mat = if (p.materialIndex in model.materials.indices) model.materials[p.materialIndex] else null
            GLES30.glUniform1f(uOutlineWidth, if (outline) 0.0035f * state.outlineScale else 0f)
            GLES30.glUniform3f(uOutlineDirScale, 1f, 1f, 1f)
            GLES30.glUniform1i(uIsOutline, if (outline) 1 else 0)
            if (outline) {
                GLES30.glUniform3f(uOutlineColor, 0.07f, 0.06f, 0.10f)
            } else {
                GLES30.glUniform4fv(uBaseColor, 1, mat?.baseColorFactor ?: floatArrayOf(1f, 1f, 1f, 1f), 0)
                val texIndex = mat?.imageIndex ?: -1
                val hasTex = texIndex >= 0 && texIndex < g.textures.size && g.textures[texIndex] != 0
                if (hasTex) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, g.textures[texIndex])
                }
                GLES30.glUniform1i(uHasTexture, if (hasTex) 1 else 0)
                val alphaTest = if (mat != null && mat.alphaMode == "MASK") mat.alphaCutoff else 0f
                GLES30.glUniform1f(uAlphaTest, alphaTest)
                GLES30.glUniform1f(uOpacity, 1f)
                GLES30.glUniform1f(uMorphWeight, if (mesh.role == MeshRole.MOUTH) mouthWeight(model, mesh, state) else 0f)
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

    /**
     * Renders one frame off screen and returns it as a bitmap. Used by the export dialog.
     * [time] is the animation time in seconds; pass null to use the player's current time.
     */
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
}
