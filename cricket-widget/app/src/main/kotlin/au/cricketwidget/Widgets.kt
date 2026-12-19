package au.cricketwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import cricketwidget.core.Team

enum class Kind { WIDE, SMALL }

abstract class BaseWidget(private val kind: Kind) : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        Scheduler.ensurePeriodic(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.update(context, manager, ids, kind)
        Scheduler.ensurePeriodic(context)
        Scheduler.refreshSoon(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        WidgetUpdater.update(context, manager, intArrayOf(id), kind)
    }

    override fun onDisabled(context: Context) {
        val m = AppWidgetManager.getInstance(context)
        val others = listOf(WideWidget::class.java, SmallWidget::class.java).sumOf {
            m.getAppWidgetIds(ComponentName(context, it)).size
        }
        if (others == 0) Scheduler.cancelAll(context)
    }
}

class WideWidget : BaseWidget(Kind.WIDE)
class SmallWidget : BaseWidget(Kind.SMALL)

object WidgetUpdater {
    private const val MAX_PIXELS = 1_200_000

    fun updateAll(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        for ((cls, kind) in listOf(WideWidget::class.java to Kind.WIDE, SmallWidget::class.java to Kind.SMALL)) {
            val ids = m.getAppWidgetIds(ComponentName(c, cls))
            if (ids.isNotEmpty()) update(c, m, ids, kind)
        }
    }

    fun update(c: Context, m: AppWidgetManager, ids: IntArray, kind: Kind) {
        val state = Store.load(c)
        val last = Store.last(c)
        val next = Store.next(c)
        val density = c.resources.displayMetrics.density
        val landscape = c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        for (id in ids) {
            val o = m.getAppWidgetOptions(id)
            val defaultW = if (kind == Kind.WIDE) 300 else 140
            val w = (if (landscape) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)).takeIf { it > 0 } ?: defaultW
            val h = (if (landscape) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)).takeIf { it > 0 } ?: 140
            var scale = density
            if (w * scale * h * scale > MAX_PIXELS) scale = kotlin.math.sqrt(MAX_PIXELS / (w.toFloat() * h)).coerceAtLeast(1f)
            val bmp = Renderer.render(c, state, w, h, scale, kind, last = last, next = next) { team: Team -> Logos.get(c, team) }
            val views = RemoteViews(c.packageName, R.layout.widget_image)
            views.setImageViewBitmap(R.id.widget_image, bmp)
            val liveId = state?.match?.takeIf { it.phase == cricketwidget.core.Phase.LIVE || it.phase == cricketwidget.core.Phase.BREAK }?.fixtureId ?: 0
            val intent = Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_FIXTURE, liveId)
            val open = PendingIntent.getActivity(c, liveId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_image, open)
            m.updateAppWidget(id, views)
        }
    }
}
