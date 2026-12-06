package com.qwe123535.bamotionswap.ui

import android.app.Application
import com.qwe123535.bamotionswap.Diagnostics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qwe123535.bamotionswap.data.Manifest
import com.qwe123535.bamotionswap.data.ModelEntry
import com.qwe123535.bamotionswap.data.ModelRepository
import com.qwe123535.bamotionswap.data.LinkEntry
import com.qwe123535.bamotionswap.data.LinkGroup
import com.qwe123535.bamotionswap.data.LinkGroupStore
import com.qwe123535.bamotionswap.data.Prefs
import com.qwe123535.bamotionswap.engine.Clip
import com.qwe123535.bamotionswap.engine.LoadedModel
import com.qwe123535.bamotionswap.engine.ModelLoader
import com.qwe123535.bamotionswap.gltf.GltfDoc
import com.qwe123535.bamotionswap.importer.ModelImporter
import com.qwe123535.bamotionswap.interaction.CafeData
import com.qwe123535.bamotionswap.interaction.Interaction
import com.qwe123535.bamotionswap.interaction.Stage
import com.qwe123535.bamotionswap.interaction.StudentSlot
import com.qwe123535.bamotionswap.interaction.VictoryData
import com.qwe123535.bamotionswap.interaction.VictoryGroup
import com.qwe123535.bamotionswap.interaction.VictorySlot
import com.qwe123535.bamotionswap.render.ViewerGlView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A model or animation the user imported from storage or a link. */
class LocalAsset(val name: String, val model: LoadedModel, val isMotion: Boolean)

class ViewerViewModel(app: Application) : AndroidViewModel(app) {

    val repo = ModelRepository(app)
    val prefs = Prefs(app)

    var glView: ViewerGlView? = null

    var manifest by mutableStateOf<Manifest?>(null)
        private set

    var favorites by mutableStateOf(prefs.favorites)
        private set
    var recents by mutableStateOf(prefs.recents)
        private set
    var onlyFavorites by mutableStateOf(false)

    var query by mutableStateOf("")
    var tab by mutableStateOf(0)               // 0 = 模型, 1 = 动作来源
    var onlyDownloaded by mutableStateOf(false)
    var onlyStudents by mutableStateOf(false)
    var onlyNpc by mutableStateOf(false)

    var current by mutableStateOf<ModelEntry?>(null)
        private set
    var motion by mutableStateOf<ModelEntry?>(null)
        private set

    var currentModel by mutableStateOf<LoadedModel?>(null)
        private set
    var motionModel by mutableStateOf<LoadedModel?>(null)
        private set

    private var loadJob: kotlinx.coroutines.Job? = null

    var loading by mutableStateOf(false)
        private set
    var loadingText by mutableStateOf<String?>(null)
        private set
    var progress by mutableStateOf(0f)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var clips by mutableStateOf<List<Clip>>(emptyList())
        private set
    var clipIndex by mutableStateOf(0)
    var playing by mutableStateOf(true)
    var speed by mutableStateOf(prefs.speed)
    var loop by mutableStateOf(prefs.loop)

    var shaderToon by mutableStateOf(prefs.toonShading)
    var outlines by mutableStateOf(prefs.outlines)
    var haloMode by mutableStateOf(prefs.haloMode)
    var headgearMode by mutableStateOf(prefs.headgearMode)
    var propsMode by mutableStateOf(prefs.propsMode)
    var mouthEnabled by mutableStateOf(prefs.mouthEnabled)
    var keepCamera by mutableStateOf(prefs.keepCamera)
    var background by mutableStateOf(prefs.background)
    var motionSwap by mutableStateOf(false)

    var theme by mutableStateOf(prefs.theme)
        private set

    private var furnitureNamesMap: Map<String, String> = emptyMap()

    private val linkStore = LinkGroupStore(app)
    val linkGroups = androidx.compose.runtime.mutableStateListOf<LinkGroup>()
    var downloadingGroup by mutableStateOf<String?>(null)

    val localModels = androidx.compose.runtime.mutableStateListOf<LocalAsset>()
    val localMotions = androidx.compose.runtime.mutableStateListOf<LocalAsset>()

    var cafeData by mutableStateOf<CafeData?>(null)
        private set
    var victoryGroups by mutableStateOf<List<VictoryGroup>>(emptyList())
        private set
    var replacingSlot by mutableStateOf<Int?>(null)

