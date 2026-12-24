package org.mhs.deenlypro.util

import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan

/**
 * Utility for parsing Arabic Quran text and applying Tajweed color coding.
 *
 * Supported Tajweed rules:
 * - Ghunnah (Nun/Mim Muschaddadah) -> Pink / Magenta
 * - Qalqalah (ق ط ب ج د with sukun) -> Red
 * - Iqlab (Nun sukun / Tanwin before ب) -> Blue
 * - Ikhfa (Nun sukun / Tanwin before Ikhfa letters) -> Purple
 * - Idgham (Nun sukun / Tanwin before Idgham letters) -> Green
 * - Madd (Mad signs ~ or ٰ ٓ) -> Orange / Gold
 */
object TajweedUtil {

    private val COLOR_GHUNNAH = Color.parseColor("#EC407A")  // Pink
    private val COLOR_QALQALAH = Color.parseColor("#E53935") // Red
    private val COLOR_IQLAB = Color.parseColor("#1E88E5")    // Blue
    private val COLOR_IKHFA = Color.parseColor("#8E24AA")    // Purple
    private val COLOR_IDGHAM = Color.parseColor("#4CAF50")   // Green
    private val COLOR_MADD = Color.parseColor("#FB8C00")     // Gold / Orange

    private const val SUKUN = '\u0652'
    private const val SHADDAH = '\u0651'
    private const val FATHATAN = '\u064B'
    private const val DAMMATAN = '\u064C'
    private const val KASRATAN = '\u064D'
    private const val MADDAH = '\u0653'
    private const val SMALL_MADDAH = '\u06E4'

    private val QALQALAH_CHARS = charArrayOf('ق', 'ط', 'ب', 'ج', 'د')
    private val IDGHAM_CHARS = charArrayOf('ي', 'ر', 'م', 'ل', 'و', 'ن')
    private val IKHFA_CHARS = charArrayOf('ت', 'ث', 'ج', 'د', 'ذ', 'ز', 'س', 'ش', 'ص', 'ض', 'ط', 'ظ', 'ف', 'ق', 'ك')

    fun format(arabicText: String, enabled: Boolean): CharSequence {
        if (!enabled || arabicText.isBlank()) return arabicText

        val builder = SpannableStringBuilder(arabicText)
        val len = arabicText.length

        var i = 0
        while (i < len) {
            val ch = arabicText[i]

            // 1. Ghunnah: Nun or Mim with Shaddah (نّ or مّ)
            if ((ch == 'ن' || ch == 'م') && i + 1 < len && arabicText[i + 1] == SHADDAH) {
                val end = (i + 2).coerceAtMost(len)
                builder.setSpan(ForegroundColorSpan(COLOR_GHUNNAH), i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                i = end
                continue
            }

            // 2. Madd signs (~ or ٓ or ۠)
            if (ch == MADDAH || ch == SMALL_MADDAH || ch == '~') {
                val start = (i - 1).coerceAtLeast(0)
                val end = (i + 1).coerceAtMost(len)
                builder.setSpan(ForegroundColorSpan(COLOR_MADD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                i++
                continue
            }

            // 3. Qalqalah: Qalqalah letter followed by Sukun (or end of word)
            if (QALQALAH_CHARS.contains(ch)) {
                var isQalqalah = false
                var spanEnd = i + 1
                if (i + 1 < len && arabicText[i + 1] == SUKUN) {
                    isQalqalah = true
                    spanEnd = i + 2
                } else if (i + 1 == len || arabicText[i + 1] == ' ' || arabicText[i + 1] == 'ۖ' || arabicText[i + 1] == 'ۗ') {
                    isQalqalah = true
                }

                if (isQalqalah) {
                    builder.setSpan(ForegroundColorSpan(COLOR_QALQALAH), i, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = spanEnd
                    continue
                }
            }

            // 4. Nun Sakinah or Tanwin rules (Iqlab, Idgham, Ikhfa)
            val isNunSakin = (ch == 'ن' && i + 1 < len && arabicText[i + 1] == SUKUN)
            val isTanwin = (ch == FATHATAN || ch == DAMMATAN || ch == KASRATAN)

            if (isNunSakin || isTanwin) {
                var nextCharIdx = if (isNunSakin) i + 2 else i + 1
                // Skip spaces or diacritics if any
                while (nextCharIdx < len && (arabicText[nextCharIdx] == ' ' || arabicText[nextCharIdx] == '\u0671')) {
                    nextCharIdx++
                }

                if (nextCharIdx < len) {
                    val nextCh = arabicText[nextCharIdx]

                    val color = when {
                        nextCh == 'ب' -> COLOR_IQLAB
                        IDGHAM_CHARS.contains(nextCh) -> COLOR_IDGHAM
                        IKHFA_CHARS.contains(nextCh) -> COLOR_IKHFA
                        else -> null
                    }

                    if (color != null) {
                        val spanEnd = (nextCharIdx + 1).coerceAtMost(len)
                        builder.setSpan(ForegroundColorSpan(color), i, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        i = spanEnd
                        continue
                    }
                }
            }

            i++
        }

        return builder
    }
}
