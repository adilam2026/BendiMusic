package ma.bendi.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ma.bendi.music.data.Lib
import ma.bendi.music.data.Rules
import ma.bendi.music.data.Track

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, big: Boolean = false, actions: @Composable () -> Unit = {}) {
    val c = LocalBm.current
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 4.dp, top = 8.dp, bottom = 4.dp).height(56.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour", tint = c.ink) }
        Text(title, style = if (big) Display.copy(fontSize = 30.sp) else Display.copy(fontSize = 20.sp, fontStyle = null, fontWeight = FontWeight.Bold),
            color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun TrackRow(t: Track, lib: Lib, current: Boolean, onClick: () -> Unit, onMenu: () -> Unit, sub: String? = null) {
    val c = LocalBm.current; val i = lib.info(t)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(t, Modifier.size(48.dp), corner = 12.dp, iconSize = 20.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(i.title, color = if (current) c.acc else c.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub ?: (i.artist ?: "Artiste inconnu"), color = c.mut, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(Rules.fmt(t.durationMs), color = c.mut, fontSize = 12.5.sp)
        IconButton(onClick = onMenu) { Icon(Icons.Rounded.MoreVert, "Actions pour ${i.title}", tint = c.mut) }
    }
}

@Composable
fun GroupRow(icon: ImageVector?, letter: String?, title: String, sub: String, third: String? = null, onClick: () -> Unit) {
    val c = LocalBm.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.accSoft), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = c.acc) else Text(letter ?: "", color = c.acc, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = c.mut, fontSize = 13.sp)
            if (third != null) Text(third, color = c.acc, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = LocalBm.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) Text(action, color = c.acc, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onAction).padding(8.dp))
    }
}

@Composable
fun Pill(text: String) {
    val c = LocalBm.current
    Text(text, color = c.mut, fontSize = 12.5.sp, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.surf)
        .border(1.dp, c.line, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 4.dp))
}

@Composable
fun Banner(text: String, icon: ImageVector? = null) {
    val c = LocalBm.current
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.accSoft).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = c.acc); Spacer(Modifier.width(10.dp)) }
        Text(text, color = c.ink, fontSize = 13.5.sp)
    }
}

@Composable
fun Dot(color: androidx.compose.ui.graphics.Color) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) }

val rowGap = Arrangement.spacedBy(10.dp)
