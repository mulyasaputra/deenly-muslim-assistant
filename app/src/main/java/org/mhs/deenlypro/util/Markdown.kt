package org.mhs.deenlypro.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineBackgroundSpan
import android.text.style.QuoteSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import androidx.core.content.ContextCompat
import org.mhs.deenlypro.R

/**
 * Small Markdown renderer for GitHub release notes (no dependencies): headings, **bold**, *italic*, ~~strike~~,
 * `code`, fenced code, links, bullet / numbered / task lists, quotes, horizontal rules and simple tables.
 */
object Markdown {

    private val inline = Regex(
        "(`([^`]+)`)" +                                   // 1,2 code
            "|(!\\[[^\\]]*]\\([^)]*\\))" +                // 3 image (dropped)
            "|(\\[([^\\]]+)]\\(([^)\\s]+)[^)]*\\))" +     // 4,5,6 link
            "|(\\*\\*(.+?)\\*\\*)" +                      // 7,8 bold
            "|(__(.+?)__)" +                              // 9,10 bold
            "|(~~(.+?)~~)" +                              // 11,12 strike
            "|(\\*(?=\\S)(.+?)(?<=\\S)\\*)" +             // 13,14 italic
            "|((?<!\\w)_(?=\\S)(.+?)(?<=\\S)_(?!\\w))" +  // 15,16 italic
            "|(https?://[^\\s)<>\\]]+)"                   // 17 bare link
    )
    private val hr = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
    private val heading = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val bullet = Regex("^(\\s*)[-*+]\\s+(.*)$")
    private val numbered = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
    private val quote = Regex("^\\s{0,3}>\\s?(.*)$")
    private val tableSep = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")

    private class Colors(ctx: Context) {
        val code = ContextCompat.getColor(ctx, R.color.accent_soft)
        val quote = ContextCompat.getColor(ctx, R.color.gold_deep)
        val rule = ContextCompat.getColor(ctx, R.color.chip_stroke)
        val muted = ContextCompat.getColor(ctx, R.color.muted)
    }

    /** [textSizePx] is the size of the TextView that will show the result (used for list indents). */
    fun render(ctx: Context, md: String, textSizePx: Float): CharSequence {
        val c = Colors(ctx)
        val out = SpannableStringBuilder()
        val measure = Paint().apply { textSize = textSizePx }
        val density = ctx.resources.displayMetrics.density
        var inCode = false

        fun endsWithBlank() = out.length >= 2 && out[out.length - 1] == '\n' && out[out.length - 2] == '\n'
        fun blankLine() {
            if (out.isNotEmpty() && !endsWithBlank()) out.append('\n')
        }

        for (raw in md.replace("\r", "").split("\n")) {
            val trimmed = raw.trim()

            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inCode = !inCode
                continue
            }
            if (inCode) {
                val s = out.length
                out.append(raw).append('\n')
                out.setSpan(TypefaceSpan("monospace"), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(BackgroundColorSpan(c.code), s, out.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(RelativeSizeSpan(0.9f), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                continue
            }
            if (trimmed.isEmpty()) {
                blankLine()
                continue
            }

            if (hr.matches(raw)) {
                blankLine()
                val s = out.length
                out.append("\u200B\n")
                out.setSpan(RuleSpan(c.rule, 1.5f * density), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                continue
            }

            val h = heading.find(raw)
            if (h != null) {
                blankLine()
                val level = h.groupValues[1].length
                val s = out.length
                appendInline(out, h.groupValues[2], c)
                out.setSpan(StyleSpan(Typeface.BOLD), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val size = when (level) { 1 -> 1.3f; 2 -> 1.2f; 3 -> 1.12f; else -> 1.05f }
                out.setSpan(RelativeSizeSpan(size), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.append('\n')
                continue
            }

            val q = quote.find(raw)
            if (q != null) {
                val s = out.length
                appendInline(out, q.groupValues[1], c)
                out.setSpan(ForegroundColorSpan(c.muted), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.append('\n')
                out.setSpan(QuoteSpan(c.quote), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                continue
            }

            val b = bullet.find(raw)
            val n = if (b == null) numbered.find(raw) else null
            if (b != null || n != null) {
                val indentSpaces = (b ?: n!!).groupValues[1].length
                val level = indentSpaces / 2
                var body = if (b != null) b.groupValues[2] else n!!.groupValues[3]
                var prefix = if (b != null) "\u2022\u00A0\u00A0" else n!!.groupValues[2] + ".\u00A0"
                if (b != null) {
                    when {
                        body.startsWith("[ ] ") -> { prefix = "\u2610\u00A0\u00A0"; body = body.substring(4) }
                        body.startsWith("[x] ", ignoreCase = true) -> { prefix = "\u2611\u00A0\u00A0"; body = body.substring(4) }
                    }
                }
                val first = (4f + 16f * level) * density
                val rest = first + measure.measureText(prefix)
                val s = out.length
                out.append(prefix)
                appendInline(out, body, c)
                out.append('\n')
                out.setSpan(LeadingMarginSpan.Standard(first.toInt(), rest.toInt()), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                continue
            }

            if (trimmed.startsWith("|")) {
                if (tableSep.matches(raw)) continue
                val cells = trimmed.trim('|').split("|").map { it.trim() }
                appendInline(out, cells.joinToString("   \u00B7   "), c)
                out.append('\n')
                continue
            }

            appendInline(out, raw.trimEnd(), c)
            out.append('\n')
        }
        while (out.isNotEmpty() && out[out.length - 1] == '\n') out.delete(out.length - 1, out.length)
        return out
    }

    private fun appendInline(out: SpannableStringBuilder, text: String, c: Colors) {
        var pos = 0
        for (m in inline.findAll(text)) {
            if (m.range.first > pos) out.append(text, pos, m.range.first)
            val start = out.length
            val g = m.groups
            when {
                g[1] != null -> {
                    out.append(g[2]!!.value)
                    out.setSpan(TypefaceSpan("monospace"), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(BackgroundColorSpan(c.code), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                g[3] != null -> Unit
                g[4] != null -> {
                    appendInline(out, g[5]!!.value, c)
                    out.setSpan(URLSpan(g[6]!!.value), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                g[7] != null || g[9] != null -> {
                    appendInline(out, (g[8] ?: g[10])!!.value, c)
                    out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                g[11] != null -> {
                    appendInline(out, g[12]!!.value, c)
                    out.setSpan(StrikethroughSpan(), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                g[13] != null || g[15] != null -> {
                    appendInline(out, (g[14] ?: g[16])!!.value, c)
                    out.setSpan(StyleSpan(Typeface.ITALIC), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                g[17] != null -> {
                    out.append(g[17]!!.value)
                    out.setSpan(URLSpan(g[17]!!.value), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            pos = m.range.last + 1
        }
        if (pos < text.length) out.append(text, pos, text.length)
    }

    /** A thin horizontal line across the whole paragraph. */
    private class RuleSpan(private val color: Int, private val thickness: Float) : LineBackgroundSpan {
        override fun drawBackground(
            canvas: Canvas, paint: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int,
            text: CharSequence, start: Int, end: Int, lineNumber: Int
        ) {
            val old = paint.color
            paint.color = color
            val y = (top + bottom) / 2f
            canvas.drawRect(left.toFloat(), y - thickness / 2f, right.toFloat(), y + thickness / 2f, paint)
            paint.color = old
        }
    }
}
