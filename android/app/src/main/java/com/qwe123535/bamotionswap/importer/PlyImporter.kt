package com.qwe123535.bamotionswap.importer

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** PLY: ASCII or binary little-endian, vertex + face elements. */
object PlyImporter {

    fun parse(bytes: ByteArray): List<StaticModelBuilder.PrimitiveSpec> {
        val headerEnd = findHeaderEnd(bytes)
        if (headerEnd < 0) return emptyList()
        val header = String(bytes, 0, headerEnd, Charsets.UTF_8)
        val lines = header.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

        var format = "ascii"
        var vertexCount = 0
        var faceCount = 0
        var vertexProps = ArrayList<String>()
        var faceListProp: String? = null
        var inVertex = false
        var inFace = false
        for (line in lines) {
            when {
                line.startsWith("format") -> format = line.split(Regex("\\s+")).getOrNull(1) ?: "ascii"
                line.startsWith("element vertex") -> {
                    inVertex = true; inFace = false
                    vertexCount = line.split(Regex("\\s+")).getOrNull(2)?.toIntOrNull() ?: 0
                }
                line.startsWith("element face") -> {
                    inVertex = false; inFace = true
                    faceCount = line.split(Regex("\\s+")).getOrNull(2)?.toIntOrNull() ?: 0
                }
                line.startsWith("property") -> {
                    val parts = line.split(Regex("\\s+"))
                    if (inVertex && parts.size >= 3) {
                        if (parts[1] != "list") vertexProps.add(parts[2])
                    } else if (inFace && parts.size >= 5 && parts[1] == "list") {
                        faceListProp = parts[4]
                    }
                }
            }
        }
        if (vertexCount == 0) return emptyList()

        val positions = FloatArray(vertexCount * 3)
        val uvs = FloatArray(vertexCount * 2)
        var hasUv = false
        val indices = ArrayList<Int>()

        val ix = indexOf(vertexProps, "x", "y", "z")
        if (format.contains("binary_little_endian") || format.contains("binary_big_endian")) {
            val order = if (format.contains("big_endian")) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
            val bb = ByteBuffer.wrap(bytes).order(order)
            bb.position(headerEnd)
            val sizes = intArrayOf(vertexProps.size)
            val propTypes = ArrayList<String>()
            // second pass to collect property types for the vertex element
            var inVertex2 = false
            for (line in lines) {
                if (line.startsWith("element vertex")) { inVertex2 = true; continue }
                if (line.startsWith("element ")) { inVertex2 = false; continue }
                if (inVertex2 && line.startsWith("property")) {
                    propTypes.add(line.split(Regex("\\s+")).getOrNull(1) ?: "float")
                }
            }
            for (v in 0 until vertexCount) {
                for ((pi, type) in propTypes.withIndex()) {
                    val value = readBinary(bb, type)
                    val name = vertexProps.getOrNull(pi) ?: ""
                    when (name) {
                        "x" -> positions[v * 3] = value
                        "y" -> positions[v * 3 + 1] = value
                        "z" -> positions[v * 3 + 2] = value
                        "s", "u", "texture_u" -> { uvs[v * 2] = value; hasUv = true }
                        "t", "v", "texture_v" -> { uvs[v * 2 + 1] = value; hasUv = true }
                    }
                }
            }
            for (f in 0 until faceCount) {
                val n = bb.get().toInt() and 0xFF
                val idx = IntArray(n) { bb.int }
                triangulate(idx, indices)
            }
        } else {
            var cursor = headerEnd
            val text = String(bytes, cursor, bytes.size - cursor, Charsets.UTF_8)
            val allLines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            var li = 0
            for (v in 0 until vertexCount) {
                val parts = allLines.getOrNull(li++)?.split(Regex("\\s+")) ?: break
                positions[v * 3] = parts.getOrNull(ix[0])?.toFloatOrNull() ?: 0f
                positions[v * 3 + 1] = parts.getOrNull(ix[1])?.toFloatOrNull() ?: 0f
                positions[v * 3 + 2] = parts.getOrNull(ix[2])?.toFloatOrNull() ?: 0f
                val si = vertexProps.indexOf("s").takeIf { it >= 0 } ?: vertexProps.indexOf("u")
                val ti = vertexProps.indexOf("t").takeIf { it >= 0 } ?: vertexProps.indexOf("v")
                if (si >= 0 && ti >= 0) {
                    uvs[v * 2] = parts.getOrNull(si)?.toFloatOrNull() ?: 0f
                    uvs[v * 2 + 1] = parts.getOrNull(ti)?.toFloatOrNull() ?: 0f
                    hasUv = true
                }
            }
            for (f in 0 until faceCount) {
                val parts = allLines.getOrNull(li++)?.split(Regex("\\s+")) ?: break
                val n = parts.getOrNull(0)?.toIntOrNull() ?: break
                val idx = IntArray(n) { parts.getOrNull(it + 1)?.toIntOrNull() ?: 0 }
                triangulate(idx, indices)
            }
        }

        if (positions.isEmpty()) return emptyList()
        val idxArray = indices.toIntArray()
        val normals = StaticModelBuilder.computeNormals(positions, idxArray)
        return listOf(
            StaticModelBuilder.PrimitiveSpec(
                positions,
                normals,
                if (hasUv) uvs else null,
                idxArray,
                0,
            )
        )
    }

    private fun indexOf(props: List<String>, a: String, b: String, c: String): IntArray =
        intArrayOf(props.indexOf(a), props.indexOf(b), props.indexOf(c))

    private fun triangulate(face: IntArray, out: ArrayList<Int>) {
        if (face.size < 3) return
        for (i in 1 until face.size - 1) {
            out.add(face[0]); out.add(face[i]); out.add(face[i + 1])
        }
    }

    private fun readBinary(bb: ByteBuffer, type: String): Float = when (type) {
        "char", "int8" -> bb.get().toFloat()
        "uchar", "uint8" -> (bb.get().toInt() and 0xFF).toFloat()
        "short", "int16" -> bb.short.toFloat()
        "ushort", "uint16" -> (bb.short.toInt() and 0xFFFF).toFloat()
        "int", "int32" -> bb.int.toFloat()
        "uint", "uint32" -> (bb.int.toLong() and 0xFFFFFFFFL).toFloat()
        "float", "float32" -> bb.float
        "double", "float64" -> bb.double.toFloat()
        else -> 0f
    }

    private fun findHeaderEnd(bytes: ByteArray): Int {
        val needle = "end_header".toByteArray(Charsets.US_ASCII)
        for (i in 0..bytes.size - needle.size) {
            var match = true
            for (j in needle.indices) {
                if (bytes[i + j] != needle[j]) { match = false; break }
            }
            if (match) {
                var p = i + needle.size
                while (p < bytes.size && (bytes[p] == '\n'.code.toByte() || bytes[p] == '\r'.code.toByte())) p++
                return p
            }
        }
        return -1
    }
}
