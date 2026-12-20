package au.cricketwidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import au.cricketwidget.Http
import cricketwidget.core.Ball
import cricketwidget.core.BallKind
import cricketwidget.core.CommentaryItem
import cricketwidget.core.CricketRepository
import cricketwidget.core.Display
import cricketwidget.core.Format
import cricketwidget.core.FullScorecard
import cricketwidget.core.InningsCard
import cricketwidget.core.MatchSummary
import cricketwidget.core.Phase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(C.card).padding(18.dp), content = content)
}

@Composable
fun BallChip(b: Ball, size: Dp = 30.dp) {
    val bg = when (b.kind) {
        BallKind.FOUR -> C.blue; BallKind.SIX -> Color(0xFF3FC45A); BallKind.WICKET -> Color(0xFFE5483F)
        BallKind.EXTRA -> C.cyan; BallKind.RUNS -> Color(0xFF48484A); BallKind.DOT -> Color(0xFF2C2C2E)
    }
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        val label = if (b.kind == BallKind.DOT) "\u2022" else b.label
        Txt(label, (size.value * if (label.length > 1) 0.36f else 0.46f).toInt(), 700, if (b.kind == BallKind.EXTRA) Color(0xFF053B44) else Color.White, maxLines = 1)
    }
}

private fun shortTitle(m: MatchSummary): String = m.title.substringAfter(", ", m.title)

@Composable
fun MatchDetail(m: MatchSummary, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val live = m.phase == Phase.LIVE || m.phase == Phase.BREAK
    var tab by rememberSaveable(m.fixtureId) { mutableIntStateOf(0) }
    var scSel by rememberSaveable(m.fixtureId) { mutableIntStateOf(-1) }
    var cmSel by rememberSaveable(m.fixtureId) { mutableIntStateOf(0) }
    var card by remember(m.fixtureId) { mutableStateOf<FullScorecard?>(null) }
    var cardFailed by remember(m.fixtureId) { mutableStateOf(false) }
    var comments by remember(m.fixtureId) { mutableStateOf<List<CommentaryItem>?>(null) }

    LaunchedEffect(m.fixtureId, live) {
        while (true) {
            val r = withContext(Dispatchers.IO) { runCatching { CricketRepository({ Http.get(it) }).fullScorecard(m.fixtureId) }.getOrNull() }
            if (r != null) { card = r; cardFailed = false } else if (card == null) cardFailed = true
            if (!live) break
            delay(20_000)
        }
    }
    val latestInn = card?.innings?.maxOfOrNull { it.number } ?: m.currentInnings?.number ?: 0
    val cmInn = if (cmSel == 0) latestInn else cmSel
    LaunchedEffect(m.fixtureId, cmInn, live) {
        if (cmInn <= 0) return@LaunchedEffect
        while (true) {
            val r = withContext(Dispatchers.IO) { runCatching { CricketRepository({ Http.get(it) }).commentary(m.fixtureId, cmInn) }.getOrNull() }
            if (r != null) comments = r else if (comments == null) comments = emptyList()
            if (!live) break
            delay(20_000)
        }
    }

    Box(modifier.fillMaxSize().background(C.bg), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 780.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { DetailHeader(m, onBack) }
            item {
                Row(Modifier.fillMaxWidth()) {
                    listOf("Summary", "Commentary", "Scorecard").forEachIndexed { i, l ->
                        Column(Modifier.weight(1f).clickable { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(l, 16, if (tab == i) 700 else 500, if (tab == i) C.text else C.dim, Modifier.padding(vertical = 10.dp))
                            Box(Modifier.fillMaxWidth().height(3.dp).background(if (tab == i) C.green else Color.Transparent))
                        }
                    }
                }
            }
            when (tab) {
                0 -> summaryItems(m, card, comments, live, cardFailed)
                1 -> commentaryItems(m, card, comments, cmInn, { cmSel = it })
                else -> scorecardItems(m, card, scSel, { scSel = it }, cardFailed)
            }
        }
    }
}

