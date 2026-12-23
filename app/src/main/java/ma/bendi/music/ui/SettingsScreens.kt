package ma.bendi.music.ui

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.bendi.music.BuildConfig
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Repo
import ma.bendi.music.data.Rules
import ma.bendi.music.data.folderPath

@Composable
private fun Card(content: @Composable () -> Unit) {
    val c = LocalBm.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surf)) { content() }
}

@Composable
private fun SetRow(icon: ImageVector, title: String, sub: String?, onClick: (() -> Unit)?, trailing: @Composable () -> Unit = { if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = LocalBm.current.mut) }) {
    val c = LocalBm.current
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.acc); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (sub != null) Text(sub, color = c.mut, fontSize = 13.sp)
        }
        trailing()
    }
}

@Composable
fun SettingsScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    val store = Repo.store
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.addFolder(uri) }
    val last = store.lastScan
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("Réglages", null, big = true) }
        item { SectionTitle("Analyse de la musique") }
        item {
            Card {
                SetRow(Icons.Rounded.Refresh, if (vm.manualScanning) "Analyse en cours…" else "Analyser maintenant",
                    if (last > 0) "Dernière analyse " + DateUtils.getRelativeTimeSpanString(last).toString().lowercase() + " · " + "%.1f".format(store.lastScanSeconds).replace('.', ',') + " s" else "Jamais lancée",
                    if (vm.manualScanning) null else ({ vm.manualScan() }), trailing = {})
                SetRow(Icons.Rounded.Refresh, "Analyse automatique chaque semaine", "Se lance quand la batterie n’est pas faible", null) {
                    Switch(vm.autoWeekly, { vm.setAuto(it) }, colors = SwitchDefaults.colors(checkedTrackColor = c.acc))
                }
                SetRow(Icons.Rounded.CreateNewFolder, "Ajouter un dossier", "Pour un dossier que le téléphone n’indexe pas" + if (store.extraFolders.isNotEmpty()) " · ${store.extraFolders.size} ajouté(s)" else "", { pick.launch(null) })
            }
        }
        item { SectionTitle("Ce qui est affiché") }
        item {
            Card {
                SetRow(Icons.Rounded.HelpOutline, "À vérifier", if (lib.review.isEmpty()) "Rien à vérifier" else Rules.count(lib.review.size) + " à trier", { vm.go(Screen.Review) })
                SetRow(Icons.Rounded.VisibilityOff, "Éléments masqués", "${lib.hidden.size} morceau(x), ${lib.hiddenFolders.size} dossier(s)", { vm.go(Screen.Hidden) })
                SetRow(Icons.Rounded.Folder, "Dossiers exclus", "${lib.manualFolders.size} choisi(s) par toi, ${lib.autoFolders.size} automatique(s)", { vm.go(Screen.ExclFolders) })
                SetRow(Icons.Rounded.Block, "Exclusions automatiques", "Appels, vocaux, dictaphone, moins de 2 min · ${lib.excluded.values.sum()} fichiers", { vm.go(Screen.Excl) })
            }
        }
        item { SectionTitle("Apparence") }
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "Comme le téléphone", "light" to "Clair", "dark" to "Sombre").forEach { (k, l) ->
                    FilterChip(selected = vm.theme == k, onClick = { vm.changeTheme(k) }, label = { Text(l) })
                }
            }
        }
        item { SectionTitle("À propos") }
        item {
            Card {
                Column(Modifier.padding(16.dp)) {
                    Logo(Modifier.height(34.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = c.mut, fontSize = 13.sp)
                    Text("Tout reste sur ton téléphone : aucune connexion internet, aucun compte.", color = c.mut, fontSize = 13.sp)
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun ReviewScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("À vérifier", { vm.back() }) }
        item { Text("Ces fichiers audio ne sont pas marqués comme musique par le téléphone. Choisis s’ils vont dans ta bibliothèque.", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        if (lib.review.isEmpty()) item { Text("Tout est trié.", color = c.mut, modifier = Modifier.padding(20.dp)) }
        items(lib.review, key = { it.key }) { t ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf).padding(14.dp)) {
                Text(t.fileName, color = c.ink, fontWeight = FontWeight.SemiBold)
                Text(t.relPath.trimEnd('/').replace("/", " › ") + " · " + Rules.fmt(t.durationMs), color = c.mut, fontSize = 12.5.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { Repo.decide(t.key, true) }) { Text("Ajouter") }
                    OutlinedButton(onClick = { Repo.decide(t.key, false) }) { Text("Masquer") }
                }
            }
        }
    }
}

