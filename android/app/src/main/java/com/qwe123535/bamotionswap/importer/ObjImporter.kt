package com.qwe123535.bamotionswap.importer

/** Wavefront OBJ (+ optional MTL) importer. Static geometry only. */
object ObjImporter {

    class Result(
        val primitives: List<StaticModelBuilder.PrimitiveSpec>,
        val materials: List<StaticModelBuilder.MaterialSpec>,
    )

    private class Group(val material: String) {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val uvs = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val vertexMap = HashMap<String, Int>()
        var hasNormals = false
        var hasUvs = false
    }

    fun parse(objText: String, mtlTexts: Map<String, String>): Result {
        val srcPositions = ArrayList<FloatArray>()
        val srcUvs = ArrayList<FloatArray>()
        val srcNormals = ArrayList<FloatArray>()

        val groups = LinkedHashMap<String, Group>()
        var current = Group("")
        groups[""] = current

        for (raw in objText.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val space = line.indexOf(' ')
            if (space < 0) continue
            val tag = line.substring(0, space)
            val rest = line.substring(space + 1).trim()
            when (tag) {
                "v" -> {
                    val p = rest.split(Regex("\\s+"))
                    if (p.size >= 3) srcPositions.add(floatArrayOf(p[0].toFloat(), p[1].toFloat(), p[2].toFloat()))
                }
                "vt" -> {
                    val p = rest.split(Regex("\\s+"))
                    if (p.size >= 2) srcUvs.add(floatArrayOf(p[0].toFloat(), p[1].toFloat()))
                }
                "vn" -> {
                    val p = rest.split(Regex("\\s+"))
                    if (p.size >= 3) srcNormals.add(floatArrayOf(p[0].toFloat(), p[1].toFloat(), p[2].toFloat()))
                }
                "usemtl" -> {
                    val name = rest.ifEmpty { "" }
                    current = groups.getOrPut(name) { Group(name) }
                }
                "o", "g" -> {
                    // start a new geometry group but keep the material
                    val name = rest + "#" + groups.size
                    current = groups.getOrPut(name) { Group(current.material) }
                }
                "f" -> {
                    val verts = rest.split(Regex("\\s+"))
                    val face = ArrayList<Int>()
                    for (v in verts) {
                        val parts = v.split('/')
                        val vi = resolveIndex(parts.getOrNull(0), srcPositions.size)
                        if (vi < 0 || vi >= srcPositions.size) continue
                        val ti = resolveIndex(parts.getOrNull(1), srcUvs.size)
                        val ni = resolveIndex(parts.getOrNull(2), srcNormals.size)
                        val key = "$vi/$ti/$ni"
                        var index = current.vertexMap[key]
                        if (index == null) {
                            index = current.positions.size / 3
                            current.vertexMap[key] = index
                            val p = srcPositions[vi]
                            current.positions.add(p[0]); current.positions.add(p[1]); current.positions.add(p[2])
                            if (ti in srcUvs.indices) {
                                val t = srcUvs[ti]
                                current.uvs.add(t[0]); current.uvs.add(t[1])
                                current.hasUvs = true
                            } else {
                                current.uvs.add(0f); current.uvs.add(0f)
                            }
                            if (ni in srcNormals.indices) {
                                val n = srcNormals[ni]
                                current.normals.add(n[0]); current.normals.add(n[1]); current.normals.add(n[2])
                                current.hasNormals = true
                            } else {
                                current.normals.add(0f); current.normals.add(0f); current.normals.add(0f)
                            }
                        }
                        face.add(index)
                    }
                    for (i in 1 until face.size - 1) {
                        current.indices.add(face[0])
                        current.indices.add(face[i])
                        current.indices.add(face[i + 1])
                    }
                }
            }
        }

        val materialNames = ArrayList<String>()
        val materialSpecs = ArrayList<StaticModelBuilder.MaterialSpec>()
        val mtlByName = HashMap<String, StaticModelBuilder.MaterialSpec>()
        for ((file, text) in mtlTexts) {
            parseMtl(text, mtlByName)
        }

        val primitives = ArrayList<StaticModelBuilder.PrimitiveSpec>()
        for ((name, g) in groups) {
            if (g.indices.isEmpty()) continue
            val materialName = g.material
            var matIndex = materialNames.indexOf(materialName)
            if (matIndex < 0) {
                materialNames.add(materialName)
                materialSpecs.add(
                    mtlByName[materialName] ?: StaticModelBuilder.MaterialSpec(
                        name = materialName.ifEmpty { "default" },
                        color = floatArrayOf(0.85f, 0.85f, 0.9f, 1f),
                    )
                )
                matIndex = materialSpecs.size - 1
            }
            val positions = g.positions.toFloatArray()
            val indices = g.indices.toIntArray()
            val normals = if (g.hasNormals) g.normals.toFloatArray() else StaticModelBuilder.computeNormals(positions, indices)
            primitives.add(
                StaticModelBuilder.PrimitiveSpec(
                    positions = positions,
                    normals = normals,
                    uvs = if (g.hasUvs) g.uvs.toFloatArray() else null,
                    indices = indices,
                    materialIndex = matIndex,
                )
            )
        }
        if (materialSpecs.isEmpty()) {
            materialSpecs.add(StaticModelBuilder.MaterialSpec("default", floatArrayOf(0.85f, 0.85f, 0.9f, 1f)))
        }
        return Result(primitives, materialSpecs)
    }

    private fun parseMtl(text: String, out: MutableMap<String, StaticModelBuilder.MaterialSpec>) {
        var name: String? = null
        var color = floatArrayOf(0.85f, 0.85f, 0.9f, 1f)
        var texture: String? = null
        fun flush() {
            val n = name ?: return
            out[n] = StaticModelBuilder.MaterialSpec(n, color, texture)
        }
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val space = line.indexOf(' ')
            if (space < 0) continue
            val tag = line.substring(0, space)
            val rest = line.substring(space + 1).trim()
            when (tag) {
                "newmtl" -> {
                    flush()
                    name = rest
                    color = floatArrayOf(0.85f, 0.85f, 0.9f, 1f)
                    texture = null
                }
                "Kd" -> {
                    val p = rest.split(Regex("\\s+"))
                    if (p.size >= 3) {
                        color = floatArrayOf(p[0].toFloat(), p[1].toFloat(), p[2].toFloat(), 1f)
                    }
                }
                "map_Kd" -> {
                    val p = rest.split(Regex("\\s+"))
                    texture = p.lastOrNull()?.replace('\\', '/')?.substringAfterLast('/')
                }
            }
        }
        flush()
    }

    private fun resolveIndex(raw: String?, count: Int): Int {
        if (raw.isNullOrEmpty()) return -1
        val value = raw.toIntOrNull() ?: return -1
        return if (value < 0) count + value else value - 1
    }
}
