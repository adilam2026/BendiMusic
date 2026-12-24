package ma.bendi.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import ma.bendi.music.data.MiniRules
import ma.bendi.music.data.Repo
import ma.bendi.music.data.Rules
import ma.bendi.music.data.ScanReport
import ma.bendi.music.data.Track
import ma.bendi.music.data.WeeklyScanWorker
import ma.bendi.music.playback.PlaybackService

sealed class Screen {
    data object Home : Screen()
    data object Lib : Screen()
    data object Search : Screen()
    data object Settings : Screen()
    data class Detail(val kind: Char, val id: String) : Screen()
    data object Player : Screen()
    data object Review : Screen()
    data object Hidden : Screen()
    data object Excl : Screen()
    data object ExclFolders : Screen()
    data object PickFolder : Screen()
}

enum class Phase { WELCOME, DENIED, READY }

class MainVm(app: Application) : AndroidViewModel(app) {
    val store = Repo.store
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val top: Screen get() = stack.last()

    var phase by mutableStateOf(Phase.WELCOME)
    var firstScanStart by mutableLongStateOf(0L)
    var banner by mutableStateOf<String?>(null)
    var scanReport by mutableStateOf<ScanReport?>(null)
    var manualScanning by mutableStateOf(false)
    var theme by mutableStateOf(store.theme)
    var view by mutableStateOf(store.view)
    var durDesc by mutableStateOf(store.durDesc)
    var autoWeekly by mutableStateOf(store.autoWeekly)
    val toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)

    // Lecture
    private var controller: MediaController? = null
    private var pendingStart: (() -> Unit)? = null
    var curKey by mutableStateOf<String?>(null)
    var playing by mutableStateOf(false)
    var posMs by mutableLongStateOf(0L)
    var durMs by mutableLongStateOf(0L)
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf(Player.REPEAT_MODE_OFF)
    var queue by mutableStateOf<List<String>>(emptyList())
    var qIndex by mutableStateOf(0)
    var source by mutableStateOf(store.lastSource)
    var askResume by mutableStateOf<PendingPlay?>(null)
    var recent by mutableStateOf(store.recent)
    var miniClosed by mutableStateOf(store.miniClosed)

    data class PendingPlay(val keys: List<String>, val index: Int, val src: String, val shuffle: Boolean, val resumeAt: Long)

    fun onPermission(granted: Boolean) {
        if (!granted) { phase = Phase.DENIED; return }
        phase = Phase.READY
        WeeklyScanWorker.apply(getApplication(), store.autoWeekly)
        connect()
        viewModelScope.launch {
            if (!Repo.hasCache) {
                firstScanStart = System.currentTimeMillis()
                val r = Repo.scan(getApplication())
                firstScanStart = 0L
                banner = "Bibliothèque prête en ${"%.1f".format(r.seconds).replace('.', ',')} s · ${Rules.count(r.total)} trouvés. Analyse automatique chaque semaine."
            } else {
                val r = Repo.quickCheck(getApplication())
                banner = when {
                    r == null -> "Bibliothèque à jour, rien de nouveau."
                    r.added.isNotEmpty() -> "Bibliothèque à jour : ${Rules.count(r.added.size)} ${if (r.added.size > 1) "nouveaux" else "nouveau"}."
                    else -> "Bibliothèque à jour."
                }
            }
            delay(5000); banner = null
        }
    }

    fun manualScan() {
        if (manualScanning) return
        manualScanning = true
        viewModelScope.launch {
            val r = runCatching { Repo.scan(getApplication()) }.getOrNull()
            manualScanning = false
            scanReport = r
            if (r == null) toasts.tryEmit("L’analyse n’a pas pu se terminer.")
        }
    }

    // ---- Navigation ----
    fun tab(s: Screen) { stack.clear(); stack.add(s) }
    fun go(s: Screen) { stack.add(s) }
    fun back(): Boolean { if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }; if (top != Screen.Home) { tab(Screen.Home); return true }; return false }
    fun openView(v: String) { changeView(v); tab(Screen.Lib) }
    fun changeView(v: String) { view = v; store.view = v }
    fun changeTheme(t: String) { theme = t; store.theme = t }
    fun setDurOrder(desc: Boolean) { durDesc = desc; store.durDesc = desc }
    fun setAuto(on: Boolean) { autoWeekly = on; store.autoWeekly = on; WeeklyScanWorker.apply(getApplication(), on) }

    fun addFolder(uri: Uri) {
        val ctx = getApplication<Application>()
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        store.extraFolders = store.extraFolders + uri.toString()
        manualScan()
    }

    // ---- Lecteur ----
    private var connecting = false
    private var polling = false
    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val f = MediaController.Builder(ctx, token).buildAsync()
        f.addListener({
            connecting = false
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) { sync() }
                override fun onPlayerError(error: PlaybackException) {
                    toasts.tryEmit("Ce morceau est introuvable : le fichier a été déplacé ou supprimé. Lecture du suivant.")
                }
            })
            sync()
            pendingStart?.let { pendingStart = null; it() }
        }, ContextCompat.getMainExecutor(ctx))
        if (polling) return
        polling = true
        viewModelScope.launch {
            while (true) {
                delay(400)
                val c = controller ?: continue
                if (c.isPlaying) { posMs = c.currentPosition; durMs = c.duration.takeIf { it != C.TIME_UNSET } ?: durMs }
            }
        }
    }

    private fun sync() {
        val c = controller ?: return
        curKey = c.currentMediaItem?.mediaId
        playing = c.isPlaying
        posMs = c.currentPosition
        durMs = c.duration.takeIf { it != C.TIME_UNSET } ?: (curKey?.let { Repo.lib.value.byKey[it]?.durationMs } ?: 0L)
        shuffle = c.shuffleModeEnabled
        repeat = c.repeatMode
        qIndex = c.currentMediaItemIndex
        queue = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        recent = store.recent
    }

    fun current(): Track? = curKey?.let { Repo.lib.value.byKey[it] }

    /** Lance une liste. Pour un morceau de plus de 20 min déjà commencé, on propose de reprendre. */
    fun play(keys: List<String>, index: Int, src: String, shuffled: Boolean = false, ask: Boolean = true) {
        if (keys.isEmpty()) return
        var list = keys; var i = index.coerceIn(0, keys.size - 1)
        if (shuffled) { val first = keys[i]; list = listOf(first) + (keys - first).shuffled(); i = 0 }
        val key = list[i]
        val resumeAt = store.resume[key] ?: 0L
        if (ask && resumeAt > 0) { askResume = PendingPlay(list, i, src, shuffled, resumeAt); return }
        start(list, i, src, shuffled, 0L)
    }

    fun answerResume(resume: Boolean) {
        val p = askResume ?: return; askResume = null
        if (!resume) store.resume = store.resume - p.keys[p.index]
        start(p.keys, p.index, p.src, p.shuffle, if (resume) p.resumeAt else 0L)
    }

    /** Reprendre directement depuis l'accueil, sans question. */
    fun resumeTrack(t: Track) {
        val c = controller
        if (c != null && curKey == t.key) { if (c.playbackState == Player.STATE_ENDED) c.seekTo(0); c.play(); return }
        val lib = Repo.lib.value
        val folder = lib.folders.firstOrNull { it.id == t.folderId }?.tracks?.map { it.key } ?: listOf(t.key)
        val i = folder.indexOf(t.key).coerceAtLeast(0)
        val at = MiniRules.resumeAt(t.key, store.resume, store.lastStopKey, store.lastStopPos)
        start(folder, i, "f|${t.folderId}", false, at)
        if (at > 0) toasts.tryEmit("Reprise à ${Rules.fmt(at)}.")
    }

    private fun start(keys: List<String>, i: Int, src: String, shuffled: Boolean, at: Long) {
        val c = controller ?: run { pendingStart = { start(keys, i, src, shuffled, at) }; connect(); return }
        val lib = Repo.lib.value
        val tracks = keys.mapNotNull { lib.byKey[it] }
        if (tracks.isEmpty()) return
        val items: List<MediaItem> = tracks.map { PlaybackService.item(it, lib) }
        miniClosed = false; store.miniClosed = false
        c.shuffleModeEnabled = false
        c.setMediaItems(items, i.coerceIn(0, items.size - 1), at)
        c.prepare(); c.play()
        source = src; store.lastSource = src
        store.lastQueue = tracks.map { it.key }; store.lastIndex = i
        if (shuffled) shuffle = true
    }

    /** Croix ou balayage : arrête la lecture, libère la place et garde la position pour l'accueil. */
    fun closeMini() {
        val c = controller
        val key = curKey
        if (key != null) {
            val pos = c?.currentPosition ?: posMs
            val dur = c?.duration?.takeIf { it != C.TIME_UNSET } ?: durMs
            store.lastStopKey = key; store.lastStopPos = MiniRules.posToKeep(pos, dur)
            store.recent = (listOf(key) + store.recent.filter { it != key }).take(30)
        }
        miniClosed = true; store.miniClosed = true
        c?.run { pause(); stop(); clearMediaItems() }
        recent = store.recent
    }

    /** Position affichée et reprise pour un morceau qui n'est pas en cours. */
    fun savedPos(key: String): Long = MiniRules.resumeAt(key, store.resume, store.lastStopKey, store.lastStopPos)

    fun toggle() { val c = controller ?: return; if (c.isPlaying) c.pause() else { if (c.playbackState == Player.STATE_ENDED) c.seekTo(0); c.play() } }
    fun next() { controller?.seekToNext() }
    fun prev() { controller?.seekToPrevious() }
    fun seek(ms: Long) { controller?.seekTo(ms); posMs = ms }
    fun jump(i: Int) { controller?.seekTo(i, 0) }
    fun toggleShuffle() { val c = controller ?: return; c.shuffleModeEnabled = !c.shuffleModeEnabled }
    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
    }
    fun playNext(t: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) { play(listOf(t.key), 0, "t|", ask = false); return }
        c.addMediaItem(c.currentMediaItemIndex + 1, PlaybackService.item(t, Repo.lib.value))
        toasts.tryEmit("Ajouté après le morceau en cours.")
    }

    override fun onCleared() { controller?.release(); controller = null; super.onCleared() }
}
