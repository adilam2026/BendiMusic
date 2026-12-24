package ma.bendi.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import ma.bendi.music.data.MiniRules
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Rules
import ma.bendi.music.data.Track

@Composable
fun MiniPlayer(vm: MainVm, lib: Lib, t: Track) {
    val c = LocalBm.current
    val frac = if (vm.durMs > 0) (vm.posMs.toFloat() / vm.durMs).coerceIn(0f, 1f) else 0f
    val scope = rememberCoroutineScope()
    val offset = remember(t.key) { Animatable(0f) }
    var width by remember { mutableFloatStateOf(0f) }
    val drag = rememberDraggableState { d -> scope.launch { offset.snapTo(offset.value + d) } }
    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth()
        .onSizeChanged { width = it.width.toFloat() }
        .offset { IntOffset(offset.value.roundToInt(), 0) }
        .graphicsLayer { alpha = 1f - (abs(offset.value) / width.coerceAtLeast(1f)).coerceIn(0f, .7f) }
        .draggable(drag, Orientation.Horizontal, onDragStopped = { v ->
            // Balayage vers la gauche ou la droite : ferme le mini-lecteur, sinon il revient en place.
            if (MiniRules.dismissed(offset.value, width, v)) { offset.animateTo(sign(offset.value) * width, tween(160)); vm.closeMini() }
            else offset.animateTo(0f)
        })
        .clip(RoundedCornerShape(18.dp)).background(c.ink)
        .clickable { vm.go(Screen.Player) }) {
        Row(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(t, Modifier.size(44.dp), corner = 10.dp, iconSize = 20.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(lib.title(t), color = c.bg, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(lib.artist(t) ?: "Artiste inconnu", color = c.bg.copy(alpha = .65f), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { vm.toggle() }) { Icon(if (vm.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (vm.playing) "Pause" else "Lecture", tint = c.bg) }
            IconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.SkipNext, "Suivant", tint = c.bg) }
            IconButton(onClick = { vm.closeMini() }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Fermer le lecteur", tint = c.bg.copy(alpha = .75f), modifier = Modifier.size(20.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(c.bg.copy(alpha = .15f))) { Box(Modifier.fillMaxWidth(frac).height(3.dp).background(c.acc)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(vm: MainVm, lib: Lib, onTrackMenu: (Track) -> Unit) {
    val c = LocalBm.current
    val t = vm.current()
    var dragging by remember { mutableStateOf(false) }
    var dragVal by remember { mutableFloatStateOf(0f) }
    var showQueue by remember { mutableStateOf(false) }
    val hue = t?.let { hueFor(it.key) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(hue?.first?.copy(alpha = .55f) ?: c.surf2, c.bg, c.bg)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.back() }) { Icon(Icons.Rounded.KeyboardArrowDown, "Réduire", tint = c.ink) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("EN LECTURE", color = c.mut, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(sourceLabel(vm.source, lib), color = c.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { showQueue = true }) { Icon(Icons.Rounded.QueueMusic, "File d’attente", tint = c.ink) }
            }
            if (t == null) {
                Spacer(Modifier.weight(1f)); Text("Rien en lecture pour le moment.", color = c.mut, modifier = Modifier.align(Alignment.CenterHorizontally)); Spacer(Modifier.weight(1f)); return@Column
            }
            Spacer(Modifier.height(20.dp))
            Cover(t, Modifier.fillMaxWidth().aspectRatio(1f), corner = 28.dp, iconSize = 96.dp)
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(lib.title(t), color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(lib.artist(t) ?: "Artiste inconnu", color = c.mut, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onTrackMenu(t) }) { Icon(Icons.Rounded.MoreVert, "Actions", tint = c.ink) }
            }
            Spacer(Modifier.height(12.dp))
            val dur = if (vm.durMs > 0) vm.durMs else (t.durationMs ?: 0L)
            val pos = if (dragging) (dragVal * dur).toLong() else vm.posMs
            Slider(value = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f, enabled = dur > 0,
                onValueChange = { dragging = true; dragVal = it }, onValueChangeFinished = { vm.seek((dragVal * dur).toLong()); dragging = false },
                colors = SliderDefaults.colors(thumbColor = c.ink, activeTrackColor = c.ink, inactiveTrackColor = c.line))
            Row(Modifier.fillMaxWidth()) {
                Text(Rules.fmt(pos), color = c.mut, fontSize = 12.sp); Spacer(Modifier.weight(1f))
                Text(if (dur > 0) Rules.fmt(dur) else "--:--", color = c.mut, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) { Icon(Icons.Rounded.Shuffle, if (vm.shuffle) "Aléatoire activé" else "Aléatoire désactivé", tint = if (vm.shuffle) c.acc else c.mut) }
                IconButton(onClick = { vm.prev() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Précédent", tint = c.ink, modifier = Modifier.size(36.dp)) }
                Box(Modifier.size(76.dp).clip(CircleShape).background(c.ink).clickable { vm.toggle() }, contentAlignment = Alignment.Center) {
                    Icon(if (vm.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (vm.playing) "Pause" else "Lecture", tint = c.bg, modifier = Modifier.size(40.dp))
                }
                IconButton(onClick = { vm.next() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "Suivant", tint = c.ink, modifier = Modifier.size(36.dp)) }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    Icon(if (vm.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        when (vm.repeat) { Player.REPEAT_MODE_ONE -> "Répéter ce morceau"; Player.REPEAT_MODE_ALL -> "Répéter la liste"; else -> "Ne pas répéter" },
                        tint = if (vm.repeat != Player.REPEAT_MODE_OFF) c.acc else c.mut)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(t.relPath.trimEnd('/').replace("/", " › ") + " · " + t.fileName, color = c.mut, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 12.dp))
        }
    }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }, containerColor = c.surf) {
        Text("File d’attente", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        LazyColumn(Modifier.fillMaxWidth().height(460.dp)) {
            itemsIndexed(vm.queue) { i, k ->
                val q = lib.byKey[k] ?: return@itemsIndexed
                Row(Modifier.fillMaxWidth().clickable { vm.jump(i) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = if (i == vm.qIndex) c.acc else c.mut, fontSize = 13.sp, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(lib.title(q), color = if (i == vm.qIndex) c.acc else c.ink, fontWeight = if (i == vm.qIndex) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(lib.artist(q) ?: "Artiste inconnu", color = c.mut, fontSize = 12.5.sp, maxLines = 1)
                    }
                    Text(Rules.fmt(q.durationMs), color = c.mut, fontSize = 12.sp)
                }
            }
        }
    }
}

fun sourceLabel(src: String, lib: Lib): String {
    val kind = src.substringBefore('|'); val id = src.substringAfter('|', "")
    return when (kind) {
        "f" -> "Dossier " + (lib.folders.firstOrNull { it.id == id }?.name ?: "")
        "a" -> "Artiste " + id.ifEmpty { "inconnu" }
        "d" -> runCatching { Rules.DurGroup.valueOf(id).label }.getOrDefault("Durée")
        "t" -> "Tous les titres"
        "s" -> "Recherche « $id »"
        "r" -> "Écoutés récemment"
        "l" -> "Longues écoutes"
        else -> "Bibliothèque"
    }
}