    // ---- manual bone posing ----
    var boneEditTarget by mutableStateOf<String?>(null)
    var boneRotX by mutableStateOf(0f)
    var boneRotY by mutableStateOf(0f)
    var boneRotZ by mutableStateOf(0f)
    private var customClipCount = 0

    val editableBones: List<String>
        get() {
            val model = currentModel ?: return emptyList()
            val joints = model.skeletons.firstOrNull()?.jointNames?.toList() ?: emptyList()
            val body = joints.filter { it.startsWith("Bip001", true) }
            return (body.ifEmpty { joints }).sorted()
        }

    fun selectBone(name: String) {
        boneEditTarget = name
        boneRotX = 0f; boneRotY = 0f; boneRotZ = 0f
        applyBoneRotation()
    }

    fun applyBoneRotation() {
        val name = boneEditTarget ?: return
        val view = glView ?: return
        if (boneRotX == 0f && boneRotY == 0f && boneRotZ == 0f) {
            view.state.boneOverrides = emptyMap()
            return
        }
        val qx = FloatArray(4); val qy = FloatArray(4); val qz = FloatArray(4)
        val qxy = FloatArray(4); val q = FloatArray(4)
        com.qwe123535.bamotionswap.engine.Quat.fromAxisAngle(qx, 1f, 0f, 0f, Math.toRadians(boneRotX.toDouble()).toFloat())
        com.qwe123535.bamotionswap.engine.Quat.fromAxisAngle(qy, 0f, 1f, 0f, Math.toRadians(boneRotY.toDouble()).toFloat())
        com.qwe123535.bamotionswap.engine.Quat.fromAxisAngle(qz, 0f, 0f, 1f, Math.toRadians(boneRotZ.toDouble()).toFloat())
        com.qwe123535.bamotionswap.engine.Quat.multiply(qxy, qy, qx)
        com.qwe123535.bamotionswap.engine.Quat.multiply(q, qz, qxy)
        view.state.boneOverrides = mapOf(name to q)
    }

    fun clearBoneRotation() {
        boneRotX = 0f; boneRotY = 0f; boneRotZ = 0f
        glView?.state?.boneOverrides = emptyMap()
    }

    /** Bakes the manual rotation into a reusable clip and selects it. */
    fun saveBoneAsClip() {
        val name = boneEditTarget ?: return
        val model = currentModel ?: return
        val view = glView ?: return
        val override = view.state.boneOverrides[name] ?: run {
            error = "先旋转骨骼再保存"
            return
        }
        val node = model.scene.nodeByName(name) ?: return
        val value = FloatArray(4)
        com.qwe123535.bamotionswap.engine.Quat.multiply(value, node.restRotation, override)
        com.qwe123535.bamotionswap.engine.Quat.normalize(value, value)
        val track = com.qwe123535.bamotionswap.engine.Track(
            node = node.index,
            path = com.qwe123535.bamotionswap.engine.TrackPath.ROTATION,
            times = floatArrayOf(0f, 1f),
            values = floatArrayOf(value[0], value[1], value[2], value[3], value[0], value[1], value[2], value[3]),
            components = 4,
            interpolation = com.qwe123535.bamotionswap.engine.Interpolation.LINEAR,
        )
        customClipCount++
        val clip = com.qwe123535.bamotionswap.engine.Clip("自定义动作 " + customClipCount, 1f, listOf(track))
        model.clips.add(clip)
        clips = model.clips.toList()
        clipIndex = clips.size - 1
        view.state.player.setClip(clip, scene = model.scene)
        view.state.boneOverrides = emptyMap()
        boneRotX = 0f; boneRotY = 0f; boneRotZ = 0f
        Diagnostics.log("bones", "saved clip " + clip.name + " bone=" + name)
    }

    private var activeInteraction: Interaction? = null
    private var activeFurniture: LoadedModel? = null
    private var activeSlots: List<StudentSlot> = emptyList()
    private var activeMotions: List<LoadedModel> = emptyList()
    private var activeModels: MutableList<LoadedModel> = mutableListOf()

    val stageSlotLabels: List<String>
        get() = activeSlots.map { it.studentCode }

    var stageMode by mutableStateOf(false)
        private set
    var stageTitle by mutableStateOf<String?>(null)
        private set

    var cachedBytes by mutableStateOf(0L)
        private set

    val currentClip: Clip? get() = clips.getOrNull(clipIndex)

    /** Set while a start-up auto-load is in flight; if the app dies, the next start skips it. */
    private val bootGuard = app.getSharedPreferences("ba-boot", android.content.Context.MODE_PRIVATE)

