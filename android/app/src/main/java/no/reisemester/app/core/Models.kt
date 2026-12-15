package no.reisemester.app.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BingoItem(val icon: String, val label: String)

@Serializable
data class BingoCard(
    val id: String,
    val title: String,
    val flag: String,
    val items: List<BingoItem>,
    val countryIds: List<String>? = null,
)

@Serializable
data class QuizQuestion(
    val id: String,
    val q: String,
    val options: List<String>,
    val answer: Int,
    val fact: String,
    val countryIds: List<String>? = null,
)

@Serializable
data class QuizCategory(
    val id: String,
    val title: String,
    val flag: String,
    val questions: List<QuizQuestion>,
    val countryIds: List<String>? = null,
)

@Serializable
data class Mission(val id: String, val icon: String, val title: String, val desc: String)

@Serializable
data class Plate(val code: String, val country: String, val flag: String, val onRoute: Boolean) {
    val id: String get() = code
}

@Serializable
data class Country(
    val id: String,
    val name: String,
    val flag: String,
    val capital: String,
    val language: String,
    val hello: String,
    val helloTip: String,
    val currency: String,
    val eat: String,
    val plate: String,
    val facts: List<String>,
    val speechLang: String,
    val speechPhrase: String,
    val latMin: Double,
    val latMax: Double,
    val lonMin: Double,
    val lonMax: Double,
) {
    val centerLat: Double get() = (latMin + latMax) / 2
    val centerLon: Double get() = (lonMin + lonMax) / 2
}

@Serializable
data class Place(val name: String, val lat: Double, val lon: Double)

@Serializable
enum class TravelMode {
    @SerialName("car") CAR,
    @SerialName("train") TRAIN,
    @SerialName("plane") PLANE,
    @SerialName("bus") BUS,
    @SerialName("boat") BOAT,
    @SerialName("foot") FOOT;

    val label: String get() = when (this) {
        CAR -> t("Bil", "Car"); TRAIN -> t("Tog", "Train"); PLANE -> t("Fly", "Plane")
        BUS -> t("Buss", "Bus"); BOAT -> t("Båt", "Boat"); FOOT -> t("Til fots", "On foot")
    }
    val emoji: String get() = when (this) {
        CAR -> "🚗"; TRAIN -> "🚆"; PLANE -> "✈️"; BUS -> "🚌"; BOAT -> "⛴️"; FOOT -> "🥾"
    }
    val isCar: Boolean get() = this == CAR
    /** Ways to spot things that fit this way of travelling (for the plates tile). */
    val findListName: String get() = if (isCar) t("Skiltjakt", "Sign hunt") else t("Finn-lista", "Spot list")
    val findListHint: String get() = if (isCar) t("Bilskilt fra Europa", "European number plates") else t("Ting å finne på veien", "Things to spot on the way")
}

@Serializable
data class Trip(
    val id: String,
    val name: String,
    val emoji: String,
    val from: Place,
    val to: Place,
    val countryIds: List<String>,
    val goalStars: Int,
    val builtIn: Boolean? = null,
    val mode: TravelMode? = null,
) {
    val displayMode: TravelMode get() = mode ?: TravelMode.CAR
}

@Serializable
data class JournalEntry(
    val id: String,
    val date: String,
    val country: String,
    val mood: String,
    val text: String,
)

@Serializable
data class PhotoEntry(
    val id: String,
    val taskId: String,
    val caption: String,
    val date: String,
    val memberId: String,
) {
    val fileName: String get() = "$id.jpg"
}

/** Per-trip progress. Every field has a default so older saves still load. */
@Serializable
data class Progress(
    val bingo: Map<String, List<String>> = emptyMap(),
    val quiz: Map<String, Boolean> = emptyMap(),
    val countries: List<String> = emptyList(),
    val missions: List<String> = emptyList(),
    val plates: List<String> = emptyList(),
    val journal: List<JournalEntry> = emptyList(),
    val flags: List<String> = emptyList(),
    val achievements: List<String> = emptyList(),
    val taste: Map<String, Int> = emptyMap(),
    val photos: List<PhotoEntry> = emptyList(),
    val pauses: List<String> = emptyList(),
)

@Serializable
data class MapRegion(val id: String, val path: String)

@Serializable
data class FamilyMember(
    val id: String,
    val name: String,
    val avatar: String,
    val age: Int,
    /**
     * File name of a real profile photo in the app's own `profiles/` folder, or null.
     * Optional, so data saved before photos existed decodes unchanged. Never shared (QR, text, print).
     * Only changed through GameStore.setMemberPhoto / removeMemberPhoto.
     */
    val photo: String? = null,
) {
    val isAdult: Boolean get() = age >= 18
    /** Younger players get a bonus so a 6-year-old and a 10-year-old compete on equal terms. */
    val factor: Double get() = when {
        age < 7 -> 1.6
        age < 10 -> 1.3
        age < 13 -> 1.1
        else -> 1.0
    }
}

val avatarChoices = listOf("🦊", "🐼", "🦁", "🐯", "🐸", "🐵", "🦄", "🐙", "🐶", "🐱", "🦖", "🐰", "🐻", "🐧", "🦉", "🐢", "🚀", "⚽️", "🌈", "🍕")

/** Who earned one star item, on which day, and how many stars it was worth. */
@Serializable
data class Credit(val memberId: String, val day: String, val stars: Int)

@Serializable
data class Reward(val id: String, val emoji: String, val title: String, val cost: Int) {
    companion object {
        val samples: List<Reward> get() = listOf(
            Reward("r1", "🍦", t("Is ved neste stopp", "Ice cream at the next stop"), 50),
            Reward("r2", "🎵", t("Velg musikken en time", "Choose the music for an hour"), 30),
            Reward("r3", "🍬", t("Velg snacks", "Choose the snacks"), 20),
        )
    }
}

@Serializable
data class Redemption(
    val id: String,
    val memberId: String,
    val rewardTitle: String,
    val emoji: String,
    val cost: Int,
    /** Epoch milliseconds. */
    val date: Long,
)

// MARK: - Bingo scoring

data class BingoScore(
    val rows: Int = 0,
    val cols: Int = 0,
    val diagonals: Int = 0,
    val fullBoard: Boolean = false,
    val bonus: Int = 0,
    val lineCells: Set<Int> = emptySet(),
)

object Bingo {
    val rows: List<List<Int>> = (0 until 4).map { r -> (0 until 4).map { r * 4 + it } }
    val cols: List<List<Int>> = (0 until 4).map { c -> (0 until 4).map { it * 4 + c } }
    val diagonals: List<List<Int>> = listOf(listOf(0, 5, 10, 15), listOf(3, 6, 9, 12))

    fun score(cardId: String, marked: Set<String>): BingoScore {
        fun has(i: Int) = marked.contains("$cardId-$i")
        val lineCells = mutableSetOf<Int>()
        fun count(lines: List<List<Int>>): Int {
            var n = 0
            for (line in lines) if (line.all(::has)) {
                n += 1
                lineCells.addAll(line)
            }
            return n
        }
        val r = count(rows)
        val c = count(cols)
        val d = count(diagonals)
        val full = (0 until 16).all(::has)
        val bonus = r * 3 + c * 3 + d * 5 + (if (full) 15 else 0)
        return BingoScore(r, c, d, full, bonus, lineCells)
    }
}