@Composable
private fun DetailHeader(m: MatchSummary, onBack: (() -> Unit)?) {
    Column(Modifier.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(C.card).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.size(22.dp), tint = C.soft)
                }
                Spacer(Modifier.width(12.dp))
            }
            Txt(shortTitle(m), 19, 700, modifier = Modifier.weight(1f), maxLines = 2)
        }
        val hc = teamColor(m.home); val ac = teamColor(m.away)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(hc, Color(0xFF16161A), ac)))
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (label, color) = formatPill(m)
                Pill(label, color, Color.Black); Spacer(Modifier.width(8.dp)); StatusPill(m)
                Spacer(Modifier.weight(1f))
                if (m.phase == Phase.UPCOMING) Txt(dayText(m.startMillis) + " \u00B7 " + timeText(m.startMillis), 14, 600, C.soft)
            }
            Spacer(Modifier.height(12.dp))
            HeaderTeam(m, m.home)
            HeaderTeam(m, m.away)
            val line = when (m.phase) {
                Phase.UPCOMING -> Display.startLine(m, java.time.ZoneId.systemDefault())
                Phase.COMPLETE -> m.resultText.ifBlank { m.statusText }
                else -> Display.chaseLine(m) ?: m.resultText
            }
            if (line.isNotBlank()) { Spacer(Modifier.height(8.dp)); Txt(line, 15, 600, C.text, maxLines = 3) }
        }
    }
}

@Composable
private fun HeaderTeam(m: MatchSummary, t: cricketwidget.core.Team) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(t.logoUrl, t.code, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Txt(t.name, 20, 700, maxLines = 1); Txt(t.code, 13, 500, C.soft) }
        if (m.inningsOf(t.id).isNotEmpty()) {
            Column(horizontalAlignment = Alignment.End) {
                val v = Display.scoreView(m, t.id)
                if (v.prior.isNotBlank()) Txt(v.prior, 13, 600, C.soft)
                if (v.demoted) Txt(v.main, 20, 700, C.soft) else Txt(v.main, 30, 800)
                val ov = Display.overs(m, t.id)
                if (ov.isNotEmpty()) Txt("$ov ov", 13, 500, C.soft)
            }
        }
    }
}

// ------------------------------------------------------------------------------- summary

private fun androidx.compose.foundation.lazy.LazyListScope.summaryItems(
    m: MatchSummary, card: FullScorecard?, comments: List<CommentaryItem>?, live: Boolean, failed: Boolean,
) {
    val last = card?.innings?.lastOrNull()
    if (live && last != null) {
        val batting = last.batters.filter { it.batting }
        if (batting.isNotEmpty()) item {
            Panel {
                Txt("AT THE CREASE", 12, 700, C.dim, spacing = 1f)
                Spacer(Modifier.height(8.dp))
                batting.forEach { b ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(b.name, 17, 600, modifier = Modifier.weight(1f), maxLines = 1)
                        Txt("${b.runs}", 20, 800)
                        Txt("  (${b.balls})", 14, 400, C.dim)
                        Txt("  SR ${"%.1f".format(b.strikeRate)}", 13, 400, C.dim)
                    }
                }
            }
        }
        val overs = comments.orEmpty().groupBy { it.over.substringBefore('.') }.entries.take(2)
        if (overs.isNotEmpty()) item {
            Panel {
                overs.forEachIndexed { i, (num, items) ->
                    if (i > 0) Spacer(Modifier.height(12.dp))
                    Txt((if (i == 0) "THIS OVER" else "PREVIOUS OVER") + " \u00B7 OVER ${num.toIntOrNull()?.plus(1) ?: num}", 12, 700, C.dim, spacing = 1f)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items.reversed().forEach { BallChip(it.ball, 32.dp) }
                    }
                }
            }
        }
    }
    if (m.phase == Phase.COMPLETE || (m.phase == Phase.BREAK) || m.resultText.isNotBlank()) item {
        Panel { Txt(m.resultText.ifBlank { m.statusText }, 17, 700) }
    }
    card?.innings?.forEach { inn -> item { InningsDigest(m, inn) } }
    if (card == null && failed) item { Panel { Txt("Match details aren\u2019t available yet.", 15, 400, C.dim) } }
    item {
        Panel {
            Txt("MATCH INFO", 12, 700, C.dim, spacing = 1f)
            Spacer(Modifier.height(8.dp))
            InfoRow("Competition", m.competition.replace("|", " "))
            InfoRow("Venue", m.venue)
            InfoRow("Date", dayText(m.startMillis) + " \u00B7 " + timeText(m.startMillis))
            InfoRow("Format", when (m.format) { Format.TEST -> "Test"; Format.ODI -> "ODI (${m.totalOvers} overs)"; Format.T20 -> "T20 (${m.totalOvers} overs)" })
        }
    }
}

