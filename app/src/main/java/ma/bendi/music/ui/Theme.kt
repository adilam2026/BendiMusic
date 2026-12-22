package ma.bendi.music.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Couleurs tirées du logo : crème, noir, vert du casque. */
@Immutable
data class BmColors(
    val bg: Color, val surf: Color, val surf2: Color, val ink: Color, val mut: Color, val line: Color,
    val acc: Color, val accSoft: Color, val accInk: Color, val brand: Color, val dark: Boolean,
)

val LightBm = BmColors(
    bg = Color(0xFFF7F3E8), surf = Color(0xFFFFFFFF), surf2 = Color(0xFFEDE6D6), ink = Color(0xFF161616),
    mut = Color(0xFF5A564C), line = Color(0xFFE3DCCB), acc = Color(0xFF14843A), accSoft = Color(0xFFDCF0E1),
    accInk = Color.White, brand = Color(0xFF22B450), dark = false,
)
val DarkBm = BmColors(
    bg = Color(0xFF0C100E), surf = Color(0xFF151B18), surf2 = Color(0xFF212925), ink = Color(0xFFF2F0E8),
    mut = Color(0xFFA5ADA8), line = Color(0xFF28312C), acc = Color(0xFF34D167), accSoft = Color(0xFF16341F),
    accInk = Color(0xFF07120B), brand = Color(0xFF22B450), dark = true,
)

val LocalBm = staticCompositionLocalOf { LightBm }

val Display = TextStyle(fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp)

@Composable
fun BendiTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val c = if (dark) DarkBm else LightBm
    val scheme = if (dark) darkColorScheme(
        primary = c.acc, onPrimary = c.accInk, background = c.bg, onBackground = c.ink, surface = c.surf, onSurface = c.ink,
        surfaceVariant = c.surf2, onSurfaceVariant = c.mut, outline = c.line, secondaryContainer = c.accSoft, onSecondaryContainer = c.acc,
        surfaceContainer = c.surf, surfaceContainerHigh = c.surf, surfaceContainerHighest = c.surf2,
    ) else lightColorScheme(
        primary = c.acc, onPrimary = c.accInk, background = c.bg, onBackground = c.ink, surface = c.surf, onSurface = c.ink,
        surfaceVariant = c.surf2, onSurfaceVariant = c.mut, outline = c.line, secondaryContainer = c.accSoft, onSecondaryContainer = c.acc,
        surfaceContainer = c.surf, surfaceContainerHigh = c.surf, surfaceContainerHighest = c.surf2,
    )
    CompositionLocalProvider(LocalBm provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
