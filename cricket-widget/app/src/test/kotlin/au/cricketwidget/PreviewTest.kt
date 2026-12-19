package au.cricketwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import cricketwidget.core.Ball
import cricketwidget.core.BallKind
import cricketwidget.core.Batter
import cricketwidget.core.Bowler
import cricketwidget.core.Format
import cricketwidget.core.Innings
import cricketwidget.core.LiveDetail
import cricketwidget.core.MatchState
import cricketwidget.core.MatchSummary
import cricketwidget.core.Phase
import cricketwidget.core.Team
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the widgets with sample data and writes PNGs to build/previews, so the layout can be
 * checked without a phone. Also asserts that rendering does not crash for every match state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PreviewTest {
    private val aus = Team(23, "AUS", "Australia", "")
    private val eng = Team(1, "ENG", "England", "")
    private val nz = Team(25, "NZ", "New Zealand", "")
    private val ind = Team(3, "IND", "India", "")
    private val thunder = Team(107, "THU", "Sydney Thunder", "")
    private val sixers = Team(109, "SIX", "Sydney Sixers", "")
    private val now = 1_800_000_000_000L

    private fun d(l: String, k: BallKind) = Ball(l, k, l != "wd" && l != "nb")
    private val over1 = listOf(d("wd", BallKind.EXTRA), d("4", BallKind.FOUR), d("2", BallKind.RUNS), d("4", BallKind.FOUR), d("6", BallKind.SIX), d("4", BallKind.FOUR), d("", BallKind.DOT)).let { l ->
        l.mapIndexed { i, b -> if (i == 0) Ball("wd", BallKind.EXTRA, false) else b }
    }
    private val over2 = listOf(Ball("4", BallKind.FOUR, true))

    private fun summary(
        home: Team, away: Team, fmt: Format, phase: Phase, innings: List<Innings>, title: String, status: String, result: String = "",
        comp: String = "Series", overs: Int = 20, day: Int = 0, start: Long = now,
    ) = MatchSummary(1, title, comp, fmt, phase, status, result, start, start, "Adelaide Oval", home, away, innings, overs, day, false)

    private fun live(bt: Int, over: List<Ball>? = over1, cur: List<Ball> = over2) = LiveDetail(
        bt, listOf(Batter("M Marsh", 16, 11, true), Batter("S Harper", 23, 11, false)), Bowler("S Curran", 0, 4), over, cur,
    )

    private val cases: List<Triple<String, MatchState, Pair<Kind, Pair<Int, Int>>>> by lazy {
        val t20 = summary(eng, aus, Format.T20, Phase.LIVE,
            listOf(Innings(1, 1, 187, 9, "20", 9.3, false, false), Innings(2, 23, 41, 1, "4.1", 9.8, false, false)),
            "England vs Australia, 1st T20I", "IN PLAY")
        val test = summary(aus, nz, Format.TEST, Phase.LIVE,
            listOf(Innings(1, 25, 384, 10, "131.3", 2.92, false, false), Innings(2, 23, 226, 4, "77.2", 2.92, false, false)),
            "Australia vs New Zealand, 2nd Test \u00B7 Day 3", "IN PLAY", "Australia trail New Zealand by 158 runs with 6 wickets remaining", day = 3, overs = 0)
        val testLong = test.copy(innings = listOf(
            Innings(1, 23, 412, 10, "120.1", 3.4, false, false), Innings(2, 25, 390, 10, "110.0", 3.5, false, false), Innings(3, 23, 96, 2, "30.0", 3.2, false, false)))
        val odi = summary(ind, aus, Format.ODI, Phase.LIVE,
            listOf(Innings(1, 3, 268, 8, "50", 5.4, false, false), Innings(2, 23, 174, 3, "32.1", 5.4, false, false)),
            "India vs Australia, 3rd ODI", "IN PLAY", overs = 50)
        val bbl = summary(thunder, sixers, Format.T20, Phase.LIVE,
            listOf(Innings(1, 107, 168, 5, "20", 8.4, false, false), Innings(2, 109, 102, 2, "11.0", 9.3, false, false)),
            "Sydney Thunder vs Sydney Sixers, BBL|16 Match 6", "IN PLAY", comp = "KFC BBL|16")
        val up = summary(aus, ind, Format.TEST, Phase.UPCOMING, emptyList(), "Australia vs India, 1st Test", "UPCOMING", start = now + 5 * 86_400_000L, overs = 0)
        val soon = up.copy(startMillis = now + (2 * 60 + 14) * 60_000L)
        val done = summary(eng, aus, Format.T20, Phase.COMPLETE,
            listOf(Innings(1, 1, 187, 9, "20", 9.3, false, false), Innings(2, 23, 188, 4, "18.2", 10.2, false, false)),
            "England vs Australia, 1st T20I", "RESULT", "Australia win by 6 wickets")
        val stumps = test.copy(phase = Phase.BREAK, statusText = "STUMPS", resultText = "Stumps: Australia trail New Zealand by 158 runs with 6 wickets remaining")
        listOf(
            Triple("wide_t20_live", MatchState(t20, live(23), now), Kind.WIDE to (320 to 140)),
            Triple("wide_test_live", MatchState(test, live(23, null, listOf(d("", BallKind.DOT), d("1", BallKind.RUNS), d("W", BallKind.WICKET))), now), Kind.WIDE to (320 to 150)),
            Triple("wide_test_3inn", MatchState(testLong, live(23, over1.takeLast(6), emptyList()), now), Kind.WIDE to (320 to 150)),
            Triple("wide_odi_chase", MatchState(odi, live(23), now), Kind.WIDE to (320 to 140)),
            Triple("wide_bbl_live", MatchState(bbl, live(109, listOf(d("1", BallKind.RUNS), d("", BallKind.DOT), d("W", BallKind.WICKET)), listOf(d("4", BallKind.FOUR))), now), Kind.WIDE to (320 to 140)),
            Triple("wide_upcoming", MatchState(up, null, now), Kind.WIDE to (320 to 140)),
            Triple("wide_starting_soon", MatchState(soon, null, now), Kind.WIDE to (320 to 140)),
            Triple("wide_result", MatchState(done, null, now), Kind.WIDE to (320 to 140)),
            Triple("wide_stumps", MatchState(stumps, null, now), Kind.WIDE to (320 to 150)),
            Triple("small_t20_live", MatchState(t20, live(23), now), Kind.SMALL to (150 to 150)),
            Triple("small_test_live", MatchState(test, live(23, null, listOf(d("", BallKind.DOT), d("1", BallKind.RUNS))), now), Kind.SMALL to (150 to 150)),
            Triple("small_upcoming", MatchState(up, null, now), Kind.SMALL to (150 to 150)),
            Triple("small_result", MatchState(done, null, now), Kind.SMALL to (150 to 150)),
            Triple("wide_nodata", MatchState(up, null, now), Kind.WIDE to (200 to 110)),
        )
    }

    private fun logo(team: Team): Bitmap {
        val b = Bitmap.createBitmap(92, 100, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = when (team.id) { 23 -> 0xFF0B7A3B.toInt(); 1 -> 0xFFE8E8EC.toInt(); 25 -> 0xFF222222.toInt(); 3 -> 0xFF1F5FD0.toInt(); 107 -> 0xFF97D700.toInt(); else -> 0xFFE0409B.toInt() }
        c.drawRoundRect(4f, 4f, 88f, 96f, 24f, 24f, p)
        p.color = if (team.id == 23) 0xFFF2C230.toInt() else Color.WHITE
        c.drawCircle(46f, 48f, 18f, p)
        return b
    }

    @Test
    fun renderAllStatesAndWritePreviews() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val scale = 2.5f
        val rendered0 = cases.map { (name, state, spec) ->
            val (kind, size) = spec
            name to Renderer.render(ctx, state, size.first, size.second, scale, kind, now) { logo(it) }
        }
        val doneM = (cases.first { it.first == "wide_result" }.second).match
        val upM = (cases.first { it.first == "wide_upcoming" }.second).match.copy(innings = emptyList())
        val extra = listOf(
            Triple("wide_split", Kind.WIDE, 320 to 150),
            Triple("wide_split_short", Kind.WIDE, 300 to 110),
            Triple("small_split", Kind.SMALL, 150 to 150),
        ).map { (name, kind, size) ->
            name to Renderer.render(ctx, null, size.first, size.second, scale, kind, now, doneM, upM) { logo(it) }
        } + listOf("wide_split_no_next" to Renderer.render(ctx, null, 320, 150, scale, Kind.WIDE, now, doneM, null) { logo(it) })
        val rendered = rendered0 + extra
        val dir = File("build/previews").apply { mkdirs() }
        val cols = 2
        val cell = 24
        val sheetW = rendered.chunked(cols).maxOf { row -> row.sumOf { it.second.width } + cell * (row.size + 1) }
        val sheetH = rendered.chunked(cols).sumOf { row -> row.maxOf { it.second.height } + cell * 2 } + cell
        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        sc.drawColor(0xFF1B1B3A.toInt())
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.LTGRAY; textSize = 18f }
        var y = cell
        for (row in rendered.chunked(cols)) {
            var x = cell
            for ((name, bmp) in row) {
                sc.drawText(name, x.toFloat(), y.toFloat() + 6f, label)
                sc.drawBitmap(bmp, x.toFloat(), y.toFloat() + 14f, null)
                x += bmp.width + cell
            }
            y += row.maxOf { it.second.height } + cell * 2
        }
        FileOutputStream(File(dir, "sheet.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        for ((name, bmp) in rendered) FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
