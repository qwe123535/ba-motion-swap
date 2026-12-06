package com.qwe123535.bamotionswap.engine

import com.qwe123535.bamotionswap.gltf.GltfAccessor
import com.qwe123535.bamotionswap.gltf.GltfDoc

/**
 * Turns a parsed glTF document into the runtime model: scene graph, skeletons, clips and
 * CPU-side geometry, with the same mesh classification rules the web viewer uses.
 */
object ModelLoader {

    // ---- rules ported from the web viewer (app.js) ----
    private val MOUTH = Regex("^Mouth\\d*_(\\d+(?:_Flipped)?)$", RegexOption.IGNORE_CASE)
    private val PROP_NAME = Regex(
        "weapon|prop|gun|grenade|bomb|book|cake|gamepad|mouse|bag|food|shield|wheelchair|bike|cycle|" +
            "mount|cockpit|bullet|brush|health|toggle|diary|flowerpot|balloon|parchment|pike|chain|dron|" +
            "calculator|instrument|tank|truck|car_|drill|turret|rocket|firework|cheer|paper|letter|leaflet|" +
            "pad|item|coin|ticket|punch|fist|stamp|candy|dessert|pie|milk|hotdog|corndog|hamburger|macaron|" +
            "bowl|fish|cat|rabbit|telescope|spanner|shuriken|frypan|hipflask|firecracker|gohei|hagoita|" +
            "dango|tube|tapwater|haniwa|pillow|parts|platform|map_|banana|seahouse|hive|magazine|amp|bass|" +
            "mike|ex\\d|trail|star",
        RegexOption.IGNORE_CASE
    )
    private val BODY_NAME = Regex("body|face|hair|eyemouth|eyebrow|^mouth_|halo|_eye|_mesh$", RegexOption.IGNORE_CASE)
    private val HALO = Regex("halo", RegexOption.IGNORE_CASE)
    private val HEADGEAR_WORD = Regex(
        "^(?:mask|helmet|hat|cap|suncap|ushanka|goggles?|swimminggoggle|glass(?:es)?|galasses|galsses|" +
            "sunglass(?:es)?|sunglas|headglass|hmd|headphones?|headset|earmuffs?|visor|chinstrap)$",
        RegexOption.IGNORE_CASE
    )
    private val EQUIPMENT = Regex("gearbody|backpack|bag|jetpack|wheelchair", RegexOption.IGNORE_CASE)
    private val BODY_BONE = Regex("^Bip001", RegexOption.IGNORE_CASE)
    private val WEAPON_BONE = Regex("weapon", RegexOption.IGNORE_CASE)

