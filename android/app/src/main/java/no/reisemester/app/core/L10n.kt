package no.reisemester.app.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class AppLanguage {
    @SerialName("no") NO,
    @SerialName("en") EN;

    val label: String get() = if (this == NO) "Norsk 🇳🇴" else "English 🇬🇧"
    val raw: String get() = if (this == NO) "no" else "en"

    companion object {
        fun fromRaw(raw: String?): AppLanguage? = when (raw) {
            "no" -> NO
            "en" -> EN
            else -> null
        }
        fun systemDefault(): AppLanguage =
            if (Locale.getDefault().language == "en") EN else NO
    }
}

/**
 * Tiny bilingual helper: t("Hjem", "Home"). GameStore sets [Lang.current]
 * whenever the language changes, so non-UI code (models, level names) can
 * localise too. The whole UI is re-keyed on language, like the iPhone app.
 */
object Lang {
    @Volatile var current: AppLanguage = AppLanguage.systemDefault()
    val isEnglish: Boolean get() = current == AppLanguage.EN
    /** Locale for dates and numbers shown to the user. */
    val locale: Locale get() = if (isEnglish) Locale.UK else Locale.forLanguageTag("nb-NO")
}

fun t(no: String, en: String): String = if (Lang.isEnglish) en else no
