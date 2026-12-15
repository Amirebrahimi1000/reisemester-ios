package no.reisemester.app.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Simple key-value storage, so the store can run in unit tests without Android. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getBool(key: String): Boolean
    fun putBool(key: String, value: Boolean)
    fun remove(key: String)
}

class PrefsStore(context: Context) : KeyValueStore {
    private val p = context.getSharedPreferences("reisemester", Context.MODE_PRIVATE)
    override fun getString(key: String) = p.getString(key, null)
    override fun putString(key: String, value: String) { p.edit().putString(key, value).apply() }
    override fun getBool(key: String) = p.getBoolean(key, false)
    override fun putBool(key: String, value: Boolean) { p.edit().putBoolean(key, value).apply() }
    override fun remove(key: String) { p.edit().remove(key).apply() }
}

class MemoryStore : KeyValueStore {
    val map = HashMap<String, Any>()
    override fun getString(key: String) = map[key] as? String
    override fun putString(key: String, value: String) { map[key] = value }
    override fun getBool(key: String) = map[key] as? Boolean ?: false
    override fun putBool(key: String, value: Boolean) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

data class Toast(val text: String, val id: String = UUID.randomUUID().toString())

data class Level(val name: String, val number: Int)

data class Standing(val member: FamilyMember, val raw: Int, val fair: Int)

data class TeamAverage(val avg: Double, val count: Int)

/**
 * The single source of truth for the app's state. All mutation happens on the
 * main thread (Compose state), and every change is written straight to storage.
 * Mirrors GameStore.swift in the iPhone app.
 */
class GameStore(
    private val kv: KeyValueStore,
    private val filesDir: File? = null,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private val tripsSer = ListSerializer(Trip.serializer())
    private val membersSer = ListSerializer(FamilyMember.serializer())
    private val ledgerSer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), Int.serializer()))
    private val rewardsSer = ListSerializer(Reward.serializer())
    private val redemptionsSer = ListSerializer(Redemption.serializer())

    private fun <T> load(ser: KSerializer<T>, key: String): T? =
        kv.getString(key)?.let { runCatching { appJson.decodeFromString(ser, it) }.getOrNull() }
    private fun <T> save(ser: KSerializer<T>, value: T, key: String) =
        kv.putString(key, appJson.encodeToString(ser, value))

    // MARK: Persisted state

    private var _language by mutableStateOf(AppLanguage.fromRaw(kv.getString("appLanguage")) ?: AppLanguage.systemDefault())
    var language: AppLanguage
        get() = _language
        set(v) {
            Lang.current = v; _language = v; kv.putString("appLanguage", v.raw)
            // Default rewards follow the language until a parent has saved their own.
            if (kv.getString("rewards") == null) _rewards = Reward.samples
        }

    private var _hasSeenWelcome by mutableStateOf(kv.getBool("seenWelcome") || !kv.getString("player").isNullOrEmpty())
    var hasSeenWelcome: Boolean
        get() = _hasSeenWelcome
        set(v) { _hasSeenWelcome = v; kv.putBool("seenWelcome", v) }

    private var _playerName by mutableStateOf(kv.getString("player") ?: "")
    var playerName: String
        get() = _playerName
        set(v) { _playerName = v; kv.putString("player", v) }

    private var _userTrips by mutableStateOf(load(tripsSer, "userTrips") ?: emptyList())
    var userTrips: List<Trip>
        get() = _userTrips
        private set(v) { _userTrips = v; save(tripsSer, v, "userTrips") }

    var activeTripId by mutableStateOf(
        kv.getString("activeTrip").let { id -> if (_userTrips.any { it.id == id }) id!! else _userTrips.firstOrNull()?.id ?: "" }
    )
        private set

    private var _progress by mutableStateOf(load(Progress.serializer(), "progress.$activeTripId") ?: Progress())
    var progress: Progress
        get() = _progress
        set(v) {
            _progress = v
            save(Progress.serializer(), v, "progress.$activeTripId")
            if (!suppress) onProgressChanged()
        }

    private var _members by mutableStateOf(
        (load(membersSer, "members") ?: emptyList()).ifEmpty {
            val saved = kv.getString("player") ?: ""
            if (saved.isNotEmpty()) listOf(FamilyMember(UUID.randomUUID().toString(), saved, "🦊", 9)) else emptyList()
        }
    )
    var members: List<FamilyMember>
        get() = _members
        private set(v) { _members = v; save(membersSer, v, "members") }

    private var _activeMemberId by mutableStateOf(kv.getString("activeMember") ?: _members.firstOrNull()?.id ?: "")
    var activeMemberId: String
        get() = _activeMemberId
        set(v) { _activeMemberId = v; kv.putString("activeMember", v) }

    /** day -> member id -> raw stars earned */
    private var _ledger by mutableStateOf(load(ledgerSer, "ledger") ?: emptyMap())
    var ledger: Map<String, Map<String, Int>>
        get() = _ledger
        private set(v) { _ledger = v; save(ledgerSer, v, "ledger") }

    private var _rewards by mutableStateOf(load(rewardsSer, "rewards") ?: Reward.samples)
    var rewards: List<Reward>
        get() = _rewards
        set(v) { _rewards = v; save(rewardsSer, v, "rewards") }

    private var _redemptions by mutableStateOf(load(redemptionsSer, "redemptions") ?: emptyList())
    var redemptions: List<Redemption>
        get() = _redemptions
        private set(v) { _redemptions = v; save(redemptionsSer, v, "redemptions") }

    private var _pin by mutableStateOf(kv.getString("parentPin") ?: "")
    var pin: String
        get() = _pin
        set(v) { _pin = v; kv.putString("parentPin", v) }

    private var _requireApproval by mutableStateOf(kv.getBool("requireApproval"))
    var requireApproval: Boolean
        get() = _requireApproval
        set(v) { _requireApproval = v; kv.putBool("requireApproval", v) }

    // MARK: Transient UI state
    var celebrateToken by mutableIntStateOf(0)
    var toast by mutableStateOf<Toast?>(null)

    private var lastStars = 0
    private var lastLevel = 1
    private var suppress = false

    init {
        Lang.current = _language
        lastStars = stars
        lastLevel = level.number
    }

    private fun resync() { lastStars = stars; lastLevel = level.number }

    private fun onProgressChanged() {
        val s = stars
        val delta = s - lastStars
        lastStars = s
        val m = activeMember
        if (delta != 0 && m != null) {
            val day = dayKey()
            val forDay = ledger[day] ?: emptyMap()
            ledger = ledger + (day to (forDay + (m.id to ((forDay[m.id] ?: 0) + delta))))
        }
        val lv = level
        if (lv.number > lastLevel) {
            celebrateToken += 1
            toast = Toast("🎉 ${t("Nivå", "Level")} ${lv.number}: ${lv.name}!")
        } else if (delta > 0) {
            toast = Toast("+$delta ⭐ ${m?.avatar ?: ""}")
            if (delta >= 3) celebrateToken += 1
        }
        lastLevel = lv.number
    }

    private inline fun updateProgress(block: (Progress) -> Progress) { progress = block(progress) }

    // MARK: Trips
    val trips: List<Trip> get() = userTrips
    val hasTrips: Boolean get() = userTrips.isNotEmpty()
    val activeTrip: Trip get() = trips.firstOrNull { it.id == activeTripId } ?: trips.firstOrNull() ?: placeholderTrip
    val routeCountries: List<Country> get() = activeTrip.countryIds.mapNotNull { AppData.country(it) }
    val routeIds: List<String> get() = activeTrip.countryIds

    fun setActiveTrip(id: String) {
        activeTripId = id
        kv.putString("activeTrip", id)
        suppress = true
        progress = load(Progress.serializer(), "progress.$id") ?: Progress()
        suppress = false
        resync()
    }
    fun addTrip(trip: Trip) { userTrips = userTrips + trip; setActiveTrip(trip.id) }
    fun deleteTrip(id: String) {
        userTrips = userTrips.filterNot { it.id == id }
        kv.remove("progress.$id")
        if (activeTripId == id) setActiveTrip(userTrips.firstOrNull()?.id ?: "")
    }

    // MARK: Content for trip
    val cards: List<BingoCard>
        get() = AppData.bingo.filter { c -> c.countryIds == null || c.countryIds.any { it in routeIds } }
    val quizCategories: List<QuizCategory>
        get() = AppData.quiz.mapNotNull { c ->
            if (c.countryIds != null && c.countryIds.none { it in routeIds }) return@mapNotNull null
            val qs = c.questions.filter { q -> q.countryIds == null || q.countryIds.any { it in routeIds } }
            if (qs.isEmpty()) null else c.copy(questions = qs)
        }
    fun missionText(m: Mission): String = m.desc.replace("{destinasjon}", activeTrip.to.name)

    // MARK: Actions
    fun marked(cardId: String): Set<String> = (progress.bingo[cardId] ?: emptyList()).toSet()
    fun toggleBingo(cardId: String, cell: Int) {
        val key = "$cardId-$cell"
        val set = marked(cardId).let { if (key in it) it - key else it + key }
        updateProgress { it.copy(bingo = it.bingo + (cardId to set.toList())) }
    }
    fun answerQuiz(id: String, correct: Boolean) {
        if (progress.quiz[id] == null) updateProgress { it.copy(quiz = it.quiz + (id to correct)) }
    }
    fun checkIn(id: String) {
        if (id !in progress.countries) updateProgress { it.copy(countries = it.countries + id) }
    }
    fun toggleMission(id: String) = updateProgress { it.copy(missions = it.missions.toggled(id)) }
    fun togglePlate(code: String) = updateProgress { it.copy(plates = it.plates.toggled(code)) }

    fun addJournal(text: String, mood: String, country: String) {
        val date = today().format(DateTimeFormatter.ofPattern(if (Lang.isEnglish) "EEEE d MMMM" else "EEEE d. MMMM", Lang.locale))
        val e = JournalEntry(UUID.randomUUID().toString(), date, country, mood, text)
        updateProgress { it.copy(journal = listOf(e) + it.journal) }
    }
    fun deleteJournal(id: String) = updateProgress { p -> p.copy(journal = p.journal.filterNot { it.id == id }) }
    fun resetTrip() {
        val p = Progress(journal = progress.journal)
        suppress = true; progress = p; suppress = false
        resync()
    }
    fun unlockAchievement(id: String) {
        if (id !in progress.achievements) updateProgress { it.copy(achievements = it.achievements + id) }
    }
    fun guessFlag(code: String, correct: Boolean) {
        if (correct && code !in progress.flags) updateProgress { it.copy(flags = it.flags + code) }
    }

    // MARK: Taste, pauses, photos
    fun rateDish(id: String, stars: Int) = updateProgress { p ->
        p.copy(taste = if (p.taste[id] == stars) p.taste - id else p.taste + (id to stars))
    }
    fun completePause(id: String) {
        if (id !in progress.pauses) updateProgress { it.copy(pauses = it.pauses + id) }
    }
    fun resetPause(id: String) = updateProgress { p -> p.copy(pauses = p.pauses.filterNot { it == id }) }

    val photoDir: File?
        get() = filesDir?.let { File(it, "photos").apply { mkdirs() } }
    fun photoFile(p: PhotoEntry): File? = photoDir?.let { File(it, p.fileName) }
    fun photo(taskId: String): PhotoEntry? = progress.photos.firstOrNull { it.taskId == taskId }

    /** Saves the JPEG bytes and records the photo, replacing any earlier photo for the same task. */
    fun addPhoto(taskId: String, data: ByteArray, caption: String) {
        val id = UUID.randomUUID().toString()
        val date = today().format(DateTimeFormatter.ofPattern(if (Lang.isEnglish) "d MMMM" else "d. MMMM", Lang.locale))
        val entry = PhotoEntry(id, taskId, caption, date, activeMemberId)
        // Write the new file first, so a failed write never loses the old photo.
        val target = photoDir?.let { File(it, entry.fileName) } ?: return
        runCatching { target.writeBytes(data) }.onFailure { return }
        val old = photo(taskId)
        updateProgress { p -> p.copy(photos = listOf(entry) + p.photos.filterNot { it.taskId == taskId }) }
        old?.let { photoFile(it)?.delete() }
    }
    fun deletePhoto(p: PhotoEntry) {
        updateProgress { pr -> pr.copy(photos = pr.photos.filterNot { it.id == p.id }) }
        photoFile(p)?.delete()
    }

    // MARK: Stars
    val bingoCellCount: Int get() = progress.bingo.values.sumOf { it.size }
    val bingoTotal: Int get() = cards.sumOf { it.items.size }
    val quizCorrect: Int get() = progress.quiz.values.count { it }
    val quizAnswered: Int get() = quizCategories.flatMap { it.questions }.count { progress.quiz[it.id] != null }
    val quizTotal: Int get() = quizCategories.sumOf { it.questions.size }

    val stars: Int
        get() {
            val p = progress
            val bonus = p.bingo.entries.sumOf { (k, v) -> Bingo.score(k, v.toSet()).bonus }
            return p.bingo.values.sumOf { it.size } + bonus + p.quiz.values.count { it } * 2 + p.countries.size * 3 +
                p.missions.size * 5 + p.plates.size * 2 + p.journal.size * 3 +
                p.flags.size * 2 + p.achievements.size * 4 + p.taste.size * 2 +
                p.photos.size * 3 + p.pauses.size * 3
        }
    val goalStars: Int get() = activeTrip.goalStars
    val level: Level
        get() {
            val p = stars.toDouble() / max(goalStars, 1).toDouble()
            return when {
                p < 0.15 -> Level(t("Nybegynner", "Beginner"), 1)
                p < 0.4 -> Level(t("Oppdager", "Explorer"), 2)
                p < 0.7 -> Level(t("Veiviser", "Guide"), 3)
                p < 1.0 -> Level(t("Ekspert", "Expert"), 4)
                else -> Level("Reisemester", 5)
            }
        }

    // MARK: Family
    val activeMember: FamilyMember? get() = members.firstOrNull { it.id == activeMemberId } ?: members.firstOrNull()
    val activeName: String get() = activeMember?.name ?: playerName

    fun dayKey(d: LocalDate = today()): String = d.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun addMember(name: String, avatar: String, age: Int) {
        val m = FamilyMember(UUID.randomUUID().toString(), name, avatar, age)
        members = members + m
        if (members.size == 1 || activeMemberId.isEmpty()) activeMemberId = m.id
    }
    fun updateMember(m: FamilyMember) { members = members.map { if (it.id == m.id) m else it } }
    fun deleteMember(id: String) {
        if (members.size <= 1) return
        members = members.filterNot { it.id == id }
        if (activeMemberId == id) activeMemberId = members.firstOrNull()?.id ?: ""
    }

    fun rawPoints(m: FamilyMember, today: Boolean): Int =
        if (today) max(0, ledger[dayKey()]?.get(m.id) ?: 0)
        else max(0, ledger.values.sumOf { it[m.id] ?: 0 })
    fun fairPoints(m: FamilyMember, today: Boolean): Int = (rawPoints(m, today) * m.factor).roundToInt()
    fun standings(today: Boolean): List<Standing> =
        members.map { Standing(it, rawPoints(it, today), fairPoints(it, today)) }.sortedByDescending { it.fair }
    /** Average fair points per player, so a team with more players is not favoured. */
    fun teamAverage(adults: Boolean, today: Boolean): TeamAverage {
        val team = members.filter { it.isAdult == adults }
        if (team.isEmpty()) return TeamAverage(0.0, 0)
        return TeamAverage(team.sumOf { fairPoints(it, today) }.toDouble() / team.size, team.size)
    }

    // MARK: Rewards
    fun spent(m: FamilyMember): Int = redemptions.filter { it.memberId == m.id }.sumOf { it.cost }
    fun balance(m: FamilyMember): Int = max(0, rawPoints(m, today = false) - spent(m))

    fun redeem(r: Reward, m: FamilyMember, now: Long = System.currentTimeMillis()): Boolean {
        if (balance(m) < r.cost) return false
        redemptions = listOf(Redemption(UUID.randomUUID().toString(), m.id, r.title, r.emoji, r.cost, now)) + redemptions
        celebrateToken += 1
        toast = Toast("${r.emoji} ${r.title}!")
        return true
    }

    companion object {
        private val placeholderTrip = Trip(
            "none", "", "🧭", Place("", 0.0, 0.0), Place("", 0.0, 0.0), emptyList(), 150, false, TravelMode.CAR,
        )
    }
}

private fun List<String>.toggled(v: String): List<String> = if (v in this) this - v else this + v
