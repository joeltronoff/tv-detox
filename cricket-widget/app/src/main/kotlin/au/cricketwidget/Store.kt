package au.cricketwidget

import android.content.Context
import cricketwidget.core.MatchState
import cricketwidget.core.MatchSummary
import cricketwidget.core.Persist

/** The last known match state, so widgets can redraw instantly without the network. */
object Store {
    private const val FILE = "cricket_state"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(c: Context): MatchState? = prefs(c).getString("state", null)?.let(Persist::fromJson)

    fun save(c: Context, s: MatchState) {
        prefs(c).edit().putString("state", Persist.toJson(s)).apply()
    }

    fun saveExtras(c: Context, last: MatchSummary?, next: MatchSummary?) {
        prefs(c).edit().putString("lastResult", Persist.listToJson(listOfNotNull(last))).putString("nextUp", Persist.listToJson(listOfNotNull(next))).apply()
    }

    fun last(c: Context): MatchSummary? = prefs(c).getString("lastResult", null)?.let(Persist::listFromJson)?.firstOrNull()
    fun next(c: Context): MatchSummary? = prefs(c).getString("nextUp", null)?.let(Persist::listFromJson)?.firstOrNull()

    fun saveCatalog(c: Context, l: List<MatchSummary>) { prefs(c).edit().putString("catalog", Persist.listToJson(l)).apply() }
    fun catalog(c: Context): List<MatchSummary>? = prefs(c).getString("catalog", null)?.let(Persist::listFromJson)?.takeIf { it.isNotEmpty() }

    fun setLastRun(c: Context, atMillis: Long, ok: Boolean, note: String) {
        prefs(c).edit().putLong("lastRun", atMillis).putBoolean("lastOk", ok).putString("note", note).apply()
    }

    fun lastRun(c: Context): Triple<Long, Boolean, String> =
        prefs(c).let { Triple(it.getLong("lastRun", 0), it.getBoolean("lastOk", true), it.getString("note", "") ?: "") }
}
