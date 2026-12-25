package app.nachzug.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.nachzug.R
import app.nachzug.core.Quality

val Ground = Color(0xFF171B22)
val Surface1 = Color(0xFF1F252E)
val Surface2 = Color(0xFF2B333F)
val Surface3 = Color(0xFF3B4655)
val Ink = Color(0xFFF1F4F8)
val Soft = Color(0xFFD0D7E1)
val Muted = Color(0xFFA3AEBD)
val Faint = Color(0xFF687485)
val Go = Color(0xFF7FB2F0)
val OnGo = Color(0xFF0C1522)
val WhiteSide = Color(0xFFF2F4F7)
val BlackSide = Color(0xFF0B0E13)
val LightSquare = Color(0xFFE4E8EE)
val DarkSquare = Color(0xFF7088A6)

val Quality.color
    get() = when (this) {
        Quality.BRILLIANT -> Color(0xFF1FAFA4)
        Quality.GREAT -> Color(0xFF8F7BE8)
        Quality.BEST -> Color(0xFF4FB477)
        Quality.EXCELLENT -> Color(0xFF8CC66B)
        Quality.GOOD -> Color(0xFF8FAE9B)
        Quality.BOOK -> Color(0xFFB0875F)
        Quality.FORCED -> Color(0xFF8590A0)
        Quality.INACCURACY -> Color(0xFFEDBB33)
        Quality.MISTAKE -> Color(0xFFEA8A32)
        Quality.MISS -> Color(0xFFEE6A5B)
        Quality.BLUNDER -> Color(0xFFD2352F)
    }

@OptIn(ExperimentalTextApi::class)
/** Atkinson Hyperlegible Next, designed for legibility. */
val AppFont = FontFamily(listOf(400, 500, 600, 700).map {
    Font(R.font.atkinson, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

@Composable
fun Theme(content: @Composable () -> Unit) {
    MaterialTheme(darkColorScheme(primary = Go, onPrimary = OnGo, background = Ground, surface = Surface1, onSurface = Ink, surfaceContainerHigh = Surface2)) {
        CompositionLocalProvider(
            LocalContentColor provides Ink,
            LocalTextStyle provides TextStyle(fontFamily = AppFont, fontSize = 15.sp, lineHeight = 21.sp, fontFeatureSettings = "tnum"),
            content = content,
        )
    }
}
