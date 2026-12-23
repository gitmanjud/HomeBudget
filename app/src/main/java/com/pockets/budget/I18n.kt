package com.pockets.budget

import java.time.format.DateTimeFormatter
import java.util.Locale

/** App languages. [speech] is what voice typing listens for. */
enum class Language(val label: String, val speech: String, val locale: Locale) {
    EN("English", "en-IN", Locale("en", "IN")),
    KN("ಕನ್ನಡ", "kn-IN", Locale("kn", "IN")),
    MR("मराठी", "mr-IN", Locale("mr", "IN")),
}

/** The language in use. Set from the saved settings; the screens are rebuilt when it changes. */
object Lang {
    @Volatile var current: Language = Language.EN
}

/** Translates an English text; unknown texts (like names the family typed) stay as they are. */
fun tr(text: String): String = when (Lang.current) {
    Language.EN -> text
    Language.KN -> Kannada[text] ?: text
    Language.MR -> Marathi[text] ?: text
}

/** Translates, then fills each {} with the next value. */
fun tr(text: String, vararg values: Any): String {
    var out = tr(text)
    values.forEach { out = out.replaceFirst("{}", it.toString()) }
    return out
}

/** A date format in the current language. */
fun dates(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Lang.current.locale)

/** Kannada and Devanagari digits to 0-9, for voice typing. */
fun plainDigits(text: String) = buildString {
    text.forEach { c ->
        append(
            when (c) {
                in '\u0CE6'..'\u0CEF' -> '0' + (c - '\u0CE6')
                in '\u0966'..'\u096F' -> '0' + (c - '\u0966')
                else -> c
            }
        )
    }
}
