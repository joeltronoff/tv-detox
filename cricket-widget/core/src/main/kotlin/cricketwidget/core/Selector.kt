package cricketwidget.core

import java.util.concurrent.TimeUnit

/** Decides which match the widget shows and how often to poll. */
object Selector {

    /** Only men's matches: Australia in any format, plus the Big Bash League. */
    fun isRelevant(m: MatchSummary): Boolean = !m.isWomen && (m.isAustralia || m.isBbl)

    private fun ausFirst(m: MatchSummary) = if (m.isAustralia) 0 else 1

    fun pick(candidates: List<MatchSummary>, now: Long): MatchSummary? {
        val c = candidates.filter(::isRelevant).distinctBy { it.fixtureId }
        if (c.isEmpty()) return null

        c.filter { it.phase == Phase.LIVE }.sortedWith(compareBy({ ausFirst(it) }, { it.startMillis })).firstOrNull()?.let { return it }
        c.filter { it.phase == Phase.BREAK }.sortedWith(compareBy({ ausFirst(it) }, { it.startMillis })).firstOrNull()?.let { return it }

        val upcoming = c.filter { it.phase == Phase.UPCOMING }.sortedBy { it.startMillis }
        val completed = c.filter { it.phase == Phase.COMPLETE }.sortedByDescending { it.startMillis }

        // About to start: show that.
        upcoming.firstOrNull { it.startMillis - now <= TimeUnit.HOURS.toMillis(2) }?.let { return it }
        // Just finished: show the result for a while.
        completed.firstOrNull { finishedRecently(it, now) }?.let { return it }
        // Otherwise the next fixture, else the latest result.
        return upcoming.sortedWith(compareBy({ it.startMillis }, { ausFirst(it) })).firstOrNull() ?: completed.firstOrNull()
    }

    /** Most recent finished relevant match. */
    fun lastResult(candidates: List<MatchSummary>): MatchSummary? =
        candidates.filter { isRelevant(it) && it.phase == Phase.COMPLETE }.maxByOrNull { it.startMillis }

    /** Next relevant match that has not started. */
    fun nextUp(candidates: List<MatchSummary>): MatchSummary? =
        candidates.filter { isRelevant(it) && it.phase == Phase.UPCOMING }.sortedWith(compareBy({ it.startMillis }, { ausFirst(it) })).firstOrNull()

    private fun finishedRecently(m: MatchSummary, now: Long): Boolean {
        val finishedBy = if (m.format == Format.TEST && m.endMillis > 0) m.endMillis else m.startMillis + TimeUnit.HOURS.toMillis(9)
        return now - finishedBy < TimeUnit.HOURS.toMillis(20) && now >= m.startMillis
    }

    /** Milliseconds until the next poll. */
    fun nextDelayMillis(m: MatchSummary?, now: Long, screenOn: Boolean): Long {
        val slow = TimeUnit.MINUTES.toMillis(15)
        m ?: return slow
        return when (m.phase) {
            Phase.LIVE -> if (screenOn) TimeUnit.SECONDS.toMillis(20) else TimeUnit.MINUTES.toMillis(2)
            Phase.BREAK -> TimeUnit.MINUTES.toMillis(2)
            Phase.UPCOMING -> {
                val until = m.startMillis - now
                when {
                    until <= TimeUnit.MINUTES.toMillis(20) -> TimeUnit.MINUTES.toMillis(1)
                    else -> minOf(slow, until - TimeUnit.MINUTES.toMillis(15))
                }
            }
            Phase.COMPLETE -> slow
        }
    }

    /** True when frequent (alarm-driven) polling is worthwhile. */
    fun isFrequent(delayMillis: Long) = delayMillis <= TimeUnit.MINUTES.toMillis(5)
}
