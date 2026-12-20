package au.cricketwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import cricketwidget.core.Ball
import cricketwidget.core.BallKind
import cricketwidget.core.Display
import cricketwidget.core.Format
import cricketwidget.core.LiveDetail
import cricketwidget.core.MatchState
import cricketwidget.core.MatchSummary
import cricketwidget.core.Phase
import cricketwidget.core.Team
import java.time.ZoneId
import kotlin.math.min

/**
 * Draws the whole widget into one bitmap so the font (Inter) and layout are fully controlled.
 * Layout is done in "design units"; the canvas is scaled so content fits any widget size.
 */
object Renderer {
    private const val CARD = 0xFF2F2F31.toInt()
    private const val WHITE = Color.WHITE
    private const val TEXT_DIM = 0xFFC4C4C8.toInt()
    private const val TEXT_MUTED = 0xFF9A9AA0.toInt()
    private const val TEXT_SOFT = 0xFFDCDCE0.toInt()
    private const val DIVIDER = 0xFF4A4A4D.toInt()
    private const val RED = 0xFFF0483E.toInt()

    fun render(
        c: Context, state: MatchState?, wDp: Int, hDp: Int, scale: Float, kind: Kind,
        now: Long = System.currentTimeMillis(),
        last: MatchSummary? = null, next: MatchSummary? = null, logo: (Team) -> Bitmap?,
    ): Bitmap {
        val wPx = (wDp * scale).toInt().coerceAtLeast(2)
        val hPx = (hDp * scale).toInt().coerceAtLeast(2)
        val bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val r = Ctx(c, canvas, logo, now)

        // Card background.
        val radius = min(wPx, hPx) * 0.12f
        r.fill.color = CARD
        canvas.drawRoundRect(RectF(0f, 0f, wPx.toFloat(), hPx.toFloat()), radius, radius, r.fill)

        val inPlay = state != null && (state.match.phase == Phase.LIVE || state.match.phase == Phase.BREAK)
        if (!inPlay && (last != null || next != null)) {
            val minWs = if (kind == Kind.WIDE) 560f else 236f
            val minHs = if (kind == Kind.WIDE) 262f else 236f
            val ss = min(wPx / minWs, hPx / minHs)
            canvas.save(); canvas.scale(ss, ss)
            if (kind == Kind.WIDE) r.splitWide(last, next, wPx / ss, hPx / ss) else r.splitSmall(last, next, wPx / ss, hPx / ss)
            canvas.restore()
            return bmp
        }
        if (state == null) {
            r.message(canvas, wPx / 2f, hPx / 2f, "Looking for matches\u2026", wPx * 0.8f, min(wPx, hPx) * 0.09f)
            return bmp
        }
        val m = state.match
        val hasSubtitle = kind == Kind.WIDE && m.format == Format.TEST && m.phase != Phase.UPCOMING && m.phase != Phase.COMPLETE && m.resultText.isNotBlank()
        val minW = if (kind == Kind.WIDE) 560f else 236f
        val minH = if (kind == Kind.WIDE) (262f + if (hasSubtitle) 18f else 0f) else 236f
        val s = min(wPx / minW, hPx / minH)
        val wd = wPx / s
        val hd = hPx / s
        canvas.save()
        canvas.scale(s, s)
        if (kind == Kind.WIDE) r.wide(state, wd, hd, hasSubtitle) else r.small(state, wd, hd)
        canvas.restore()
        return bmp
    }

    private class Ctx(val c: Context, val cv: Canvas, val logo: (Team) -> Bitmap?, val now: Long) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { fontFeatureSettings = "tnum" }

        fun style(size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.LEFT): TextPaint {
            text.textSize = size
            text.typeface = Fonts.weight(c, weight)
            text.color = color
            text.textAlign = align
            text.letterSpacing = 0f
            return text
        }

        fun width(s: String, size: Float, weight: Int): Float = style(size, weight, WHITE).measureText(s)

