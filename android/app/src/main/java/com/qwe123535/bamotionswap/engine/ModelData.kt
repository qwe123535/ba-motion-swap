package com.qwe123535.bamotionswap.engine

enum class MeshRole { BODY, MOUTH, HALO, PROP, HEADGEAR, ACCESSORY, OTHER }

class PrimitiveData(
    var positions: FloatArray,
    var normals: FloatArray?,
    var uvs: FloatArray?,
    var joints: IntArray?,
    var weights: FloatArray?,
    var indices: IntArray,
    var morphPositions: List<FloatArray>,
    val materialIndex: Int,
    val vertexCount: Int,
) {
    fun releaseCpu() {
        positions = FloatArray(0)
        normals = null
        uvs = null
        joints = null
        weights = null
        indices = IntArray(0)
        morphPositions = emptyList()
    }
}

class MeshData(
    val name: String,
    val nodeIndex: Int,
    val skinIndex: Int,
    val primitives: List<PrimitiveData>,
    var role: MeshRole,
    val mouthCode: String?,
    val materialNames: List<String>,
    /** Bone slots (per skin) this mesh is skinned to, with a weight above a small threshold. */
    val usedJoints: Set<Int>,
)

class MaterialData(
    val name: String,
    val baseColorTexture: Int,
    val imageIndex: Int,
    val baseColorFactor: FloatArray,
    val alphaMode: String,
    val alphaCutoff: Float,
    val doubleSided: Boolean,
)

class LoadedModel(
    val name: String,
    val scene: Scene,
    val meshes: List<MeshData>,
    val materials: List<MaterialData>,
    val skeletons: List<Skeleton>,
    val clips: MutableList<Clip>,
    val bounds: Aabb,
    val height: Float,
    /** Images referenced by materials, decoded lazily by the renderer. */
    val textureImages: List<ByteArray?>,
    val textureMimeTypes: List<String?>,
) {
    val bones: List<String> get() = skeletons.firstOrNull()?.jointNames?.toList() ?: emptyList()

    /** Drops the CPU-side geometry once it lives on the GPU; animations and bones stay usable. */
    fun releaseCpuGeometry() {
        for (mesh in meshes) {
            for (p in mesh.primitives) p.releaseCpu()
        }
    }

    fun clipsMatching(prefix: String): List<Clip> = clips.filter { it.name.startsWith(prefix, ignoreCase = true) }
}
