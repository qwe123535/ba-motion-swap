package com.qwe123535.bamotionswap.interaction

import com.qwe123535.bamotionswap.gltf.Json
import com.qwe123535.bamotionswap.gltf.arr
import com.qwe123535.bamotionswap.gltf.bool
import com.qwe123535.bamotionswap.gltf.float
import com.qwe123535.bamotionswap.gltf.floats
import com.qwe123535.bamotionswap.gltf.int
import com.qwe123535.bamotionswap.gltf.str

/** One clip segment of a participant's timeline (times in seconds). */
class Segment(
    val clip: String,
    val start: Float,
    val duration: Float,
    val clipIn: Float,
    val timeScale: Float,
) {
    val end: Float get() = start + duration
}

class FurnitureDef(
    val id: String,
    val glb: String,
    val rootNode: String,
    val animations: List<String>,
)

class StudentMotionDef(
    val code: String,
    val studentGlb: String,
    val motionGlb: String,
    val clips: List<String>,
)

class FurnitureTrack(
    val rootNode: String,
    val trackName: String,
    val segments: List<Segment>,
)

class StudentSlot(
    val trackName: String,
    val studentCode: String,
    val studentGlb: String,
    val motionGlb: String,
    val anchorPosition: FloatArray,
    val anchorRotation: FloatArray,
    val anchorScale: FloatArray,
    val segments: List<Segment>,
)

class Interaction(
    val id: String,
    val furnitureId: String,
    val furnitureGlb: String,
    val groupTrack: String,
    val duration: Float,
    val loop: Boolean,
    val multiStudent: Boolean,
    val furnitureTracks: List<FurnitureTrack>,
    val studentSlots: List<StudentSlot>,
) {
    val participantCount: Int get() = studentSlots.size

    fun displayName(furnitureNames: Map<String, String>): String {
        val base = furnitureNames[furnitureId] ?: furnitureId
        return if (studentSlots.isEmpty()) base else "$base · ${studentSlots.size} 人"
    }
}

class VictorySlot(
    val model: String,
    val file: String,
    val position: Int,
    val startClip: String,
    val endClip: String,
    val startDuration: Float,
    val endDuration: Float,
)

class VictoryGroup(
    val id: String,
    val slots: List<VictorySlot>,
    val layout: String,
)