    fun load(name: String, doc: GltfDoc): LoadedModel {
        val scene = Scene()
        val nodes = ArrayList<Node>()
        for ((i, def) in doc.nodes.withIndex()) {
            // +1: index 0 is the synthetic root, so Node.index always equals its position in scene.nodes
            val node = Node(i + 1, def.name.ifEmpty { "node$i" })
            nodes.add(node)
        }

        for ((i, def) in doc.nodes.withIndex()) {
            val node = nodes[i]
            if (def.matrix != null && def.matrix.size == 16) {
                decompose(def.matrix, node.translation, node.rotation, node.scale)
            } else {
                def.translation?.let { System.arraycopy(it, 0, node.translation, 0, 3) }
                def.rotation?.let { System.arraycopy(it, 0, node.rotation, 0, 4) }
                def.scale?.let { System.arraycopy(it, 0, node.scale, 0, 3) }
            }
            Quat.normalize(node.rotation, node.rotation)
            node.meshIndex = def.mesh
            node.skinIndex = def.skin
            for (child in def.children) {
                val c = nodes[child]
                c.parent = node
                node.children.add(c)
            }
        }

        val roots = ArrayList<Node>()
        for (idx in doc.sceneRoots) if (idx in nodes.indices) roots.add(nodes[idx])
        if (roots.isEmpty()) for (n in nodes) if (n.parent == null) roots.add(n)

        // A synthetic root keeps the whole model under one transform for framing.
        val syntheticRoot = Node(0, "__root__")
        for (r in roots) {
            r.parent = syntheticRoot
            syntheticRoot.children.add(r)
        }
        scene.rootNode = syntheticRoot
        scene.nodes.add(syntheticRoot)
        scene.nodes.addAll(nodes)
        scene.roots.add(syntheticRoot)

        for (n in scene.nodes) n.saveRest()
        scene.updateWorldTransforms()

        val skeletons = ArrayList<Skeleton>()
        for (skin in doc.skins) {
            val ibm = FloatArray(skin.joints.size * 16)
            if (skin.inverseBindMatrices >= 0) {
                val data = doc.readFloats(skin.inverseBindMatrices)
                System.arraycopy(data, 0, ibm, 0, minOf(data.size, ibm.size))
            } else {
                for (j in skin.joints.indices) Mat4.identity(ibm)
            }
            val names = Array(skin.joints.size) { j ->
                val ni = skin.joints[j]
                if (ni in nodes.indices) nodes[ni].name else "joint$j"
            }
            // +1: scene.nodes[0] is the synthetic root added above.
            val jointNodes = IntArray(skin.joints.size) { skin.joints[it] + 1 }
            skeletons.add(Skeleton(jointNodes, names, ibm))
        }

        val meshes = ArrayList<MeshData>()
        for ((nodeIdx, node) in nodes.withIndex()) {
            if (node.meshIndex < 0 || node.meshIndex >= doc.meshes.size) continue
            val meshDef = doc.meshes[node.meshIndex]
            val prims = ArrayList<PrimitiveData>()
            val materialNames = ArrayList<String>()
            val usedJoints = HashSet<Int>()
            for (p in meshDef.primitives) {
                val posAcc = p.attributes["POSITION"] ?: continue
                val positions = doc.readFloats(posAcc)
                val count = positions.size / 3
                val normals = p.attributes["NORMAL"]?.let { doc.readFloats(it) }
                val uvs = p.attributes["TEXCOORD_0"]?.let { doc.readFloats(it) }
                val joints = p.attributes["JOINTS_0"]?.let { doc.readInts(it) }
                val weights = p.attributes["WEIGHTS_0"]?.let { doc.readFloats(it) }
                val indices = if (p.indices >= 0) doc.readInts(p.indices) else IntArray(count) { it }
                val morphPositions = ArrayList<FloatArray>()
                for (target in p.targets) {
                    val acc = target["POSITION"] ?: continue
                    morphPositions.add(doc.readFloats(acc))
                }
                if (joints != null && weights != null) {
                    for (v in 0 until count) {
                        for (k in 0 until 4) {
                            val w = weights[v * 4 + k]
                            if (w > 0.01f) usedJoints.add(joints[v * 4 + k])
                        }
                    }
                }
                prims.add(
                    PrimitiveData(
                        positions = positions,
                        normals = normals,
                        uvs = uvs,
                        joints = joints,
                        weights = weights,
                        indices = indices,
                        morphPositions = morphPositions,
                        materialIndex = p.material,
                        vertexCount = count,
                    )
                )
                materialNames.add(if (p.material >= 0 && p.material < doc.materials.size) doc.materials[p.material].name else "")
            }
            if (prims.isEmpty()) continue

            val mouthMatch = MOUTH.matchEntire(meshDef.name)
            val role = when {
                mouthMatch != null -> MeshRole.MOUTH
                HALO.containsMatchIn(meshDef.name) || materialNames.any { HALO.containsMatchIn(it) } -> MeshRole.HALO
                isProp(meshDef.name, materialNames, node.skinIndex >= 0, usedJoints, skeletons) -> MeshRole.PROP
                else -> MeshRole.BODY
            }
            val headgear = role == MeshRole.BODY && isHeadgearMesh(usedJoints, node.skinIndex, skeletons)
            meshes.add(
                MeshData(
                    name = meshDef.name,
                    nodeIndex = nodeIdx + 1,
                    skinIndex = node.skinIndex,
                    primitives = prims,
                    role = if (headgear) MeshRole.HEADGEAR else role,
                    mouthCode = mouthMatch?.groupValues?.get(1),
                    materialNames = materialNames,
                    usedJoints = usedJoints,
                )
            )
        }

        // Bounds from bind-pose geometry (skinned meshes use their skeleton's rest pose, which is
        // what the nodes already hold before any clip is applied).
        val bounds = Aabb()
        val tmp = FloatArray(3)
        val identity = FloatArray(16).also { Mat4.identity(it) }
        for (m in meshes) {
            if (m.role == MeshRole.MOUTH) continue
            // A skinned mesh is posed by its skeleton, so its own node transform does not apply.
            val matrix = if (m.skinIndex >= 0) identity else scene.nodes[m.nodeIndex].world
            for (p in m.primitives) {
                for (v in 0 until p.vertexCount) {
                    Mat4.transformPoint(tmp, matrix, p.positions[v * 3], p.positions[v * 3 + 1], p.positions[v * 3 + 2])
                    bounds.add(tmp[0], tmp[1], tmp[2])
                }
            }
        }

        val clips = ArrayList<Clip>()
        for (anim in doc.animations) {
            val tracks = ArrayList<Track>()
            var duration = 0f
            for (ch in anim.channels) {
                if (ch.node < 0 || ch.sampler < 0 || ch.sampler >= anim.samplers.size) continue
                val sampler = anim.samplers[ch.sampler]
                val times = doc.readFloats(sampler.input)
                if (times.isEmpty()) continue
                if (times[times.size - 1] > duration) duration = times[times.size - 1]
                val path = when (ch.path) {
                    "translation" -> TrackPath.TRANSLATION
                    "rotation" -> TrackPath.ROTATION
                    "scale" -> TrackPath.SCALE
                    "weights" -> TrackPath.WEIGHTS
                    else -> continue
                }
                val comps = when (path) {
                    TrackPath.TRANSLATION, TrackPath.SCALE -> 3
                    TrackPath.ROTATION -> 4
                    TrackPath.WEIGHTS -> {
                        val acc = doc.accessors[sampler.output]
                        if (acc.components > 0) acc.components else 1
                    }
                }
                val values = doc.readFloats(sampler.output)
                val interp = when (sampler.interpolation) {
                    "STEP" -> Interpolation.STEP
                    "CUBICSPLINE" -> Interpolation.CUBICSPLINE
                    else -> Interpolation.LINEAR
                }
                tracks.add(
                    Track(
                        node = ch.node + 1, // +1: the synthetic root occupies index 0
                        path = path,
                        times = times,
                        values = values,
                        components = comps,
                        interpolation = interp,
                    )
                )
            }
            if (tracks.isNotEmpty()) clips.add(Clip(anim.name, duration, tracks))
        }

        val textures = ArrayList<ByteArray?>()
        val mimes = ArrayList<String?>()
        for (i in doc.images.indices) {
            textures.add(doc.imageBytes(i))
            mimes.add(doc.images[i].mimeType)
        }

        val materials = doc.materials.map { mat ->
            val imageIndex = if (mat.baseColorTexture >= 0 && mat.baseColorTexture < doc.textures.size) {
                doc.textures[mat.baseColorTexture].source
            } else -1
            MaterialData(mat.name, mat.baseColorTexture, imageIndex, mat.baseColorFactor, mat.alphaMode, mat.alphaCutoff, mat.doubleSided)
        }

        val height = if (bounds.isValid) bounds.sizeY else 1f

        return LoadedModel(
            name = name,
            scene = scene,
            meshes = meshes,
            materials = materials,
            skeletons = skeletons,
            clips = clips.toMutableList(),
            bounds = bounds,
            height = if (height > 0.001f) height else 1f,
            textureImages = textures,
            textureMimeTypes = mimes,
        )
    }

