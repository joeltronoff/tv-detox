package au.cricketwidget.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.cricketwidget.Scheduler
import au.cricketwidget.Store
import au.cricketwidget.Updater
import cricketwidget.core.MatchSummary
import cricketwidget.core.Selector
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
fun CricketApp(model: AppModel) {
    CricketTheme {
        val cfg = LocalConfiguration.current
        // Window width decides the layout, so folding/unfolding/rotating just reflows (the activity is not restarted).
        val twoPane = cfg.screenWidthDp >= 840

        BackHandler(enabled = model.showSettings || model.showSearch || (!twoPane && model.detailOpen)) {
            when {
                model.showSettings -> model.showSettings = false
                model.showSearch -> model.showSearch = false
                else -> model.detailOpen = false
            }
        }
        LaunchedEffect(model.active) {
            if (model.active) {
                var first = true
                while (true) {
                    model.refreshCatalog(silent = !first)
                    first = false
                    delay(if (model.anyLive) 20_000L else 300_000L)
                }
            }
        }

        val selected = model.find(model.selectedId)
        val fallback = remember(model.catalog) { model.catalog?.let { Selector.pick(it, System.currentTimeMillis()) } }
        val onPick: (MatchSummary) -> Unit = { if (twoPane) model.selectedId = it.fixtureId else model.open(it) }

        Box(Modifier.fillMaxSize().background(C.bg)) {
            when {
                model.tab == 2 -> LadderScreen(model)
                twoPane -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(470.dp).fillMaxSize()) {
                        if (model.tab == 0) HomeScreen(model, onPick, (selected ?: fallback)?.fixtureId) else MatchesScreen(model, onPick, (selected ?: fallback)?.fixtureId)
                    }
                    Box(Modifier.width(1.dp).fillMaxSize().background(C.line))
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        val m = selected ?: fallback
                        if (m != null) MatchDetail(m, onBack = null)
                        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt("Select a match", 16, 500, C.dim) }
                    }
                }
                model.detailOpen && selected != null -> MatchDetail(selected, onBack = { model.detailOpen = false })
                model.tab == 0 -> HomeScreen(model, onPick, null)
                else -> MatchesScreen(model, onPick, null)
            }

            GlassNav(
                model.tab, { model.tab = it; model.detailOpen = false },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
            )

            if (model.showSearch) SearchScreen(model) { m -> model.showSearch = false; if (twoPane) { model.selectedId = m.fixtureId; model.tab = 0 } else { model.open(m); model.tab = 0 } }
            if (model.showSettings) SettingsScreen(model)
        }
    }
}

@Composable
private fun OverlayHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTap(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(12.dp))
        Txt(title, 24, 800)
    }
}

@Composable
fun SettingsScreen(model: AppModel) {
    val ctx = LocalContext.current
    val exact = remember(model.active, model.showSettings) { Scheduler.canUseExactAlarms(ctx) }
    val (at, ok, note) = remember(model.updatedAt, model.showSettings) { Store.lastRun(ctx) }
    Box(Modifier.fillMaxSize().background(C.bg).clickable(enabled = false) {}, contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 680.dp).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { OverlayHeader("Settings") { model.showSettings = false } }
            item {
                Panel {
                    Txt("Live updates", 17, 700)
                    Spacer(Modifier.height(6.dp))
                    Txt(
                        if (exact) "Widgets refresh about every 20 seconds while a match is being played: allowed."
                        else "To refresh every ~20 seconds during a match, allow \u201CAlarms & reminders\u201D for this app. Without it, updates arrive every few minutes.",
                        14, 400, C.dim,
                    )
                    if (!exact && Build.VERSION.SDK_INT >= 31) {
                        Spacer(Modifier.height(12.dp))
                        FilterPill("Allow live updates", true) {
                            ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                        }
                    }
                }
            }
            item {
                Panel {
                    Txt("Widgets", 17, 700)
                    Spacer(Modifier.height(6.dp))
                    val whenText = if (at == 0L) "never" else DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(at))
                    Txt("Last widget update: $whenText" + if (ok) "" else " (failed: $note)", 14, 400, C.dim)
                    Spacer(Modifier.height(12.dp))
                    FilterPill("Refresh widgets now", true) {
                        Thread { val d = Updater.run(ctx.applicationContext); Scheduler.afterRun(ctx.applicationContext, d) }.start()
                    }
                }
            }
            item {
                Panel {
                    Txt("About", 17, 700)
                    Spacer(Modifier.height(6.dp))
                    Txt("Men\u2019s matches only: Australia in every format, plus the Big Bash League.", 14, 400, C.dim)
                    Spacer(Modifier.height(6.dp))
                    Txt("Scores, scorecards, commentary and the BBL ladder come from cricket.com.au\u2019s public feed (unofficial, no account needed). ICC rankings are read from Cricbuzz\u2019s public page. Font: Inter (SIL OFL).", 13, 400, C.dim)
                    Spacer(Modifier.height(12.dp))
                    FilterPill("Open cricket.com.au", false) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.cricket.com.au"))) }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(model: AppModel, onPick: (MatchSummary) -> Unit) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val results = model.catalog.orEmpty().filter {
        q.isBlank() || it.title.contains(q, true) || it.venue.contains(q, true) || it.competition.contains(q, true) ||
            it.home.name.contains(q, true) || it.away.name.contains(q, true)
    }.sortedByDescending { it.startMillis }
    Box(Modifier.fillMaxSize().background(C.bg).clickable(enabled = false) {}, contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 680.dp).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { OverlayHeader("Search") { model.showSearch = false } }
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(C.card).padding(horizontal = 18.dp, vertical = 14.dp)) {
                    if (q.isEmpty()) Txt("Team, venue or series", 16, 400, C.dim)
                    BasicTextField(
                        q, { q = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                        textStyle = TextStyle(color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, fontFamily = LocalInter.current),
                        cursorBrush = SolidColor(C.green),
                    )
                }
            }
            items(results, key = { it.fixtureId }) { m -> MatchCard(m, { onPick(m) }, Modifier.fillMaxWidth()) }
        }
    }
}
