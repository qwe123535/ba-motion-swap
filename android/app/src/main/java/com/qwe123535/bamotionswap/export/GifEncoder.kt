package com.qwe123535.bamotionswap.export

import android.graphics.Bitmap
import java.io.OutputStream

/**
 * Minimal GIF89a writer with per-frame local palettes (median cut) and LZW compression.
 * Transparency is 1-bit, matching what the web viewer's GIF export does.
 */
class GifEncoder(private val width: Int, private val height: Int, private val loop: Boolean = true) {

    private val out = java.io.ByteArrayOutputStream()
    private var frameCount = 0
    private var started = false

    fun addFrame(bitmap: Bitmap, delayMs: Int, transparent: Boolean) {
        if (!started) {
            writeHeader()
            started = true
        }
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val quant = Quantizer.quantize(pixels, if (transparent) 255 else 256)
        val palette = quant.palette
        val indexed = quant.indices

        // Graphic control extension
        out.write(0x21); out.write(0xF9); out.write(0x04)
        val transparencyFlag = if (transparent) 1 else 0
        out.write((0 shl 2) or transparencyFlag) // disposal = keep, transparency flag
        writeShort(delayMs / 10)
        out.write(if (transparent) quant.transparentIndex else 0)
        out.write(0)

        // Image descriptor with local colour table
        out.write(0x2C)
        writeShort(0); writeShort(0)
        writeShort(width); writeShort(height)
        val tableBits = paletteBits(palette.size)
        out.write(0x80 or (tableBits - 1))
        for (i in 0 until (1 shl tableBits)) {
            val c = if (i < palette.size) palette[i] else 0
            out.write((c shr 16) and 0xFF)
            out.write((c shr 8) and 0xFF)
            out.write(c and 0xFF)
        }
        LzwEncoder.write(out, indexed, maxOf(2, tableBits), width, height)
        frameCount++
    }

    fun finish(target: OutputStream) {
        if (started) out.write(0x3B) // trailer
        target.write(out.toByteArray())
        target.flush()
    }

    private fun writeHeader() {
        "GIF89a".forEach { out.write(it.code) }
        writeShort(width)
        writeShort(height)
        out.write(0x70) // no global colour table, 8-bit colour resolution
        out.write(0)
        out.write(0)
        if (loop) {
            out.write(0x21); out.write(0xFF); out.write(0x0B)
            "NETSCAPE2.0".forEach { out.write(it.code) }
            out.write(0x03); out.write(0x01)
            writeShort(0) // loop forever
            out.write(0)
        }
    }

    private fun writeShort(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    private fun paletteBits(size: Int): Int {
        var bits = 1
        while ((1 shl bits) < size) bits++
        return bits.coerceIn(1, 8)
    }
}

class QuantResult(val palette: IntArray, val indices: ByteArray, val transparentIndex: Int)

/** Median-cut colour quantiser. */
object Quantizer {

    fun quantize(pixels: IntArray, maxColors: Int): QuantResult {
        var transparentCount = 0
        val opaque = ArrayList<Int>(pixels.size)
        for (p in pixels) {
            if ((p ushr 24) < 128) transparentCount++ else opaque.add(p and 0xFFFFFF)
        }
        val limit = if (transparentCount > 0) maxColors - 1 else maxColors
        val palette = medianCut(opaque, limit.coerceAtLeast(2))
        val transparentIndex = if (transparentCount > 0) palette.size else 0

        val allPalette = IntArray(palette.size + if (transparentCount > 0) 1 else 0)
        System.arraycopy(palette, 0, allPalette, 0, palette.size)
        if (transparentCount > 0) allPalette[palette.size] = 0

        // nearest colour lookup with a small cache
        val cache = HashMap<Int, Byte>(4096)
        val indices = ByteArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            if ((p ushr 24) < 128 && transparentCount > 0) {
                indices[i] = transparentIndex.toByte()
                continue
            }
            val rgb = p and 0xFFFFFF
            val cached = cache[rgb]
            if (cached != null) {
                indices[i] = cached
                continue
            }
            var best = 0
            var bestDist = Int.MAX_VALUE
            for (k in palette.indices) {
                val c = palette[k]
                val dr = ((c shr 16) and 0xFF) - ((rgb shr 16) and 0xFF)
                val dg = ((c shr 8) and 0xFF) - ((rgb shr 8) and 0xFF)
                val db = (c and 0xFF) - (rgb and 0xFF)
                val d = dr * dr + dg * dg + db * db
                if (d < bestDist) { bestDist = d; best = k }
            }
            indices[i] = best.toByte()
            if (cache.size < 4096) cache[rgb] = best.toByte()
        }
        return QuantResult(allPalette, indices, transparentIndex)
    }

