package cricketwidget.core

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun res(name: String): String =
    CoreTest::class.java.getResource("/api/$name")!!.readText()

/** Serves the saved real responses (captured while an Australia v NZ Test was live). */
private fun stub(url: String): String = when {
    "matchticker" in url -> res("ticker.json")
    "views/scorecard" in url -> res("scorecard.json")
    "views/comments" in url -> res("comments.json")
    "TeamId=23" in url && "IsCompleted=false" in url -> res("aus_upcoming.json")
    "TeamId=23" in url && "IsCompleted=true" in url -> res("aus_completed.json")
    "IsBigBash" in url && "IsCompleted=false" in url -> res("bbl_upcoming.json")
    "IsBigBash" in url && "IsCompleted=true" in url -> res("bbl_completed.json")
    else -> error("unexpected url $url")
}

private val NOW = Instant.parse("2026-12-19T03:45:00Z").toEpochMilli()

class CoreTest {

    @Test fun parsesTickerAndFiltersMensAustraliaAndBbl() {
        val all = Parse.fixtures(res("ticker.json"), NOW)
        assertEquals(4, all.size)
        val relevant = all.filter(Selector::isRelevant).map { it.fixtureId }.sorted()
        // Test (AUS v NZ) and BBL match; not South Africa v England, not the women's WNCL game.
        assertEquals(listOf(40186, 40724), relevant)
        assertTrue(all.first { it.fixtureId == 40794 }.isWomen)
    }

    @Test fun liveTestIsParsedWithScoresAndPhase() {
        val m = Parse.fixtures(res("ticker.json"), NOW).first { it.fixtureId == 40186 }
        assertEquals(Phase.LIVE, m.phase)
        assertEquals(Format.TEST, m.format)
        assertEquals("IN PLAY", m.statusText)
        assertEquals("Australia vs New Zealand, 2nd Test \u00B7 Day 3", m.title)
        assertEquals("AUS", m.home.code)
        assertTrue(m.home.logoUrl.startsWith("https://"))
        assertEquals("384", Display.score(m, 25)) // NZ all out
        assertTrue(Display.score(m, 23).startsWith("22") && Display.score(m, 23).endsWith("-4"), Display.score(m, 23))
        val balls = m.inningsOf(23).single().ballsBowled
        assertTrue(balls in (77 * 6)..(78 * 6), "balls=$balls")
        assertEquals(oversToBalls(m.inningsOf(23).single().oversText), balls)
    }

    @Test fun bblUpcomingIsNamedAndNotLive() {
        val m = Parse.fixtures(res("ticker.json"), NOW).first { it.fixtureId == 40724 }
        assertEquals(Phase.UPCOMING, m.phase)
        assertEquals(Format.T20, m.format)
        assertTrue(m.isBbl)
        assertEquals("Sydney Thunder vs Sydney Sixers, BBL|16 Match 6", m.title)
        assertEquals(20, m.totalOvers)
        assertEquals("\u2013", Display.score(m, m.home.id))
    }

    @Test fun selectorPrefersLiveThenRecentResultThenUpcoming() {
        val all = CricketRepository(::stub) { NOW }.discover()
        // The live Test always wins over everything else.
        assertEquals(40186, Selector.pick(all, NOW)!!.fixtureId)

        val noLive = all.filter { it.phase == Phase.UPCOMING || it.phase == Phase.COMPLETE }
        // With nothing live, BBL match 5 finished ~10h ago and match 6 is 4.5h away: show the fresh result.
        assertEquals(40723, Selector.pick(noLive, NOW)!!.fixtureId)
        // Within 2h of the next BBL match, switch to it.
        assertEquals(40724, Selector.pick(noLive, Instant.parse("2026-12-19T06:30:00Z").toEpochMilli())!!.fixtureId)
        // A week later with nothing recent, show the next fixture rather than an old result.
        val later = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        assertEquals(Phase.UPCOMING, Selector.pick(noLive.filter { it.startMillis > later - 3 * 86_400_000L || it.phase == Phase.UPCOMING }, later)!!.phase)
        assertNull(Selector.pick(emptyList(), NOW))
    }

