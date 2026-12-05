package com.qwe123535.bamotionswap.export

import android.graphics.Bitmap
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/** Minimal APNG writer: 8-bit RGBA frames, deflate compressed, optional looping. */
class ApngEncoder(private val width: Int, private val height: Int, private val loop: Boolean = true) {

    private val out = java.io.ByteArrayOutputStream()
    private var frames = 0
    private var sequence = 0

    fun addFrame(bitmap: Bitmap, delayMs: Int) {
        if (frames == 0) {
            writeSignatureAndHeader()
            writeActl()
        }
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val raw = ByteArray(height * (1 + width * 4))
        var p = 0
        for (y in 0 until height) {
            raw[p++] = 0 // filter: none
            for (x in 0 until width) {
                val c = pixels[y * width + x]
                raw[p++] = ((c shr 16) and 0xFF).toByte()
                raw[p++] = ((c shr 8) and 0xFF).toByte()
                raw[p++] = (c and 0xFF).toByte()
                raw[p++] = ((c ushr 24) and 0xFF).toByte()
            }
        }
        val compressed = deflate(raw)
        val fc = fctlChunk(delayMs, if (frames == 0) 0 else sequence)
        sequence++
        if (frames == 0) {
            out.write(fc)
            writeChunk("IDAT", compressed)
        } else {
            out.write(fc)
            writeChunk("fdAT", sequenceBytes(sequence - 1) + compressed)
        }
        frames++
    }

    fun finish(target: OutputStream) {
        writeChunk("IEND", ByteArray(0))
        target.write(out.toByteArray())
        target.flush()
    }

    private fun writeSignatureAndHeader() {
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val ihdr = java.io.ByteArrayOutputStream()
        ihdr.write(intBytes(width))
        ihdr.write(intBytes(height))
        ihdr.write(8)      // bit depth
        ihdr.write(6)      // colour type RGBA
        ihdr.write(0)      // compression
        ihdr.write(0)      // filter
        ihdr.write(0)      // interlace
        writeChunk("IHDR", ihdr.toByteArray())
    }

    private fun writeActl() {
        val b = java.io.ByteArrayOutputStream()
        b.write(intBytes(0)) // num_frames unknown up front
        b.write(intBytes(if (loop) 0 else 1))
        writeChunk("acTL", b.toByteArray())
    }

    private fun fctlChunk(delayMs: Int, seq: Int): ByteArray {
        val b = java.io.ByteArrayOutputStream()
        b.write(intBytes(seq))
        b.write(intBytes(width))
        b.write(intBytes(height))
        b.write(intBytes(0))
        b.write(intBytes(0))
        b.write(shortBytes(maxOf(1, delayMs * 1000 / 1000))) // delay_num (ms)
        b.write(shortBytes(1000))                            // delay_den
        b.write(0) // dispose op: none
        b.write(0) // blend op: source
        val data = b.toByteArray()
        val chunk = java.io.ByteArrayOutputStream()
        chunk.write(intBytes(data.size))
        chunk.write("fcTL".toByteArray(Charsets.US_ASCII))
        chunk.write(data)
        chunk.write(intBytes(crc("fcTL".toByteArray(Charsets.US_ASCII) + data)))
        return chunk.toByteArray()
    }

    private fun sequenceBytes(seq: Int): ByteArray = intBytes(seq)

    private fun writeChunk(type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        out.write(intBytes(data.size))
        out.write(typeBytes)
        out.write(data)
        out.write(intBytes(crc(typeBytes + data)))
    }

    private fun crc(bytes: ByteArray): Int {
        val c = CRC32()
        c.update(bytes)
        return c.value.toInt()
    }

    private fun intBytes(v: Int): ByteArray = byteArrayOf(
        ((v ushr 24) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte(),
    )

    private fun shortBytes(v: Int): ByteArray = byteArrayOf(
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte(),
    )

    private fun deflate(raw: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_SPEED)
        deflater.setInput(raw)
        deflater.finish()
        val buffer = ByteArray(raw.size / 2 + 1024)
        val result = java.io.ByteArrayOutputStream()
        while (!deflater.finished()) {
            val n = deflater.deflate(buffer)
            result.write(buffer, 0, n)
        }
        deflater.end()
        return result.toByteArray()
    }
}
