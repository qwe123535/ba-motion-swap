package com.qwe123535.bamotionswap.gltf

import java.nio.ByteBuffer
import java.nio.ByteOrder

class GltfAccessor(
    val bufferView: Int,
    val byteOffset: Int,
    val componentType: Int,
    val count: Int,
    val type: String,
    val normalized: Boolean,
) {
    val components: Int = when (type) {
        "SCALAR" -> 1
        "VEC2" -> 2
        "VEC3" -> 3
        "VEC4" -> 4
        "MAT2" -> 4
        "MAT3" -> 9
        "MAT4" -> 16
        else -> 1
    }
    val componentSize: Int = when (componentType) {
        COMP_BYTE, COMP_UNSIGNED_BYTE -> 1
        COMP_SHORT, COMP_UNSIGNED_SHORT -> 2
        COMP_UNSIGNED_INT, COMP_FLOAT -> 4
        else -> 4
    }

    companion object {
        const val COMP_BYTE = 5120
        const val COMP_UNSIGNED_BYTE = 5121
        const val COMP_SHORT = 5122
        const val COMP_UNSIGNED_SHORT = 5123
        const val COMP_UNSIGNED_INT = 5125
        const val COMP_FLOAT = 5126
    }
}

class GltfBufferView(
    val buffer: Int,
    val byteOffset: Int,
    val byteLength: Int,
    val byteStride: Int,
)

class GltfImage(val bufferView: Int, val mimeType: String?, val uri: String?)
class GltfTexture(val source: Int, val sampler: Int)
class GltfMaterial(
    val name: String,
    val baseColorTexture: Int,
    val baseColorFactor: FloatArray,
    val alphaMode: String,
    val alphaCutoff: Float,
    val doubleSided: Boolean,
)

class GltfPrimitive(
    val attributes: Map<String, Int>,
    val indices: Int,
    val material: Int,
    val targets: List<Map<String, Int>>,
    val mode: Int,
)

class GltfMesh(val name: String, val primitives: List<GltfPrimitive>)

class GltfNode(
    val name: String,
    val children: IntArray,
    val matrix: FloatArray?,
    val translation: FloatArray?,
    val rotation: FloatArray?,
    val scale: FloatArray?,
    val mesh: Int,
    val skin: Int,
)

class GltfSkin(val joints: IntArray, val inverseBindMatrices: Int)

class GltfAnimationChannel(val node: Int, val path: String, val sampler: Int)
class GltfAnimationSampler(val input: Int, val output: Int, val interpolation: String)
class GltfAnimation(
    val name: String,
    val channels: List<GltfAnimationChannel>,
    val samplers: List<GltfAnimationSampler>,
)

