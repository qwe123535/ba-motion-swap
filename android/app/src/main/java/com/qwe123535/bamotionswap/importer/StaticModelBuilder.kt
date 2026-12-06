package com.qwe123535.bamotionswap.importer

import com.qwe123535.bamotionswap.engine.Aabb
import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.MaterialData
import com.qwe123535.bamotionswap.engine.MeshData
import com.qwe123535.bamotionswap.engine.MeshRole
import com.qwe123535.bamotionswap.engine.Mat4
import com.qwe123535.bamotionswap.engine.Node
import com.qwe123535.bamotionswap.engine.PrimitiveData
import com.qwe123535.bamotionswap.engine.Scene

/** Turns plain triangle soup (OBJ / STL / PLY) into the runtime model the renderer understands. */
object StaticModelBuilder {

    class MaterialSpec(
        val name: String,
        val color: FloatArray,
        val textureFile: String? = null,
        val doubleSided: Boolean = true,
    )

    class PrimitiveSpec(
        val positions: FloatArray,
        val normals: FloatArray?,
        val uvs: FloatArray?,
        val indices: IntArray,
        val materialIndex: Int,
    )

    fun build(
        name: String,
        primitives: List<PrimitiveSpec>,
        materials: List<MaterialSpec>,
        textureBytes: Map<String, ByteArray>,
    ): LoadedModel {
        val textureFiles = LinkedHashMap<String, Int>()
        val textureImages = ArrayList<ByteArray?>()
        val mimes = ArrayList<String?>()

        val materialData = materials.map { spec ->
            var imageIndex = -1
            val file = spec.textureFile
            if (file != null) {
                val existing = textureFiles[file]
                if (existing != null) {
                    imageIndex = existing
                } else {
                    val bytes = textureBytes[file]
                    if (bytes != null) {
                        textureImages.add(bytes)
                        mimes.add(guessMime(file))
                        imageIndex = textureImages.size - 1
                        textureFiles[file] = imageIndex
                    }
                }
            }
            MaterialData(
                name = spec.name,
                baseColorTexture = imageIndex,
                imageIndex = imageIndex,
                baseColorFactor = spec.color,
                alphaMode = "OPAQUE",
                alphaCutoff = 0.5f,
                doubleSided = spec.doubleSided,
            )
        }

        val primData = primitives.map { spec ->
            PrimitiveData(
                positions = spec.positions,
                normals = spec.normals,
                uvs = spec.uvs,
                joints = null,
                weights = null,
                indices = spec.indices,
                morphPositions = emptyList(),
                materialIndex = spec.materialIndex.coerceIn(0, maxOf(0, materialData.size - 1)),
                vertexCount = spec.positions.size / 3,
            )
        }

        val scene = Scene()
        val root = Node(0, "__root__")
        scene.rootNode = root
        scene.nodes.add(root)
        scene.roots.add(root)

        val meshNode = Node(1, name.substringBeforeLast('.'))
        meshNode.parent = root
        root.children.add(meshNode)
        meshNode.meshIndex = 0
        scene.nodes.add(meshNode)

        for (n in scene.nodes) n.saveRest()
        scene.updateWorldTransforms()

        val bounds = Aabb()
        val tmp = FloatArray(3)
        for (p in primData) {
            for (v in 0 until p.vertexCount) {
                Mat4.transformPoint(tmp, meshNode.world, p.positions[v * 3], p.positions[v * 3 + 1], p.positions[v * 3 + 2])
                bounds.add(tmp[0], tmp[1], tmp[2])
            }
        }

        val mesh = MeshData(
            name = meshNode.name,
            nodeIndex = 1,
            skinIndex = -1,
            primitives = primData,
            role = MeshRole.BODY,
            mouthCode = null,
            materialNames = materialData.map { it.name },
            usedJoints = emptySet(),
        )

        val height = if (bounds.isValid) bounds.sizeY else 1f
        return LoadedModel(
            name = name,
            scene = scene,
            meshes = listOf(mesh),
            materials = materialData,
            skeletons = emptyList(),
            clips = mutableListOf(),
            bounds = bounds,
            height = if (height > 0.001f) height else 1f,
            textureImages = textureImages,
            textureMimeTypes = mimes,
        )
    }

    fun guessMime(file: String): String? = when (file.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        else -> null
    }

    /** Computes flat per-face normals for a non-indexed triangle soup. */
    fun computeNormals(positions: FloatArray, indices: IntArray): FloatArray {
        val normals = FloatArray(positions.size)
        var i = 0
        while (i + 2 < indices.size) {
            val a = indices[i] * 3
            val b = indices[i + 1] * 3
            val c = indices[i + 2] * 3
            val ax = positions[b] - positions[a]
            val ay = positions[b + 1] - positions[a + 1]
            val az = positions[b + 2] - positions[a + 2]
            val bx = positions[c] - positions[a]
            val by = positions[c + 1] - positions[a + 1]
            val bz = positions[c + 2] - positions[a + 2]
            val nx = ay * bz - az * by
            val ny = az * bx - ax * bz
            val nz = ax * by - ay * bx
            for (idx in intArrayOf(a, b, c)) {
                normals[idx] += nx
                normals[idx + 1] += ny
                normals[idx + 2] += nz
            }
            i += 3
        }
        var v = 0
        while (v < normals.size) {
            val len = Math.sqrt((normals[v] * normals[v] + normals[v + 1] * normals[v + 1] + normals[v + 2] * normals[v + 2]).toDouble()).toFloat()
            if (len > 1e-8f) {
                normals[v] /= len
                normals[v + 1] /= len
                normals[v + 2] /= len
            } else {
                normals[v + 1] = 1f
            }
            v += 3
        }
        return normals
    }
}
