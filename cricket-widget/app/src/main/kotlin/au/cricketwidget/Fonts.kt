package au.cricketwidget

import android.content.Context
import android.graphics.Typeface

/** Inter (variable font, SIL OFL) – the closest free match to Cridget's SF Pro look. */
object Fonts {
    private val cache = HashMap<Int, Typeface>()

    fun weight(c: Context, w: Int): Typeface = cache.getOrPut(w) {
        runCatching {
            Typeface.Builder(c.applicationContext.assets, "fonts/InterVariable.ttf")
                .setFontVariationSettings("'wght' $w")
                .build()
        }.getOrNull() ?: Typeface.create("sans-serif", if (w >= 600) Typeface.BOLD else Typeface.NORMAL)
    }
}
