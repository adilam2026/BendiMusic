package ma.bendi.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Rules
import ma.bendi.music.data.Track

/** Morceaux d'un groupe (dossier, artiste, durée), dans l'ordre affiché. */
fun groupTracks(lib: Lib, kind: Char, id: String, desc: Boolean): List<Track> = when (kind) {
    'f' -> lib.folders.firstOrNull { it.id == id }?.tracks.orEmpty()
    'a' -> lib.artists.firstOrNull { (it.name ?: "") == id }?.tracks.orEmpty()
    'd' -> lib.visible.filter { Rules.durGroup(it.durationMs).name == id }.let { l -> if (desc) l.sortedByDescending { it.durationMs ?: -1 } else l.sortedBy { it.durationMs ?: Long.MAX_VALUE } }
    else -> lib.titles
}

@Composable
fun LibraryScreen(vm: MainVm, lib: Lib, pad: PaddingValues, onTrackMenu: (Track) -> Unit) {
    val c = LocalBm.current
    val tabs = listOf("folders" to "Dossiers", "durations" to "Durées", "artists" to "Artistes", "titles" to "Titres")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("Bibliothèque", null, big = true) }
        item {
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf2).padding(4.dp)) {
                tabs.forEach { (k, l) ->
                    val sel = vm.view == k
                    Text(l, color = if (sel) c.bg else c.ink, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) c.ink else c.surf2)
                            .clickable { vm.changeView(k) }.padding(vertical = 10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        item {
            Row(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf).clickable { vm.tab(Screen.Search) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, tint = c.mut); Spacer(Modifier.width(10.dp))
                Text("Titre, artiste, dossier, nom de fichier", color = c.mut, fontSize = 14.sp)
            }
        }
        vm.banner?.let { b -> item { Banner(b) } }
        when (vm.view) {
            "folders" -> items(lib.folders, key = { it.id }) { f ->
                GroupRow(if (f.sd) Icons.Rounded.SdCard else Icons.Rounded.Folder, null, f.name,
                    "${Rules.count(f.tracks.size)} · ${Rules.total(f.tracks.sumOf { it.durationMs ?: 0L })}",
                    if (f.homonym || f.sd) f.parent.ifEmpty { "Stockage interne" } else null) { vm.go(Screen.Detail('f', f.id)) }
            }
            "durations" -> items(Rules.DurGroup.entries.toList()) { g ->
                val ts = lib.visible.filter { Rules.durGroup(it.durationMs) == g }
                if (ts.isNotEmpty()) GroupRow(Icons.Rounded.AccessTime, null, g.label,
                    Rules.count(ts.size) + if (g != Rules.DurGroup.U) " · " + Rules.total(ts.sumOf { it.durationMs ?: 0L }) else "") { vm.go(Screen.Detail('d', g.name)) }
            }
            "artists" -> items(lib.artists, key = { it.name ?: "\u0000" }) { a ->
                GroupRow(if (a.name == null) Icons.Rounded.Person else null, a.name?.trim()?.firstOrNull()?.uppercase(), a.label,
                    "${Rules.count(a.tracks.size)} · ${Rules.total(a.tracks.sumOf { it.durationMs ?: 0L })}") { vm.go(Screen.Detail('a', a.name ?: "")) }
            }
            else -> {
                item { Text("${Rules.count(lib.titles.size)}, de A à Z", color = c.mut, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                itemsIndexed(lib.titles, key = { _, t -> t.key }) { i, t ->
                    TrackRow(t, lib, vm.curKey == t.key, onClick = { vm.play(lib.titles.map { it.key }, i, "t|"); vm.go(Screen.Player) }, onMenu = { onTrackMenu(t) })
                }
            }
        }
    }
}

@Composable
fun DetailScreen(vm: MainVm, lib: Lib, s: Screen.Detail, pad: PaddingValues, onTrackMenu: (Track) -> Unit, onFolderMenu: (String) -> Unit) {
    val c = LocalBm.current
    val ts = groupTracks(lib, s.kind, s.id, vm.durDesc)
    val folder = if (s.kind == 'f') lib.folders.firstOrNull { it.id == s.id } else null
    val name = when (s.kind) { 'f' -> folder?.name ?: "Dossier"; 'a' -> s.id.ifEmpty { "Artiste inconnu" }; else -> runCatching { Rules.DurGroup.valueOf(s.id).label }.getOrDefault("") }
    val sub = when (s.kind) {
        'f' -> (if (folder?.sd == true) "" else "Stockage interne › ") + (folder?.id?.substringAfter('|')?.trimEnd('/')?.replace("/", " › ") ?: "")
        'a' -> if (s.id.isEmpty()) "Morceaux sans artiste connu, aussi présents dans Dossiers, Durées et Titres" else "Artiste"
        else -> "Groupe calculé sur la durée réelle"
    }
    val src = "${s.kind}|${s.id}"
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("", { vm.back() }) { if (s.kind == 'f') IconButton(onClick = { onFolderMenu(s.id) }) { Icon(Icons.Rounded.MoreVert, "Actions du dossier", tint = c.ink) } } }
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (s.kind == 'f' && ts.isNotEmpty()) Mosaic(ts, Modifier.size(112.dp).padding(bottom = 12.dp))
                Text(name, style = Display.copy(fontSize = 28.sp), color = c.ink)
                Text(sub, color = c.mut, fontSize = 13.5.sp, modifier = Modifier.padding(top = 4.dp))
                Text("${Rules.count(ts.size)} · ${Rules.total(ts.sumOf { it.durationMs ?: 0L })}" + if (ts.any { it.durationMs == null }) " connues" else "", color = c.mut, fontSize = 13.5.sp)
            }
        }
        if (ts.isEmpty()) { item { Text("Plus aucun morceau visible ici.", color = c.mut, modifier = Modifier.padding(20.dp)) }; return@LazyColumn }
        item {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { vm.play(ts.map { it.key }, 0, src); vm.go(Screen.Player) }) { Icon(Icons.Rounded.PlayArrow, null); Text("Lire tout") }
                OutlinedButton(onClick = { vm.play(ts.map { it.key }, (ts.indices).random(), src, shuffled = true); vm.go(Screen.Player) }) { Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Aléatoire") }
            }
        }
        if (s.kind == 'd') item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !vm.durDesc, onClick = { vm.setDurOrder(false) }, label = { Text("Du plus court") })
                FilterChip(selected = vm.durDesc, onClick = { vm.setDurOrder(true) }, label = { Text("Du plus long") })
            }
        }
        itemsIndexed(ts, key = { _, t -> t.key }) { i, t ->
            TrackRow(t, lib, vm.curKey == t.key, onClick = { vm.play(ts.map { it.key }, i, src); vm.go(Screen.Player) }, onMenu = { onTrackMenu(t) })
        }
    }
}