        /** Draws [s] shrinking the font to fit [maxW]. Returns the drawn width. */
        fun fit(s: String, x: Float, y: Float, size: Float, weight: Int, color: Int, align: Paint.Align, maxW: Float, minSize: Float = size * 0.5f): Float {
            var sz = size
            val p = style(sz, weight, color, align)
            while (p.measureText(s) > maxW && sz > minSize) { sz -= 1f; p.textSize = sz }
            val shown = if (p.measureText(s) > maxW) TextUtils.ellipsize(s, p, maxW, TextUtils.TruncateAt.END).toString() else s
            cv.drawText(shown, x, y, p)
            return p.measureText(shown)
        }

        fun message(canvas: Canvas, cx: Float, cy: Float, s: String, maxW: Float, size: Float) {
            fit(s, cx, cy, size, 500, TEXT_DIM, Paint.Align.CENTER, maxW)
        }

        /** Multi-line centred text, at most [maxLines]. */
        fun wrapped(s: String, cx: Float, top: Float, maxW: Float, size: Float, weight: Int, color: Int, maxLines: Int) {
            val p = style(size, weight, color, Paint.Align.LEFT)
            val layout = StaticLayout.Builder.obtain(s, 0, s.length, p, maxW.toInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
            cv.save(); cv.translate(cx - maxW / 2f, top); layout.draw(cv); cv.restore()
        }

        /** Runs of mixed-size text on one baseline. */
        fun parts(items: List<Triple<String, Float, Int>>, x: Float, y: Float, align: Paint.Align) {
            val gap = 5f
            val widths = items.map { (t, sz, w) -> width(t, sz, w) }
            val total = widths.sum() + gap * (items.size - 1)
            var cx = if (align == Paint.Align.RIGHT) x - total else x
            items.forEachIndexed { i, (t, sz, w) ->
                val p = style(sz, w, if (sz <= 14f) TEXT_MUTED else TEXT_DIM, Paint.Align.LEFT)
                cv.drawText(t, cx, y, p)
                cx += widths[i] + gap
            }
        }

        fun logoOrBadge(team: Team, cx: Float, top: Float, boxW: Float, boxH: Float) {
            val bmp = logo(team)
            if (bmp != null) {
                val sc = min(boxW / bmp.width, boxH / bmp.height)
                val w = bmp.width * sc
                val h = bmp.height * sc
                cv.drawBitmap(bmp, null, RectF(cx - w / 2, top + (boxH - h) / 2, cx + w / 2, top + (boxH + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            } else {
                val rad = min(boxW, boxH) / 2f
                fill.color = 0xFF4A4A4F.toInt()
                cv.drawCircle(cx, top + boxH / 2, rad, fill)
                fit(team.code.take(3), cx, top + boxH / 2 + rad * 0.3f, rad * 0.8f, 800, WHITE, Paint.Align.CENTER, rad * 1.6f)
            }
        }

        fun pill(label: String, cx: Float, cy: Float, color: Int, size: Float, h: Float) {
            val p = style(size, 700, WHITE, Paint.Align.LEFT)
            p.letterSpacing = 0.06f
            val w = p.measureText(label) + h * 0.95f
            fill.color = color
            cv.drawRoundRect(RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), h / 2.6f, h / 2.6f, fill)
            p.textAlign = Paint.Align.CENTER
            cv.drawText(label, cx, cy + size * 0.36f, p)
            p.letterSpacing = 0f
        }

        fun bat(cx: Float, cy: Float, len: Float) {
            fill.color = TEXT_MUTED
            cv.save(); cv.rotate(45f, cx, cy)
            cv.drawRoundRect(RectF(cx - len * 0.12f, cy - len / 2, cx + len * 0.12f, cy + len / 2), 2f, 2f, fill)
            cv.restore()
        }

        fun chipColor(k: BallKind) = when (k) {
            BallKind.FOUR -> 0xFF3B82F6.toInt()
            BallKind.SIX -> 0xFF3FC45A.toInt()
            BallKind.WICKET -> 0xFFE5483F.toInt()
            BallKind.EXTRA -> 0xFF58D4E6.toInt()
            else -> 0xFF3A3A3D.toInt()
        }

        /** Previous over, a gap, the current over, then empty rings for balls still to come. */
        fun chips(prev: List<Ball>?, cur: List<Ball>, x: Float, cy: Float, d: Float, maxW: Float, center: Boolean) {
            val gap = d * 0.2f
            val remaining = (6 - cur.count { it.legal }).coerceAtLeast(0)
            val n = (prev?.size ?: 0) + cur.size + remaining
            val groupGap = if (prev != null) d * 0.45f else 0f
            var dd = d
            fun total(dm: Float) = n * dm + (n - 1) * dm * 0.2f + (if (prev != null) dm * 0.45f else 0f)
            if (total(dd) > maxW) dd = d * maxW / total(dd)
            val g = dd * 0.2f
            var cx = if (center) x + (maxW - total(dd)) / 2f else x
            var lastX = -1f
            fun one(b: Ball?) {
                val rad = dd / 2f
                val mid = cx + rad
                when {
                    b == null -> { stroke.color = 0xFF5A5A5E.toInt(); stroke.strokeWidth = dd * 0.08f; cv.drawCircle(mid, cy, rad - stroke.strokeWidth / 2, stroke) }
                    b.kind == BallKind.DOT -> { fill.color = 0xFF6A6A6E.toInt(); cv.drawCircle(mid, cy, dd * 0.2f, fill) }
                    else -> {
                        fill.color = chipColor(b.kind)
                        cv.drawCircle(mid, cy, rad, fill)
                        val dark = b.kind == BallKind.EXTRA
                        val sz = if (b.label.length > 1) dd * 0.42f else dd * 0.52f
                        style(sz, 700, if (dark) 0xFF053B44.toInt() else WHITE, Paint.Align.CENTER)
                        cv.drawText(b.label, mid, cy + sz * 0.36f, text)
                    }
                }
                if (b != null) lastX = mid
                cx += dd + g
            }
            prev?.forEach { one(it) }
            if (prev != null) cx += groupGap - g
            cur.forEach { one(it) }
            // Ring the most recent ball.
            if (lastX > 0f) {
                stroke.color = 0xFF3B82F6.toInt(); stroke.strokeWidth = dd * 0.09f
                val lastBall = cur.lastOrNull() ?: prev?.lastOrNull()
                if (lastBall != null && lastBall.kind != BallKind.DOT) cv.drawCircle(lastX, cy, dd / 2f + dd * 0.1f, stroke)
            }
            repeat(remaining) { one(null) }
        }

        fun batterLine(name: String, runs: Int, balls: Int, rightX: Float, y: Float, size: Float, maxW: Float, shortName: Boolean) {
            val small = size * 0.7f
            val ballsS = balls.toString()
            val wBalls = width(ballsS, small, 400) + 5f
            val runsS = runs.toString()
            val wRuns = width(runsS, size, 700) + 6f
            var nm = name
            if (shortName) nm = name.substringAfter(' ', name)
            val nameMax = (maxW - wBalls - wRuns).coerceAtLeast(20f)
            // draw right to left
            style(small, 400, TEXT_MUTED, Paint.Align.RIGHT); cv.drawText(ballsS, rightX, y, text)
            style(size, 700, WHITE, Paint.Align.RIGHT); cv.drawText(runsS, rightX - wBalls, y, text)
            fit(nm, rightX - wBalls - wRuns, y, size, 400, TEXT_SOFT, Paint.Align.RIGHT, nameMax, size * 0.6f)
        }

        fun bowlerLine(live: LiveDetail?, x: Float, y: Float, size: Float, maxW: Float, shortName: Boolean) {
            val b = live?.bowler ?: return
            val fig = "${b.wickets}/${b.runs}"
            val wf = width(fig, size, 700) + 6f
            val nm = if (shortName) b.name.substringAfter(' ', b.name) else b.name
            val used = fit(nm, x, y, size, 400, TEXT_SOFT, Paint.Align.LEFT, (maxW - wf).coerceAtLeast(20f), size * 0.6f)
            style(size, 700, WHITE, Paint.Align.LEFT); cv.drawText(fig, x + used + 6f, y, text)
        }

        fun pillSpec(m: MatchSummary): Pair<String, Int> = when (m.phase) {
            Phase.LIVE -> "IN PLAY" to 0xFF2F8F2F.toInt()
            Phase.BREAK -> m.statusText to 0xFF2D62C8.toInt()
            Phase.COMPLETE -> "RESULT" to 0xFFA8741A.toInt()
            Phase.UPCOMING -> (if (m.startMillis - now in 0..(24 * 3600_000L)) Display.countdown(m, now).uppercase() else "UPCOMING") to 0xFF555558.toInt()
        }

        fun nonLiveText(m: MatchSummary): String = when (m.phase) {
            Phase.UPCOMING -> Display.startLine(m, ZoneId.systemDefault())
            else -> m.resultText.ifBlank { m.statusText }
        }

        fun teamMetrics(s: MatchState, t: Team, left: Boolean, x: Float, y: Float) {
            val m = s.match
            val overs = Display.overs(m, t.id)
            if (overs.isEmpty()) return
            val rr = Display.runRate(m, t.id)
            val batting = Display.isBatting(s, t.id)
            val items = ArrayList<Triple<String, Float, Int>>()
            if (left) {
                items += Triple(overs, 18f, 400); items += Triple("Ov", 13f, 400)
                if (rr.isNotEmpty()) { items += Triple(rr, 18f, 400); items += Triple("RR", 13f, 400) }
                if (batting) {
                    val total = items.sumOf { width(it.first, it.second, it.third).toDouble() }.toFloat() + 5f * (items.size - 1)
                    bat(x + total + 14f, y - 6f, 17f)
                }
                parts(items, x, y, Paint.Align.LEFT)
            } else {
                if (rr.isNotEmpty()) { items += Triple("RR", 13f, 400); items += Triple(rr, 18f, 400) }
                items += Triple("Ov", 13f, 400); items += Triple(overs, 18f, 400)
                if (batting) {
                    val total = items.sumOf { width(it.first, it.second, it.third).toDouble() }.toFloat() + 5f * (items.size - 1)
                    bat(x - total - 14f, y - 6f, 17f)
                }
                parts(items, x, y, Paint.Align.RIGHT)
            }
        }

        fun progress(frac: Float?, x: Float, y: Float, w: Float, left: Boolean) {
            frac ?: return
            val x0 = if (left) x else x - w
            fill.color = DIVIDER
            cv.drawRoundRect(RectF(x0, y, x0 + w, y + 4f), 2f, 2f, fill)
            fill.color = RED
            cv.drawRoundRect(RectF(x0, y, x0 + w * frac.coerceAtLeast(0.02f), y + 4f), 2f, 2f, fill)
        }

        // ------------------------------------------------------------------ wide

        /** Score block: optional small prior-innings line above, main score, or a smaller dim total when demoted. */
        fun scoreBlock(v: Display.ScoreView, dim: Boolean, x: Float, y: Float, align: Paint.Align, avail: Float, big: Float, priorSz: Float, demotedSz: Float) {
            val white = if (dim) 0xFF8E8E93.toInt() else WHITE
            if (v.demoted) { fit(v.main, x, y, demotedSz, 600, 0xFF8E8E93.toInt(), align, avail, 12f); return }
            if (v.prior.isNotBlank()) fit(v.prior, x, y - big * 0.9f, priorSz, 600, 0xFF8E8E93.toInt(), align, avail, 9f)
            fit(v.main, x, y, big, 700, white, align, avail, 15f)
        }

        fun wide(s: MatchState, wd: Float, hd: Float, hasSubtitle: Boolean) {
            val m = s.match
            val pad = 24f
            val dy = if (hasSubtitle) 18f else 0f
            fit(m.title, wd / 2, 38f, 19f, 500, TEXT_DIM, Paint.Align.CENTER, wd - pad * 2, 12f)
            if (hasSubtitle) fit(m.resultText, wd / 2, 58f, 14f, 400, TEXT_MUTED, Paint.Align.CENTER, wd - pad * 2, 10f)

            val logoBoxW = 46f; val logoBoxH = 50f
            val lx = pad + logoBoxW / 2; val rx = wd - pad - logoBoxW / 2
            val top = 54f + dy
            logoOrBadge(m.home, lx, top, logoBoxW, logoBoxH)
            logoOrBadge(m.away, rx, top, logoBoxW, logoBoxH)
            fit(m.home.code, lx, top + logoBoxH + 21f, 18f, 600, 0xFFCFCFD4.toInt(), Paint.Align.CENTER, 70f)
            fit(m.away.code, rx, top + logoBoxH + 21f, 18f, 600, 0xFFCFCFD4.toInt(), Paint.Align.CENTER, 70f)

            val (pillText, pillColor) = pillSpec(m)
            val pillW = width(pillText, 15f, 700) + 30f
            val sx0 = pad + logoBoxW + 18f
            val availScore = wd / 2 - pillW / 2 - 10f - sx0
            val scoreY = top + 52f
            val metricY = scoreY + 28f
            val barY = metricY + 10f
            val vH = Display.scoreView(s, m.home.id); val vA = Display.scoreView(s, m.away.id)
            val dimH = m.inningsOf(m.home.id).isEmpty(); val dimA = m.inningsOf(m.away.id).isEmpty()
            scoreBlock(vH, dimH, sx0, scoreY, Paint.Align.LEFT, availScore, 46f, 15f, 30f)
            scoreBlock(vA, dimA, wd - sx0, scoreY, Paint.Align.RIGHT, availScore, 46f, 15f, 30f)
            pill(pillText, wd / 2, scoreY - 17f, pillColor, 15f, 30f)
            teamMetrics(s, m.home, true, sx0, metricY)
            teamMetrics(s, m.away, false, wd - sx0, metricY)
            if (m.phase != Phase.UPCOMING) {
                progress(Display.oversFraction(m, m.home.id), sx0, barY, 130f, true)
                progress(Display.oversFraction(m, m.away.id), wd - sx0, barY, 130f, false)
            }

            // Bottom block, anchored to the bottom edge.
            val divY = hd - 86f
            fill.color = DIVIDER
            cv.drawRect(pad, divY, wd - pad, divY + 1.5f, fill)
            val live = s.live
            if (m.phase == Phase.LIVE && live != null) {
                val half = (wd - pad * 2) * 0.46f
                bowlerLine(live, pad, divY + 30f, 20f, half, false)
                chips(live.previousOver, live.currentOver, pad, divY + 54f, 26f, (wd - pad * 2) * 0.62f, false)
                val chase = Display.chaseLine(m)
                var by = divY + 30f
                for (b in live.batters.take(2)) {
                    batterLine(b.name, b.runs, b.balls, wd - pad, by, 20f, (wd - pad * 2) * 0.5f, false)
                    by += 26f
                }
                if (chase != null && live.batters.size < 2) fit(chase, wd - pad, divY + 56f, 14f, 400, TEXT_MUTED, Paint.Align.RIGHT, half, 10f)
            } else {
                val txt = nonLiveText(m)
                wrapped(txt, wd / 2, divY + 14f, wd - pad * 2, if (m.phase == Phase.COMPLETE) 20f else 17f, if (m.phase == Phase.COMPLETE) 700 else 400, if (m.phase == Phase.COMPLETE) WHITE else TEXT_DIM, 2)
            }
        }


        // ------------------------------------------------------------------ last result | next match

        private fun label(s: String, cx: Float, y: Float, size: Float) {
            val p = style(size, 700, TEXT_MUTED, Paint.Align.CENTER); p.letterSpacing = 0.14f
            cv.drawText(s, cx, y, p); p.letterSpacing = 0f
        }

        private fun dateText(m: MatchSummary): String =
            java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.getDefault())
                .format(java.time.Instant.ofEpochMilli(m.startMillis).atZone(ZoneId.systemDefault()))

        private fun timeText(m: MatchSummary): String =
            java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.getDefault())
                .format(java.time.Instant.ofEpochMilli(m.startMillis).atZone(ZoneId.systemDefault()))

        private fun resultRow(m: MatchSummary, t: Team, x0: Float, x1: Float, cy: Float, logoSz: Float, codeSz: Float, scoreSz: Float) {
            logoOrBadge(t, x0 + logoSz / 2, cy - logoSz / 2, logoSz, logoSz)
            val score = Display.score(m, t.id).ifBlank { "\u2013" }
            val sw = fit(score, x1, cy + scoreSz * 0.36f, scoreSz, 700, WHITE, Paint.Align.RIGHT, (x1 - x0) * 0.62f, scoreSz * 0.5f)
            fit(t.code, x0 + logoSz + 10f, cy + codeSz * 0.36f, codeSz, 600, 0xFFCFCFD4.toInt(), Paint.Align.LEFT, (x1 - x0) - logoSz - sw - 18f, codeSz * 0.6f)
        }

        fun splitWide(last: MatchSummary?, next: MatchSummary?, wd: Float, hd: Float) {
            val half = wd / 2f
            val pad = 24f
            fill.color = DIVIDER
            cv.drawRect(half - 0.75f, 26f, half + 0.75f, hd - 26f, fill)
            if (last != null) {
                label("LAST RESULT", half / 2f, 36f, 13f)
                fit(last.title, half / 2f, 60f, 15f, 400, TEXT_DIM, Paint.Align.CENTER, half - pad * 2, 10f)
                resultRow(last, last.home, pad, half - pad, 100f, 36f, 22f, 36f)
                resultRow(last, last.away, pad, half - pad, 150f, 36f, 22f, 36f)
                wrapped(last.resultText.ifBlank { last.statusText }, half / 2f, hd - 72f, half - pad * 2, 18f, 700, WHITE, 2)
            } else message(cv, half / 2f, hd / 2f, "No recent result", half - pad * 2, 16f)
            if (next != null) {
                val cx = half + half / 2f
                label("NEXT MATCH", cx, 36f, 13f)
                fit(next.title, cx, 60f, 15f, 400, TEXT_DIM, Paint.Align.CENTER, half - pad * 2, 10f)
                val lx = half + pad + 24f; val rx = wd - pad - 24f
                logoOrBadge(next.home, lx, 84f, 46f, 50f)
                logoOrBadge(next.away, rx, 84f, 46f, 50f)
                fit(next.home.code, lx, 158f, 18f, 600, 0xFFCFCFD4.toInt(), Paint.Align.CENTER, 64f)
                fit(next.away.code, rx, 158f, 18f, 600, 0xFFCFCFD4.toInt(), Paint.Align.CENTER, 64f)
                val mid = half - 60f - 0f
                val mw = (rx - lx) - 70f
                fit(dateText(next), cx, 104f, 20f, 700, WHITE, Paint.Align.CENTER, mw, 12f)
                fit(timeText(next), cx, 126f, 16f, 400, TEXT_DIM, Paint.Align.CENTER, mw, 11f)
                fit(next.venue.substringBefore(',').ifBlank { next.venue }, cx, 146f, 14f, 400, TEXT_MUTED, Paint.Align.CENTER, mw, 9f)
                val cd = Display.countdown(next, now)
                if (cd.isNotBlank()) pill(cd.uppercase(), cx, 172f, 0xFF4A4A4E.toInt(), 12f, 24f)
            } else message(cv, half + half / 2f, hd / 2f, "No upcoming match", half - pad * 2, 16f)
        }

        fun splitSmall(last: MatchSummary?, next: MatchSummary?, wd: Float, hd: Float) {
            val pad = 16f
            if (last != null) {
                label("LAST RESULT", wd / 2f, 22f, 10f)
                resultRow(last, last.home, pad, wd - pad, 48f, 22f, 15f, 21f)
                resultRow(last, last.away, pad, wd - pad, 78f, 22f, 15f, 21f)
                fit(last.resultText.ifBlank { last.statusText }, wd / 2f, 108f, 13f, 700, WHITE, Paint.Align.CENTER, wd - pad * 2, 9f)
            }
            fill.color = DIVIDER
            cv.drawRect(pad, 120f, wd - pad, 121.5f, fill)
            if (next != null) {
                label("NEXT", wd / 2f, 140f, 10f)
                val lx = pad + 16f; val rx = wd - pad - 16f
                logoOrBadge(next.home, lx, 150f, 30f, 33f)
                logoOrBadge(next.away, rx, 150f, 30f, 33f)
                fit(next.home.code, lx, 202f, 14f, 600, 0xFFCFCFD4.toInt(), Paint.Align.CENTER, 44f, 9f)
                fit(next.away.code, rx, 202f, 14f, 600, 0xFFCFCFD4.toInt(), Paint.Align.CENTER, 44f, 9f)
                val mw = (rx - lx) - 50f
                fit(dateText(next), wd / 2f, 166f, 15f, 700, WHITE, Paint.Align.CENTER, mw, 9f)
                fit(timeText(next), wd / 2f, 186f, 13f, 400, TEXT_DIM, Paint.Align.CENTER, mw, 9f)
            } else message(cv, wd / 2f, 170f, "No upcoming match", wd - pad * 2, 14f)
        }

        // ------------------------------------------------------------------ small

        fun small(s: MatchState, wd: Float, hd: Float) {
            val m = s.match
            val pad = 16f
            val logoW = 30f; val logoH = 33f
            logoOrBadge(m.home, pad + logoW / 2, 14f, logoW, logoH)
            logoOrBadge(m.away, wd - pad - logoW / 2, 14f, logoW, logoH)
            style(16f, 600, 0xFFCFCFD4.toInt(), Paint.Align.LEFT)
            cv.drawText(m.home.code, pad + logoW + 8f, 36f, text)
            style(16f, 600, 0xFFCFCFD4.toInt(), Paint.Align.RIGHT)
            val awayCodeX = wd - pad - logoW - 8f
            cv.drawText(m.away.code, awayCodeX, 36f, text)
            if (Display.isBatting(s, m.away.id)) bat(awayCodeX - width(m.away.code, 16f, 600) - 10f, 30f, 14f)
            if (Display.isBatting(s, m.home.id)) bat(pad + logoW + 8f + width(m.home.code, 16f, 600) + 10f, 30f, 14f)

            val colW = (wd - pad * 2 - 6f) / 2f
            val sy = 74f
            val dimH = m.inningsOf(m.home.id).isEmpty(); val dimA = m.inningsOf(m.away.id).isEmpty()
            scoreBlock(Display.scoreView(s, m.home.id), dimH, pad, sy, Paint.Align.LEFT, colW, 27f, 12f, 19f)
            scoreBlock(Display.scoreView(s, m.away.id), dimA, wd - pad, sy, Paint.Align.RIGHT, colW, 27f, 12f, 19f)
            fun sub(t: Team) = m.inningsOf(t.id).lastOrNull()?.let { "${it.oversText} Ov \u00B7 ${Display.runRate(m, t.id)}" }.orEmpty()
            fit(sub(m.home), pad, 94f, 13f, 400, TEXT_MUTED, Paint.Align.LEFT, colW, 9f)
            fit(sub(m.away), wd - pad, 94f, 13f, 400, TEXT_MUTED, Paint.Align.RIGHT, colW, 9f)
            val (pillText, pillColor) = pillSpec(m)
            pill(pillText.take(12), wd / 2, 114f, pillColor, 10f, 18f)

            val live = s.live
            if (m.phase == Phase.LIVE && live != null) {
                chips(null, live.currentOver.takeLast(8), pad, 146f, 21f, wd - pad * 2, true)
                val by = hd - 40f
                val bw = (wd - pad * 2) * 0.46f
                live.bowler?.let {
                    fit(it.name.substringAfter(' ', it.name), pad, by, 15f, 400, TEXT_SOFT, Paint.Align.LEFT, bw, 10f)
                    style(16f, 700, WHITE, Paint.Align.LEFT); cv.drawText("${it.wickets}/${it.runs}", pad, by + 20f, text)
                }
                var y = by
                for (b in live.batters.take(2)) {
                    batterLine(b.name, b.runs, b.balls, wd - pad, y, 15f, (wd - pad * 2) * 0.55f, true)
                    y += 20f
                }
            } else {
                val txt = nonLiveText(m)
                wrapped(txt, wd / 2, 134f, wd - pad * 2, if (m.phase == Phase.COMPLETE) 17f else 15f, if (m.phase == Phase.COMPLETE) 700 else 400, if (m.phase == Phase.COMPLETE) WHITE else TEXT_DIM, 4)
            }
        }
    }

}