    init {
        linkGroups.addAll(linkStore.load())
        viewModelScope.launch {
            val m = withContext(Dispatchers.IO) { repo.manifest }
            withContext(Dispatchers.IO) {
                runCatching {
                    val cafeText = getApplication<Application>().assets.open("cafe_interactions.json")
                        .bufferedReader().use { it.readText() }
                    cafeData = CafeData.parse(cafeText)
                    runCatching {
                        val namesText = getApplication<Application>().assets.open("furniture-names.json")
                            .bufferedReader().use { it.readText() }
                        @Suppress("UNCHECKED_CAST")
                        val parsed = com.qwe123535.bamotionswap.gltf.Json.parse(namesText) as? Map<String, Any?>
                        if (parsed != null) {
                            furnitureNamesMap = parsed.entries.mapNotNull { (k, value) ->
                                (value as? String)?.let { k to it }
                            }.toMap()
                        }
                    }
                    val victoryText = getApplication<Application>().assets.open("victory-interactions.json")
                        .bufferedReader().use { it.readText() }
                    victoryGroups = VictoryData.parse(victoryText)
                }.onFailure { Diagnostics.log("interactions", Diagnostics.stackTrace(it)) }
            }
            manifest = m
            cachedBytes = withContext(Dispatchers.IO) { repo.cachedSize() }
            val crashedLastTime = bootGuard.getBoolean("loading", false)
            if (crashedLastTime) {
                Diagnostics.log("boot", "previous start crashed while loading; skipping auto-load")
                prefs.lastModel = null
            }
            bootGuard.edit().putBoolean("loading", false).apply()
            val lastName = if (crashedLastTime) null else prefs.lastModel
            val entry = lastName?.let { m.byName[it] } ?: m.models.firstOrNull()
            if (entry != null) selectModel(entry)
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            cachedBytes = withContext(Dispatchers.IO) { repo.cachedSize() }
        }
    }

    fun filteredModels(): List<ModelEntry> {
        val m = manifest ?: return emptyList()
        val q = query.trim().lowercase()
        return m.models.filter { e ->
            if (onlyFavorites && !favorites.contains(e.name)) return@filter false
            if (q.isNotEmpty()) {
                val zh = repo.chineseNames[e.name] ?: ""
                if (!e.name.lowercase().contains(q) && !e.base.lowercase().contains(q) && !zh.contains(q)) return@filter false
            }
            if (onlyDownloaded && !repo.isCached(e)) return@filter false
            if (onlyStudents && e.isNpc) return@filter false
            if (onlyNpc && !e.isNpc) return@filter false
            true
        }
    }

    fun selectModel(entry: ModelEntry) {
        if (current?.name == entry.name && currentModel != null) return
        current = entry
        prefs.lastModel = entry.name
        pushRecent(entry.name)
        load(entry, isMotion = false)
    }

    fun selectMotion(entry: ModelEntry) {
        motion = entry
        prefs.lastMotion = entry.name
        motionSwap = true
        load(entry, isMotion = true)
    }

    fun clearMotion() {
        motion = null
        motionModel = null
        motionSwap = false
        glView?.state?.motionSwap = false
        glView?.state?.motionModel = null
    }

