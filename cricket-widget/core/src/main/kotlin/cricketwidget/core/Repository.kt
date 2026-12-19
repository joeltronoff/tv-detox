package cricketwidget.core

/**
 * Fetches and combines data. [get] performs an HTTP GET and returns the body; it throws on failure.
 * Source: cricket.com.au's public API (free, no key). It is unofficial, so every call is guarded.
 */
class CricketRepository(
    private val get: (String) -> String,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    data class Result(val state: MatchState?, val nextDelayMillis: Long, val last: MatchSummary? = null, val next: MatchSummary? = null)

    fun ticker(): List<MatchSummary> = Parse.fixtures(get("$BASE/web/matchticker/fixtures"), now())

    private fun query(path: String): List<MatchSummary> =
        runCatching { Parse.fixtures(get("$BASE$path"), now()) }.getOrDefault(emptyList())

    /** Everything that could be shown: the live ticker plus the next/last Australia and BBL fixtures. */
    fun discover(): List<MatchSummary> {
        val all = ArrayList<MatchSummary>()
        runCatching { all += ticker() }
        val common = "IsWomenMatch=false&IsInningInclude=true"
        all += query("/web/fixtures/yearfilter?TeamId=${MatchSummary.AUSTRALIA_MEN_ID}&IsCompleted=false&Limit=3&$common")
        all += query("/web/fixtures/yearfilter?TeamId=${MatchSummary.AUSTRALIA_MEN_ID}&IsCompleted=true&Limit=2&$common")
        all += query("/web/fixtures/yearfilter?IsBigBash=true&IsCompleted=false&Limit=3&$common")
        all += query("/web/fixtures/yearfilter?IsBigBash=true&IsCompleted=true&Limit=2&$common")
        // Ticker entries are the freshest, and come first, so distinctBy keeps them.
        return all.distinctBy { it.fixtureId }
    }

    fun refresh(prev: MatchState?, screenOn: Boolean = true): Result {
        val t = now()
        // Fast path while a match is being followed: only the cheap ticker is needed to re-find it.
        var summary: MatchSummary? = null
        var all: List<MatchSummary>? = null
        if (prev != null && (prev.match.phase == Phase.LIVE || prev.match.phase == Phase.BREAK)) {
            // Re-pick from the ticker each time, so a different match going live (e.g. a BBL game while a
            // Test sits at stumps) takes over instead of the widget sticking with the match it had.
            summary = runCatching { ticker() }.getOrNull()
                ?.let { Selector.pick(it, t) }
                ?.takeIf { it.phase == Phase.LIVE || it.phase == Phase.BREAK }
        }
        if (summary == null) { all = discover(); summary = Selector.pick(all, t) }
        if (summary == null) return Result(prev, Selector.nextDelayMillis(prev?.match, t, screenOn))

        val live = if (summary.phase == Phase.LIVE) liveDetail(summary) ?: prev?.live?.takeIf { prev.match.fixtureId == summary.fixtureId } else null
        val state = MatchState(summary, live, t)
        val inPlay = summary.phase == Phase.LIVE || summary.phase == Phase.BREAK
        var last: MatchSummary? = null
        var next: MatchSummary? = null
        if (!inPlay) {
            val pool = all ?: discover()
            last = Selector.lastResult(pool)
            next = Selector.nextUp(pool)
        }
        return Result(state, Selector.nextDelayMillis(summary, t, screenOn), last, next)
    }

    // ---- App screens (fetched on demand; never polled in the background) ----

    /** A wider window of fixtures than the widget needs: recent results and the coming fortnight. */
    fun catalog(): List<MatchSummary> {
        val all = ArrayList<MatchSummary>()
        runCatching { all += ticker() }
        val common = "IsWomenMatch=false&IsInningInclude=true"
        all += query("/web/fixtures/yearfilter?TeamId=${MatchSummary.AUSTRALIA_MEN_ID}&IsCompleted=false&Limit=12&$common")
        all += query("/web/fixtures/yearfilter?TeamId=${MatchSummary.AUSTRALIA_MEN_ID}&IsCompleted=true&Limit=8&$common")
        all += query("/web/fixtures/yearfilter?IsBigBash=true&IsCompleted=false&Limit=20&$common")
        all += query("/web/fixtures/yearfilter?IsBigBash=true&IsCompleted=true&Limit=12&$common")
        return all.distinctBy { it.fixtureId }.filter(Selector::isRelevant)
    }

    fun fullScorecard(fixtureId: Int): FullScorecard? =
        Extras.fullScorecard(get("$BASE/web/views/scorecard?FixtureId=$fixtureId"))

    fun commentary(fixtureId: Int, inningNumber: Int): List<CommentaryItem> =
        Extras.commentaryItems(get("$BASE/web/views/comments?FixtureId=$fixtureId&InningNumber=$inningNumber&OverLimit=20"))

    fun bblStandings(): List<StandingRow> {
        val fx = get("$BASE/web/fixtures/yearfilter?IsBigBash=true&IsCompleted=false&Limit=1&IsWomenMatch=false")
        val id = Extras.competitionId(fx)
            ?: Extras.competitionId(get("$BASE/web/fixtures/yearfilter?IsBigBash=true&IsCompleted=true&Limit=1&IsWomenMatch=false"))
            ?: return emptyList()
        return Extras.standings(get("$BASE/views/standings?CompetitionId=$id"))
    }

    /** ICC men's team rankings via Cricbuzz's public rankings page (the ICC site blocks apps). Null if the page changed. */
    fun rankings(getPage: (String) -> String): Rankings? =
        Extras.rankings(getPage("https://www.cricbuzz.com/cricket-stats/icc-rankings/men/teams"))

    fun liveDetail(m: MatchSummary): LiveDetail? {
        val inningsNumber = m.currentInnings?.number ?: return null
        val score = runCatching { Parse.scorecard(get("$BASE/web/views/scorecard?FixtureId=${m.fixtureId}")) }.getOrNull()
        val comm = runCatching {
            Parse.commentary(get("$BASE/web/views/comments?FixtureId=${m.fixtureId}&InningNumber=$inningsNumber&OverLimit=2"))
        }.getOrNull()
        if (score == null && comm == null) return null

        val overs = comm?.overs.orEmpty()
        val last = overs.lastOrNull()
        val (prevOver, curOver) = when {
            last == null -> null to emptyList()
            last.legalBalls >= 6 -> last.balls to emptyList()
            else -> overs.getOrNull(overs.size - 2)?.balls to last.balls
        }
        val bowlerId = comm?.lastBowlerId ?: score?.flaggedBowlerId
        return LiveDetail(
            battingTeamId = score?.battingTeamId ?: m.currentInnings!!.teamId,
            batters = score?.batters.orEmpty(),
            bowler = bowlerId?.let { score?.bowlers?.get(it) },
            previousOver = prevOver,
            currentOver = curOver,
        )
    }

    companion object {
        const val BASE = "https://apiv2.cricket.com.au"
    }
}
