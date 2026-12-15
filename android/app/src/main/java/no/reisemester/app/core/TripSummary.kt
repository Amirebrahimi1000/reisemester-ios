package no.reisemester.app.core

/*
 * Trip summary (docs/feature-spec.md §4): fills the shared templates
 * summary_template[_en].html / .txt. Pure Kotlin (no android.*), testable on the JVM.
 */

data class SummaryStanding(val avatar: String, val name: String, val raw: Int, val fair: Int)

/** A photo already scaled and JPEG-encoded by the caller, as base64. */
data class SummaryPhoto(val base64Jpeg: String, val caption: String)

data class TripSummaryData(
    val tripEmoji: String,
    val tripName: String,
    val from: String,
    val to: String,
    val distanceKm: Int,
    val date: String,
    val stars: Int,
    val levelNumber: Int,
    val levelName: String,
    val countryFlags: List<String>,
    val countriesCount: Int,
    val quizCorrect: Int,
    val quizAnswered: Int,
    val bingoFound: Int,
    val platesFound: Int,
    val missionsDone: Int,
    val pausesDone: Int,
    val photosCount: Int,
    val journalCount: Int,
    /** Sorted like the leaderboard (total). */
    val standings: List<SummaryStanding>,
    /** At most [TripSummary.MAX_PHOTOS], newest first. */
    val photos: List<SummaryPhoto>,
    /** All entries, newest first. */
    val journal: List<JournalEntry>,
)

object TripSummary {
    const val MAX_PHOTOS = 12
    const val PHOTO_MAX_SIDE = 800
    const val PHOTO_QUALITY = 70

    private val placeholder = Regex("""\{\{([A-Z_]+)\}\}""")

    /** Escapes & < > " ' for safe insertion into HTML text and attributes. */
    fun escapeHtml(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (c in s) when (c) {
            '&' -> sb.append("&amp;")
            '<' -> sb.append("&lt;")
            '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            '\'' -> sb.append("&#39;")
            else -> sb.append(c)
        }
        return sb.toString()
    }

    /**
     * Replaces every {{NAME}} in one pass (so user text containing "{{…}}" is never
     * substituted again). Unknown placeholders become empty, so no "{{NAME}}" is left.
     */
    fun fill(template: String, values: Map<String, String>): String =
        placeholder.replace(template) { m -> values[m.groupValues[1]] ?: "" }

    private fun scalarValues(d: TripSummaryData): Map<String, String> = mapOf(
        "TRIP_EMOJI" to d.tripEmoji,
        "TRIP_NAME" to d.tripName,
        "FROM" to d.from,
        "TO" to d.to,
        "DISTANCE_KM" to d.distanceKm.toString(),
        "DATE" to d.date,
        "STARS" to d.stars.toString(),
        "LEVEL_NUMBER" to d.levelNumber.toString(),
        "LEVEL_NAME" to d.levelName,
        "COUNTRY_FLAGS" to d.countryFlags.joinToString(" "),
        "COUNTRIES_COUNT" to d.countriesCount.toString(),
        "QUIZ_CORRECT" to d.quizCorrect.toString(),
        "QUIZ_ANSWERED" to d.quizAnswered.toString(),
        "BINGO_FOUND" to d.bingoFound.toString(),
        "PLATES_FOUND" to d.platesFound.toString(),
        "MISSIONS_DONE" to d.missionsDone.toString(),
        "PAUSES_DONE" to d.pausesDone.toString(),
        "PHOTOS_COUNT" to d.photosCount.toString(),
        "JOURNAL_COUNT" to d.journalCount.toString(),
    )

    fun html(template: String, d: TripSummaryData): String {
        val e = ::escapeHtml
        val values = scalarValues(d).mapValues { e(it.value) }.toMutableMap()
        values["STANDINGS_ROWS"] = d.standings.mapIndexed { i, s ->
            "<tr><td>${i + 1}</td><td>${e(s.avatar)} ${e(s.name)}</td><td class=\"num\">${s.raw}</td><td class=\"num\">${s.fair}</td></tr>"
        }.joinToString("")
        values["STANDINGS_TEXT"] = standingsText(d).let(e)
        values["PHOTOS_HTML"] = d.photos.take(MAX_PHOTOS).joinToString("") { p ->
            // Base64 only contains [A-Za-z0-9+/=]; escaped anyway so nothing can break out of the attribute.
            "<figure><img src=\"data:image/jpeg;base64,${e(p.base64Jpeg)}\" alt=\"\"><figcaption>${e(p.caption)}</figcaption></figure>"
        }
        values["JOURNAL_HTML"] = d.journal.joinToString("") { j ->
            "<article><h3>${e(j.mood)} ${e(j.date)} · ${e(j.country)}</h3><p>${e(j.text)}</p></article>"
        }
        return fill(template, values)
    }

    fun text(template: String, d: TripSummaryData): String {
        val values = scalarValues(d).toMutableMap()
        values["STANDINGS_TEXT"] = standingsText(d)
        values["STANDINGS_ROWS"] = ""
        values["PHOTOS_HTML"] = ""
        values["JOURNAL_HTML"] = ""
        return fill(template, values)
    }

    private fun standingsText(d: TripSummaryData): String =
        d.standings.mapIndexed { i, s -> "${i + 1}. ${s.avatar} ${s.name} – ${s.fair} ⭐\n" }.joinToString("")
}
