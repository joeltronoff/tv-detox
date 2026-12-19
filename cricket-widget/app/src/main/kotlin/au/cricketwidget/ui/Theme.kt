package au.cricketwidget.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import cricketwidget.core.Team

object C {
    val bg = Color(0xFF000000)
    val card = Color(0xFF1C1C1E)
    val card2 = Color(0xFF2C2C2E)
    val line = Color(0xFF3A3A3C)
    val text = Color.White
    val soft = Color(0xFFDCDCE0)
    val dim = Color(0xFFA1A1A6)
    val green = Color(0xFF30D158)
    val red = Color(0xFFFF453A)
    val blue = Color(0xFF3B82F6)
    val amber = Color(0xFFE0A030)
    val cyan = Color(0xFF58D4E6)
    val orange = Color(0xFFFF9F0A)
}

@OptIn(ExperimentalTextApi::class)
private fun interFamily(ctx: Context): FontFamily = FontFamily(
    listOf(400, 500, 600, 700, 800).map { w ->
        Font(
            path = "fonts/InterVariable.ttf", assetManager = ctx.assets, weight = FontWeight(w), style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(w)),
        )
    }
)

val LocalInter = compositionLocalOf<FontFamily> { FontFamily.Default }

@Composable
fun CricketTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val family = remember { interFamily(ctx) }
    MaterialTheme(colorScheme = darkColorScheme(background = C.bg, surface = C.card, primary = C.green, onSurface = C.text, onBackground = C.text)) {
        CompositionLocalProvider(LocalInter provides family, content = content)
    }
}

/** Approximate brand colours, used for the match header gradient. */
fun teamColor(t: Team): Color = when (t.code.uppercase()) {
    "AUS" -> Color(0xFF0B6B3A)
    "NZ" -> Color(0xFF2B2B2B)
    "ENG" -> Color(0xFF1B3A8A)
    "IND" -> Color(0xFF1D5FD0)
    "RSA", "SA" -> Color(0xFF0A7A4B)
    "PAK" -> Color(0xFF0F5B2F)
    "SL" -> Color(0xFF1F3A93)
    "WI" -> Color(0xFF7B1230)
    "AFG" -> Color(0xFF0A5CB8)
    "BAN" -> Color(0xFF0A6B4B)
    "ZIM" -> Color(0xFFB02A2A)
    "IRE" -> Color(0xFF14804F)
    "SIX" -> Color(0xFFD0178A)
    "SCO" -> Color(0xFFE08A00)
    "STA" -> Color(0xFF1FA34A)
    "STR" -> Color(0xFF1470CC)
    "HEA" -> Color(0xFF0E9E96)
    "HUR" -> Color(0xFF5B2C83)
    "THU" -> Color(0xFF7FB82A)
    "REN" -> Color(0xFFD0202F)
    else -> Color(0xFF3A3A3F)
}