    private fun isProp(
        meshName: String,
        materialNames: List<String>,
        skinned: Boolean,
        usedJoints: Set<Int>,
        skeletons: List<Skeleton>,
    ): Boolean {
        val mats = materialNames.joinToString(" ")
        if (MOUTH.matches(meshName) || HALO.containsMatchIn(meshName)) return false
        if (PROP_NAME.containsMatchIn(meshName) && !Regex("body|face|hair", RegexOption.IGNORE_CASE).containsMatchIn(meshName)) return true
        if (BODY_NAME.containsMatchIn("$meshName $mats")) return false
        if (meshName.endsWith("_mesh", ignoreCase = true) && skinned) {
            val head = Regex("head$", RegexOption.IGNORE_CASE)
            val bones = bonesUsedBy(usedJoints, skeletons)
            if (bones.any { head.containsMatchIn(it) }) return false
        }
        return true
    }

    private fun bonesUsedBy(usedJoints: Set<Int>, skeletons: List<Skeleton>): List<String> {
        val skin = skeletons.firstOrNull() ?: return emptyList()
        return usedJoints.mapNotNull { if (it in skin.jointNames.indices) skin.jointNames[it] else null }
    }

    private fun isHeadgearMesh(usedJoints: Set<Int>, skinIndex: Int, skeletons: List<Skeleton>): Boolean {
        if (skinIndex < 0 || skinIndex >= skeletons.size) return false
        val skin = skeletons[skinIndex]
        if (usedJoints.isEmpty()) return false
        return usedJoints.all { slot ->
            val name = skin.jointNames.getOrNull(slot) ?: return@all false
            HEADGEAR_WORD.matches(boneTail(name))
        }
    }

