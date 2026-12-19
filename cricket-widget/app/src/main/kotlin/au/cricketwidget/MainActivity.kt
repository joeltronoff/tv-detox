package au.cricketwidget

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import au.cricketwidget.ui.AppModel
import au.cricketwidget.ui.CricketApp

/**
 * The companion app. Window-size changes (fold/unfold, rotate) are handled in place (see the manifest),
 * so the open match survives; the layout reflows from the window width.
 */
class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        model = AppModel.get(this)
        handle(intent)
        setContent { CricketApp(model) }
        Scheduler.ensurePeriodic(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** A widget tap carries the live match id; otherwise the app just opens on Home. */
    private fun handle(i: Intent?) {
        val id = i?.getIntExtra(EXTRA_FIXTURE, 0) ?: 0
        if (id > 0) {
            model.tab = 0
            model.selectedId = id
            model.detailOpen = true
        }
    }

    override fun onResume() {
        super.onResume()
        model.active = true
        Thread {
            val d = Updater.run(applicationContext)
            Scheduler.afterRun(applicationContext, d)
        }.start()
    }

    override fun onPause() {
        model.active = false
        super.onPause()
    }

    companion object {
        const val EXTRA_FIXTURE = "fixtureId"
    }
}