/** Parsed cafe interaction database (furniture timelines, participant motions, 249 interactions). */
class CafeData(
    val furniture: Map<String, FurnitureDef>,
    val studentMotions: Map<String, StudentMotionDef>,
    val interactions: List<Interaction>,
) {
    companion object {
        fun parse(text: String): CafeData {
            @Suppress("UNCHECKED_CAST")
            val root = Json.parse(text) as? Map<String, Any?> ?: error("cafe data is not an object")

            val furniture = LinkedHashMap<String, FurnitureDef>()
            @Suppress("UNCHECKED_CAST")
            (root["furniture"] as? Map<String, Any?>)?.forEach { (id, value) ->
                val o = value as? Map<String, Any?> ?: return@forEach
                furniture[id] = FurnitureDef(
                    id = id,
                    glb = o.str("glb") ?: "",
                    rootNode = o.str("rootNode") ?: "",
                    animations = o.arr("animations")?.mapNotNull { it as? String } ?: emptyList(),
                )
            }

            val motions = LinkedHashMap<String, StudentMotionDef>()
            @Suppress("UNCHECKED_CAST")
            (root["studentMotions"] as? Map<String, Any?>)?.forEach { (code, value) ->
                val o = value as? Map<String, Any?> ?: return@forEach
                motions[code] = StudentMotionDef(
                    code = code,
                    studentGlb = o.str("studentGlb") ?: "",
                    motionGlb = o.str("motionGlb") ?: "",
                    clips = o.arr("clips")?.mapNotNull { it as? String } ?: emptyList(),
                )
            }

            val interactions = ArrayList<Interaction>()
            root.arr("interactions")?.forEach { item ->
                @Suppress("UNCHECKED_CAST")
                val o = item as? Map<String, Any?> ?: return@forEach
                val furnitureTracks = ArrayList<FurnitureTrack>()
                o.arr("furnitureTracks")?.forEach { tItem ->
                    @Suppress("UNCHECKED_CAST")
                    val t = tItem as? Map<String, Any?> ?: return@forEach
                    furnitureTracks.add(
                        FurnitureTrack(
                            rootNode = t.str("rootNode") ?: "",
                            trackName = t.str("trackName") ?: "",
                            segments = parseSegments(t.arr("segments")),
                        )
                    )
                }
                val slots = ArrayList<StudentSlot>()
                o.arr("studentSlots")?.forEach { sItem ->
                    @Suppress("UNCHECKED_CAST")
                    val s = sItem as? Map<String, Any?> ?: return@forEach
                    @Suppress("UNCHECKED_CAST")
                    val anchor = s["anchor"] as? Map<String, Any?>
                    slots.add(
                        StudentSlot(
                            trackName = s.str("trackName") ?: "",
                            studentCode = s.str("studentCode") ?: "",
                            studentGlb = s.str("studentGlb") ?: "",
                            motionGlb = s.str("motionGlb") ?: "",
                            anchorPosition = anchor?.floats("position") ?: floatArrayOf(0f, 0f, 0f),
                            anchorRotation = anchor?.floats("quaternion") ?: floatArrayOf(0f, 0f, 0f, 1f),
                            anchorScale = anchor?.floats("scale") ?: floatArrayOf(1f, 1f, 1f),
                            segments = parseSegments(s.arr("segments")),
                        )
                    )
                }
                interactions.add(
                    Interaction(
                        id = o.str("id") ?: "",
                        furnitureId = o.str("furnitureId") ?: "",
                        furnitureGlb = o.str("furnitureGlb") ?: "",
                        groupTrack = o.str("groupTrack") ?: "",
                        duration = o.float("duration", 0f),
                        loop = o.bool("loop", true),
                        multiStudent = o.bool("multiStudent"),
                        furnitureTracks = furnitureTracks,
                        studentSlots = slots,
                    )
                )
            }

            return CafeData(furniture, motions, interactions)
        }

        private fun parseSegments(list: List<Any?>?): List<Segment> {
            if (list == null) return emptyList()
            val out = ArrayList<Segment>()
            for (item in list) {
                @Suppress("UNCHECKED_CAST")
                val s = item as? Map<String, Any?> ?: continue
                out.add(
                    Segment(
                        clip = s.str("clip") ?: "",
                        start = s.float("start", 0f),
                        duration = s.float("duration", 0f),
                        clipIn = s.float("clipIn", 0f),
                        timeScale = s.float("timeScale", 1f),
                    )
                )
            }
            return out
        }
    }
}

object VictoryData {
    fun parse(text: String): List<VictoryGroup> {
        val root = Json.parse(text) ?: return emptyList()
        val list: List<Any?> = when (root) {
            is List<*> -> root
            is Map<*, *> -> root.values.toList()
            else -> return emptyList()
        }
        val groups = ArrayList<VictoryGroup>()
        for (item in list) {
            @Suppress("UNCHECKED_CAST")
            val o = item as? Map<String, Any?> ?: continue
            val slots = ArrayList<VictorySlot>()
            o.arr("slots")?.forEach { sItem ->
                @Suppress("UNCHECKED_CAST")
                val s = sItem as? Map<String, Any?> ?: return@forEach
                slots.add(
                    VictorySlot(
                        model = s.str("model") ?: "",
                        file = s.str("file") ?: "",
                        position = s.int("position", 1),
                        startClip = s.str("start") ?: "",
                        endClip = s.str("end") ?: "",
                        startDuration = s.float("startDur", 0f),
                        endDuration = s.float("endDur", 0f),
                    )
                )
            }
            groups.add(VictoryGroup(o.str("id") ?: "", slots, o.str("layout") ?: "stage"))
        }
        return groups
    }
}
