package com.qwe123535.bamotionswap.importer

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** STL: binary or ASCII, triangle soup with no materials. */
object StlImporter {

    fun parse(bytes: ByteArray): List<StaticModelBuilder.PrimitiveSpec> {
        val binary = isBinary(bytes)
        return if (binary) parseBinary(bytes) else parseAscii(bytes)
    }

    private fun isBinary(bytes: ByteArray): Boolean {
        if (bytes.size < 84) return false
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(80)
        val count = bb.int
        if (count <= 0) return false
        return 84L + count.toLong() * 50L == bytes.size.toLong()
    }

    private fun parseBinary(bytes: ByteArray): List<StaticModelBuilder.PrimitiveSpec> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(80)
        val count = bb.int
        val positions = FloatArray(count * 9)
        val normals = FloatArray(count * 9)
        val indices = IntArray(count * 3)
        var p = 0
        for (t in 0 until count) {
            val nx = bb.float
            val ny = bb.float
            val nz = bb.float
            for (k in 0 until 3) {
                positions[p] = bb.float
                positions[p + 1] = bb.float
                positions[p + 2] = bb.float
                normals[p] = nx
                normals[p + 1] = ny
                normals[p + 2] = nz
                indices[t * 3 + k] = t * 3 + k
                p += 3
            }
            bb.short // attribute byte count
        }
        return listOf(StaticModelBuilder.PrimitiveSpec(positions, normals, null, indices, 0))
    }

    private fun parseAscii(bytes: ByteArray): List<StaticModelBuilder.PrimitiveSpec> {
        val text = String(bytes, Charsets.UTF_8)
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Int>()
        var currentNormal = floatArrayOf(0f, 1f, 0f)
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("facet normal")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 5) {
                    currentNormal = floatArrayOf(
                        parts[2].toFloatOrNull() ?: 0f,
                        parts[3].toFloatOrNull() ?: 0f,
                        parts[4].toFloatOrNull() ?: 0f,
                    )
                }
            } else if (line.startsWith("vertex")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    positions.add(parts[1].toFloatOrNull() ?: 0f)
                    positions.add(parts[2].toFloatOrNull() ?: 0f)
                    positions.add(parts[3].toFloatOrNull() ?: 0f)
                    normals.add(currentNormal[0])
                    normals.add(currentNormal[1])
                    normals.add(currentNormal[2])
                    indices.add(positions.size / 3 - 1)
                }
            }
        }
        if (positions.isEmpty()) return emptyList()
        return listOf(
            StaticModelBuilder.PrimitiveSpec(
                positions.toFloatArray(),
                normals.toFloatArray(),
                null,
                indices.toIntArray(),
                0,
            )
        )
    }
}
