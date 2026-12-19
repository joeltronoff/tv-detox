package au.cricketwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import cricketwidget.core.Selector
import java.util.concurrent.TimeUnit

/**
 * Two layers:
 *  - a 15-minute WorkManager job that keeps fixtures fresh and notices when a match goes live;
 *  - exact alarms every ~20s, chained only while a match is live (or about to start).
 */
object Scheduler {
    private const val PERIODIC = "cricket-periodic"
    private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun ensurePeriodic(c: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).setConstraints(net).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun refreshSoon(c: Context) {
        WorkManager.getInstance(c).enqueue(OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(net).build())
    }

    fun cancelAll(c: Context) {
        WorkManager.getInstance(c).cancelUniqueWork(PERIODIC)
        cancelAlarm(c)
    }

    private fun pending(c: Context): PendingIntent =
        PendingIntent.getBroadcast(c, 1, Intent(c, AlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun canUseExactAlarms(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    private fun setAlarm(c: Context, delayMillis: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = System.currentTimeMillis() + delayMillis
        if (canUseExactAlarms(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c))
    }

    fun cancelAlarm(c: Context) = (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c))

    /** Chain the next alarm if polling is frequent; otherwise the periodic job carries on. */
    fun afterRun(c: Context, delayMillis: Long) {
        if (Selector.isFrequent(delayMillis)) setAlarm(c, delayMillis) else cancelAlarm(c)
    }

    /** Safety net: make sure a chain keeps going even if this run is killed part-way. */
    fun safetyAlarm(c: Context) = setAlarm(c, 45_000)
}

class RefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Scheduler.afterRun(applicationContext, Updater.run(applicationContext))
        return Result.success()
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val c = context.applicationContext
        Scheduler.safetyAlarm(c)
        Thread {
            try {
                Scheduler.afterRun(c, Updater.run(c))
            } finally {
                pending.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Scheduler.ensurePeriodic(context)
        Scheduler.refreshSoon(context)
    }
}
