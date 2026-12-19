package au.cricketwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import cricketwidget.core.Team
import java.io.File

/** Team logos are downloaded once from the feed and cached on disk. */
object Logos {
    private val mem = HashMap<String, Bitmap>()

    private fun file(c: Context, t: Team): File =
        File(File(c.filesDir, "logos").apply { mkdirs() }, "${t.id}-${t.logoUrl.hashCode()}.png")

    fun get(c: Context, t: Team): Bitmap? {
        mem[t.logoUrl]?.let { return it }
        val f = file(c, t)
        if (!f.exists()) return null
        val bmp = decode(f.readBytes()) ?: return null
        mem[t.logoUrl] = bmp
        return bmp
    }

    /** Call from a background thread. */
    fun prefetch(c: Context, teams: List<Team>) {
        for (t in teams) {
            if (t.logoUrl.isBlank() || file(c, t).exists()) continue
            runCatching { file(c, t).writeBytes(Http.bytes(t.logoUrl)) }
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / (sample * 2) >= 192) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