    fun boneTail(name: String): String {
        var n = name.trim()
        if (n.startsWith("Bip001", ignoreCase = true)) n = n.substring(6).trim()
        n = n.replace(Regex("_?\\d+$"), "")
        return n
    }

    fun isBodyBone(name: String): Boolean = BODY_BONE.containsMatchIn(name) && !WEAPON_BONE.containsMatchIn(name)

    fun isEquipmentBone(name: String): Boolean = EQUIPMENT.containsMatchIn(name)

    /** Decomposes a column-major 4x4 into translation / rotation / scale. */
    private fun decompose(m: FloatArray, t: FloatArray, r: FloatArray, s: FloatArray) {
        t[0] = m[12]; t[1] = m[13]; t[2] = m[14]
        var sx = Math.sqrt((m[0] * m[0] + m[1] * m[1] + m[2] * m[2]).toDouble()).toFloat()
        val sy = Math.sqrt((m[4] * m[4] + m[5] * m[5] + m[6] * m[6]).toDouble()).toFloat()
        val sz = Math.sqrt((m[8] * m[8] + m[9] * m[9] + m[10] * m[10]).toDouble()).toFloat()
        if (determinant3(m) < 0) sx = -sx
        s[0] = sx; s[1] = sy; s[2] = sz
        val inv = floatArrayOf(
            m[0] / sx, m[1] / sx, m[2] / sx, 0f,
            m[4] / sy, m[5] / sy, m[6] / sy, 0f,
            m[8] / sz, m[9] / sz, m[10] / sz, 0f,
            0f, 0f, 0f, 1f
        )
        Mat4.toQuat(r, inv)
    }

    private fun determinant3(m: FloatArray): Float =
        m[0] * (m[5] * m[10] - m[6] * m[9]) -
            m[4] * (m[1] * m[10] - m[2] * m[9]) +
            m[8] * (m[1] * m[6] - m[2] * m[5])
}
