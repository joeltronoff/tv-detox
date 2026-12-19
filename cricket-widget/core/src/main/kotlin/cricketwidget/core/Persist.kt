package cricketwidget.core

import org.json.JSONArray
import org.json.JSONObject

/** Compact JSON round-trip so the widget can draw from the last known state without the network. */
object Persist {

    private fun team(t: Team) = JSONObject().put("id", t.id).put("code", t.code).put("name", t.name).put("logo", t.logoUrl)
    private fun team(o: JSONObject) = Team(o.getInt("id"), o.getString("code"), o.getString("name"), o.getString("logo"))

    private fun ball(b: Ball) = JSONObject().put("l", b.label).put("k", b.kind.name).put("g", b.legal)
    private fun ball(o: JSONObject) = Ball(o.getString("l"), BallKind.valueOf(o.getString("k")), o.getBoolean("g"))
    private fun balls(l: List<Ball>?) = l?.let { JSONArray(it.map(::ball)) }
    private fun balls(a: JSONArray?): List<Ball>? = a?.let { x -> (0 until x.length()).map { ball(x.getJSONObject(it)) } }

    fun toJson(s: MatchState): String {
        val m = s.match
        val o = JSONObject()
            .put("at", s.fetchedAtMillis)
            .put("id", m.fixtureId).put("title", m.title).put("comp", m.competition)
            .put("fmt", m.format.name).put("phase", m.phase.name).put("status", m.statusText)
            .put("result", m.resultText).put("start", m.startMillis).put("end", m.endMillis)
            .put("venue", m.venue).put("home", team(m.home)).put("away", team(m.away))
            .put("overs", m.totalOvers).put("day", m.matchDay).put("women", m.isWomen)
            .put("innings", JSONArray(m.innings.map {
                JSONObject().put("n", it.number).put("t", it.teamId).put("r", it.runs).put("w", it.wickets)
                    .put("o", it.oversText).put("rr", it.runRate).put("d", it.declared).put("f", it.followOn)
            }))
        s.live?.let { l ->
            o.put("live", JSONObject()
                .put("bt", l.battingTeamId)
                .put("batters", JSONArray(l.batters.map {
                    JSONObject().put("n", it.name).put("r", it.runs).put("b", it.balls).put("s", it.onStrike)
                }))
                .put("bowler", l.bowler?.let { JSONObject().put("n", it.name).put("w", it.wickets).put("r", it.runs) })
                .put("prev", balls(l.previousOver))
                .put("cur", balls(l.currentOver)))
        }
        return o.toString()
    }

    fun fromJson(json: String): MatchState? = runCatching {
        val o = JSONObject(json)
        val inn = o.getJSONArray("innings")
        val match = MatchSummary(
            fixtureId = o.getInt("id"), title = o.getString("title"), competition = o.getString("comp"),
            format = Format.valueOf(o.getString("fmt")), phase = Phase.valueOf(o.getString("phase")),
            statusText = o.getString("status"), resultText = o.getString("result"),
            startMillis = o.getLong("start"), endMillis = o.getLong("end"), venue = o.getString("venue"),
            home = team(o.getJSONObject("home")), away = team(o.getJSONObject("away")),
            innings = (0 until inn.length()).map {
                val i = inn.getJSONObject(it)
                Innings(i.getInt("n"), i.getInt("t"), i.getInt("r"), i.getInt("w"), i.getString("o"), i.getDouble("rr"), i.getBoolean("d"), i.getBoolean("f"))
            },
            totalOvers = o.getInt("overs"), matchDay = o.getInt("day"), isWomen = o.getBoolean("women"),
        )
        val live = o.optJSONObject("live")?.let { l ->
            val b = l.getJSONArray("batters")
            val bw = l.optJSONObject("bowler")
            LiveDetail(
                battingTeamId = l.getInt("bt"),
                batters = (0 until b.length()).map {
                    val x = b.getJSONObject(it); Batter(x.getString("n"), x.getInt("r"), x.getInt("b"), x.getBoolean("s"))
                },
                bowler = bw?.let { Bowler(it.getString("n"), it.getInt("w"), it.getInt("r")) },
                previousOver = balls(l.optJSONArray("prev")),
                currentOver = balls(l.optJSONArray("cur")) ?: emptyList(),
            )
        }
        MatchState(match, live, o.getLong("at"))
    }.getOrNull()

    fun listToJson(l: List<MatchSummary>): String = JSONArray(l.map { JSONObject(toJson(MatchState(it, null, 0))) }).toString()

    fun listFromJson(json: String): List<MatchSummary> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { fromJson(a.getJSONObject(it).toString())?.match }
    }.getOrDefault(emptyList())
}
