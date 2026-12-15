package no.reisemester.app.core

import android.content.Context
import kotlinx.serialization.json.Json

val appJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

/**
 * Bundled content. The JSON files are the same ones the iPhone app uses
 * (android/app/build.gradle.kts points the assets folder at Reisemester/Resources),
 * so there is one source of truth for quiz, bingo, countries and so on.
 */
object AppData {
    /** Returns the file's text, or null if it is missing. Tests swap this for a file reader. */
    @Volatile var reader: (String) -> String? = { null }
    private val cache = HashMap<String, Any>()

    fun init(context: Context) {
        val assets = context.applicationContext.assets
        reader = { name -> runCatching { assets.open(name).bufferedReader().use { it.readText() } }.getOrNull() }
        synchronized(cache) { cache.clear() }
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun <reified T> load(name: String): List<T> = synchronized(cache) {
        cache.getOrPut(name) {
            reader("$name.json")?.let { runCatching { appJson.decodeFromString<List<T>>(it) }.getOrNull() } ?: emptyList<T>()
        } as List<T>
    }

    private inline fun <reified T> loadLang(name: String): List<T> {
        if (Lang.isEnglish) {
            val en: List<T> = load("${name}_en")
            if (en.isNotEmpty()) return en
        }
        return load(name)
    }

    val bingo: List<BingoCard> get() = loadLang("bingo")
    val quiz: List<QuizCategory> get() = loadLang("quiz")
    val missions: List<Mission> get() = loadLang("missions")
    val plates: List<Plate> get() = loadLang("plates")
    val countries: List<Country> get() = loadLang("countries")
    val trips: List<Trip> get() = load("trips")
    val regions: List<MapRegion> get() = load("europe")
    fun country(id: String): Country? = countries.firstOrNull { it.id == id }
}
