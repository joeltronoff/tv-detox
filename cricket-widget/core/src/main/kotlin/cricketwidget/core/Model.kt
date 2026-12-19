package cricketwidget.core

enum class Phase { UPCOMING, LIVE, BREAK, COMPLETE }
enum class Format { TEST, ODI, T20 }
enum class BallKind { DOT, RUNS, FOUR, SIX, WICKET, EXTRA }

data class Team(val id: Int, val code: String, val name: String, val logoUrl: String)

data class Innings(
    val number: Int,
    val teamId: Int,
    val runs: Int,
    val wickets: Int,
    val oversText: String,
    val runRate: Double,
    val declared: Boolean,
    val followOn: Boolean,
) {
    /** Legal balls bowled, from an overs string such as "77.2". */
    val ballsBowled: Int get() = oversToBalls(oversText)
}

data class MatchSummary(
    val fixtureId: Int,
    val title: String,
    val competition: String,
    val format: Format,
    val phase: Phase,
    /** Short label for the status pill, e.g. "IN PLAY", "STUMPS", "RESULT". */
    val statusText: String,
    val resultText: String,
    val startMillis: Long,
    val endMillis: Long,
    val venue: String,
    val home: Team,
    val away: Team,
    val innings: List<Innings>,
    val totalOvers: Int,
    val matchDay: Int,
    val isWomen: Boolean,
) {
    val isAustralia: Boolean get() = home.id == AUSTRALIA_MEN_ID || away.id == AUSTRALIA_MEN_ID
    val isBbl: Boolean get() = competition.contains("BBL", ignoreCase = true) && !competition.contains("WBBL", ignoreCase = true)

    fun team(id: Int): Team = if (home.id == id) home else away

    /** All innings for a team in order, with Test follow-ons handled by innings number. */
    fun inningsOf(teamId: Int): List<Innings> = innings.filter { it.teamId == teamId }.sortedBy { it.number }

    val currentInnings: Innings? get() = innings.maxByOrNull { it.number }

    companion object {
        const val AUSTRALIA_MEN_ID = 23
    }
}

data class Batter(val name: String, val runs: Int, val balls: Int, val onStrike: Boolean)
data class Bowler(val name: String, val wickets: Int, val runs: Int)
data class Ball(val label: String, val kind: BallKind, val legal: Boolean)

data class LiveDetail(
    val battingTeamId: Int,
    val batters: List<Batter>,
    val bowler: Bowler?,
    /** The over before the current one (null if none yet). Chronological. */
    val previousOver: List<Ball>?,
    /** Balls delivered so far in the current over, chronological. */
    val currentOver: List<Ball>,
)

data class MatchState(
    val match: MatchSummary,
    val live: LiveDetail?,
    val fetchedAtMillis: Long,
)

fun oversToBalls(overs: String): Int {
    if (overs.isBlank()) return 0
    val parts = overs.split('.')
    val whole = parts[0].toIntOrNull() ?: return 0
    val part = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return whole * 6 + part
}