@Composable
fun SearchScreen(vm: MainVm, lib: Lib, pad: PaddingValues, onTrackMenu: (Track) -> Unit) {
    val c = LocalBm.current
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val folders = if (q.isBlank()) emptyList() else lib.folders.filter { Rules.matches(q, it.name, it.parent) }
    val artists = if (q.isBlank()) emptyList() else lib.artists.filter { it.name != null && Rules.matches(q, it.name) }
    val tracks = if (q.isBlank()) emptyList() else lib.titles.filter { t -> val i = lib.info(t); Rules.matches(q, i.title, i.artist, t.fileName, t.relPath) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item {
            OutlinedTextField(q, { q = it }, Modifier.padding(16.dp).fillMaxWidth().focusRequester(focus), singleLine = true,
                placeholder = { Text("Titre, artiste, dossier, fichier…") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Effacer") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(focusedContainerColor = c.surf, unfocusedContainerColor = c.surf))
        }
        if (q.isBlank()) item { Text("Les accents et les voyelles arabes sont ignorés : « edith » trouve « Édith », « كلثوم » trouve « كُلثوم ».", color = c.mut, fontSize = 13.5.sp, modifier = Modifier.padding(horizontal = 20.dp)) }
        else if (folders.isEmpty() && artists.isEmpty() && tracks.isEmpty()) item { Text("Aucun résultat pour « $q ».", color = c.mut, modifier = Modifier.padding(20.dp)) }
        if (folders.isNotEmpty()) { item { SectionTitle("Dossiers") }; items(folders, key = { "f" + it.id }) { f -> GroupRow(Icons.Rounded.Folder, null, f.name, Rules.count(f.tracks.size), f.parent.ifEmpty { null }) { vm.go(Screen.Detail('f', f.id)) } } }
        if (artists.isNotEmpty()) { item { SectionTitle("Artistes") }; items(artists, key = { "a" + it.name }) { a -> GroupRow(null, a.name?.firstOrNull()?.uppercase(), a.label, Rules.count(a.tracks.size)) { vm.go(Screen.Detail('a', a.name ?: "")) } } }
        if (tracks.isNotEmpty()) {
            item { SectionTitle("Morceaux") }
            itemsIndexed(tracks.take(200), key = { _, t -> "t" + t.key }) { i, t ->
                TrackRow(t, lib, vm.curKey == t.key, onClick = { vm.play(tracks.map { it.key }, i, "s|$q"); vm.go(Screen.Player) }, onMenu = { onTrackMenu(t) },
                    sub = (lib.artist(t) ?: "Artiste inconnu") + " · " + t.relPath.trimEnd('/').substringAfterLast('/'))
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
