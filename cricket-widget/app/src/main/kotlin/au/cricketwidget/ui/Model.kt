package au.cricketwidget.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import au.cricketwidget.Http
import au.cricketwidget.Store
import cricketwidget.core.CricketRepository
import cricketwidget.core.MatchSummary
import cricketwidget.core.Phase
import cricketwidget.core.Rankings
import cricketwidget.core.StandingRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Screen state shared across fold/unfold (the activity is never recreated, and this outlives it anyway). */
class AppModel private constructor(private val app: Context) {
    var catalog by mutableStateOf<List<MatchSummary>?>(Store.catalog(app))
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var updatedAt by mutableLongStateOf(0L)

    var standings by mutableStateOf<List<StandingRow>?>(null)
    var standingsError by mutableStateOf<String?>(null)
    var rankings by mutableStateOf<Rankings?>(null)
    var rankingsError by mutableStateOf<String?>(null)

    var selectedId by mutableStateOf<Int?>(null)
    var detailOpen by mutableStateOf(false)
    var tab by mutableStateOf(0)
    var showSettings by mutableStateOf(false)
    var showSearch by mutableStateOf(false)
    var active by mutableStateOf(false)

    private fun repo() = CricketRepository({ Http.get(it) })

    val anyLive: Boolean get() = catalog.orEmpty().any { it.phase == Phase.LIVE || it.phase == Phase.BREAK }

    fun find(id: Int?): MatchSummary? = id?.let { i -> catalog?.firstOrNull { it.fixtureId == i } }

    fun open(m: MatchSummary) { selectedId = m.fixtureId; detailOpen = true }

    suspend fun refreshCatalog(silent: Boolean = false) {
        if (!silent) loading = true
        try {
            val list = withContext(Dispatchers.IO) { repo().catalog() }
            if (list.isNotEmpty()) {
                catalog = list
                updatedAt = System.currentTimeMillis()
                error = null
                withContext(Dispatchers.IO) { Store.saveCatalog(app, list) }
            } else if (catalog == null) error = "Couldn\u2019t load matches. Check your connection and pull down to retry."
        } catch (e: Exception) {
            if (catalog == null) error = "Couldn\u2019t load matches. Check your connection and pull down to retry."
        } finally { if (!silent) loading = false }
    }

    suspend fun loadStandings(force: Boolean = false) {
        if (standings != null && !force) return
        standingsError = null
        try {
            val r = withContext(Dispatchers.IO) { repo().bblStandings() }
            if (r.isEmpty()) standingsError = "The BBL ladder isn\u2019t available yet." else standings = r
        } catch (e: Exception) { standingsError = "Couldn\u2019t load the ladder." }
    }

    suspend fun loadRankings(force: Boolean = false) {
        if (rankings != null && !force) return
        rankingsError = null
        try {
            val r = withContext(Dispatchers.IO) { repo().rankings { Http.page(it) } }
            if (r == null) rankingsError = "The rankings source changed, so the table can\u2019t be read right now." else rankings = r
        } catch (e: Exception) { rankingsError = "Couldn\u2019t load the ICC rankings." }
    }

    companion object {
        @Volatile private var instance: AppModel? = null
        fun get(c: Context): AppModel = instance ?: synchronized(this) { instance ?: AppModel(c.applicationContext).also { instance = it } }
    }
}
