package com.qwe123535.bamotionswap.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qwe123535.bamotionswap.gltf.Json
import com.qwe123535.bamotionswap.gltf.arr
import com.qwe123535.bamotionswap.gltf.bool
import com.qwe123535.bamotionswap.gltf.str

/** One link inside a group. Nothing is downloaded until the user asks for it. */
class LinkEntry(val url: String) {
    var selected by mutableStateOf(true)
    /** 未下载 / 下载中 / 已完成 / 失败 */
    var state by mutableStateOf("未下载")
    var importedName by mutableStateOf<String?>(null)

    val displayName: String
        get() = url.substringAfterLast('/').substringBefore('?').ifEmpty { url }
}

/** A named group of links, e.g. "模组 A" with several model files. */
class LinkGroup(
    val id: String,
    var name: String,
    val links: MutableList<LinkEntry>,
    var asMotion: Boolean = false,
)

/** Persists link groups as JSON in SharedPreferences. */
class LinkGroupStore(private val context: Context) {
    private val sp = context.getSharedPreferences("ba-link-groups", Context.MODE_PRIVATE)

    fun load(): List<LinkGroup> {
        val text = sp.getString("groups", null) ?: return emptyList()
        val root = runCatching { Json.parse(text) }.getOrNull() ?: return emptyList()
        val list = (root as? List<*>) ?: return emptyList()
        val groups = ArrayList<LinkGroup>()
        for (item in list) {
            @Suppress("UNCHECKED_CAST")
            val o = item as? Map<String, Any?> ?: continue
            val links = ArrayList<LinkEntry>()
            o.arr("links")?.forEach { l ->
                @Suppress("UNCHECKED_CAST")
                val lo = l as? Map<String, Any?> ?: return@forEach
                val url = lo.str("url") ?: return@forEach
                links.add(LinkEntry(url).also { it.selected = lo.bool("selected", true) })
            }
            groups.add(
                LinkGroup(
                    id = o.str("id") ?: System.nanoTime().toString(),
                    name = o.str("name") ?: "分组",
                    links = links,
                    asMotion = o.bool("asMotion"),
                )
            )
        }
        return groups
    }

    fun save(groups: List<LinkGroup>) {
        val arr = ArrayList<Any?>()
        for (g in groups) {
            val links = ArrayList<Any?>()
            for (l in g.links) {
                links.add(mapOf("url" to l.url, "selected" to l.selected))
            }
            arr.add(mapOf("id" to g.id, "name" to g.name, "asMotion" to g.asMotion, "links" to links))
        }
        val text = toJson(arr)
        sp.edit().putString("groups", text).apply()
    }

    private fun toJson(value: Any?): String = when (value) {
        null -> "null"
        is String -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        is Boolean -> value.toString()
        is Number -> value.toString()
        is Map<*, *> -> value.entries.joinToString(",", "{", "}") { (k, v) -> toJson(k.toString()) + ":" + toJson(v) }
        is List<*> -> value.joinToString(",", "[", "]") { toJson(it) }
        else -> "\"" + value.toString() + "\""
    }
}