@Composable
private fun InfoRow(k: String, v: String) {
    if (v.isBlank()) return
    Row(Modifier.padding(vertical = 5.dp)) {
        Txt(k, 14, 400, C.dim, Modifier.width(100.dp))
        Txt(v, 14, 500, C.soft, Modifier.weight(1f))
    }
}

@Composable
private fun InningsDigest(m: MatchSummary, inn: InningsCard) {
    val team = m.team(inn.teamId)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(team.logoUrl, team.code, 28.dp)
            Spacer(Modifier.width(10.dp))
            Txt("${team.name} \u00B7 innings ${inn.number}", 15, 700, modifier = Modifier.weight(1f), maxLines = 1)
            Txt("${inn.runs}-${inn.wickets}", 18, 800)
            Txt("  ${inn.overs} ov", 12, 400, C.dim)
        }
        Spacer(Modifier.height(8.dp))
        inn.batters.sortedByDescending { it.runs }.take(2).forEach {
            Row(Modifier.padding(vertical = 3.dp)) {
                Txt(it.name + if (!it.out) "*" else "", 15, 500, C.soft, Modifier.weight(1f), maxLines = 1)
                Txt("${it.runs}", 15, 700); Txt(" (${it.balls})", 13, 400, C.dim)
            }
        }
        Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(C.line))
        inn.bowlers.sortedWith(compareByDescending<cricketwidget.core.BowlRow> { it.wickets }.thenBy { it.runs }).take(2).forEach {
            Row(Modifier.padding(vertical = 3.dp)) {
                Txt(it.name, 15, 500, C.soft, Modifier.weight(1f), maxLines = 1)
                Txt("${it.wickets}/${it.runs}", 15, 700); Txt(" (${it.overs})", 13, 400, C.dim)
            }
        }
    }
}

// ----------------------------------------------------------------------------- commentary

private fun androidx.compose.foundation.lazy.LazyListScope.commentaryItems(
    m: MatchSummary, card: FullScorecard?, comments: List<CommentaryItem>?, selectedInn: Int, onSelect: (Int) -> Unit,
) {
    val inns = card?.innings.orEmpty()
    if (inns.size > 1) item {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            inns.forEach { FilterPill("${m.team(it.teamId).code} ${it.runs}-${it.wickets}", it.number == selectedInn) { onSelect(it.number) } }
        }
    }
    val list = comments
    when {
        list == null -> item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = C.dim) } }
        list.isEmpty() -> item { Panel { Txt("Ball-by-ball commentary isn\u2019t available for this match.", 15, 400, C.dim) } }
        else -> items(list.size) { i ->
            val c = list[i]
            val newOver = i == 0 || list[i - 1].over.substringBefore('.') != c.over.substringBefore('.')
            Column {
                if (newOver) Txt("Over ${(c.over.substringBefore('.').toIntOrNull() ?: 0) + 1}", 13, 700, C.dim, Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp), spacing = 0.5f)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.card).padding(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Txt(c.over, 13, 600, C.dim, Modifier.width(40.dp).padding(top = 6.dp))
                    BallChip(c.ball, 28.dp)
                    Spacer(Modifier.width(12.dp))
                    Txt(c.text.ifBlank { "No commentary for this ball." }, 15, if (c.isWicket) 600 else 400, if (c.isWicket) C.text else C.soft, Modifier.weight(1f))
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------ scorecard

private fun androidx.compose.foundation.lazy.LazyListScope.scorecardItems(
    m: MatchSummary, card: FullScorecard?, sel: Int, onSelect: (Int) -> Unit, failed: Boolean,
) {
    val inns = card?.innings.orEmpty()
    if (inns.isEmpty()) {
        item { Panel { Txt(if (failed) "The scorecard isn\u2019t available yet." else "Loading\u2026", 15, 400, C.dim) } }
        return
    }
    val idx = if (sel in inns.indices) sel else inns.lastIndex
    item {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            inns.forEachIndexed { i, inn -> FilterPill("${m.team(inn.teamId).code} \u00B7 inns ${inn.number}", i == idx) { onSelect(i) } }
        }
    }
    val inn = inns[idx]
    item { BatTable(m, inn) }
    item { BowlTable(m, inn) }
}

