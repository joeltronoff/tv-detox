package cricketwidget.core

import org.json.JSONArray
import org.json.JSONObject

// ---- Full scorecard -------------------------------------------------------------------------

data class BatRow(
    val name: String, val dismissal: String, val runs: Int, val balls: Int,
    val fours: Int, val sixes: Int, val strikeRate: Double, val batting: Boolean, val out: Boolean,
)
data class BowlRow(val name: String, val overs: String, val maidens: Int, val runs: Int, val wickets: Int, val economy: Double)
data class FallOfWicket(val order: Int, val name: String, val runs: Int, val overs: String)
data class InningsCard(
    val number: Int, val teamId: Int, val runs: Int, val wickets: Int, val overs: String,
    val batters: List<BatRow>, val yetToBat: List<String>, val bowlers: List<BowlRow>,
    val fall: List<FallOfWicket>, val extrasText: String, val extrasTotal: Int,
)
data class FullScorecard(val innings: List<InningsCard>)

// ---- Commentary -----------------------------------------------------------------------------

data class CommentaryItem(val over: String, val text: String, val ball: Ball, val isWicket: Boolean)

// ---- Tables ---------------------------------------------------------------------------------

data class StandingRow(
    val position: Int, val team: Team, val played: Int, val won: Int, val lost: Int,
    val noResult: Int, val points: Int, val netRunRate: Double, val colorHex: String,
)
data class RankRow(val rank: Int, val name: String, val matches: Int, val rating: Int, val points: Int, val imageId: String) {
    val flagUrl: String get() = if (imageId.isBlank()) "" else "https://static.cricbuzz.com/a/img/v1/72x54/i1/c$imageId/x.jpg"
}
data class Rankings(val test: List<RankRow>, val odi: List<RankRow>, val t20: List<RankRow>) {
    fun of(f: Format) = when (f) { Format.TEST -> test; Format.ODI -> odi; Format.T20 -> t20 }
}

object Extras {

    fun fullScorecard(json: String): FullScorecard? {
        val root = JSONObject(json)
        val fixture = root.optJSONObject("Fixture") ?: return null
        val names = HashMap<Int, String>()
        root.optJSONArray("Players")?.let { p ->
            for (i in 0 until p.length()) {
                val po = p.optJSONObject(i) ?: continue
                names[po.optInt("Id")] = Parse.shortName(po.optString("FirstName"), po.optString("LastName"), po.optString("DisplayName"))
            }
        }
        val inns = fixture.optJSONArray("Innings") ?: return null
        val out = ArrayList<InningsCard>()
        for (i in 0 until inns.length()) {
            val o = inns.optJSONObject(i) ?: continue
            val bats = ArrayList<BatRow>()
            val bArr = o.optJSONArray("Batsmen") ?: JSONArray()
            for (j in 0 until bArr.length()) {
                val b = bArr.optJSONObject(j) ?: continue
                val out0 = b.optBoolean("IsOut")
                val batting = b.optBoolean("IsBatting")
                if (!out0 && !batting && b.optInt("BallsFaced") == 0 && b.optInt("RunsScored") == 0 && b.optInt("BattingOrder") <= 0) continue
                bats += BatRow(
                    name = names[b.optInt("PlayerId")] ?: "?",
                    dismissal = if (out0) b.optString("DismissalText") else if (batting) "batting" else "not out",
                    runs = b.optInt("RunsScored"), balls = b.optInt("BallsFaced"),
                    fours = b.optInt("FoursScored"), sixes = b.optInt("SixesScored"),
                    strikeRate = b.optDouble("StrikeRate", 0.0), batting = batting, out = out0,
                )
            }
            val bowls = ArrayList<BowlRow>()
            val wArr = o.optJSONArray("Bowlers") ?: JSONArray()
            for (j in 0 until wArr.length()) {
                val b = wArr.optJSONObject(j) ?: continue
                bowls += BowlRow(
                    names[b.optInt("PlayerId")] ?: "?", b.optString("OversBowled"), b.optInt("MaidensBowled"),
                    b.optInt("RunsConceded"), b.optInt("WicketsTaken"), b.optDouble("Economy", 0.0),
                )
            }
            val fow = ArrayList<FallOfWicket>()
            val fArr = o.optJSONArray("Wickets") ?: JSONArray()
            for (j in 0 until fArr.length()) {
                val f = fArr.optJSONObject(j) ?: continue
                fow += FallOfWicket(f.optInt("Order"), names[f.optInt("PlayerId")] ?: "?", f.optInt("Runs"), f.optString("OverBallDisplay"))
            }
            val extras = o.optInt("TotalExtras")
            val parts = ArrayList<String>()
            fun add(k: String, label: String) { val v = o.optInt(k); if (v > 0) parts += "$label $v" }
            add("ByesRuns", "b"); add("LegByesRuns", "lb"); add("WideBalls", "w"); add("NoBalls", "nb"); add("Penalties", "p")
            out += InningsCard(
                number = o.optInt("InningNumber"), teamId = o.optInt("BattingTeamId"),
                runs = o.optInt("RunsScored"), wickets = o.optInt("NumberOfWicketsFallen"), overs = o.optString("OversBowled"),
                batters = bats.toList(), yetToBat = emptyList(), bowlers = bowls, fall = fow.sortedBy { it.order },
                extrasText = parts.joinToString(", "), extrasTotal = extras,
            )
        }
        return FullScorecard(out.sortedBy { it.number })
    }

