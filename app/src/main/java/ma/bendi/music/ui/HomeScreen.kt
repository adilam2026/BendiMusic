package ma.bendi.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ma.bendi.music.R
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Rules
import java.util.Calendar

@Composable
fun Logo(modifier: Modifier = Modifier) {
    val c = LocalBm.current
    Image(painterResource(if (c.dark) R.drawable.logo_dark else R.drawable.logo_light), "BendiMusic", modifier)
}

@Composable
fun ScanProgress(vm: MainVm, lib: Lib) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(vm.firstScanStart) { while (vm.firstScanStart > 0) { now = System.currentTimeMillis(); delay(100) } }
    val c = LocalBm.current
    val secs = ((now - vm.firstScanStart).coerceAtLeast(0)) / 1000.0
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.accSoft).padding(14.dp)) {
        Row { Text("Recherche de ta musique…", color = c.ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("%.1f s".format(secs).replace('.', ','), color = c.acc, fontWeight = FontWeight.Bold) }
        Text("Android a déjà indexé tes fichiers : la lecture de l’index prend quelques secondes.", color = c.mut, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp)); LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.acc, trackColor = c.surf)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(Modifier.height(34.dp)); Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.manualScan() }) { Icon(Icons.Rounded.Refresh, "Rechercher de nouvelles chansons", tint = c.ink) }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text(if (hour < 5 || hour >= 18) "Bonsoir Adil" else "Bonjour Adil", color = c.mut, fontSize = 14.sp)
                Text("Toute ta musique", style = Display, color = c.ink)
                Row { Text("est ", style = Display, color = c.ink); Text("ici", style = Display, color = c.brand); Text(".", style = Display, color = c.ink) }
                if (lib.visible.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(Rules.count(lib.visible.size)); Pill("${lib.folders.size} dossiers"); Pill("${lib.artists.count { it.name != null }} artistes"); Pill(Rules.total(lib.totalMs) + " d’écoute")
                }
            }
        }
        if (vm.firstScanStart > 0) item { ScanProgress(vm, lib) }
        vm.banner?.let { b -> item { Banner(b, Icons.Rounded.CheckCircle) } }
        if (lib.visible.isEmpty() && vm.firstScanStart == 0L) {
            item {
                Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.MusicNote, null, tint = c.mut, modifier = Modifier.size(48.dp))
                    Text("Aucune musique trouvée", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 10.dp))
                    Text("Android ne signale aucun morceau pour l’instant. Lance une recherche ou ajoute un dossier dans les réglages.", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                    Button(onClick = { vm.manualScan() }) { Text("Rechercher de nouvelles chansons") }
                }
            }
            return@LazyColumn
        }
        // Dernière écoute
        val cur = vm.current()
        val last = cur ?: vm.recent.firstNotNullOfOrNull { k -> lib.byKey[k]?.takeIf { t -> lib.visible.any { it.key == t.key } } }
        if (last != null) item {
            val i = lib.info(last); val isCur = cur?.key == last.key
            val pos = if (isCur) vm.posMs else (vm.store.resume[last.key] ?: 0L)
            val dur = last.durationMs ?: if (isCur) vm.durMs else 0L
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFF111613))) {
                Canvas(Modifier.size(220.dp).align(Alignment.TopEnd)) {
                    drawArc(c.brand, startAngle = -100f, sweepAngle = 190f, useCenter = false, topLeft = Offset(size.width * 0.25f, -size.height * 0.35f),
                        size = Size(size.width, size.height), style = Stroke(width = 26.dp.toPx()))
                }
                Column(Modifier.padding(16.dp)) {
                    Text(if (isCur && vm.playing) "En lecture" else "Dernière écoute", color = Color(0xFF9FE0B4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(last, Modifier.size(76.dp), corner = 16.dp)
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(i.title, color = Color(0xFFF2F0E8), fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(i.artist ?: "Artiste inconnu", color = Color(0xFFF2F0E8).copy(alpha = .75f), fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val pc = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
                    Box(Modifier.padding(top = 14.dp, bottom = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .16f))) {
                        Box(Modifier.fillMaxWidth(pc).height(5.dp).background(c.brand))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (pos > 0) "${Rules.fmt(pos)} / ${Rules.fmt(dur)}" else Rules.fmt(dur), color = Color(0xFFF2F0E8).copy(alpha = .85f), fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        if (isCur && vm.playing) Button(onClick = { vm.go(Screen.Player) }, colors = ButtonDefaults.buttonColors(containerColor = c.brand, contentColor = Color(0xFF07120B))) { Text("Ouvrir", fontWeight = FontWeight.Bold) }
                        else Button(onClick = { vm.resumeTrack(last) }, colors = ButtonDefaults.buttonColors(containerColor = c.brand, contentColor = Color(0xFF07120B))) {
                            Icon(Icons.Rounded.PlayArrow, null); Text(if (pos > 0) "Reprendre" else "Réécouter", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        // Explorer
        item { SectionTitle("Explorer ta musique") }
        item {
            val groups = Rules.DurGroup.entries.count { g -> lib.visible.any { Rules.durGroup(it.durationMs) == g } }
            val tiles = listOf(
                Triple("folders", "Dossiers", "${lib.folders.size} dossiers"), Triple("durations", "Durées", "$groups groupes"),
                Triple("artists", "Artistes", "${lib.artists.count { it.name != null }} artistes"), Triple("titles", "Titres", Rules.count(lib.visible.size)),
            )
            val icons = mapOf("folders" to Icons.Rounded.Folder, "durations" to Icons.Rounded.AccessTime, "artists" to Icons.Rounded.Person, "titles" to Icons.Rounded.MusicNote)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = rowGap) {
                tiles.chunked(2).forEach { row ->
                    Row(horizontalArrangement = rowGap) {
                        row.forEach { (k, l, n) ->
                            Column(Modifier.weight(1f).heightIn(min = 104.dp).clip(RoundedCornerShape(20.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(20.dp))
                                .clickable { vm.openView(k) }.padding(14.dp)) {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.accSoft), contentAlignment = Alignment.Center) { Icon(icons[k]!!, null, tint = c.acc) }
                                Spacer(Modifier.height(10.dp))
                                Text(l, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(n, color = c.mut, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }
        }
        // Récents
        val rec = vm.recent.filter { it != last?.key }.mapNotNull { lib.byKey[it] }.filter { t -> t.key in lib.visibleKeys }.take(10)
        if (rec.isNotEmpty()) {
            item { SectionTitle("Écoutés récemment") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(rec, key = { it.key }) { t ->
                        val i = lib.info(t)
                        Column(Modifier.width(128.dp).clickable {
                            val f = lib.folders.firstOrNull { it.id == t.folderId }?.tracks?.map { it.key } ?: listOf(t.key)
                            vm.play(f, f.indexOf(t.key).coerceAtLeast(0), "f|${t.folderId}"); vm.go(Screen.Player)
                        }) {
                            Cover(t, Modifier.size(128.dp), corner = 18.dp, iconSize = 40.dp)
                            Text(i.title, color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                            Text(i.artist ?: "Artiste inconnu", color = c.mut, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        // Dossiers
        item { SectionTitle("Tes dossiers", "Voir la liste") { vm.openView("folders") } }
        items(lib.folders.chunked(2)) { row ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { f ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(20.dp))
                        .clickable { vm.go(Screen.Detail('f', f.id)) }.padding(10.dp)) {
                        Mosaic(f.tracks, Modifier.fillMaxWidth())
                        Text(f.name, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                        Text("${Rules.count(f.tracks.size)} · ${Rules.total(f.tracks.sumOf { it.durationMs ?: 0L })}", color = c.mut, fontSize = 12.5.sp, maxLines = 1)
                        if (f.homonym || f.sd) Text(f.parent.ifEmpty { "Stockage interne" }, color = c.acc, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        // Longues écoutes
        val longs = lib.visible.filter { Rules.durGroup(it.durationMs) == Rules.DurGroup.E }.sortedBy { it.durationMs }
        if (longs.isNotEmpty()) {
            item { SectionTitle("Longues écoutes", "Tout voir") { vm.go(Screen.Detail('d', "E")) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(longs, key = { it.key }) { t ->
                        val i = lib.info(t); val r = vm.store.resume[t.key]
                        Column(Modifier.width(220.dp).clickable { vm.play(longs.map { it.key }, longs.indexOf(t), "d|E"); vm.go(Screen.Player) }) {
                            Box {
                                Cover(t, Modifier.width(220.dp).height(124.dp), corner = 18.dp, iconSize = 40.dp)
                                Text(if (r != null) "reprise ${Rules.fmt(r)}" else Rules.fmt(t.durationMs), color = Color.White, fontSize = 11.5.sp,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(9.dp)).background(Color.Black.copy(alpha = .6f)).padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                            Text(i.title, color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                            Text(i.artist ?: "Artiste inconnu", color = c.mut, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { vm.openView("titles") }, modifier = Modifier.padding(16.dp).fillMaxWidth()) {
                Icon(Icons.Rounded.LibraryMusic, null); Spacer(Modifier.width(8.dp)); Text("Voir toute la bibliothèque")
            }
        }
    }
}
