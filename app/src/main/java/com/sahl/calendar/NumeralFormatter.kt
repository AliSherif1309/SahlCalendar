package com.sahl.calendar

/**
 * Shared helper for displaying digits in Eastern Arabic-Indic (٠..٩) or Western (0..9) style.
 * Never use for internal storage, numeric calculations, or ContentProvider numeric columns.
 */
object NumeralFormatter {
    const val STYLE_ARABIC = "ar"
    const val STYLE_WESTERN = "en"

    private const val EASTERN_DIGITS = "٠١٢٣٤٥٦٧٨٩"

    fun formatDigits(text: String, useArabicIndic: Boolean): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(
                when {
                    useArabicIndic && ch in '0'..'9' -> EASTERN_DIGITS[ch - '0']
                    !useArabicIndic && ch in '٠'..'٩' -> ('0' + (ch - '٠'))
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun resolveArabicIndic(storedPref: String?, effectiveLang: String): Boolean = when (storedPref) {
        STYLE_ARABIC -> true
        STYLE_WESTERN -> false
        else -> effectiveLang == "ar"
    }

    fun toAsciiDigits(text: String): String = formatDigits(text, false)
}
