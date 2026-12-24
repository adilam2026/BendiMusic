package ma.bendi.music.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

/** Bibliothèque en mémoire, calculée à partir de l'analyse et des choix gardés dans l'application. */
class Lib(
    val all: List<Track>,
    val visible: List<Track>,
    val review: List<Track>,
    val hidden: List<Track>,
    val hiddenFolders: List<String>,
    val excluded: Map<Rules.Excl, Int>,
    val autoFolders: List<AutoFolder>,
    val allowedFolders: List<String>,
    val manualFolders: List<String>,
    val anyFolders: List<AnyFolder>,
    val info: Map<String, Info>,
    val folders: List<Folder>,
    val artists: List<ArtistGroup>,
    val titles: List<Track>,
    val byKey: Map<String, Track>,
) {
    fun info(t: Track): Info = info[t.key] ?: Info(t.fileName, null, Source.FILE, emptyList())
    fun title(t: Track) = info(t).title
    fun artist(t: Track) = info(t).artist
    val visibleKeys: Set<String> by lazy { visible.mapTo(HashSet()) { it.key } }
    val totalMs: Long get() = visible.sumOf { it.durationMs ?: 0L }

    companion object { val EMPTY = Lib(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyMap()) }
}

object Repo {
    lateinit var store: Store
        private set
    private var raw: List<Track> = emptyList()
    private val _lib = MutableStateFlow(Lib.EMPTY)
    val lib: StateFlow<Lib> = _lib
    val loaded = MutableStateFlow(false)
    private val mutex = Mutex()
    private val collator: Collator = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }

    fun init(ctx: Context) {
        if (::store.isInitialized) return
        store = Store(ctx.applicationContext)
        store.loadLibrary()?.let { raw = it; loaded.value = true }
        recompute()
    }

    val hasCache: Boolean get() = raw.isNotEmpty() || store.lastScan > 0

    /** Analyse complète (premier lancement, bouton manuel, analyse de la semaine). */
    suspend fun scan(ctx: Context): ScanReport = mutex.withLock {
        withContext(Dispatchers.IO) {
            val t0 = System.nanoTime()
            val old = raw
            val fresh = Scanner.scan(ctx.applicationContext, old, store.extraFolders)
            val secs = (System.nanoTime() - t0) / 1e9
            raw = fresh
            store.saveLibrary(fresh)
            store.lastScan = System.currentTimeMillis()
            store.lastScanSeconds = secs.toFloat()
            store.generation = Scanner.generation(ctx)
            loaded.value = true
            migrateMoved(old, fresh)
            recompute()
            val allow = store.allowedFolders; val manual = store.excludedFolders
            Scanner.report(old, fresh, secs, _lib.value.visible.size) {
                (it.excl == null || it.folderId in allow) && !Rules.inExcludedFolder(it.folderId, manual)
            }
        }
    }

    /** Fichier déplacé qui a changé d'identifiant : on garde corrections, masquage, tri et reprise. */
    private fun migrateMoved(old: List<Track>, fresh: List<Track>) {
        val newKeys = fresh.mapTo(HashSet()) { it.key }
        val sig = { t: Track -> t.fileName.lowercase() + "|" + t.size }
        val freshBySig = fresh.filter { it.key !in old.mapTo(HashSet()) { o -> o.key } }.groupBy(sig)
        val map = old.filter { it.key !in newKeys }.mapNotNull { o -> freshBySig[sig(o)]?.singleOrNull()?.let { o.key to it.key } }.toMap()
        if (map.isEmpty()) return
        fun <V> Map<String, V>.remap() = entries.associate { (k, v) -> (map[k] ?: k) to v }
        store.corrections = store.corrections.remap()
        store.review = store.review.remap()
        store.resume = store.resume.remap()
        map[store.lastStopKey]?.let { store.lastStopKey = it }
        store.hidden = store.hidden.mapTo(HashSet()) { map[it] ?: it }
        store.recent = store.recent.map { map[it] ?: it }
    }

    /** Au lancement : si Android signale un changement depuis la dernière fois, on relit l'index. */
    suspend fun quickCheck(ctx: Context): ScanReport? {
        val gen = withContext(Dispatchers.IO) { Scanner.generation(ctx) }
        if (gen.isNotEmpty() && gen == store.generation && raw.isNotEmpty() && store.extraFolders.isEmpty()) return null
        return scan(ctx)
    }

    fun recompute() {
        val s = store
        val corr = s.corrections; val hiddenK = s.hidden; val hiddenF = s.hiddenFolders; val review = s.review
        val allow = s.allowedFolders; val manual = s.excludedFolders
        val outFolders = raw.mapTo(HashSet()) { it.folderId }.filterTo(HashSet()) { Rules.inExcludedFolder(it, manual) }
        val inPlay = raw.filter { it.folderId !in outFolders }
        val autoOut = { t: Track -> t.excl != null && t.folderId !in allow }
        val considered = inPlay.filter { !autoOut(it) && !Rules.tooShort(it.durationMs, it.durChecked) }
        val known = considered.mapNotNull { it.tagArtist }.map { Rules.norm(it) }.toSet()
        val info = HashMap<String, Info>(raw.size)
        for (t in considered) {
            val c = corr[t.key]
            val parsed = if (t.tagTitle == null || t.tagArtist == null) Rules.parseFileName(t.fileName, known) else null
            val title = c?.first ?: t.tagTitle ?: parsed!!.title
            val artist = c?.second ?: t.tagArtist ?: parsed?.artist
            val src = when { c != null -> Source.CORRECTION; t.tagTitle != null -> Source.TAG; else -> Source.FILE }
            val amb = if (c == null && t.tagTitle == null && t.tagArtist == null) parsed?.ambiguous.orEmpty() else emptyList()
            info[t.key] = Info(title, artist, src, amb)
        }
        val reviewList = considered.filter { !it.isMusic && it.folderId !in allow && it.folderId !in hiddenF && review[it.key] == null && it.key !in hiddenK }
        val visible = considered.filter {
            it.key !in hiddenK && it.folderId !in hiddenF && (it.isMusic || it.folderId in allow || review[it.key] == "add") && review[it.key] != "hide"
        }
        val excluded = inPlay.mapNotNull { if (autoOut(it)) it.excl else if (Rules.tooShort(it.durationMs, it.durChecked)) Rules.Excl.SHORT else null }.groupingBy { it }.eachCount()
        val title = { t: Track -> info[t.key]?.title ?: t.fileName }
        // Dossiers
        val byFolder = visible.groupBy { it.folderId }
        val nameOf = { id: String -> id.substringAfter('|').trimEnd('/').substringAfterLast('/').ifEmpty { "Racine" } }
        val counts = byFolder.keys.groupingBy { nameOf(it).lowercase() }.eachCount()
        val folders = byFolder.map { (id, ts) ->
            val path = id.substringAfter('|').trimEnd('/')
            val parent = path.substringBeforeLast('/', "")
            val sd = ts.first().sd
            Folder(id, nameOf(id), (if (sd) "Carte SD" + (if (parent.isNotEmpty()) " › " else "") else "") + parent.replace("/", " › "),
                sd, ts.sortedWith(compareBy(collator) { t: Track -> title(t) }), (counts[nameOf(id).lowercase()] ?: 0) > 1)
        }.sortedWith(compareBy(collator) { f: Folder -> f.name }.thenBy { it.parent })
        val artists = visible.groupBy { info[it.key]?.artist?.trim()?.ifEmpty { null } }
            .map { (a, ts) -> ArtistGroup(a, ts.sortedWith(compareBy(collator) { t: Track -> title(t) })) }
            .sortedWith(compareBy<ArtistGroup> { it.name == null }.thenBy(collator) { it.label })
        val titles = visible.sortedWith(compareBy(collator) { t: Track -> title(t) })
        _lib.value = Lib(
            all = raw, visible = visible, review = reviewList,
            hidden = considered.filter { it.key in hiddenK || review[it.key] == "hide" },
            hiddenFolders = hiddenF.toList(), excluded = excluded,
            autoFolders = inPlay.groupBy { it.folderId }.filterValues { ts -> ts.any(autoOut) }
                .map { (id, ts) -> val out = ts.filter(autoOut); AutoFolder(id, out.groupingBy { it.excl!! }.eachCount().maxByOrNull { it.value }!!.key, out.size, ts.size) }
                .sortedWith(compareBy(collator) { a: AutoFolder -> folderPath(a.id) }),
            allowedFolders = allow.sorted(), manualFolders = manual.sorted(),
            anyFolders = inPlay.filter { !autoOut(it) && it.folderId !in hiddenF }.groupingBy { it.folderId }.eachCount()
                .map { (id, n) -> AnyFolder(id, n) }.sortedWith(compareBy(collator) { a: AnyFolder -> folderPath(a.id) }), info = info,
            folders = folders, artists = artists, titles = titles, byKey = raw.associateBy { it.key },
        )
    }

    // ---- Actions gardées dans l'application ----
    fun correct(key: String, title: String?, artist: String?) {
        val m = store.corrections.toMutableMap()
        if (title == null && artist == null) m.remove(key) else m[key] = title to artist
        store.corrections = m; recompute()
    }
    fun hide(key: String) { store.hidden = store.hidden + key; recompute() }
    fun unhide(key: String) { store.hidden = store.hidden - key; store.review = store.review - key; recompute() }
    fun hideFolder(id: String) { store.hiddenFolders = store.hiddenFolders + id; recompute() }
    fun unhideFolder(id: String) { store.hiddenFolders = store.hiddenFolders - id; recompute() }
    /** Exclure un dossier et ses sous-dossiers ; il sort aussi de la liste des dossiers réautorisés. */
    fun excludeFolder(id: String) { store.excludedFolders = store.excludedFolders + id; store.allowedFolders = store.allowedFolders - id; recompute() }
    fun includeFolder(id: String) { store.excludedFolders = store.excludedFolders - id; recompute() }
    fun allowFolder(id: String) { store.allowedFolders = store.allowedFolders + id; recompute() }
    fun disallowFolder(id: String) { store.allowedFolders = store.allowedFolders - id; recompute() }
    fun decide(key: String, add: Boolean) { store.review = store.review + (key to if (add) "add" else "hide"); recompute() }
}