    /** Newest ball first. Each item carries the text the commentators wrote. */
    fun commentaryItems(json: String): List<CommentaryItem> {
        val inning = JSONObject(json).optJSONObject("Inning") ?: return emptyList()
        val overs = inning.optJSONArray("Overs") ?: return emptyList()
        val out = ArrayList<CommentaryItem>()
        for (i in 0 until overs.length()) {
            val ov = overs.optJSONObject(i) ?: continue
            val balls = ov.optJSONArray("Balls") ?: continue
            for (j in 0 until balls.length()) {
                val b = balls.optJSONObject(j) ?: continue
                val msgs = b.optJSONArray("Comments")
                val text = buildString {
                    if (msgs != null) for (k in 0 until msgs.length()) {
                        val m = msgs.optJSONObject(k)?.optString("Message").orEmpty()
                        if (m.isNotBlank()) { if (isNotEmpty()) append(' '); append(m) }
                    }
                }
                val overNo = (ov.optInt("OverNumber") - 1).coerceAtLeast(0)
                out += CommentaryItem("$overNo.${b.optInt("BallNumber")}", text, Parse.ball(b), b.optBoolean("IsWicket"))
            }
        }
        return out
    }

    fun standings(json: String): List<StandingRow> {
        val arr = JSONObject(json).optJSONArray("Standings") ?: return emptyList()
        val out = ArrayList<StandingRow>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val t = o.optJSONObject("Team")
            val id = o.optInt("TeamId")
            val team = Team(
                id, o.optString("ShortName").ifBlank { t?.optString("ShortName").orEmpty() },
                o.optString("TeamName").removeSuffix(" Men").trim(),
                t?.optString("LogoUrl").orEmpty().ifBlank { "https://static-files.cricket-australia.pulselive.com/flag/$id.png" },
            )
            out += StandingRow(
                o.optInt("Position"), team, o.optInt("Played"), o.optInt("Won"), o.optInt("Lost"),
                o.optInt("NoResult"), o.optInt("Points"), o.optDouble("NetRunRate", 0.0), t?.optString("TeamColor").orEmpty(),
            )
        }
        return out.sortedBy { it.position }
    }

    /** First competition id found in a fixtures response, e.g. the current BBL season. */
    fun competitionId(fixturesJson: String): Int? {
        val arr = JSONObject(fixturesJson).optJSONArray("Fixtures") ?: return null
        for (i in 0 until arr.length()) {
            val id = arr.optJSONObject(i)?.optJSONObject("Competition")?.optInt("Id") ?: 0
            if (id > 0) return id
        }
        return null
    }

    /**
     * ICC men's team rankings, read from the rankings page's embedded data.
     * The page holds three tables; they are told apart by size (Test has the fewest teams, T20I the most).
     */
    fun rankings(html: String): Rankings? {
        val s = html.replace("\\\"", "\"")
        val rx = Regex("""\{"id":"\d+","rank":"(\d+)","name":"([^"]+)","matches":"(\d+)","rating":"(\d+)","points":"(\d+)"(?:[^{}]*?"imageId":"(\d*)")?""")
        val groups = ArrayList<MutableList<RankRow>>()
        var cur: MutableList<RankRow>? = null
        for (m in rx.findAll(s)) {
            val rank = m.groupValues[1].toInt()
            if (rank == 1 || cur == null) { cur = ArrayList(); groups += cur }
            cur.add(RankRow(rank, m.groupValues[2], m.groupValues[3].toInt(), m.groupValues[4].toInt(), m.groupValues[5].toInt(), m.groupValues[6]))
        }
        if (groups.size != 3) return null
        val sorted = groups.sortedBy { it.size }
        if (sorted.any { it.size < 8 }) return null
        return Rankings(sorted[0].take(12), sorted[1].take(12), sorted[2].take(12))
    }
}
