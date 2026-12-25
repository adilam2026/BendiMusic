package ma.bendi.music.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ma.bendi.music.R
import ma.bendi.music.data.Track

private object Thumbs {
    val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    val missing = HashSet<String>()
    /** Logo BendiMusic, décodé une seule fois, pour les morceaux sans pochette. */
    var logo: ImageBitmap? = null
}

val HUES = listOf(
    Color(0xFF22B450) to Color(0xFF0B4D22), Color(0xFF161616) to Color(0xFF4A4A44), Color(0xFFD9622B) to Color(0xFFF2C14E),
    Color(0xFF1F4FD1) to Color(0xFF6FA8FF), Color(0xFF8A2F5E) to Color(0xFFF29BB9), Color(0xFF0F766E) to Color(0xFF7FD8C4),
    Color(0xFF5B4220) to Color(0xFFD4AB6A), Color(0xFF0B4D22) to Color(0xFF9FE0B4),
)

fun hueFor(key: String): Pair<Color, Color> = HUES[(key.hashCode() and 0x7fffffff) % HUES.size]

/** Pochette du morceau si le fichier en contient une, sinon le logo BendiMusic. */
@Composable
fun Cover(t: Track?, modifier: Modifier = Modifier, corner: Dp = 14.dp, iconSize: Dp = 28.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(initialValue = t?.let { Thumbs.cache.get(it.key) }, t?.key) {
        if (t == null || value != null || t.key in Thumbs.missing) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.loadThumbnail(Uri.parse(t.uri), Size(320, 320), null) }.getOrNull()
        }?.also { Thumbs.cache.put(t.key, it) } ?: run { Thumbs.missing += t.key; null }
    }
    val shape = RoundedCornerShape(corner)
    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            if (t != null) {
                val logo = Thumbs.logo ?: BitmapFactory.decodeResource(ctx.resources, R.drawable.cover_default).asImageBitmap().also { Thumbs.logo = it }
                Image(logo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                val c1 = LocalBm.current.surf2
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c1, c1))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(iconSize))
                }
            }
        }
    }
}

/** Mosaïque de 4 pochettes pour un dossier. */
@Composable
fun Mosaic(tracks: List<Track>, modifier: Modifier = Modifier, corner: Dp = 14.dp) {
    val four = (0 until 4).map { tracks.getOrNull(it) }
    Column(modifier.aspectRatio(1f).clip(RoundedCornerShape(corner)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (r in 0..1) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (c in 0..1) Cover(four[r * 2 + c], Modifier.weight(1f).fillMaxHeight(), corner = 0.dp, iconSize = 18.dp)
        }
    }
}