@Composable
fun HiddenScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("Éléments masqués", { vm.back() }) }
        if (lib.hidden.isEmpty() && lib.hiddenFolders.isEmpty()) item { Text("Rien n’est masqué.", color = c.mut, modifier = Modifier.padding(20.dp)) }
        if (lib.hiddenFolders.isNotEmpty()) item { SectionTitle("Dossiers") }
        items(lib.hiddenFolders, key = { "f$it" }) { id ->
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Folder, null, tint = c.mut); Spacer(Modifier.width(12.dp))
                Text(id.substringAfter('|').trimEnd('/').replace("/", " › "), color = c.ink, modifier = Modifier.weight(1f))
                TextButton(onClick = { Repo.unhideFolder(id) }) { Text("Réafficher") }
            }
        }
        if (lib.hidden.isNotEmpty()) item { SectionTitle("Morceaux") }
        items(lib.hidden, key = { "t" + it.key }) { t ->
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(lib.title(t), color = c.ink); Text(t.fileName, color = c.mut, fontSize = 12.sp)
                }
                TextButton(onClick = { Repo.unhide(t.key) }) { Text("Réafficher") }
            }
        }
    }
}

@Composable
fun ExclScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("Exclusions automatiques", { vm.back() }) }
        item { Text("Ces fichiers ne sont pas montrés. La règle regarde le dossier, le nom du fichier et l’artiste, jamais le seul format. Pour réafficher un dossier : Réglages › Dossiers exclus.", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        items(Rules.Excl.entries.toList()) { e ->
            Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(e.label, color = c.ink, modifier = Modifier.weight(1f))
                Text("${lib.excluded[e] ?: 0}", color = c.mut)
            }
        }
    }
}

@Composable
private fun FolderLine(id: String, sub: String?, action: String, onAction: () -> Unit) {
    val c = LocalBm.current
    Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Folder, null, tint = c.mut); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(folderPath(id), color = c.ink, fontSize = 15.sp)
            if (sub != null) Text(sub, color = c.mut, fontSize = 12.5.sp)
        }
        TextButton(onClick = onAction) { Text(action) }
    }
}

/** Réglages › Dossiers exclus : choix manuels, exclusions automatiques et dossiers réautorisés. */
@Composable
fun ExclFoldersScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("Dossiers exclus", { vm.back() }) }
        item { Text("Un dossier exclu disparaît de l’application avec ses sous-dossiers. Les fichiers restent sur ton téléphone.", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        item { Button(onClick = { vm.go(Screen.PickFolder) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) { Text("Exclure un dossier") } }
        item { SectionTitle("Exclus par toi") }
        if (lib.manualFolders.isEmpty()) item { Text("Aucun pour l’instant.", color = c.mut, modifier = Modifier.padding(horizontal = 20.dp)) }
        items(lib.manualFolders, key = { "m$it" }) { id -> FolderLine(id, null, "Réafficher") { Repo.includeFolder(id) } }
        if (lib.allowedFolders.isNotEmpty()) {
            item { SectionTitle("Toujours affichés") }
            items(lib.allowedFolders, key = { "o$it" }) { id -> FolderLine(id, "Ignore les exclusions automatiques", "Annuler") { Repo.disallowFolder(id) } }
        }
        item { SectionTitle("Exclus automatiquement") }
        if (lib.autoFolders.isEmpty()) item { Text("Aucun dossier concerné.", color = c.mut, modifier = Modifier.padding(horizontal = 20.dp)) }
        items(lib.autoFolders, key = { "a" + it.id }) { f ->
            FolderLine(f.id, f.reason.label + " · " + if (f.count < f.total) "${f.count} sur ${f.total} fichiers, le reste est affiché" else f.count.toString() + if (f.count > 1) " fichiers" else " fichier", "Afficher") { Repo.allowFolder(f.id) }
        }
    }
}

@Composable
fun PickFolderScreen(vm: MainVm, lib: Lib, pad: PaddingValues) {
    val c = LocalBm.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
        item { TopBar("Exclure un dossier", { vm.back() }) }
        item { Text("Tous les dossiers qui contiennent de l’audio affiché.", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        if (lib.anyFolders.isEmpty()) item { Text("Aucun dossier à exclure.", color = c.mut, modifier = Modifier.padding(20.dp)) }
        items(lib.anyFolders, key = { it.id }) { f ->
            FolderLine(f.id, f.count.toString() + if (f.count > 1) " fichiers" else " fichier", "Exclure") {
                Repo.excludeFolder(f.id); vm.toasts.tryEmit("Dossier exclu.")
            }
        }
    }
}