    @Test fun refreshBuildsLiveDetailFromScorecardAndBalls() {
        val repo = CricketRepository(::stub) { NOW }
        val r = repo.refresh(null)
        val s = assertNotNull(r.state)
        assertEquals(40186, s.match.fixtureId)
        val live = assertNotNull(s.live)
        assertEquals(23, live.battingTeamId)
        // Travis Head on strike, Josh Inglis at the other end.
        assertEquals(listOf("T Head", "J Inglis"), live.batters.map { it.name })
        assertEquals(129, live.batters[0].runs)
        assertEquals(200, live.batters[0].balls)
        assertTrue(live.batters[0].onStrike)
        assertNotNull(live.bowler)
        // Over 78 has 3 balls so far; over 77 is complete.
        assertEquals(3, live.currentOver.size)
        assertEquals(6, live.previousOver!!.count { it.legal })
        assertEquals(20_000L, r.nextDelayMillis)
    }

    @Test fun ballMapping() {
        fun b(json: String) = Parse.ball(org.json.JSONObject(json))
        assertEquals(Ball("", BallKind.DOT, true), b("""{"RunsScored":0,"TeamRuns":0}"""))
        assertEquals(Ball("W", BallKind.WICKET, true), b("""{"IsWicket":true}"""))
        assertEquals(Ball("wd", BallKind.EXTRA, false), b("""{"IsWide":true,"TeamRuns":1}"""))
        assertEquals(Ball("nb", BallKind.EXTRA, false), b("""{"IsNoBall":true,"TeamRuns":1}"""))
        assertEquals(Ball("4", BallKind.FOUR, true), b("""{"RunsScored":4,"TeamRuns":4,"IsBoundry":true}"""))
        assertEquals(Ball("6", BallKind.SIX, true), b("""{"RunsScored":6,"TeamRuns":6}"""))
        assertEquals(Ball("2", BallKind.RUNS, true), b("""{"RunsScored":2,"TeamRuns":2}"""))
    }

    @Test fun fullOverAndWideDoNotMiscount() {
        val over = Parse.Over(1, listOf(
            Ball("wd", BallKind.EXTRA, false), Ball("4", BallKind.FOUR, true), Ball("", BallKind.DOT, true),
        ))
        assertEquals(2, over.legalBalls)
    }

    @Test fun persistRoundTrips() {
        val s = CricketRepository(::stub) { NOW }.refresh(null).state!!
        val back = Persist.fromJson(Persist.toJson(s))
        assertEquals(s, back)
        assertNull(Persist.fromJson("not json"))
    }

    @Test fun pollingPolicy() {
        val m = Parse.fixtures(res("ticker.json"), NOW)
        val live = m.first { it.fixtureId == 40186 }
        val up = m.first { it.fixtureId == 40724 }
        assertEquals(20_000L, Selector.nextDelayMillis(live, NOW, true))
        assertEquals(120_000L, Selector.nextDelayMillis(live, NOW, false))
        // BBL starts 4.5h away: slow poll; 10 minutes away: every minute.
        assertEquals(15 * 60_000L, Selector.nextDelayMillis(up, NOW, true))
        assertEquals(60_000L, Selector.nextDelayMillis(up, up.startMillis - 10 * 60_000L, true))
        assertFalse(Selector.isFrequent(15 * 60_000L))
        assertTrue(Selector.isFrequent(20_000L))
    }

    @Test fun displayHelpers() {
        val t20 = MatchSummary(
            1, "t", "BBL|16", Format.T20, Phase.LIVE, "IN PLAY", "", 0, 0, "", Team(1, "AAA", "A", ""), Team(2, "BBB", "B", ""),
            listOf(Innings(1, 1, 150, 6, "20", 7.5, false, false), Innings(2, 2, 55, 1, "6.0", 9.2, false, false)),
            20, 0, false,
        )
        assertEquals("Need 96 off 84 \u00B7 RRR 6.86", Display.chaseLine(t20))
        assertEquals("150-6", Display.score(t20, 1))
        assertEquals(0.3f, Display.oversFraction(t20, 2)!!, 0.001f)
        assertEquals("9.2", Display.runRate(t20, 2))
        assertEquals("in 2h 14m", Display.countdown(t20.copy(startMillis = NOW + (2 * 60 + 14) * 60_000L), NOW))
        val line = Display.startLine(t20.copy(startMillis = Instant.parse("2026-12-26T00:30:00Z").toEpochMilli(), venue = "Gabba"), ZoneId.of("Australia/Brisbane"), Locale.ENGLISH)
        assertEquals("Sat 26 Dec \u00B7 10:30 AM \u00B7 Gabba", line)
    }

