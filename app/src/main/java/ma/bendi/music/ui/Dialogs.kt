package ma.bendi.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Repo
import ma.bendi.music.data.Rules
import ma.bendi.music.data.ScanReport
import ma.bendi.music.data.Source
import ma.bendi.music.data.Track

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalBm.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.ink); Spacer(Modifier.width(16.dp)); Text(label, color = c.ink, fontSize = 15.5.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMenu(vm: MainVm, lib: Lib, t: Track, onFiche: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalBm.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surf) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 8.dp)) {
            Text(lib.title(t), color = c.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text((lib.artist(t) ?: "Artiste inconnu") + " · " + Rules.fmt(t.durationMs), color = c.mut, fontSize = 13.sp)
        }
        SheetRow(Icons.Rounded.PlaylistAdd, "Lire ensuite") { vm.playNext(t); onDismiss() }
        SheetRow(Icons.Rounded.Edit, "Fiche du morceau et correction") { onFiche() }
        SheetRow(Icons.Rounded.Folder, "Ouvrir le dossier") { vm.go(Screen.Detail('f', t.folderId)); onDismiss() }
        SheetRow(Icons.Rounded.VisibilityOff, "Masquer ce morceau") { Repo.hide(t.key); vm.toasts.tryEmit("Morceau masqué. Retrouve-le dans Réglages › Éléments masqués."); onDismiss() }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FicheDialog(lib: Lib, t: Track, onDismiss: () -> Unit) {
    val c = LocalBm.current
    val info = lib.info(t)
    var title by remember { mutableStateOf(info.title) }
    var artist by remember { mutableStateOf(info.artist ?: "") }
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surf,
        title = { Text("Fiche du morceau", color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Fichier : ${t.fileName}", color = c.mut, fontSize = 13.sp)
                Text("Emplacement : " + (if (t.sd) "Carte SD › " else "Stockage interne › ") + t.relPath.trimEnd('/').replace("/", " › "), color = c.mut, fontSize = 13.sp)
                Text("Durée : ${Rules.fmt(t.durationMs)} · Source du nom : " + when (info.source) { Source.CORRECTION -> "ta correction"; Source.TAG -> "étiquette du fichier"; Source.FILE -> "nom du fichier" }, color = c.mut, fontSize = 13.sp)
                if (info.ambiguous.isNotEmpty()) {
                    Text("Le nom du fichier peut se lire de deux façons :", color = c.ink, fontSize = 13.5.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        info.ambiguous.forEach { (ti, a) -> AssistChip(onClick = { artist = a; title = ti }, label = { Text("$a — $ti", fontSize = 12.sp) }) }
                    }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Titre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(artist, { artist = it }, label = { Text("Artiste") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (info.source == Source.CORRECTION) TextButton(onClick = { Repo.correct(t.key, null, null); onDismiss() }) { Text("Revenir au nom d’origine") }
            }
        },
        confirmButton = { TextButton(onClick = { Repo.correct(t.key, title.trim().ifEmpty { null }, artist.trim().ifEmpty { null }); onDismiss() }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderMenu(vm: MainVm, id: String, onDismiss: () -> Unit) {
    val c = LocalBm.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surf) {
        SheetRow(Icons.Rounded.VisibilityOff, "Masquer ce dossier") {
            Repo.hideFolder(id); vm.toasts.tryEmit("Dossier masqué. Retrouve-le dans Réglages › Éléments masqués."); onDismiss(); vm.back()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ScanResultDialog(r: ScanReport, onDismiss: () -> Unit) {
    val c = LocalBm.current
    val s = "%.1f".format(r.seconds).replace('.', ',')
    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surf,
        title = { Text("Analyse terminée en $s s", color = c.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${Rules.count(r.total)} dans ta bibliothèque.", color = c.ink)
                Text(if (r.added.isEmpty()) "Aucun nouveau morceau." else "${r.added.size} ${if (r.added.size > 1) "nouveaux" else "nouveau"} : " + r.added.take(3).joinToString(", ") { it.fileName } + if (r.added.size > 3) "…" else "", color = c.mut, fontSize = 14.sp)
                if (r.removed.isNotEmpty()) Text("${r.removed.size} ${if (r.removed.size > 1) "fichiers ont disparu" else "fichier a disparu"} du téléphone.", color = c.mut, fontSize = 14.sp)
                if (r.moved.isNotEmpty()) Text("${r.moved.size} ${if (r.moved.size > 1) "morceaux déplacés" else "morceau déplacé"}, tes corrections sont gardées.", color = c.mut, fontSize = 14.sp)
                if (r.duplicates > 0) Text("${r.duplicates} doublons possibles.", color = c.mut, fontSize = 14.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } })
}

@Composable
fun ResumeDialog(vm: MainVm, lib: Lib, p: MainVm.PendingPlay) {
    val c = LocalBm.current
    val t = lib.byKey[p.keys[p.index]]
    AlertDialog(onDismissRequest = { vm.askResume = null }, containerColor = c.surf,
        title = { Text("Reprendre là où tu t’étais arrêté ?", color = c.ink) },
        text = { Text((t?.let { lib.title(it) } ?: "") + " · tu étais à ${Rules.fmt(p.resumeAt)}" + (t?.durationMs?.let { " sur ${Rules.fmt(it)}" } ?: ""), color = c.mut) },
        confirmButton = { TextButton(onClick = { vm.answerResume(true) }) { Text("Reprendre à ${Rules.fmt(p.resumeAt)}") } },
        dismissButton = { TextButton(onClick = { vm.answerResume(false) }) { Text("Depuis le début") } })
}