    private fun load(entry: ModelEntry, isMotion: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            bootGuard.edit().putBoolean("loading", true).apply()
            loading = true
            error = null
            progress = 0f
            loadingText = if (isMotion) "加载动作模型 ${entry.name}" else "加载 ${entry.name}"
            Diagnostics.log("load", "start ${entry.name} file=${entry.file} size=${entry.size} motion=$isMotion")
            try {
                val file = repo.download(entry) { p -> progress = p }
                Diagnostics.log("load", "downloaded ${file.absolutePath} bytes=${file.length()}")
                loadingText = "解析 ${entry.name}"
                val model = withContext(Dispatchers.Default) {
                    val bytes = file.readBytes()
                    val doc = GltfDoc.parseGlb(bytes)
                    ModelLoader.load(entry.name, doc)
                }
                Diagnostics.log("load", "parsed ${entry.name}: meshes=${model.meshes.size} clips=${model.clips.size} skins=${model.skeletons.size} h=${model.height}")
                if (isMotion) {
                    motionModel = model
                    motionSwap = true
                    clips = model.clips
                    clipIndex = 0
                    val view = glView
                    if (view != null) {
                        view.state.motionModel = model
                        view.state.motionSwap = true
                        view.state.motionPlayer.setClip(model.clips.firstOrNull())
                        view.state.motionPlayer.playing = playing
                        view.state.motionPlayer.speed = speed
                        view.state.motionPlayer.loop = loop
                    }
                } else {
                    currentModel = model
                    if (motionModel != null && motionSwap) {
                        clips = motionModel!!.clips
                    } else {
                        clips = model.clips
                    }
                    clipIndex = 0
                    val view = glView
                    if (view != null) {
                        val st = view.state
                        st.model = model
                        if (!keepCamera) st.frameRequested = true
                        st.player.setClip(model.clips.firstOrNull())
                        st.player.playing = playing
                        st.player.speed = speed
                        st.player.loop = loop
                        view.submitModel(model)
                    }
                }
                withContext(Dispatchers.IO) { repo.enforceCacheLimit() }
                bootGuard.edit().putBoolean("loading", false).apply()
                refreshCacheSize()
            } catch (t: Throwable) {
                Diagnostics.log("load-fail", Diagnostics.stackTrace(t))
                bootGuard.edit().putBoolean("loading", false).apply()
                // A model that fails to parse is either corrupt on disk or unsupported:
                // drop the cached file so the next attempt downloads it again, and stop
                // auto-loading it at start-up.
                if (!isMotion) {
                    runCatching { repo.deleteCache(entry) }
                    if (prefs.lastModel == entry.name) prefs.lastModel = null
                }
                error = "这个模型加载失败（已清掉缓存，可重试）：" + (t.message ?: t.toString())
            } finally {
                loading = false
                loadingText = null
            }
        }
    }

    fun selectClip(index: Int) {
        if (index !in clips.indices) return
        clipIndex = index
        val view = glView ?: return
        if (motionSwap && motionModel != null) {
            view.state.motionPlayer.setClip(clips[index], scene = view.state.motionModel?.scene)
            view.state.motionPlayer.playing = playing
            view.state.motionPlayer.speed = speed
            view.state.motionPlayer.loop = loop
        } else {
            view.state.player.setClip(clips[index], scene = view.state.model?.scene)
            view.state.player.playing = playing
        }
    }

    fun togglePlay() {
        playing = !playing
        glView?.state?.player?.playing = playing
    }

    fun seekTo(fraction: Float) {
        val view = glView ?: return
        val p = if (motionSwap && motionModel != null) view.state.motionPlayer else view.state.player
        val duration = p.duration
        p.time = (fraction * duration).coerceIn(0f, duration)
    }

    fun applySettings() {
        val st = glView?.state ?: return
        st.toonShading = shaderToon
        st.outlines = outlines
        st.haloMode = haloMode
        st.headgearMode = headgearMode
        st.propsMode = propsMode
        st.mouthEnabled = mouthEnabled
        st.backgroundColor = colorToRgb(background)
        st.player.speed = speed
        st.player.loop = loop
        st.player.playing = playing
        st.motionSwap = motionSwap && motionModel != null
        st.motionModel = motionModel
        prefs.toonShading = shaderToon
        prefs.outlines = outlines
        prefs.haloMode = haloMode
        prefs.headgearMode = headgearMode
        prefs.propsMode = propsMode
        prefs.mouthEnabled = mouthEnabled
        prefs.keepCamera = keepCamera
        prefs.background = background
        prefs.speed = speed
        prefs.loop = loop
    }

    fun clearError() { error = null }

    /** Aborts whatever download/parse is running so the UI cannot get stuck. */
    fun cancelLoading() {
        loadJob?.cancel()
        loadJob = null
        loading = false
        loadingText = null
        progress = 0f
        bootGuard.edit().putBoolean("loading", false).apply()
        Diagnostics.log("load", "cancelled by user")
    }

    fun toggleFavorite(entry: ModelEntry) {
        val next = if (favorites.contains(entry.name)) favorites - entry.name else favorites + entry.name
        favorites = next
        prefs.favorites = next
    }

    fun isFavorite(entry: ModelEntry): Boolean = favorites.contains(entry.name)

    fun chineseName(entry: ModelEntry): String? = repo.chineseNames[entry.name]

    private fun pushRecent(name: String) {
        val next = (listOf(name) + recents.filter { it != name }).take(20)
        recents = next
        prefs.recents = next
    }

    fun recentEntries(): List<ModelEntry> {
        val m = manifest ?: return emptyList()
        return recents.mapNotNull { m.byName[it] }
    }

    // ---- link groups ----

    private fun persistGroups() {
        linkStore.save(linkGroups.toList())
    }

    fun createLinkGroup(name: String, urlsText: String, asMotion: Boolean): LinkGroup? {
        val urls = urlsText.split('\n', ',', ' ')
            .map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
        if (urls.isEmpty()) {
            error = "没有识别到有效的 http(s) 链接"
            return null
        }
        val group = LinkGroup(
            id = System.currentTimeMillis().toString(),
            name = name.ifBlank { "链接分组 " + (linkGroups.size + 1) },
            links = urls.map { LinkEntry(it) }.toMutableList(),
            asMotion = asMotion,
        )
        linkGroups.add(group)
        persistGroups()
        return group
    }

    fun renameGroup(group: LinkGroup, name: String) {
        group.name = name
        persistGroups()
    }

    fun deleteGroup(group: LinkGroup) {
        linkGroups.remove(group)
        persistGroups()
    }

    fun mergeGroups(target: LinkGroup, source: LinkGroup) {
        val existing = target.links.map { it.url }.toSet()
        source.links.filter { it.url !in existing }.forEach { target.links.add(it) }
        linkGroups.remove(source)
        persistGroups()
    }

    fun setGroupMotion(group: LinkGroup, asMotion: Boolean) {
        group.asMotion = asMotion
        persistGroups()
    }

    fun toggleAll(group: LinkGroup, selected: Boolean) {
        group.links.forEach { it.selected = selected }
        persistGroups()
    }

    /** Downloads only the ticked links of a group. */
    fun downloadGroup(group: LinkGroup) {
        val targets = group.links.filter { it.selected && it.state != "已完成" && it.state != "下载中" }
        if (targets.isEmpty()) {
            error = "没有勾选待下载的链接"
            return
        }
        viewModelScope.launch {
            loading = true
            error = null
            downloadingGroup = group.id
            var done = 0
            try {
                targets.forEachIndexed { index, entry ->
                    entry.state = "下载中"
                    loadingText = "下载 ${index + 1}/${targets.size} " + entry.displayName
                    progress = 0f
                    try {
                        val bytes = withContext(Dispatchers.IO) {
                            val request = okhttp3.Request.Builder().url(entry.url)
                                .header("User-Agent", "BAMotionSwap").build()
                            repo.httpClient.newCall(request).execute().use { response ->
                                if (!response.isSuccessful) throw IllegalStateException("HTTP " + response.code)
                                response.body?.bytes() ?: throw IllegalStateException("空响应")
                            }
                        }
                        val name = entry.displayName.ifEmpty { "链接资源" }
                        val model = withContext(Dispatchers.Default) {
                            ModelImporter.import(name, bytes)
                        }
                        entry.importedName = name
                        entry.state = "已完成"
                        done++
                        if (group.asMotion) {
                            localMotions.add(LocalAsset(name, model, true))
                        } else {
                            localModels.add(LocalAsset(name, model, false))
                        }
                        Diagnostics.log("link", "imported " + entry.url + " meshes=" + model.meshes.size + " clips=" + model.clips.size)
                    } catch (t: Throwable) {
                        entry.state = "失败"
                        Diagnostics.log("link-fail", Diagnostics.stackTrace(t))
                    }
                    progress = (index + 1).toFloat() / targets.size
                }
                persistGroups()
                if (done > 0) {
                    if (group.asMotion) {
                        localMotions.lastOrNull()?.let { selectLocalMotion(it) }
                    } else {
                        localModels.lastOrNull()?.let { selectLocalModel(it) }
                    }
                }
            } finally {
                loading = false
                loadingText = null
                downloadingGroup = null
            }
        }
    }

    /** Imports one or more .glb files chosen by the user. Animations may contain no meshes. */
    fun importUris(uris: List<android.net.Uri>, asMotion: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val files = LinkedHashMap<String, ByteArray>()
                uris.forEachIndexed { index, uri ->
                    loadingText = "读取 ${index + 1}/${uris.size}"
                    progress = index.toFloat() / uris.size
                    val name = queryDisplayName(uri) ?: "本地文件 ${index + 1}"
                    val bytes = withContext(Dispatchers.IO) {
                        getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    } ?: throw IllegalStateException("无法读取文件")
                    files[name] = bytes
                }
                val modelNames = files.keys.filter { ModelImporter.isModelFile(it) }
                if (modelNames.isEmpty()) {
                    throw IllegalStateException("没有识别到模型文件（支持 glb / gltf / obj / stl / ply）")
                }
                if (asMotion) {
                    val animated = modelNames.filter {
                        val ext = ModelImporter.extensionOf(it)
                        ext == "glb" || ext == "gltf"
                    }
                    if (animated.isEmpty()) throw IllegalStateException("这种格式不含动画，无法作为动作导入")
                }
                val imported = ArrayList<LocalAsset>()
                modelNames.forEachIndexed { index, fileName ->
                    loadingText = "解析 ${index + 1}/${modelNames.size} ${fileName}"
                    progress = index.toFloat() / modelNames.size
                    val bytes = files[fileName] ?: return@forEachIndexed
                    val model = withContext(Dispatchers.Default) {
                        ModelImporter.import(fileName, bytes, files)
                    }
                    imported.add(LocalAsset(fileName, model, asMotion))
                    Diagnostics.log("import", "file ${fileName} meshes=${model.meshes.size} clips=${model.clips.size}")
                }
                finishImport(imported, asMotion)
            } catch (t: Throwable) {
                Diagnostics.log("import-fail", Diagnostics.stackTrace(t))
                error = "导入失败：" + (t.message ?: t.toString())
            } finally {
                loading = false
                loadingText = null
            }
        }
    }

    /** Imports a model or animation from an http(s) link. */
    fun importUrl(url: String, asMotion: Boolean) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            loading = true
            error = null
            loadingText = "下载链接"
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val request = okhttp3.Request.Builder().url(trimmed).header("User-Agent", "BAMotionSwap").build()
                    repo.httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IllegalStateException("HTTP " + response.code)
                        response.body?.bytes() ?: throw IllegalStateException("空响应")
                    }
                }
                val name = trimmed.substringAfterLast('/').substringBefore('?').ifEmpty { "链接模型" }
                val model = withContext(Dispatchers.Default) { ModelImporter.import(name, bytes) }
                finishImport(listOf(LocalAsset(name, model, asMotion)), asMotion)
                Diagnostics.log("import", "url ${trimmed} meshes=${model.meshes.size} clips=${model.clips.size}")
            } catch (t: Throwable) {
                Diagnostics.log("import-fail", Diagnostics.stackTrace(t))
                error = "导入失败：" + (t.message ?: t.toString())
            } finally {
                loading = false
                loadingText = null
            }
        }
    }

    private fun finishImport(imported: List<LocalAsset>, asMotion: Boolean) {
        if (imported.isEmpty()) return
        if (asMotion) {
            localMotions.addAll(imported)
            selectLocalMotion(imported.first())
        } else {
            localModels.addAll(imported)
            selectLocalModel(imported.first())
        }
    }

    fun selectLocalModel(asset: LocalAsset) {
        currentModel = asset.model
        stageMode = false
        if (motionModel != null && motionSwap) clips = motionModel!!.clips else clips = asset.model.clips
        clipIndex = 0
        val view = glView ?: return
        view.submitStage(null)
        view.state.model = asset.model
        if (!keepCamera) view.state.frameRequested = true
        view.state.player.setClip(asset.model.clips.firstOrNull(), scene = view.state.model?.scene)
        view.state.player.playing = playing
        view.submitModel(asset.model)
        Diagnostics.log("import", "selected model ${asset.name} clips=${asset.model.clips.size}")
    }

    fun selectLocalMotion(asset: LocalAsset) {
        motionModel = asset.model
        motionSwap = true
        clips = asset.model.clips
        clipIndex = 0
        val view = glView ?: return
        view.state.motionModel = asset.model
        view.state.motionSwap = true
        view.state.motionPlayer.setClip(asset.model.clips.firstOrNull())
        view.state.motionPlayer.playing = playing
        Diagnostics.log("import", "selected motion ${asset.name} clips=${asset.model.clips.size}")
    }

    fun removeLocal(asset: LocalAsset) {
        if (asset.isMotion) localMotions.remove(asset) else localModels.remove(asset)
    }

    private fun queryDisplayName(uri: android.net.Uri): String? = runCatching {
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        }
    }.getOrNull()

    private suspend fun loadModelFromPath(path: String, label: String): LoadedModel {
        loadingText = "下载 " + label + "（" + path.substringAfterLast('/') + "）"
        progress = 0f
        val file = repo.downloadPath(path) { p -> progress = p }
        loadingText = "解析 " + label
        val bytes = file.readBytes()
        return withContext(Dispatchers.Default) {
            ModelLoader.load(label, GltfDoc.parseGlb(bytes))
        }
    }

    fun loadInteraction(interaction: Interaction) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            progress = 0f
            stageMode = false
            try {
                loadingText = "加载家具"
                val furniture = if (interaction.furnitureGlb.isNotEmpty()) {
                    loadModelFromPath(interaction.furnitureGlb, interaction.furnitureId)
                } else null
                val participants = ArrayList<com.qwe123535.bamotionswap.interaction.Participant>()
                interaction.studentSlots.forEachIndexed { index, slot ->
                    loadingText = "加载角色 ${index + 1}/${interaction.studentSlots.size}（${slot.studentCode}）"
                    val entry = manifest?.byName?.get(slot.studentGlb.removeSuffix(".glb"))
                        ?: manifest?.models?.firstOrNull { it.file == slot.studentGlb }
                    val model = if (entry != null) {
                        withContext(Dispatchers.Default) {
                            val file = repo.download(entry) { p -> progress = p }
                            loadingText = "解析 " + entry.name
                            ModelLoader.load(entry.name, GltfDoc.parseGlb(file.readBytes()))
                        }
                    } else {
                        loadModelFromPath(slot.studentGlb, slot.studentCode)
                    }
                    loadingText = "加载动作 ${index + 1}/${interaction.studentSlots.size}（${slot.studentCode}）"
                    val motion = loadModelFromPath(slot.motionGlb, slot.studentCode + "_motion")
                    participants.add(com.qwe123535.bamotionswap.interaction.Participant(slot, model, motion))
                }
                val stage = Stage.fromInteraction(interaction, furniture, participants)
                activeInteraction = interaction
                activeFurniture = furniture
                activeSlots = interaction.studentSlots
                activeMotions = participants.map { it.motion }
                activeModels = participants.map { it.model }.toMutableList()
                glView?.submitStage(stage)
                stageMode = true
                stageTitle = interaction.displayName(furnitureNames())
                Diagnostics.log("stage", "loaded ${interaction.id} actors=${stage.actors.size} dur=${stage.duration}")
            } catch (t: Throwable) {
                Diagnostics.log("stage-fail", Diagnostics.stackTrace(t))
                error = t.message ?: t.toString()
            } finally {
                loading = false
                loadingText = null
            }
        }
    }

    fun loadVictory(group: VictoryGroup) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            progress = 0f
            stageMode = false
            try {
                val models = ArrayList<Pair<VictorySlot, LoadedModel>>()
                group.slots.forEachIndexed { index, slot ->
                    loadingText = "加载 ${slot.model}（${index + 1}/${group.slots.size}）"
                    val entry = manifest?.byName?.get(slot.model)
                    val model = if (entry != null) {
                        withContext(Dispatchers.Default) {
                            val file = repo.download(entry) { p -> progress = p }
                            loadingText = "解析 " + entry.name
                            ModelLoader.load(entry.name, GltfDoc.parseGlb(file.readBytes()))
                        }
                    } else {
                        loadModelFromPath(slot.file, slot.model)
                    }
                    models.add(slot to model)
                }
                val stage = Stage.fromVictory(group, models)
                glView?.submitStage(stage)
                stageMode = true
                stageTitle = "胜利动作 · ${group.slots.size} 人"
                Diagnostics.log("stage", "victory ${group.id} actors=${stage.actors.size} dur=${stage.duration}")
            } catch (t: Throwable) {
                Diagnostics.log("stage-fail", Diagnostics.stackTrace(t))
                error = t.message ?: t.toString()
            } finally {
                loading = false
                loadingText = null
            }
        }
    }

    /** Swaps one participant of the running interaction for another model. */
    fun replaceParticipant(slotIndex: Int, entry: ModelEntry) {
        val interaction = activeInteraction ?: return
        if (slotIndex !in activeSlots.indices) return
        viewModelScope.launch {
            loading = true
            error = null
            loadingText = "替换参与者：" + entry.name
            try {
                val model = withContext(Dispatchers.Default) {
                    val file = repo.download(entry) { p -> progress = p }
                    ModelLoader.load(entry.name, GltfDoc.parseGlb(file.readBytes()))
                }
                activeModels[slotIndex] = model
                // Swap just this actor: rebuilding the whole stage re-uploads every model and
                // can run the device out of memory.
                glView?.replaceActor(slotIndex + 1, model, activeSlots[slotIndex].segments)
                stageMode = true
                Diagnostics.log("stage", "replaced slot " + slotIndex + " with " + entry.name)
            } catch (t: Throwable) {
                Diagnostics.log("stage-fail", Diagnostics.stackTrace(t))
                error = "替换失败：" + (t.message ?: t.toString())
            } finally {
                loading = false
                loadingText = null
            }
        }
    }

    fun exitStage() {
        activeInteraction = null
        activeFurniture = null
        activeSlots = emptyList()
        activeMotions = emptyList()
        activeModels = mutableListOf()
        replacingSlot = null
        stageMode = false
        stageTitle = null
        glView?.submitStage(null)
        currentModel?.let { glView?.submitModel(it) }
    }

    fun seekStage(fraction: Float) {
        val view = glView ?: return
        val renderer = view.rendererRef
        val duration = renderer.stageDuration()
        if (duration > 0f) view.setStageTime(fraction * duration)
    }

    fun furnitureNames(): Map<String, String> = furnitureNamesMap

    fun changeTheme(value: String) {
        theme = value
        prefs.theme = value
    }

    fun stepFrame(frames: Int) {
        val view = glView ?: return
        val p = view.state.player
        val dt = (1f / 30f) * frames
        var t = p.time + dt
        if (p.duration > 0f) {
            while (t < 0f) t += p.duration
            while (t > p.duration) t -= p.duration
        } else {
            t = 0f
        }
        p.time = t
        p.playing = false
        playing = false
    }

    fun shareLink(): String {
        val model = current?.name ?: return ""
        val sb = StringBuilder("bamotionswap://view?model=")
        sb.append(java.net.URLEncoder.encode(model, "UTF-8"))
        motion?.let { sb.append("&motion=").append(java.net.URLEncoder.encode(it.name, "UTF-8")) }
        currentClip?.let { sb.append("&anim=").append(java.net.URLEncoder.encode(it.name, "UTF-8")) }
        return sb.toString()
    }

    fun copyShareLink(): String {
        val link = shareLink()
        if (link.isEmpty()) return ""
        val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("BA Motion Swap", link))
        return link
    }

    fun openFromLink(uri: android.net.Uri?) {
        if (uri == null) return
        val modelName = uri.getQueryParameter("model") ?: return
        val m = manifest ?: return
        m.byName[modelName]?.let { selectModel(it) }
        uri.getQueryParameter("motion")?.let { name -> m.byName[name]?.let { selectMotion(it) } }
        uri.getQueryParameter("anim")?.let { name ->
            val index = clips.indexOfFirst { it.name == name }
            if (index >= 0) selectClip(index)
        }
    }

    fun importPanorama(uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                        android.graphics.BitmapFactory.decodeStream(it)
                    }
                }
                if (bmp != null) {
                    val scaled = if (bmp.width > 4096) {
                        android.graphics.Bitmap.createScaledBitmap(bmp, 4096, (bmp.height * 4096 / bmp.width).coerceAtLeast(1), true)
                    } else bmp
                    val view = glView ?: return@launch
                    view.state.panoramaVersion = view.state.panoramaVersion + 1
                    view.state.panoramaEnabled = true
                    view.state.panoramaBitmap = scaled
                } else {
                    error = "无法解码这张图片"
                }
            } catch (t: Throwable) {
                error = t.message ?: t.toString()
            }
        }
    }

    fun clearPanorama() {
        val view = glView ?: return
        view.state.panoramaEnabled = false
        view.state.panoramaBitmap = null
    }

    fun exportDiagnostics() {
        Diagnostics.log("diag", "export requested")
        Diagnostics.exportToDownloads(getApplication(), Diagnostics.readLatest(getApplication()))
    }

    fun resetCamera() {
        val model = currentModel ?: return
        glView?.state?.camera?.frame(model.bounds)
    }

    fun deleteDownload(entry: ModelEntry) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.deleteCache(entry) }
            refreshCacheSize()
        }
    }

    fun clearAllDownloads() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.clearCache() }
            refreshCacheSize()
        }
    }

    fun randomModel() {
        val list = filteredModels()
        if (list.isEmpty()) return
        selectModel(list.random())
    }

    fun swapModelAndMotion() {
        val c = current
        val m = motion
        if (c == null || m == null) return
        selectModel(m)
        selectMotion(c)
    }

    fun exportPathFor(name: String): File {
        val dir = File(getApplication<Application>().getExternalFilesDir(null) ?: getApplication<Application>().filesDir, "exports")
        dir.mkdirs()
        return File(dir, name)
    }

    private fun colorToRgb(color: Int): FloatArray {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }
}