    @Test fun testScoreFormatting() {
        val inns = listOf(
            Innings(1, 23, 412, 10, "120.1", 3.4, false, false),
            Innings(2, 25, 390, 10, "110.0", 3.5, false, false),
            Innings(3, 23, 96, 2, "30.0", 3.2, false, false),
        )
        val m = MatchSummary(2, "t", "c", Format.TEST, Phase.LIVE, "IN PLAY", "", 0, 0, "", Team(23, "AUS", "Australia", ""), Team(25, "NZ", "New Zealand", ""), inns, 0, 3, false)
        assertEquals("412 & 96-2", Display.score(m, 23))
        assertEquals("390", Display.score(m, 25))
    }

    @Test fun fullScorecardAndCommentary() {
        val sc = Extras.fullScorecard(res("scorecard.json"))!!
        assertTrue(sc.innings.isNotEmpty())
        val last = sc.innings.last()
        assertTrue(last.batters.any { it.out && it.dismissal.isNotBlank() })
        assertTrue(last.bowlers.isNotEmpty())
        assertEquals(4, last.fall.size)
        assertEquals(6, last.extrasTotal)
        val items = Extras.commentaryItems(res("comments.json"))
        assertTrue(items.isNotEmpty())
        assertTrue(items.any { it.text.isNotBlank() })
    }

    @Test fun standingsParse() {
        val rows = Extras.standings(res("standings.json"))
        assertEquals(8, rows.size)
        assertEquals(1, rows.first().position)
        assertTrue(rows.first().team.name.isNotBlank())
        assertEquals(4691, Extras.competitionId(res("bbl_completed.json")))
    }

    @Test fun rankingsParse() {
        val r = Extras.rankings(res("rankings_snippet.txt"))!!
        assertEquals(1, r.test.first().rank)
        assertTrue(r.test.size <= 12 && r.test.size >= 8)
        assertTrue(r.t20.size >= r.odi.size)
        assertTrue(r.test.any { it.name == "Australia" })
        assertTrue(r.test.first().flagUrl.startsWith("https://static.cricbuzz.com"))
    }

    @Test fun lastAndNext() {
        val all = Parse.fixtures(res("aus_upcoming.json"), NOW) + Parse.fixtures(res("aus_completed.json"), NOW)
        val last = Selector.lastResult(all)!!
        val next = Selector.nextUp(all)!!
        assertEquals(Phase.COMPLETE, last.phase)
        assertEquals(Phase.UPCOMING, next.phase)
        val back = Persist.listFromJson(Persist.listToJson(listOf(last, next)))
        assertEquals(listOf(last.fixtureId, next.fixtureId), back.map { it.fixtureId })
    }

    @Test
    fun scoreViewEmphasisInPlayTest() {
        fun inn(n: Int, t: Int, r: Int, w: Int) = Innings(n, t, r, w, "10.0", 3.0, false, false)
        val base = MatchSummary(1, "t", "", Format.TEST, Phase.LIVE, "", "", 0L, 1L, "", Team(1, "AUS", "Australia", ""), Team(2, "NZ", "New Zealand", ""),
            listOf(inn(1, 1, 363, 10), inn(2, 2, 384, 10), inn(3, 2, 44, 1)), 0, 4, false)
        val st = MatchState(base, LiveDetail(2, emptyList(), null, null, emptyList()), 0L)
        val nz = Display.scoreView(st, 2)
        assertEquals("1st inns 384", nz.prior); assertEquals("44-1", nz.main); assertEquals(false, nz.demoted)
        val au = Display.scoreView(st, 1)
        assertEquals("363", au.main); assertEquals(true, au.demoted)
        val t20 = MatchState(base.copy(format = Format.T20), st.live, 0L)
        assertEquals("", Display.scoreView(t20, 2).prior)
    }
}