    private fun medianCut(colors: List<Int>, maxColors: Int): IntArray {
        if (colors.isEmpty()) return intArrayOf(0)
        val boxes = ArrayList<ArrayList<Int>>()
        boxes.add(ArrayList(colors))
        while (boxes.size < maxColors) {
            var target = -1
            var targetRange = -1
            for (i in boxes.indices) {
                val b = boxes[i]
                if (b.size < 2) continue
                val r = range(b)
                if (r > targetRange) { targetRange = r; target = i }
            }
            if (target < 0) break
            val box = boxes[target]
            val channel = widestChannel(box)
            box.sortBy { (it shr channel) and 0xFF }
            val mid = box.size / 2
            val left = ArrayList(box.subList(0, mid))
            val right = ArrayList(box.subList(mid, box.size))
            boxes[target] = left
            boxes.add(right)
        }
        val palette = IntArray(boxes.size)
        for (i in boxes.indices) {
            var r = 0L; var g = 0L; var b = 0L
            for (c in boxes[i]) {
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
            }
            val n = boxes[i].size.coerceAtLeast(1)
            palette[i] = ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
        return palette
    }

    private fun range(box: List<Int>): Int {
        var rMin = 255; var rMax = 0; var gMin = 255; var gMax = 0; var bMin = 255; var bMax = 0
        for (c in box) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (r < rMin) rMin = r; if (r > rMax) rMax = r
            if (g < gMin) gMin = g; if (g > gMax) gMax = g
            if (b < bMin) bMin = b; if (b > bMax) bMax = b
        }
        return maxOf(rMax - rMin, gMax - gMin, bMax - bMin)
    }

    private fun widestChannel(box: List<Int>): Int {
        var rMin = 255; var rMax = 0; var gMin = 255; var gMax = 0; var bMin = 255; var bMax = 0
        for (c in box) {
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (r < rMin) rMin = r; if (r > rMax) rMax = r
            if (g < gMin) gMin = g; if (g > gMax) gMax = g
            if (b < bMin) bMin = b; if (b > bMax) bMax = b
        }
        val dr = rMax - rMin
        val dg = gMax - gMin
        val db = bMax - bMin
        return when {
            dr >= dg && dr >= db -> 16
            dg >= db -> 8
            else -> 0
        }
    }
}

/** GIF LZW encoder. */
object LzwEncoder {
    fun write(out: OutputStream, indices: ByteArray, colorBits: Int, width: Int, height: Int) {
        val minCodeSize = colorBits.coerceIn(2, 8)
        out.write(minCodeSize)
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = endCode + 1
        var dict = HashMap<Int, Int>()

        val bitBuffer = BitWriter(out)
        bitBuffer.write(clearCode, codeSize)
        var prefix = indices[0].toInt() and 0xFF

        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val existing = dict[key]
            if (existing != null) {
                prefix = existing
            } else {
                bitBuffer.write(prefix, codeSize)
                dict[key] = nextCode
                nextCode++
                if (nextCode > (1 shl codeSize) && codeSize < 12) {
                    codeSize++
                }
                if (nextCode >= 4096) {
                    bitBuffer.write(clearCode, codeSize)
                    dict = HashMap()
                    codeSize = minCodeSize + 1
                    nextCode = endCode + 1
                }
                prefix = k
            }
        }
        bitBuffer.write(prefix, codeSize)
        bitBuffer.write(endCode, codeSize)
        bitBuffer.flush()

        // data is written as sub-blocks of at most 255 bytes
        val data = bitBuffer.bytes.toByteArray()
        var offset = 0
        while (offset < data.size) {
            val n = minOf(255, data.size - offset)
            out.write(n)
            out.write(data, offset, n)
            offset += n
        }
        out.write(0)
    }

    private class BitWriter(val out: OutputStream) {
        val bytes = java.io.ByteArrayOutputStream()
        private var current = 0
        private var bitCount = 0

        fun write(code: Int, size: Int) {
            current = current or (code shl bitCount)
            bitCount += size
            while (bitCount >= 8) {
                bytes.write(current and 0xFF)
                current = current ushr 8
                bitCount -= 8
            }
        }

        fun flush() {
            if (bitCount > 0) {
                bytes.write(current and 0xFF)
                current = 0
                bitCount = 0
            }
        }
    }
}
