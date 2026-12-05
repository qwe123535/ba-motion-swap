package com.qwe123535.bamotionswap.gltf

/**
 * A small, dependency-free JSON parser. Objects become [Map], arrays become [List],
 * numbers become [Double], strings [String], booleans [Boolean] and null [JSON_NULL].
 */
object Json {
    val JSON_NULL: Any = object {}

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val v = p.value()
        return v
    }

    private class Parser(val s: String) {
        var i = 0

        fun skipWs() {
            while (i < s.length) {
                val c = s[i]
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++ else break
            }
        }

        fun value(): Any? {
            skipWs()
            if (i >= s.length) return null
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); JSON_NULL }
                else -> num()
            }
        }

        fun expect(word: String) {
            if (!s.startsWith(word, i)) throw IllegalArgumentException("bad literal at $i")
            i += word.length
        }

        fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++ // {
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                skipWs()
                val k = str()
                skipWs()
                if (s[i] != ':') throw IllegalArgumentException("expected ':' at $i")
                i++
                m[k] = value()
                skipWs()
                if (i >= s.length) break
                if (s[i] == ',') { i++; continue }
                if (s[i] == '}') { i++; break }
                throw IllegalArgumentException("expected ',' or '}' at $i")
            }
            return m
        }

        fun arr(): List<Any?> {
            val l = ArrayList<Any?>()
            i++ // [
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                l.add(value())
                skipWs()
                if (i >= s.length) break
                if (s[i] == ',') { i++; continue }
                if (s[i] == ']') { i++; break }
                throw IllegalArgumentException("expected ',' or ']' at $i")
            }
            return l
        }

        fun str(): String {
            if (s[i] != '"') throw IllegalArgumentException("expected string at $i")
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s[i++]
                        when (e) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = s.substring(i, i + 4)
                                sb.append(hex.toInt(16).toChar())
                                i += 4
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        fun num(): Double {
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            while (i < s.length) {
                val c = s[i]
                if ((c in '0'..'9') || c == '.' || c == 'e' || c == 'E' || c == '-' || c == '+') i++ else break
            }
            return s.substring(start, i).toDouble()
        }
    }

}

// ---- typed accessors ----
@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.obj(key: String): Map<String, Any?>? = this[key] as? Map<String, Any?>

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.arr(key: String): List<Any?>? = this[key] as? List<Any?>

fun Map<String, Any?>.str(key: String): String? = this[key] as? String

fun Map<String, Any?>.int(key: String, def: Int = -1): Int {
    val v = this[key] as? Double ?: return def
    return v.toInt()
}

fun Map<String, Any?>.float(key: String, def: Float = 0f): Float = (this[key] as? Double)?.toFloat() ?: def

fun Map<String, Any?>.bool(key: String, def: Boolean = false): Boolean = this[key] as? Boolean ?: def

fun Map<String, Any?>.floats(key: String): FloatArray? {
    val l = arr(key) ?: return null
    val out = FloatArray(l.size)
    for (k in l.indices) out[k] = (l[k] as? Double)?.toFloat() ?: 0f
    return out
}

fun Map<String, Any?>.ints(key: String): IntArray? {
    val l = arr(key) ?: return null
    val out = IntArray(l.size)
    for (k in l.indices) out[k] = (l[k] as? Double)?.toInt() ?: 0
    return out
}

