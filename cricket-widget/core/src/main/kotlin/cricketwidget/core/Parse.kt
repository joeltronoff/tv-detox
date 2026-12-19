package cricketwidget.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Parsing of cricket.com.au API responses. Everything here is defensive: the feed is unofficial. */
object Parse {

    fun team(o: JSONObject?): Team? {
        if (o == null) return null
        val id = o.optInt("Id", -1)
        if (id < 0) return null
        return Team(
            id = id,
            code = o.optString("ShortName").ifBlank { o.optString("Name").take(3).uppercase() },
            name = o.optString("Name").removeSuffix(" Men").trim(),
            logoUrl = o.optString("LogoUrl"),
        )
    }

    fun innings(a: JSONArray?): List<Innings> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Innings(
                number = o.optInt("InningNumber"),
                teamId = o.optInt("BattingTeamId"),
                runs = o.optInt("RunsScored"),
                wickets = o.optInt("NumberOfWicketsFallen"),
                oversText = o.optString("OversBowled"),
                runRate = o.optDouble("CurrentRunRate", 0.0),
                declared = o.optBoolean("IsDeclared"),
                followOn = o.optBoolean("IsFollowOn"),
            )
        }.sortedBy { it.number }
    }

    private fun millis(s: String): Long =
        if (s.isBlank()) 0L else runCatching { Instant.parse(s).toEpochMilli() }.getOrDefault(0L)

    /** "InningsBreak" -> "INNINGS BREAK", "InPlay" -> "IN PLAY". */
    fun prettyStatus(id: String): String =
        id.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").trim().uppercase()

    private fun ordinalFormat(f: String) = f

    /** Parses one fixture object (ticker, yearfilter or scorecard "Fixture"). Null when it lacks teams. */
    fun fixture(o: JSONObject, nowMillis: Long): MatchSummary? {
        val home = team(o.optJSONObject("HomeTeam")) ?: return null
        val away = team(o.optJSONObject("AwayTeam")) ?: return null
        val competition = o.optJSONObject("Competition")?.optString("Name").orEmpty()
        val gameType = o.optString("GameType")
        val format = when {
            gameType.contains("Test", true) -> Format.TEST
            gameType.contains("T20", true) -> Format.T20
            else -> Format.ODI
        }
        val totalOvers = o.optInt("TotalOvers").takeIf { it > 0 }
            ?: when (format) { Format.T20 -> 20; Format.ODI -> 50; Format.TEST -> 0 }
        val start = millis(o.optString("StartDateTime"))
        val end = millis(o.optString("EndDateTime"))
        val completed = o.optBoolean("IsCompleted")
        val statusId = o.optString("GameStatusId")
        val live = o.optBoolean("IsLive") || statusId.equals("InPlay", true)
        val phase = when {
            completed -> Phase.COMPLETE
            live -> Phase.LIVE
            start in 1..nowMillis -> Phase.BREAK
            else -> Phase.UPCOMING
        }
        val statusText = when (phase) {
            Phase.LIVE -> "IN PLAY"
            Phase.BREAK -> prettyStatus(statusId).ifBlank { "BREAK" }
            Phase.COMPLETE -> "RESULT"
            Phase.UPCOMING -> "UPCOMING"
        }
        val name = o.optString("Name")
        val day = o.optInt("MatchDay")
        val comp = competition.removePrefix("KFC ").trim()
        val titleTail = when {
            format == Format.TEST && day > 0 && phase != Phase.COMPLETE && phase != Phase.UPCOMING -> "$name \u00B7 Day $day"
            format == Format.T20 && gameType.contains("Domestic", true) && comp.contains("BBL") -> "$comp $name"
            else -> name
        }
        val venueObj = o.optJSONObject("Venue")
        val venue = o.optString("OverrideVenueName").ifBlank { venueObj?.optString("Name").orEmpty() }
        return MatchSummary(
            fixtureId = o.optInt("Id"),
            title = "${home.name} vs ${away.name}, $titleTail".trimEnd(',', ' '),
            competition = competition,
            format = format,
            phase = phase,
            statusText = statusText,
            resultText = o.optString("ResultText"),
            startMillis = start,
            endMillis = end,
            venue = venue,
            home = home,
            away = away,
            innings = innings(o.optJSONArray("Innings")),
            totalOvers = totalOvers,
            matchDay = day,
            isWomen = o.optBoolean("IsWomensMatch") || o.optBoolean("IsWomensTeam") ||
                (o.optJSONObject("Competition")?.optBoolean("IsWomensCompetition") ?: false),
        )
    }

    fun fixtures(json: String, nowMillis: Long): List<MatchSummary> {
        val arr = JSONObject(json).optJSONArray("Fixtures") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { f -> fixture(f, nowMillis) } }
    }

    // ---- Scorecard ----

    data class ScoreDetail(
        val inningsNumber: Int,
        val battingTeamId: Int,
        val batters: List<Batter>,
        val bowlers: Map<Int, Bowler>,
        val flaggedBowlerId: Int?,
        val playerNames: Map<Int, String>,
    )

    /** "Travis Head" -> "T Head". */
    fun shortName(first: String, last: String, display: String): String {
        val l = last.trim()
        val f = first.trim()
        return when {
            l.isNotEmpty() && f.isNotEmpty() -> "${f.first()} $l"
            l.isNotEmpty() -> l
            else -> display.trim()
        }
    }

    fun scorecard(json: String): ScoreDetail? {
        val root = JSONObject(json)
        val fixture = root.optJSONObject("Fixture") ?: return null
        val names = HashMap<Int, String>()
        root.optJSONArray("Players")?.let { p ->
            for (i in 0 until p.length()) {
                val po = p.optJSONObject(i) ?: continue
                names[po.optInt("Id")] = shortName(po.optString("FirstName"), po.optString("LastName"), po.optString("DisplayName"))
            }
        }
        val inns = fixture.optJSONArray("Innings") ?: return null
        var latest: JSONObject? = null
        for (i in 0 until inns.length()) {
            val o = inns.optJSONObject(i) ?: continue
            if (latest == null || o.optInt("InningNumber") > latest.optInt("InningNumber")) latest = o
        }
        latest ?: return null
        val batters = ArrayList<Batter>()
        latest.optJSONArray("Batsmen")?.let { b ->
            for (i in 0 until b.length()) {
                val o = b.optJSONObject(i) ?: continue
                if (!o.optBoolean("IsBatting")) continue
                batters += Batter(
                    name = names[o.optInt("PlayerId")] ?: "?",
                    runs = o.optInt("RunsScored"),
                    balls = o.optInt("BallsFaced"),
                    onStrike = o.optBoolean("IsOnStrike"),
                )
            }
        }
        val bowlers = HashMap<Int, Bowler>()
        var flagged: Int? = null
        latest.optJSONArray("Bowlers")?.let { b ->
            for (i in 0 until b.length()) {
                val o = b.optJSONObject(i) ?: continue
                val id = o.optInt("PlayerId")
                bowlers[id] = Bowler(names[id] ?: "?", o.optInt("WicketsTaken"), o.optInt("RunsConceded"))
                if (o.optBoolean("IsOnStrike")) flagged = id
            }
        }
        return ScoreDetail(
            inningsNumber = latest.optInt("InningNumber"),
            battingTeamId = latest.optInt("BattingTeamId"),
            batters = batters.sortedByDescending { it.onStrike },
            bowlers = bowlers,
            flaggedBowlerId = flagged,
            playerNames = names,
        )
    }

    // ---- Ball by ball ----

    data class Over(val number: Int, val balls: List<Ball>) {
        val legalBalls: Int get() = balls.count { it.legal }
    }

    data class Commentary(val overs: List<Over>, val lastBowlerId: Int?)

    fun ball(b: JSONObject): Ball {
        val wide = b.optBoolean("IsWide")
        val noBall = b.optBoolean("IsNoBall")
        val legal = !wide && !noBall
        val teamRuns = b.optInt("TeamRuns", b.optInt("Runs"))
        val batRuns = b.optInt("RunsScored")
        return when {
            b.optBoolean("IsWicket") -> Ball("W", BallKind.WICKET, legal)
            wide -> Ball("wd", BallKind.EXTRA, false)
            noBall -> Ball("nb", BallKind.EXTRA, false)
            batRuns == 6 -> Ball("6", BallKind.SIX, true)
            batRuns == 4 -> Ball("4", BallKind.FOUR, true)
            teamRuns <= 0 -> Ball("", BallKind.DOT, true)
            else -> Ball(teamRuns.toString(), BallKind.RUNS, true)
        }
    }

    /** Overs come newest-first from the API; this returns them oldest-first with balls oldest-first. */
    fun commentary(json: String): Commentary {
        val inning = JSONObject(json).optJSONObject("Inning") ?: return Commentary(emptyList(), null)
        val overs = inning.optJSONArray("Overs") ?: return Commentary(emptyList(), null)
        var lastBowler: Int? = null
        val out = ArrayList<Over>()
        for (i in 0 until overs.length()) {
            val o = overs.optJSONObject(i) ?: continue
            val balls = o.optJSONArray("Balls") ?: JSONArray()
            val list = ArrayList<Ball>()
            for (j in 0 until balls.length()) {
                val b = balls.optJSONObject(j) ?: continue
                if (lastBowler == null && out.isEmpty() && j == 0) lastBowler = b.optInt("BowlerPlayerId").takeIf { it > 0 }
                list += ball(b)
            }
            list.reverse()
            if (list.isNotEmpty()) out += Over(o.optInt("OverNumber"), list)
        }
        out.sortBy { it.number }
        return Commentary(out, lastBowler)
    }
}
