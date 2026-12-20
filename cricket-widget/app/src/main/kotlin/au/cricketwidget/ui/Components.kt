package au.cricketwidget.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.cricketwidget.Logos
import cricketwidget.core.Display
import cricketwidget.core.Format
import cricketwidget.core.MatchSummary
import cricketwidget.core.Phase
import cricketwidget.core.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun Txt(
    text: String, size: Int = 15, weight: Int = 400, color: Color = C.text, modifier: Modifier = Modifier,
    align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, spacing: Float = 0f,
) {
    Text(
        text, modifier, color = color, fontSize = size.sp, fontWeight = FontWeight(weight), fontFamily = LocalInter.current,
        textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis, letterSpacing = spacing.sp,
        style = TextStyle(fontFeatureSettings = "tnum", lineHeight = (size * 1.3f).sp),
    )
}

@Composable
fun Logo(url: String, code: String, size: Dp) {
    val ctx = LocalContext.current
    // State is keyed by url, so a reused row never keeps the previous team's image.
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(Logos.peek(url)?.asImageBitmap()) }
    LaunchedEffect(url) {
        if (bmp == null) bmp = withContext(Dispatchers.IO) { Logos.byUrl(ctx, url)?.asImageBitmap() }
    }
    val b = bmp
    if (b != null) {
        Image(b, null, Modifier.size(size), contentScale = ContentScale.Fit)
    } else {
        Box(Modifier.size(size).clip(CircleShape).background(C.card2), contentAlignment = Alignment.Center) {
            Txt(code.take(3), (size.value * 0.28f).toInt().coerceAtLeast(9), 700, C.soft)
        }
    }
}

@Composable
fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, size: Int = 13) {
    Box(modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 11.dp, vertical = 4.dp)) {
        Txt(text, size, 600, fg, maxLines = 1)
    }
}

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
private val DAY_TIME = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.getDefault())
fun dayText(ms: Long): String = DAY.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
fun dayTimeText(ms: Long): String = DAY_TIME.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
fun timeText(ms: Long): String =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

fun formatPill(m: MatchSummary): Pair<String, Color> = when {
    m.isBbl -> "BBL" to Color(0xFFFF4FA3)
    m.format == Format.TEST -> "Test" to C.orange
    m.format == Format.ODI -> "ODI" to Color(0xFFBF8CF2)
    else -> "T20I" to C.orange
}

@Composable
fun StatusPill(m: MatchSummary) {
    when (m.phase) {
        Phase.LIVE -> Pill(if (m.format == Format.TEST && m.matchDay > 0) "Live \u00B7 Day ${m.matchDay}" else "Live", C.green, Color.Black)
        Phase.BREAK -> Pill(m.statusText.lowercase().replaceFirstChar { it.uppercase() }, C.blue, Color.White)
        Phase.COMPLETE -> Pill("Result", Color(0xFF4A3A14), C.amber)
        Phase.UPCOMING -> Pill("Upcoming", C.cyan, Color(0xFF053B44))
    }
}

@Composable
fun TeamRow(m: MatchSummary, t: Team) {
    val has = m.inningsOf(t.id).isNotEmpty()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(t.logoUrl, t.code, 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(t.name, 18, 600, maxLines = 1)
            Txt(t.code, 13, 400, C.dim)
        }
        if (has) {
            Column(horizontalAlignment = Alignment.End) {
                val v = Display.scoreView(m, t.id)
                if (v.prior.isNotBlank()) Txt(v.prior, 12, 600, C.dim)
                if (v.demoted) Txt(v.main, 17, 600, C.dim) else Txt(v.main, 24, 700)
                val ov = Display.overs(m, t.id)
                val rr = Display.runRate(m, t.id)
                if (ov.isNotEmpty()) Txt((if (rr.isNotEmpty()) "RR $rr  " else "") + "Ov $ov", 12, 400, C.dim)
            }
        } else if (m.phase == Phase.UPCOMING || m.phase == Phase.LIVE) {
            Txt("Yet to bat", 17, 400, C.dim)
        }
    }
}

@Composable
fun MatchCard(m: MatchSummary, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.clip(shape).background(C.card)
            .then(if (selected) Modifier.border(2.dp, C.blue, shape) else Modifier)
            .clickable(onClick = onClick).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (label, color) = formatPill(m)
            Pill(label, color, Color.Black)
            Spacer(Modifier.width(8.dp))
            StatusPill(m)
            Spacer(Modifier.weight(1f))
            if (m.phase == Phase.UPCOMING) Pill(dayTimeText(m.startMillis), C.blue, Color.White)
        }
        Spacer(Modifier.height(10.dp))
        Txt(m.title, 15, 400, C.dim, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        TeamRow(m, m.home)
        TeamRow(m, m.away)
        Spacer(Modifier.height(6.dp))
        val foot = when (m.phase) {
            Phase.UPCOMING -> Display.startLine(m, ZoneId.systemDefault())
            Phase.COMPLETE -> m.resultText.ifBlank { m.statusText }
            else -> (Display.chaseLine(m) ?: m.resultText).ifBlank { m.venue }
        }
        if (foot.isNotBlank()) Txt(foot, 14, if (m.phase == Phase.COMPLETE) 600 else 400, if (m.phase == Phase.COMPLETE) C.text else C.dim, maxLines = 2)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Txt(text, 22, 700, modifier = modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp))
}

/** Rounded segmented switch, used for Results/Today/Upcoming and BBL/ICC. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(C.card).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (i == selected) C.card2 else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Txt(o, 15, if (i == selected) 700 else 500, if (i == selected) C.text else C.dim, maxLines = 1) }
        }
    }
}

@Composable
fun FilterPill(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) C.text else C.card).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) { Txt(text, 14, 600, if (on) Color.Black else C.soft, maxLines = 1) }
}

private data class NavItem(val label: String, val icon: ImageVector)

/** Floating translucent pill, the same size folded and unfolded. */
@Composable
fun GlassNav(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(36.dp)
    val items = remember {
        listOf(
            NavItem("Home", Icons.Filled.Home),
            NavItem("Matches", Icons.Filled.DateRange),
            NavItem("Ladder", Icons.AutoMirrored.Filled.List),
        )
    }
    Row(
        modifier.fillMaxWidth(0.92f).widthIn(max = 372.dp).height(70.dp)
            .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xCC3C3C41), Color(0xCC1B1B1F))))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x80FFFFFF), Color(0x1AFFFFFF))), shape)
            .padding(7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, it ->
            val on = i == selected
            Column(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(30.dp))
                    .background(if (on) Color(0x38FFFFFF) else Color.Transparent)
                    .clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(it.icon, it.label, Modifier.size(24.dp), tint = if (on) Color.White else Color(0xB8FFFFFF))
                Txt(it.label, 12, 600, if (on) Color.White else Color(0xB8FFFFFF), maxLines = 1)
            }
        }
    }
}