class GltfDoc(
    val nodes: List<GltfNode>,
    val meshes: List<GltfMesh>,
    val accessors: List<GltfAccessor>,
    val bufferViews: List<GltfBufferView>,
    val materials: List<GltfMaterial>,
    val textures: List<GltfTexture>,
    val images: List<GltfImage>,
    val skins: List<GltfSkin>,
    val animations: List<GltfAnimation>,
    val sceneRoots: IntArray,
    val bin: ByteArray,
    val externalBuffers: Map<Int, ByteArray>,
    val externalImages: Map<String, ByteArray> = emptyMap(),
) {
    private fun bufferBytes(index: Int): ByteArray =
        if (index == 0) bin else externalBuffers[index] ?: ByteArray(0)

    fun viewBytes(viewIndex: Int): ByteArray {
        val v = bufferViews[viewIndex]
        val buf = bufferBytes(v.buffer)
        val end = (v.byteOffset + v.byteLength).coerceAtMost(buf.size)
        val start = v.byteOffset.coerceAtMost(end)
        return buf.copyOfRange(start, end)
    }

    fun imageBytes(imageIndex: Int): ByteArray? {
        if (imageIndex < 0 || imageIndex >= images.size) return null
        val img = images[imageIndex]
        if (img.bufferView >= 0) return viewBytes(img.bufferView)
        val uri = img.uri ?: return null
        if (uri.startsWith("data:")) {
            val comma = uri.indexOf(',')
            if (comma < 0) return null
            return try {
                android.util.Base64.decode(uri.substring(comma + 1), android.util.Base64.DEFAULT)
            } catch (t: Throwable) {
                null
            }
        }
        val name = uri.replace('\\', '/').substringAfterLast('/')
        return externalImages[name] ?: externalImages[uri]
    }

    /** Reads an accessor into floats, de-normalising integer types when [GltfAccessor.normalized]. */
    fun readFloats(accessorIndex: Int): FloatArray {
        val a = accessors[accessorIndex]
        val out = FloatArray(a.count * a.components)
        if (a.bufferView < 0) return out
        val view = bufferViews[a.bufferView]
        val buf = bufferBytes(view.buffer)
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        val stride = if (view.byteStride > 0) view.byteStride else a.components * a.componentSize
        var base = view.byteOffset + a.byteOffset
        for (e in 0 until a.count) {
            var p = base
            for (c in 0 until a.components) {
                out[e * a.components + c] = readComponent(bb, p, a)
                p += a.componentSize
            }
            base += stride
        }
        return out
    }

    fun readInts(accessorIndex: Int): IntArray {
        val a = accessors[accessorIndex]
        val out = IntArray(a.count * a.components)
        if (a.bufferView < 0) return out
        val view = bufferViews[a.bufferView]
        val buf = bufferBytes(view.buffer)
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        val stride = if (view.byteStride > 0) view.byteStride else a.components * a.componentSize
        var base = view.byteOffset + a.byteOffset
        for (e in 0 until a.count) {
            var p = base
            for (c in 0 until a.components) {
                out[e * a.components + c] = when (a.componentType) {
                    GltfAccessor.COMP_BYTE -> bb.get(p).toInt()
                    GltfAccessor.COMP_UNSIGNED_BYTE -> bb.get(p).toInt() and 0xFF
                    GltfAccessor.COMP_SHORT -> bb.getShort(p).toInt()
                    GltfAccessor.COMP_UNSIGNED_SHORT -> bb.getShort(p).toInt() and 0xFFFF
                    GltfAccessor.COMP_UNSIGNED_INT -> bb.getInt(p)
                    else -> bb.getFloat(p).toInt()
                }
                p += a.componentSize
            }
            base += stride
        }
        return out
    }

    private fun readComponent(bb: ByteBuffer, p: Int, a: GltfAccessor): Float = when (a.componentType) {
        GltfAccessor.COMP_FLOAT -> bb.getFloat(p)
        GltfAccessor.COMP_UNSIGNED_BYTE -> {
            val v = (bb.get(p).toInt() and 0xFF).toFloat()
            if (a.normalized) v / 255f else v
        }
        GltfAccessor.COMP_BYTE -> {
            val v = bb.get(p).toFloat()
            if (a.normalized) (v / 127f).coerceIn(-1f, 1f) else v
        }
        GltfAccessor.COMP_UNSIGNED_SHORT -> {
            val v = (bb.getShort(p).toInt() and 0xFFFF).toFloat()
            if (a.normalized) v / 65535f else v
        }
        GltfAccessor.COMP_SHORT -> {
            val v = bb.getShort(p).toFloat()
            if (a.normalized) (v / 32767f).coerceIn(-1f, 1f) else v
        }
        GltfAccessor.COMP_UNSIGNED_INT -> bb.getInt(p).toFloat()
        else -> 0f
    }

    companion object {
        private const val MAGIC = 0x46546C67 // "glTF"
        private const val CHUNK_JSON = 0x4E4F534A
        private const val CHUNK_BIN = 0x004E4942

        /** Parses a binary glTF (.glb) file. */
        fun parseGlb(bytes: ByteArray): GltfDoc {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (bb.int != MAGIC) throw IllegalArgumentException("not a GLB file")
            val version = bb.int
            if (version != 2) throw IllegalArgumentException("unsupported GLB version $version")
            bb.int // total length
            var jsonText: String? = null
            var bin = ByteArray(0)
            while (bb.remaining() >= 8) {
                val chunkLength = bb.int
                val chunkType = bb.int
                if (chunkLength < 0 || chunkLength > bb.remaining()) break
                val chunk = ByteArray(chunkLength)
                bb.get(chunk)
                when (chunkType) {
                    CHUNK_JSON -> jsonText = String(chunk, Charsets.UTF_8)
                    CHUNK_BIN -> bin = chunk
                }
            }
            val text = jsonText ?: throw IllegalArgumentException("GLB has no JSON chunk")
            return parseJson(text, bin, emptyMap())
        }

        /** Parses a .gltf JSON document with its binary buffers already loaded. */
        fun parseJson(
            text: String,
            bin: ByteArray,
            externalBuffers: Map<Int, ByteArray>,
            externalImages: Map<String, ByteArray> = emptyMap(),
        ): GltfDoc {
            @Suppress("UNCHECKED_CAST")
            val root = Json.parse(text) as? Map<String, Any?>
                ?: throw IllegalArgumentException("glTF JSON root is not an object")

            val accessors = ArrayList<GltfAccessor>()
            root.arr("accessors")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                accessors.add(
                    GltfAccessor(
                        bufferView = o.int("bufferView", -1),
                        byteOffset = o.int("byteOffset", 0),
                        componentType = o.int("componentType", GltfAccessor.COMP_FLOAT),
                        count = o.int("count", 0),
                        type = o.str("type") ?: "SCALAR",
                        normalized = o.bool("normalized"),
                    )
                )
            }

            val bufferViews = ArrayList<GltfBufferView>()
            root.arr("bufferViews")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                bufferViews.add(
                    GltfBufferView(
                        buffer = o.int("buffer", 0),
                        byteOffset = o.int("byteOffset", 0),
                        byteLength = o.int("byteLength", 0),
                        byteStride = o.int("byteStride", 0),
                    )
                )
            }

            val images = ArrayList<GltfImage>()
            root.arr("images")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                images.add(GltfImage(o.int("bufferView", -1), o.str("mimeType"), o.str("uri")))
            }

            val textures = ArrayList<GltfTexture>()
            root.arr("textures")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                textures.add(GltfTexture(o.int("source", -1), o.int("sampler", -1)))
            }

            val materials = ArrayList<GltfMaterial>()
            root.arr("materials")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                val pbr = o.obj("pbrMetallicRoughness")
                val bct = pbr?.obj("baseColorTexture")?.int("index", -1) ?: -1
                val factor = pbr?.floats("baseColorFactor") ?: floatArrayOf(1f, 1f, 1f, 1f)
                materials.add(
                    GltfMaterial(
                        name = o.str("name") ?: "",
                        baseColorTexture = bct,
                        baseColorFactor = factor,
                        alphaMode = o.str("alphaMode") ?: "OPAQUE",
                        alphaCutoff = o.float("alphaCutoff", 0.5f),
                        doubleSided = o.bool("doubleSided"),
                    )
                )
            }

            val meshes = ArrayList<GltfMesh>()
            root.arr("meshes")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                val prims = ArrayList<GltfPrimitive>()
                o.arr("primitives")?.forEach { pItem ->
                    @Suppress("UNCHECKED_CAST")
                    val p = pItem as Map<String, Any?>
                    val attrs = HashMap<String, Int>()
                    p.obj("attributes")?.forEach { (k, v) ->
                        if (v is Double) attrs[k] = v.toInt()
                    }
                    val targets = ArrayList<Map<String, Int>>()
                    p.arr("targets")?.forEach { tItem ->
                        @Suppress("UNCHECKED_CAST")
                        val t = tItem as Map<String, Any?>
                        val tm = HashMap<String, Int>()
                        t.forEach { (k, v) -> if (v is Double) tm[k] = v.toInt() }
                        targets.add(tm)
                    }
                    prims.add(
                        GltfPrimitive(
                            attributes = attrs,
                            indices = p.int("indices", -1),
                            material = p.int("material", -1),
                            targets = targets,
                            mode = p.int("mode", 4),
                        )
                    )
                }
                meshes.add(GltfMesh(o.str("name") ?: "", prims))
            }

            val nodes = ArrayList<GltfNode>()
            root.arr("nodes")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                nodes.add(
                    GltfNode(
                        name = o.str("name") ?: "",
                        children = o.ints("children") ?: IntArray(0),
                        matrix = o.floats("matrix"),
                        translation = o.floats("translation"),
                        rotation = o.floats("rotation"),
                        scale = o.floats("scale"),
                        mesh = o.int("mesh", -1),
                        skin = o.int("skin", -1),
                    )
                )
            }

            val skins = ArrayList<GltfSkin>()
            root.arr("skins")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                skins.add(GltfSkin(o.ints("joints") ?: IntArray(0), o.int("inverseBindMatrices", -1)))
            }

            val animations = ArrayList<GltfAnimation>()
            root.arr("animations")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as Map<String, Any?>
                val channels = ArrayList<GltfAnimationChannel>()
                o.arr("channels")?.forEach { cItem ->
                    @Suppress("UNCHECKED_CAST")
                    val c = cItem as Map<String, Any?>
                    val target = c.obj("target")
                    channels.add(
                        GltfAnimationChannel(
                            node = target?.int("node", -1) ?: -1,
                            path = target?.str("path") ?: "",
                            sampler = c.int("sampler", -1),
                        )
                    )
                }
                val samplers = ArrayList<GltfAnimationSampler>()
                o.arr("samplers")?.forEach { sItem ->
                    @Suppress("UNCHECKED_CAST")
                    val s = sItem as Map<String, Any?>
                    samplers.add(
                        GltfAnimationSampler(
                            input = s.int("input", -1),
                            output = s.int("output", -1),
                            interpolation = s.str("interpolation") ?: "LINEAR",
                        )
                    )
                }
                animations.add(GltfAnimation(o.str("name") ?: "", channels, samplers))
            }

            val sceneRoots: IntArray = run {
                val scenes = root.arr("scenes")
                val sceneIndex = root.int("scene", 0)
                val scene = scenes?.getOrNull(sceneIndex)
                @Suppress("UNCHECKED_CAST")
                val sceneMap = scene as? Map<String, Any?>
                sceneMap?.ints("nodes") ?: IntArray(0)
            }

            return GltfDoc(
                nodes = nodes,
                meshes = meshes,
                accessors = accessors,
                bufferViews = bufferViews,
                materials = materials,
                textures = textures,
                images = images,
                skins = skins,
                animations = animations,
                sceneRoots = sceneRoots,
                bin = bin,
                externalBuffers = externalBuffers,
                externalImages = externalImages,
            )
        }
    }
}
