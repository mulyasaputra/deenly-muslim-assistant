package org.mhs.deenlypro.util

object TranslitUtil {

    /**
     * Formats transliteration string according to user preference:
     * style 0 = Sederhana (Ejaan Indonesia Tanpa Simbol)
     * style 1 = Tajwid Indonesia (aa/ii/uu)
     * style 2 = Diakritik Asli (Internasional)
     */
    fun format(text: String, style: Int): String {
        if (text.isBlank()) return text
        return when (style) {
            0 -> toIndonesianSimple(text)
            1 -> toIndonesianSpelling(text)
            else -> text
        }
    }

    private fun toIndonesianSimple(s: String): String {
        var str = s
        // 1. Clean API artifact Ayn encodings
        str = str.replace("AAa", "'a").replace("AAi", "'i").replace("AAu", "'u")
            .replace("AAL", "'l").replace("AA", "'")

        // 2. Convert Middle Eastern vowel digraphs ('ee' -> 'i', 'oo' -> 'u')
        str = str.replace("eee", "i").replace("ee", "i")
            .replace("ooo", "u").replace("oo", "u")

        // 3. Convert Middle Eastern consonant spellings to Indonesian conventions
        str = str.replace("allatheena", "al-ladzina")
            .replace("allathina", "al-ladzina")
            .replace("alatheena", "al-ladzina")
            .replace("latheena", "ladzina")
            .replace("lathina", "ladzina")

        // 4. Convert diacritics to clean Indonesian letters
        str = str.replace("ā", "a").replace("Ā", "A")
            .replace("ī", "i").replace("Ī", "I")
            .replace("ū", "u").replace("Ū", "U")
            .replace("ḥ", "h").replace("Ḥ", "H")
            .replace("ṣ", "s").replace("Ṣ", "S")
            .replace("ḍ", "d").replace("Ḍ", "D")
            .replace("ṭ", "t").replace("Ṭ", "T")
            .replace("ẓ", "z").replace("Ẓ", "Z")
            .replace("ʿ", "'").replace("ʾ", "'")
            .replace("‘", "'").replace("’", "'")
            .replace("`", "'")

        // 5. Clean common Middle Eastern word joins/prefixes
        str = str.replace("Bismi Allahi", "Bismillahir")
            .replace("bismi Allahi", "bismillahir")
            .replace("arrahmani arraheem", "rahmanir-rahim")
            .replace("arrahmani", "ar-rahmani")
            .replace("arraheem", "ar-rahim")
            .replace("alAAalameen", "al-'alamin")
            .replace("alAAalamin", "al-'alamin")
            .replace("addeen", "ad-din")
            .replace("assirata", "as-sirata")
            .replace("almustaqeem", "al-mustaqim")
            .replace("almustaqim", "al-mustaqim")
            .replace("almaghdoobi", "al-maghdubi")
            .replace("addalleen", "ad-dallin")
            .replace("addallin", "ad-dallin")

        return fixWordSpacingAndHyphens(str)
    }

    private fun toIndonesianSpelling(s: String): String {
        var str = s
        str = str.replace("AAa", "'aa").replace("AAi", "'ii").replace("AAu", "'uu")
            .replace("AAL", "'l").replace("AA", "'")

        str = str.replace("eee", "ii").replace("ee", "ii")
            .replace("ooo", "uu").replace("oo", "uu")

        str = str.replace("allatheena", "al-ladziina")
            .replace("allathina", "al-ladziina")
            .replace("alatheena", "al-ladziina")
            .replace("latheena", "ladziina")
            .replace("lathina", "ladziina")

        str = str.replace("ā", "aa").replace("Ā", "Aa")
            .replace("ī", "ii").replace("Ī", "Ii")
            .replace("ū", "uu").replace("Ū", "Uu")
            .replace("ḥ", "h").replace("Ḥ", "H")
            .replace("ṣ", "s").replace("Ṣ", "S")
            .replace("ḍ", "dh").replace("Ḍ", "Dh")
            .replace("ṭ", "th").replace("Ṭ", "Th")
            .replace("ẓ", "z").replace("Ẓ", "Z")
            .replace("ʿ", "'").replace("ʾ", "'")
            .replace("‘", "'").replace("’", "'")
            .replace("`", "'")

        str = str.replace("Bismi Allahi", "Bismillaahir")
            .replace("bismi Allahi", "bismillaahir")
            .replace("arrahmani arraheem", "rahmaanir-rahiim")
            .replace("arrahmani", "ar-rahmaani")
            .replace("arraheem", "ar-rahiim")
            .replace("alAAalameen", "al-'aalamiin")
            .replace("alAAalamin", "al-'aalamiin")
            .replace("addeen", "ad-diin")
            .replace("assirata", "as-shirootha")
            .replace("almustaqeem", "al-mustaqiim")
            .replace("almustaqim", "al-mustaqiim")
            .replace("almaghdoobi", "al-maghduubi")
            .replace("addalleen", "ad-doolliin")
            .replace("addallin", "ad-doolliin")

        return fixWordSpacingAndHyphens(str)
    }

    private fun fixWordSpacingAndHyphens(s: String): String {
        val sb = StringBuilder()
        for (i in s.indices) {
            val c = s[i]
            if (i > 0 && c.isUpperCase() && s[i - 1].isLowerCase()) {
                sb.append(' ')
            }
            sb.append(c)
        }
        var result = sb.toString().trim()
        result = result.replace(Regex("\\s+"), " ")
            .replace("wa-", "wa ")
            .replace("bi-", "bi ")
            .replace("- ", " ")
        return result
    }
}
