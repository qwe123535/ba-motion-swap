package com.qwe123535.bamotionswap.swap

import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.Mat4
import com.qwe123535.bamotionswap.engine.Node
import com.qwe123535.bamotionswap.engine.Quat

/**
 * Plays one model's animation on another.
 *
 * Each mapped bone's world-space rotation is taken from the donor, expressed relative to the
 * donor's own rest pose, and applied on top of the target's rest pose. That way differing bone
 * orientations and proportions both work, which is what the web viewer does.
 */
object MotionSwap {

    private class Rig(
        val bones: Map<String, Int>,     // bone name -> node index
        val order: IntArray,             // node indices, parents first
        val depth: IntArray,             // per node index
        val restWorldQuat: Array<FloatArray>,
        val rootNode: Int,
        val restRootTranslation: FloatArray,
    )

    private val rigCache = HashMap<LoadedModel, Rig>()

    private fun rigFor(model: LoadedModel): Rig = synchronized(rigCache) {
        rigCache.getOrPut(model) { buildRig(model) }
    }

    private fun buildRig(model: LoadedModel): Rig {
        val scene = model.scene
        // depth per node
        val depth = IntArray(scene.nodes.size) { -1 }
        fun walk(n: Node, d: Int) {
            depth[n.index] = d
            for (c in n.children) walk(c, d + 1)
        }
        scene.rootNode?.let { walk(it, 0) }

        val bones = HashMap<String, Int>()
        val skeleton = model.skeletons.firstOrNull()
        if (skeleton != null) {
            for (j in skeleton.jointNodes.indices) {
                val nodeIndex = skeleton.jointNodes[j]
                val name = skeleton.jointNames[j]
                bones.putIfAbsent(name, nodeIndex)
            }
        }
        // Animation-only files (the cafe interaction motions) carry bones but no skins, so fall back
        // to matching plain node names.
        for (n in scene.nodes) if (n.name.isNotEmpty()) bones.putIfAbsent(n.name, n.index)

        // rest world rotations, captured from the bind pose
        val rest = Array(scene.nodes.size) { FloatArray(4) }
        val prevPose = Array(scene.nodes.size) { 0 }
        // make sure the pose is at rest while capturing
        val saved = scene.nodes.map { it.rotation.copyOf() to it.translation.copyOf() }
        scene.resetPose()
        scene.updateWorldTransforms()
        for (n in scene.nodes) Mat4.toQuat(rest[n.index], n.world)
        // restore
        for (i in scene.nodes.indices) {
            System.arraycopy(saved[i].first, 0, scene.nodes[i].rotation, 0, 4)
            System.arraycopy(saved[i].second, 0, scene.nodes[i].translation, 0, 3)
        }
        scene.updateWorldTransforms()

        val order = scene.nodes.filter { it.index < depth.size && depth[it.index] >= 0 }
            .sortedBy { depth[it.index] }
            .map { it.index }
            .toIntArray()

        val rootBone = bones.entries.firstOrNull { it.key.contains("Bip001", true) && !it.key.contains(" ") }
            ?: bones.entries.firstOrNull { it.key.contains("Bip001", true) }
        val rootNode = rootBone?.value ?: (scene.rootNode?.index ?: 0)
        val restRootTranslation = scene.nodes[rootNode].restTranslation.copyOf()

        return Rig(bones, order, depth, rest, rootNode, restRootTranslation)
    }

    fun canSwap(model: LoadedModel): Boolean = rigFor(model).bones.isNotEmpty()

    /**
     * Applies the donor's current pose to [target]. The caller must have already posed and updated
     * the donor's scene. Returns true when a swap actually happened.
     */
    fun apply(target: LoadedModel, donor: LoadedModel, targetPlayerPaused: Boolean = true): Boolean {
        if (!canSwap(target) || !canSwap(donor)) return false
        val tRig = rigFor(target)
        val dRig = rigFor(donor)
        val heightRatio = (target.height / donor.height).coerceIn(0.5f, 2f)

        val tScene = target.scene
        val dScene = donor.scene

        tScene.resetPose()

        val worldQuat = Array(tScene.nodes.size) { FloatArray(4) }
        val invRest = FloatArray(4)
        val desired = FloatArray(4)
        val parentQ = FloatArray(4)
        val localQ = FloatArray(4)
        val donorRel = FloatArray(4)

        for (nodeIndex in tRig.order) {
            val tNode = tScene.nodes[nodeIndex]
            val name = tNode.name
            val dNodeIndex = dRig.bones[name]
            if (dNodeIndex != null) {
                val dNode = dScene.nodes[dNodeIndex]
                Mat4.toQuat(donorRel, dNode.world)
                // donorRel = donorWorld * inverse(donorRest)
                Quat.conjugate(invRest, dRig.restWorldQuat[dNodeIndex])
                Quat.multiply(desired, donorRel, invRest)
                // desired world = donorRel * targetRest
                Quat.multiply(desired, desired, tRig.restWorldQuat[nodeIndex])
                val parent = tNode.parent
                if (parent != null && parent.index in worldQuat.indices) {
                    Quat.conjugate(parentQ, worldQuat[parent.index])
                    Quat.multiply(localQ, parentQ, desired)
                } else {
                    System.arraycopy(desired, 0, localQ, 0, 4)
                }
                Quat.normalize(localQ, localQ)
                System.arraycopy(localQ, 0, tNode.rotation, 0, 4)
            }
            // root motion: copy the donor root's translation delta, scaled by height
            if (nodeIndex == tRig.rootNode && dRig.rootNode < dScene.nodes.size) {
                val dRoot = dScene.nodes[dRig.rootNode]
                for (k in 0 until 3) {
                    val delta = dRoot.translation[k] - dRoot.restTranslation[k]
                    tNode.translation[k] = tNode.restTranslation[k] + delta * heightRatio
                }
            }
            tNode.updateLocal()
            val parent = tNode.parent
            if (parent != null && parent.index in worldQuat.indices && tRig.depth[parent.index] >= 0) {
                // parent world matrix is up to date because parents come first in `order`
                Mat4.multiply(tNode.world, parent.world, tNode.local)
            } else {
                System.arraycopy(tNode.local, 0, tNode.world, 0, 16)
            }
            Mat4.toQuat(worldQuat[nodeIndex], tNode.world)
        }

        // mouth shapes: the target plays the donor's timing, matched by mouth code
        val donorMouth = HashMap<String, Float>()
        for (m in donor.meshes) {
            val code = m.mouthCode ?: continue
            val node = dScene.nodes[m.nodeIndex]
            if (node.morphWeights.isNotEmpty()) donorMouth[code] = node.morphWeights[0]
        }
        if (donorMouth.isNotEmpty()) {
            for (m in target.meshes) {
                val code = m.mouthCode ?: continue
                val node = tScene.nodes[m.nodeIndex]
                val w = donorMouth[code]
                if (w != null) {
                    if (node.morphWeights.size < 1) node.morphWeights = FloatArray(1)
                    node.morphWeights[0] = w
                }
            }
        }

        tScene.updateWorldTransforms()
        return true
    }

    fun clearCache() {
        synchronized(rigCache) { rigCache.clear() }
    }
}
