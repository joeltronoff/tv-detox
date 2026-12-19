package cricketwidget.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Text shaping for the widget, kept free of Android so it can be tested. */
object Display {

    /** "412 & 96-2" for a Test side, "187-9" for limited overs, "–" if the side has not batted. */
    fun score(m: MatchSummary, teamId: Int): String {
        val list = if (m.format == Format.TEST) m.inningsOf(teamId) else m.inningsOf(teamId).takeLast(1)
        if (list.isEmpty()) return "\u2013"
        return list.mapIndexed { i, inn ->
            val last = i == list.lastIndex
            when {
                inn.wickets >= 10 && m.format == Format.TEST -> "${inn.runs}"
                inn.declared && !last -> "${inn.runs}d"
                inn.declared -> "${inn.runs}-${inn.wickets}d"
                else -> "${inn.runs}-${inn.wickets}"
            }
        }.joinToString(" & ")
    }

    /** Overs text for the team's latest innings, or "". */
    fun overs(m: MatchSummary, teamId: Int): String = m.inningsOf(teamId).lastOrNull()?.oversText.orEmpty()

    fun runRate(m: MatchSummary, teamId: Int): String =
        m.inningsOf(teamId).lastOrNull()?.takeIf { it.ballsBowled > 0 }?.let { String.format(Locale.US, "%.1f", it.runRate) }.orEmpty()

    /** Fraction of the innings used, for the progress bar (limited overs only). */
    fun oversFraction(m: MatchSummary, teamId: Int): Float? {
        if (m.format == Format.TEST || m.totalOvers <= 0) return null
        val inn = m.inningsOf(teamId).lastOrNull() ?: return 0f
        return (inn.ballsBowled / (m.totalOvers * 6f)).coerceIn(0f, 1f)
    }

    fun isBatting(s: MatchState, teamId: Int): Boolean = s.match.phase == Phase.LIVE && s.live?.battingTeamId == teamId

    /** Chase line for limited-overs second innings: "Need 95 off 107 · RRR 5.33". */
    fun chaseLine(m: MatchSummary): String? {
        if (m.format == Format.TEST || m.phase != Phase.LIVE) return null
        val inns = m.innings.sortedBy { it.number }
        if (inns.size != 2) return null
        val target = inns[0].runs + 1
        val need = target - inns[1].runs
        val ballsLeft = m.totalOvers * 6 - inns[1].ballsBowled
        if (need <= 0 || ballsLeft <= 0) return null
        val rrr = need * 6.0 / ballsLeft
        return String.format(Locale.US, "Need %d off %d \u00B7 RRR %.2f", need, ballsLeft, rrr)
    }

    fun startLine(m: MatchSummary, zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val t = Instant.ofEpochMilli(m.startMillis).atZone(zone)
        val date = DateTimeFormatter.ofPattern("EEE d MMM", locale).format(t)
        val time = DateTimeFormatter.ofPattern("h:mm a", locale).format(t)
        return listOf("$date \u00B7 $time", m.venue).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
    }

    /** "in 2h 14m" / "in 3d" – used on the pill when the match is close. */
    fun countdown(m: MatchSummary, now: Long): String {
        val mins = ((m.startMillis - now) / 60000).coerceAtLeast(0)
        return when {
            mins >= 60 * 24 -> "in ${mins / (60 * 24)}d"
            mins >= 60 -> "in ${mins / 60}h ${mins % 60}m"
            else -> "in ${mins}m"
        }
    }
}
