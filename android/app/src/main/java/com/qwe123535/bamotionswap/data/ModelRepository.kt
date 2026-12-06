package com.qwe123535.bamotionswap.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.qwe123535.bamotionswap.Diagnostics
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads model files from the repository named in models.json (kotonbu/BlueArchiveModels at a
 * pinned commit) and keeps them in the app's private storage. Several mirrors are tried in order
 * because raw.githubusercontent.com is frequently unreachable from mainland networks.
 */
class ModelRepository(private val context: Context) {

    companion object {
        const val DEFAULT_CACHE_LIMIT = 3L * 1024 * 1024 * 1024
    }

    /** Shared HTTP client, also used for importing models from links. */
    val httpClient: OkHttpClient get() = client

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val cacheDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    /** English model name -> 简体中文名, from assets/name-zh.json. */
    val chineseNames: Map<String, String> by lazy {
        runCatching {
            val text = context.assets.open("name-zh.json").bufferedReader().use { it.readText() }
            @Suppress("UNCHECKED_CAST")
            val map = com.qwe123535.bamotionswap.gltf.Json.parse(text) as? Map<String, Any?>
            map?.entries?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap() ?: emptyMap()
        }.getOrDefault(emptyMap())
    }

    val manifest: Manifest by lazy {
        val text = context.assets.open("models.json").bufferedReader().use { it.readText() }
        Manifest.parse(text)
    }

    fun cachedFile(entry: ModelEntry): File? {
        val f = File(cacheDir, fileName(entry))
        return if (f.exists() && f.length() > 0) f else null
    }

    fun isCached(entry: ModelEntry): Boolean = cachedFile(entry) != null

    fun cachedSize(): Long = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Keeps the download cache under [limitBytes], deleting the least recently used files first. */
    fun enforceCacheLimit(limitBytes: Long = DEFAULT_CACHE_LIMIT) {
        val files = cacheDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= limitBytes) break
            if (f.name.endsWith(".part")) continue
            val size = f.length()
            if (f.delete()) total -= size
        }
    }

    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    fun deleteCache(entry: ModelEntry) {
        cachedFile(entry)?.delete()
    }

    private fun fileName(entry: ModelEntry): String {
        val safe = entry.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val tail = if (entry.sha.length >= 8) entry.sha.take(8) else entry.file.hashCode().toString()
        return "${safe}_$tail.glb"
    }

    private fun urlCandidates(entry: ModelEntry): List<String> {
        val repo = manifest.repo
        val commit = manifest.commit
        val path = encodePath(entry.file)
        val raw = "https://raw.githubusercontent.com/$repo/$commit/$path"
        return listOf(
            raw,
            "https://cdn.jsdelivr.net/gh/$repo@$commit/$path",
            "https://ghproxy.net/$raw",
            "https://gh-proxy.com/$raw",
            "https://ghfast.top/$raw",
            "https://raw.gitmirror.com/$repo/$commit/$path",
            "https://github.moeyy.xyz/$raw",
            "https://gh.llkk.cc/$raw",
        )
    }

    private fun encodePath(path: String): String =
        path.split("/").joinToString("/") { seg ->
            java.net.URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }

    /** Downloads any file of the models repository by its repository-relative path. */
    suspend fun downloadPath(relPath: String, onProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val dest = File(cacheDir, "repo_" + relPath.replace(Regex("[^A-Za-z0-9._-]"), "_") + "." + (relPath.substringAfterLast('.', "bin")))
        if (dest.exists() && dest.length() > 1024) return@withContext dest
        var lastError: Exception? = null
        for (url in urlCandidatesForPath(relPath)) {
            val tmp = File(cacheDir, dest.name + ".part")
            try {
                Diagnostics.log("net", "try " + url)
                // resume a partial file when the server supports ranges
                val already = if (tmp.exists()) tmp.length() else 0L
                val builder = Request.Builder().url(url).header("User-Agent", "BAMotionSwap")
                if (already > 0) builder.header("Range", "bytes=" + already + "-")
                client.newCall(builder.build()).execute().use { response ->
                    val resumed = response.code == 206
                    if (!response.isSuccessful && !resumed) throw IOException("HTTP " + response.code)
                    val body = response.body ?: throw IOException("empty body")
                    val remaining = body.contentLength()
                    val total = if (resumed) already + remaining else remaining
                    body.byteStream().use { input ->
                        java.io.FileOutputStream(tmp, resumed).use { out ->
                            val buf = ByteArray(64 * 1024)
                            var read = if (resumed) already else 0L
                            var last = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                read += n
                                if (total > 0 && read - last > 256 * 1024) { last = read; onProgress((read.toFloat() / total).coerceIn(0f, 1f)) }
                            }
                        }
                    }
                }
                if (tmp.length() < 1024) throw IOException("truncated")
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
                onProgress(1f)
                return@withContext dest
            } catch (e: Exception) {
                lastError = e
                Diagnostics.log("net", "failed " + url + " -> " + e.message)
                tmp.delete()
            }
        }
        throw IOException("所有下载源均失败: " + (lastError?.message ?: ""), lastError)
    }

    private fun urlCandidatesForPath(path: String): List<String> {
        val repo = manifest.repo
        val commit = manifest.commit
        val p = encodePath(path)
        val raw = "https://raw.githubusercontent.com/$repo/$commit/$p"
        return listOf(
            raw,
            "https://cdn.jsdelivr.net/gh/$repo@$commit/$p",
            "https://ghproxy.net/$raw",
            "https://gh-proxy.com/$raw",
            "https://ghfast.top/$raw",
            "https://raw.gitmirror.com/$repo/$commit/$p",
            "https://github.moeyy.xyz/$raw",
        )
    }

    /** Downloads [entry], reporting 0..1 progress. Returns the cached file. */
    suspend fun download(entry: ModelEntry, onProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        cachedFile(entry)?.let { return@withContext it }
        var lastError: Exception? = null
        for (url in urlCandidates(entry)) {
            val tmp = File(cacheDir, fileName(entry) + ".part")
            try {
                Diagnostics.log("net", "try " + url)
                val request = Request.Builder().url(url).header("User-Agent", "BAMotionSwap").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
                    val body = response.body ?: throw IOException("empty body")
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var read = 0L
                            var lastReport = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                read += n
                                if (total > 0 && read - lastReport > 256 * 1024) {
                                    lastReport = read
                                    onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                if (tmp.length() < 1024) throw IOException("truncated download from $url")
                val dest = File(cacheDir, fileName(entry))
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                onProgress(1f)
                return@withContext dest
            } catch (e: Exception) {
                lastError = e
                Diagnostics.log("net", "failed " + url + " -> " + e.message)
                tmp.delete()
            }
        }
        throw IOException("所有下载源均失败: ${lastError?.message}", lastError)
    }
}