@Composable
private fun BatTable(m: MatchSummary, inn: InningsCard) {
    Panel {
        Txt("${m.team(inn.teamId).name.uppercase()} \u00B7 INNINGS ${inn.number}", 12, 700, C.dim, spacing = 1f)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints {
            val narrow = maxWidth < 380.dp
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("BATTER", 11, 600, C.dim, Modifier.weight(1f), spacing = 0.5f)
                    HCell("R", 38.dp); HCell("B", 38.dp)
                    if (!narrow) { HCell("4s", 32.dp); HCell("6s", 32.dp) }
                    HCell("SR", 52.dp)
                }
                inn.batters.forEach { b ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                    Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(b.name + if (b.batting) " \u2022" else "", 15, 600, maxLines = 1)
                            Txt(b.dismissal, 12, 400, C.dim, maxLines = 2)
                        }
                        VCell("${b.runs}", 38.dp, true); VCell("${b.balls}", 38.dp)
                        if (!narrow) { VCell("${b.fours}", 32.dp); VCell("${b.sixes}", 32.dp) }
                        VCell("%.1f".format(b.strikeRate), 52.dp)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                Row(Modifier.padding(vertical = 9.dp)) {
                    Column(Modifier.weight(1f)) {
                        Txt("Extras", 15, 600)
                        if (inn.extrasText.isNotBlank()) Txt(inn.extrasText, 12, 400, C.dim)
                    }
                    VCell("${inn.extrasTotal}", 38.dp, true)
                }
                Row(Modifier.padding(vertical = 6.dp)) {
                    Txt("Total", 15, 700, modifier = Modifier.weight(1f))
                    Txt("${inn.runs}-${inn.wickets}  (${inn.overs} ov)", 15, 700)
                }
                if (inn.fall.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Txt("FALL OF WICKETS", 11, 700, C.dim, spacing = 1f)
                    Spacer(Modifier.height(4.dp))
                    Txt(inn.fall.joinToString("  \u00B7  ") { "${it.order}-${it.runs} (${it.name}, ${it.overs} ov)" }, 13, 400, C.soft)
                }
            }
        }
    }
}

@Composable
private fun BowlTable(m: MatchSummary, inn: InningsCard) {
    Panel {
        Txt("${m.team(if (inn.teamId == m.home.id) m.away.id else m.home.id).name.uppercase()} BOWLING", 12, 700, C.dim, spacing = 1f)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("BOWLER", 11, 600, C.dim, Modifier.weight(1f), spacing = 0.5f)
            HCell("O", 42.dp); HCell("M", 32.dp); HCell("R", 38.dp); HCell("W", 32.dp); HCell("ECO", 48.dp)
        }
        inn.bowlers.forEach { b ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
            Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(b.name, 15, 600, modifier = Modifier.weight(1f), maxLines = 1)
                VCell(b.overs, 42.dp); VCell("${b.maidens}", 32.dp); VCell("${b.runs}", 38.dp); VCell("${b.wickets}", 32.dp, true); VCell("%.2f".format(b.economy), 48.dp)
            }
        }
    }
}

@Composable private fun HCell(t: String, w: Dp) = Txt(t, 11, 600, C.dim, Modifier.width(w), TextAlign.End, spacing = 0.5f)
@Composable private fun VCell(t: String, w: Dp, bold: Boolean = false) =
    Txt(t, 15, if (bold) 700 else 400, if (bold) C.text else C.soft, Modifier.width(w), TextAlign.End, maxLines = 1)
