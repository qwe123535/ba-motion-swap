package com.qwe123535.bamotionswap.data

import com.qwe123535.bamotionswap.gltf.Json
import com.qwe123535.bamotionswap.gltf.arr
import com.qwe123535.bamotionswap.gltf.int
import com.qwe123535.bamotionswap.gltf.str

class ModelEntry(
    val name: String,
    val base: String,
    val variant: String,
    val file: String,
    val size: Long,
    val sha: String,
    val iconId: Int,
    val iconName: String?,
) {
    val iconAsset: String
        get() = when {
            iconName != null -> "icons/$iconName.webp"
            iconId > 0 -> "icons/$iconId.webp"
            else -> ""
        }

    val isNpc: Boolean
        get() = iconName != null || Regex("\\((Boss|Raid)\\)$|\\bMob$").containsMatchIn(name)

    val displayName: String get() = name
}

class Manifest(
    val repo: String,
    val commit: String,
    val models: List<ModelEntry>,
) {
    val byName: Map<String, ModelEntry> = models.associateBy { it.name }

    companion object {
        fun parse(text: String): Manifest {
            @Suppress("UNCHECKED_CAST")
            val root = Json.parse(text) as? Map<String, Any?> ?: error("models.json is not an object")
            val repo = root.str("repo") ?: "kotonbu/BlueArchiveModels"
            val commit = root.str("commit") ?: "main"
            val models = ArrayList<ModelEntry>()
            root.arr("models")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as? Map<String, Any?> ?: return@forEach
                val iconRaw = o["icon"]
                val iconId = (iconRaw as? Double)?.toInt() ?: 0
                val iconName = iconRaw as? String
                models.add(
                    ModelEntry(
                        name = o.str("name") ?: "",
                        base = o.str("base") ?: "",
                        variant = o.str("variant") ?: "",
                        file = o.str("file") ?: "",
                        size = (o["size"] as? Double)?.toLong() ?: 0L,
                        sha = o.str("sha") ?: "",
                        iconId = iconId,
                        iconName = iconName,
                    )
                )
            }
            return Manifest(repo, commit, models)
        }
    }
}
