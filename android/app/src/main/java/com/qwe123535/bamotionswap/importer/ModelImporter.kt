package com.qwe123535.bamotionswap.importer

import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.ModelLoader
import com.qwe123535.bamotionswap.gltf.GltfDoc
import com.qwe123535.bamotionswap.gltf.Json
import com.qwe123535.bamotionswap.gltf.arr
import com.qwe123535.bamotionswap.gltf.str

class UnsupportedFormatException(val extension: String) :
    IllegalArgumentException("不支持的模型格式：.${extension.ifEmpty { "未知" }}")

/**
 * One entry point for every format the app can open:
 * GLB, glTF (embedded or with side-car .bin/textures), OBJ (+MTL), STL and PLY.
 */
object ModelImporter {

    val SUPPORTED_EXTENSIONS = listOf("glb", "gltf", "obj", "stl", "ply")

    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun isModelFile(name: String): Boolean = extensionOf(name) in SUPPORTED_EXTENSIONS

    fun isResourceFile(name: String): Boolean = when (extensionOf(name)) {
        "bin", "mtl", "png", "jpg", "jpeg", "webp", "bmp" -> true
        else -> false
    }

    /**
     * @param resources other files the user picked at the same time, keyed by file name,
     * used to resolve .gltf buffers/textures and OBJ materials.
     */
    fun import(name: String, bytes: ByteArray, resources: Map<String, ByteArray> = emptyMap()): LoadedModel {
        return when (extensionOf(name)) {
            "glb" -> ModelLoader.load(name, GltfDoc.parseGlb(bytes))
            "gltf" -> importGltf(name, bytes, resources)
            "obj" -> importObj(name, bytes, resources)
            "stl" -> {
                val prims = StlImporter.parse(bytes)
                if (prims.isEmpty()) throw IllegalStateException("STL 里没有可用的三角形")
                StaticModelBuilder.build(
                    name, prims,
                    listOf(StaticModelBuilder.MaterialSpec("default", floatArrayOf(0.85f, 0.85f, 0.9f, 1f))),
                    emptyMap(),
                )
            }
            "ply" -> {
                val prims = PlyImporter.parse(bytes)
                if (prims.isEmpty()) throw IllegalStateException("PLY 里没有可用的网格")
                StaticModelBuilder.build(
                    name, prims,
                    listOf(StaticModelBuilder.MaterialSpec("default", floatArrayOf(0.85f, 0.85f, 0.9f, 1f))),
                    emptyMap(),
                )
            }
            else -> throw UnsupportedFormatException(extensionOf(name))
        }
    }

    private fun importGltf(name: String, bytes: ByteArray, resources: Map<String, ByteArray>): LoadedModel {
        val text = String(bytes, Charsets.UTF_8)
        @Suppress("UNCHECKED_CAST")
        val root = Json.parse(text) as? Map<String, Any?> ?: error("glTF 文件不是合法的 JSON")

        val externalBuffers = HashMap<Int, ByteArray>()
        root.arr("buffers")?.forEachIndexed { index, item ->
            @Suppress("UNCHECKED_CAST")
            val o = item as? Map<String, Any?> ?: return@forEachIndexed
            val uri = o.str("uri") ?: return@forEachIndexed
            if (uri.startsWith("data:")) {
                val comma = uri.indexOf(',')
                if (comma > 0) {
                    runCatching {
                        externalBuffers[index] = android.util.Base64.decode(
                            uri.substring(comma + 1), android.util.Base64.DEFAULT
                        )
                    }
                }
            } else {
                val key = uri.replace('\\', '/').substringAfterLast('/')
                resources[key]?.let { externalBuffers[index] = it }
            }
        }

        val externalImages = HashMap<String, ByteArray>()
        for ((key, value) in resources) {
            if (StaticModelBuilder.guessMime(key) != null) externalImages[key] = value
        }

        val doc = GltfDoc.parseJson(text, ByteArray(0), externalBuffers, externalImages)
        return ModelLoader.load(name, doc)
    }

    private fun importObj(name: String, bytes: ByteArray, resources: Map<String, ByteArray>): LoadedModel {
        val text = String(bytes, Charsets.UTF_8)
        val mtlTexts = HashMap<String, String>()
        for ((key, value) in resources) {
            if (key.endsWith(".mtl", ignoreCase = true)) {
                mtlTexts[key] = String(value, Charsets.UTF_8)
            }
        }
        val result = ObjImporter.parse(text, mtlTexts)
        if (result.primitives.isEmpty()) throw IllegalStateException("OBJ 里没有可用的面")
        val textures = HashMap<String, ByteArray>()
        for ((key, value) in resources) {
            if (StaticModelBuilder.guessMime(key) != null) textures[key] = value
        }
        return StaticModelBuilder.build(name, result.primitives, result.materials, textures)
    }
}
