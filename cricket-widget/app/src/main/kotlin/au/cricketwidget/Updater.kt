package au.cricketwidget

import android.content.Context
import android.os.PowerManager
import cricketwidget.core.CricketRepository

/** One refresh cycle: fetch, store, redraw. Always call off the main thread. */
object Updater {
    private const val RETRY_MILLIS = 60_000L

    /** Returns how long to wait before the next refresh. */
    fun run(context: Context): Long {
        val c = context.applicationContext
        val screenOn = (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        val prev = Store.load(c)
        return try {
            val result = CricketRepository({ Http.get(it) }).refresh(prev, screenOn)
            if (result.last != null || result.next != null) {
                Store.saveExtras(c, result.last, result.next)
                Logos.prefetch(c, listOfNotNull(result.last, result.next).flatMap { listOf(it.home, it.away) })
            }
            result.state?.let {
                Store.save(c, it)
                Logos.prefetch(c, listOf(it.match.home, it.match.away))
            }
            Store.setLastRun(c, System.currentTimeMillis(), true, result.state?.match?.title ?: "No matches found")
            WidgetUpdater.updateAll(c)
            result.nextDelayMillis
        } catch (e: Exception) {
            Store.setLastRun(c, System.currentTimeMillis(), false, e.message ?: e.javaClass.simpleName)
            RETRY_MILLIS
        }
    }
}
