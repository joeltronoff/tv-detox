package au.cricketwidget

import android.app.Activity
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

/** Minimal status screen: what the widgets are showing, and the one-off exact-alarm permission. */
class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var alarm: TextView
    private lateinit var alarmBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad * 2, pad, pad) }
        fun text(size: Float, bold: Boolean = false) = TextView(this).apply {
            textSize = size; if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(0, pad / 2, 0, pad / 2)
        }
        col.addView(text(24f, true).apply { text = "Cricket Widget" })
        col.addView(text(14f).apply { text = "Live scores for the Australian men\u2019s team (all formats) and the Big Bash League. Long-press your home screen \u2192 Widgets \u2192 Cricket Widget to add it." })
        status = text(15f).also { col.addView(it) }
        col.addView(Button(this).apply { text = "Refresh now"; setOnClickListener { refresh() } })
        alarm = text(14f).also { col.addView(it) }
        alarmBtn = Button(this).apply {
            text = "Allow live updates"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 31) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }.also { col.addView(it) }
        col.addView(Button(this).apply {
            text = "Open cricket.com.au"
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.cricket.com.au"))) }
        })
        col.addView(text(11f).apply {
            gravity = Gravity.START
            text = "Scores: cricket.com.au public feed (unofficial). Font: Inter (SIL OFL)."
        })
        setContentView(ScrollView(this).apply { addView(col) })
        Scheduler.ensurePeriodic(this)
    }

    override fun onResume() {
        super.onResume()
        show()
        refresh()
    }

    private fun refresh() {
        status.text = "Refreshing\u2026"
        Thread {
            val d = Updater.run(applicationContext)
            Scheduler.afterRun(applicationContext, d)
            runOnUiThread { show() }
        }.start()
    }

    private fun show() {
        val state = Store.load(this)
        val (at, ok, note) = Store.lastRun(this)
        val whenText = if (at == 0L) "never" else DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(at))
        status.text = buildString {
            append("Showing: ").append(state?.match?.title ?: "nothing yet").append('\n')
            state?.match?.let { append("Status: ").append(it.statusText).append('\n') }
            append("Last update: ").append(whenText).append(if (ok) "" else "  (failed: $note)")
        }
        val exact = Scheduler.canUseExactAlarms(this)
        alarm.text = if (exact) "Live updates every ~20 seconds during matches: allowed."
        else "Live updates every ~20 seconds during matches need the \u201CAlarms & reminders\u201D permission. Without it, updates arrive every few minutes."
        alarmBtn.isEnabled = !exact
    }
}
