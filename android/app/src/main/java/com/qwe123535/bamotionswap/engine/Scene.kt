package com.qwe123535.bamotionswap.engine

/** One node of the model hierarchy. TRS is the animated state; rest values are kept separately. */
class Node(val index: Int, var name: String) {
    var parent: Node? = null
    val children = ArrayList<Node>()

    val translation = floatArrayOf(0f, 0f, 0f)
    val rotation = floatArrayOf(0f, 0f, 0f, 1f)
    val scale = floatArrayOf(1f, 1f, 1f)

    val restTranslation = floatArrayOf(0f, 0f, 0f)
    val restRotation = floatArrayOf(0f, 0f, 0f, 1f)
    val restScale = floatArrayOf(1f, 1f, 1f)

    val local = FloatArray(16)
    val world = FloatArray(16)

    var meshIndex = -1
    var skinIndex = -1

    /** Morph target weights driven by animation ("weights" channel). */
    var morphWeights: FloatArray = FloatArray(0)

    var visible = true

    fun saveRest() {
        System.arraycopy(translation, 0, restTranslation, 0, 3)
        System.arraycopy(rotation, 0, restRotation, 0, 4)
        System.arraycopy(scale, 0, restScale, 0, 3)
    }

    fun resetToRest() {
        System.arraycopy(restTranslation, 0, translation, 0, 3)
        System.arraycopy(restRotation, 0, rotation, 0, 4)
        System.arraycopy(restScale, 0, scale, 0, 3)
    }

    fun updateLocal() {
        Mat4.compose(local, translation, rotation, scale)
    }

    fun updateWorld(parentWorld: FloatArray?) {
        updateLocal()
        if (parentWorld != null) Mat4.multiply(world, parentWorld, local) else System.arraycopy(local, 0, world, 0, 16)
    }
}

class Scene {
    val nodes = ArrayList<Node>()
    val roots = ArrayList<Node>()
    var rootNode: Node? = null

    fun updateWorldTransforms() {
        for (r in roots) updateWorldRecursive(r, null)
    }

    private fun updateWorldRecursive(n: Node, parentWorld: FloatArray?) {
        n.updateWorld(parentWorld)
        for (c in n.children) updateWorldRecursive(c, n.world)
    }

    fun resetPose() {
        for (n in nodes) n.resetToRest()
    }

    fun nodeByName(name: String): Node? {
        for (n in nodes) if (n.name == name) return n
        return null
    }
}

class Skeleton(
    val jointNodes: IntArray,
    val jointNames: Array<String>,
    val inverseBind: FloatArray,
) {
    val jointCount: Int get() = jointNodes.size
    val nameToSlot: Map<String, Int> = HashMap<String, Int>().apply {
        for (i in jointNames.indices) putIfAbsent(jointNames[i], i)
    }

    /** Bone matrices for the GPU: inverseBind * nodeWorld. */
    fun writeBoneMatrices(scene: Scene, out: FloatArray) {
        val tmp = FloatArray(16)
        for (j in jointNodes.indices) {
            val node = scene.nodes[jointNodes[j]]
            val off = j * 16
            mulOffset(tmp, node.world, inverseBind, j * 16)
            System.arraycopy(tmp, 0, out, off, 16)
        }
    }
}

/** 4x4 * 4x4 where the right operand starts at [bOffset] in [b]. */
private fun mulOffset(out: FloatArray, a: FloatArray, b: FloatArray, bOffset: Int) {
    for (c in 0 until 4) {
        val c4 = c * 4
        val b0 = b[bOffset + c4]; val b1 = b[bOffset + c4 + 1]
        val b2 = b[bOffset + c4 + 2]; val b3 = b[bOffset + c4 + 3]
        out[c4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
        out[c4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
        out[c4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
        out[c4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
    }
}

class Aabb {
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var minZ = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    var maxZ = -Float.MAX_VALUE

    val isValid: Boolean get() = minX <= maxX
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
    val centerZ: Float get() = (minZ + maxZ) * 0.5f
    val sizeX: Float get() = maxX - minX
    val sizeY: Float get() = maxY - minY
    val sizeZ: Float get() = maxZ - minZ
    val radius: Float get() = Math.sqrt((sizeX * sizeX + sizeY * sizeY + sizeZ * sizeZ).toDouble()).toFloat() * 0.5f

    fun add(x: Float, y: Float, z: Float) {
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (z < minZ) minZ = z
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
        if (z > maxZ) maxZ = z
    }

    fun addAll(other: Aabb) {
        if (!other.isValid) return
        add(other.minX, other.minY, other.minZ)
        add(other.maxX, other.maxY, other.maxZ)
    }

    fun union(b: Aabb): Aabb {
        val r = Aabb()
        if (isValid) r.addAll(this)
        r.addAll(b)
        return r
    }
}
