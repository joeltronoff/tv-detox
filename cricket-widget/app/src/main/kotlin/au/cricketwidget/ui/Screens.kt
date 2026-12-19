package au.cricketwidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cricketwidget.core.Format
import cricketwidget.core.MatchSummary
import cricketwidget.core.Phase
import cricketwidget.core.RankRow
import cricketwidget.core.StandingRow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface ListRow {
    data class Head(val text: String) : ListRow
    data class Item(val m: MatchSummary) : ListRow
}

private fun MatchSummary.date(): LocalDate = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
private fun isLive(m: MatchSummary) = m.phase == Phase.LIVE || m.phase == Phase.BREAK

/** The one list used by Home and Matches: a grid whose column count follows the window width. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchGrid(
    model: AppModel, rows: List<ListRow>, selectedId: Int?, onPick: (MatchSummary) -> Unit,
    header: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    PullToRefreshBox(isRefreshing = model.loading, onRefresh = { scope.launch { model.refreshCatalog() } }, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(320.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
            if (rows.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        when {
                            model.catalog == null && model.error == null -> CircularProgressIndicator(color = C.dim)
                            model.error != null && model.catalog == null -> Txt(model.error ?: "", 15, 400, C.dim, align = TextAlign.Center)
                            else -> Txt("Nothing to show here.", 15, 400, C.dim)
                        }
                    }
                }
            }
            for (r in rows) when (r) {
                is ListRow.Head -> item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(r.text) }
                is ListRow.Item -> item { MatchCard(r.m, { onPick(r.m) }, Modifier.fillMaxWidth(), selected = r.m.fixtureId == selectedId) }
            }
        }
    }
}

@Composable
fun IconTap(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(C.card).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, Modifier.size(22.dp), tint = C.soft)
    }
}

@Composable
fun HomeScreen(model: AppModel, onPick: (MatchSummary) -> Unit, selectedId: Int?) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val all = model.catalog.orEmpty()
    val shown = all.filter {
        when (filter) { 1 -> it.isAustralia; 2 -> it.isBbl; 3 -> isLive(it); else -> true }
    }
    val today = LocalDate.now()
    val live = shown.filter(::isLive).sortedBy { it.startMillis }
    val todays = shown.filter { !isLive(it) && it.date() == today }.sortedBy { it.startMillis }
    val next7 = shown.filter { it.phase == Phase.UPCOMING && it.date().isAfter(today) && !it.date().isAfter(today.plusDays(7)) }.sortedBy { it.startMillis }
    val recent = shown.filter { it.phase == Phase.COMPLETE && it.date().isBefore(today) }.sortedByDescending { it.startMillis }.take(4)
    val rows = buildList {
        if (live.isNotEmpty()) { add(ListRow.Head("Live now")); live.forEach { add(ListRow.Item(it)) } }
        if (todays.isNotEmpty()) { add(ListRow.Head("Today")); todays.forEach { add(ListRow.Item(it)) } }
        if (next7.isNotEmpty()) { add(ListRow.Head("Next 7 Days")); next7.forEach { add(ListRow.Item(it)) } }
        if (recent.isNotEmpty()) { add(ListRow.Head("Recent results")); recent.forEach { add(ListRow.Item(it)) } }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        MatchGrid(model, rows, selectedId, onPick) {
            Column {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Cricket", 32, 800, modifier = Modifier.weight(1f))
                    IconTap(Icons.Filled.Search, "Search") { model.showSearch = true }
                    Spacer(Modifier.width(10.dp))
                    IconTap(Icons.Filled.Settings, "Settings") { model.showSettings = true }
                }
                Row(Modifier.padding(top = 14.dp, bottom = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Australia", "BBL", "Live").forEachIndexed { i, l ->
                        FilterPill(l, filter == i + 1) { filter = if (filter == i + 1) 0 else i + 1 }
                    }
                }
            }
        }
    }
}

@Composable
fun MatchesScreen(model: AppModel, onPick: (MatchSummary) -> Unit, selectedId: Int?) {
    var seg by rememberSaveable { mutableIntStateOf(1) }
    val all = model.catalog.orEmpty()
    val today = LocalDate.now()
    val rows = buildList {
        when (seg) {
            0 -> all.filter { it.phase == Phase.COMPLETE }.sortedByDescending { it.startMillis }.take(14).forEach { add(ListRow.Item(it)) }
            1 -> all.filter { isLive(it) || it.date() == today }.sortedBy { it.startMillis }.forEach { add(ListRow.Item(it)) }
            else -> {
                var last: LocalDate? = null
                all.filter { it.phase == Phase.UPCOMING && it.date().isAfter(today) }.sortedBy { it.startMillis }.forEach {
                    if (it.date() != last) { add(ListRow.Head(dayText(it.startMillis))); last = it.date() }
                    add(ListRow.Item(it))
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        MatchGrid(model, rows, selectedId, onPick) {
            Column(Modifier.padding(bottom = 6.dp)) {
                Txt("Matches", 32, 800, modifier = Modifier.padding(top = 12.dp, start = 6.dp, bottom = 12.dp))
                Segmented(listOf("Results", "Today", "Upcoming"), seg, { seg = it }, Modifier.fillMaxWidth().widthIn(max = 520.dp))
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ ladder

@Composable
private fun HeadCell(t: String, w: Dp, align: TextAlign = TextAlign.End) =
    Txt(t, 12, 600, C.dim, Modifier.width(w), align, spacing = 0.5f, maxLines = 1)

@Composable
fun LadderScreen(model: AppModel) {
    var seg by rememberSaveable { mutableIntStateOf(0) }
    var fmt by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(seg) { if (seg == 0) model.loadStandings() else model.loadRankings() }
    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 760.dp).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Txt("Ladder", 32, 800, modifier = Modifier.padding(top = 12.dp, start = 6.dp, bottom = 12.dp))
                    Segmented(listOf("BBL Ladder", "ICC Rankings"), seg, { seg = it }, Modifier.fillMaxWidth())
                }
            }
            if (seg == 0) {
                val rows = model.standings
                when {
                    rows != null -> item { BblTable(rows) }
                    model.standingsError != null -> item { Retry(model.standingsError!!) { scope.launch { model.loadStandings(true) } } }
                    else -> item { Loading() }
                }
                item { Txt("Source: cricket.com.au", 12, 400, C.dim, Modifier.padding(start = 6.dp)) }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Test", "ODI", "T20I").forEachIndexed { i, l -> FilterPill(l, fmt == i) { fmt = i } }
                    }
                }
                val r = model.rankings
                when {
                    r != null -> item { RankTable(r.of(listOf(Format.TEST, Format.ODI, Format.T20)[fmt])) }
                    model.rankingsError != null -> item { Retry(model.rankingsError!!) { scope.launch { model.loadRankings(true) } } }
                    else -> item { Loading() }
                }
                item { Txt("ICC men\u2019s team rankings, read from Cricbuzz\u2019s public rankings page.", 12, 400, C.dim, Modifier.padding(start = 6.dp)) }
            }
        }
    }
}

@Composable private fun Loading() = Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.dim) }

@Composable
private fun Retry(msg: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.card).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(msg, 15, 400, C.dim, align = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        FilterPill("Try again", true, onRetry)
    }
}

@Composable
private fun BblTable(rows: List<StandingRow>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(C.card).padding(vertical = 10.dp, horizontal = 14.dp)) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            HeadCell("#", 24.dp, TextAlign.Start)
            Txt("TEAM", 12, 600, C.dim, Modifier.weight(1f), spacing = 0.5f)
            HeadCell("P", 28.dp); HeadCell("W", 28.dp); HeadCell("L", 28.dp); HeadCell("NR", 30.dp); HeadCell("NRR", 56.dp); HeadCell("PTS", 40.dp)
        }
        rows.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(r.position.toString(), 15, 600, C.dim, Modifier.width(24.dp))
                Logo(r.team.logoUrl, r.team.code, 28.dp)
                Spacer(Modifier.width(10.dp))
                Txt(r.team.name, 16, 600, modifier = Modifier.weight(1f), maxLines = 1)
                Cell(r.played.toString(), 28.dp); Cell(r.won.toString(), 28.dp); Cell(r.lost.toString(), 28.dp); Cell(r.noResult.toString(), 30.dp)
                Cell((if (r.netRunRate > 0) "+" else "") + String.format("%.3f", r.netRunRate), 56.dp)
                Cell(r.points.toString(), 40.dp, bold = true)
            }
        }
    }
}

@Composable
private fun Cell(t: String, w: Dp, bold: Boolean = false) = Txt(t, 15, if (bold) 700 else 400, if (bold) C.text else C.soft, Modifier.width(w), TextAlign.End, maxLines = 1)

@Composable
private fun RankTable(rows: List<RankRow>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(C.card).padding(vertical = 10.dp, horizontal = 14.dp)) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            HeadCell("#", 28.dp, TextAlign.Start)
            Txt("TEAM", 12, 600, C.dim, Modifier.weight(1f), spacing = 0.5f)
            HeadCell("MATCHES", 72.dp); HeadCell("POINTS", 66.dp); HeadCell("RATING", 62.dp)
        }
        rows.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
            val aus = r.name == "Australia"
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp)).background(if (aus) Color(0x2230D158) else Color.Transparent)
                    .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Txt(r.rank.toString(), 15, 600, C.dim, Modifier.width(28.dp).padding(start = 4.dp))
                Logo(r.flagUrl, r.name, 28.dp)
                Spacer(Modifier.width(10.dp))
                Txt(r.name, 16, 600, modifier = Modifier.weight(1f), maxLines = 1)
                Cell(r.matches.toString(), 72.dp); Cell(r.points.toString(), 66.dp); Cell(r.rating.toString(), 62.dp, bold = true)
            }
        }
    }
}
