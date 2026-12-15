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
import kotlin.random.Random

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

/**
 * One row on the leaderboard. [deviceName] is set for players imported from another
 * phone (shown as "📱 <deviceName>"); they never count towards balance or rewards.
 */
data class Standing(val member: FamilyMember, val raw: Int, val fair: Int, val deviceName: String? = null) {
    val isRemote: Boolean get() = deviceName != null
}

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
    /** Current time in Unix seconds (injectable for tests). */
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
    /** Crops/scales profile photos. Injectable so unit tests run without android.graphics. */
    private val photoEncoder: ProfilePhotoEncoder = AndroidProfilePhotoEncoder,
) {
    private val tripsSer = ListSerializer(Trip.serializer())
    private val membersSer = ListSerializer(FamilyMember.serializer())
    private val ledgerSer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), Int.serializer()))
    private val creditsSer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), Credit.serializer()))
    private val rewardsSer = ListSerializer(Reward.serializer())
    private val redemptionsSer = ListSerializer(Redemption.serializer())
    private val remoteDevicesSer = MapSerializer(String.serializer(), DeviceSnapshot.serializer())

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
            val old = _progress
            _progress = v
            save(Progress.serializer(), v, "progress.$activeTripId")
            if (!suppress) onProgressChanged(old, v)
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

    /**
     * Stars earned before credits existed: day -> member id -> raw stars.
     * Read-only; kept so families who upgrade don't lose points.
     */
    val legacyLedger: Map<String, Map<String, Int>> = load(ledgerSer, "ledger") ?: emptyMap()

    /** trip id -> star item key -> who earned it. The source of truth for each player's points. */
    private var _credits by mutableStateOf(load(creditsSer, "credits") ?: emptyMap())
    var credits: Map<String, Map<String, Credit>>
        get() = _credits
        private set(v) { _credits = v; save(creditsSer, v, "credits") }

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

    /**
     * Leaderboard snapshots imported from other phones: deviceId -> newest snapshot.
     * The only place remote players live; they are read by [standings] and [teamAverage]
     * and never touch members, credits, balance or redemptions.
     */
    private var _remoteDevices by mutableStateOf(load(remoteDevicesSer, "remoteDevices") ?: emptyMap())
    var remoteDevices: Map<String, DeviceSnapshot>
        get() = _remoteDevices
        private set(v) { _remoteDevices = v; save(remoteDevicesSer, v, "remoteDevices") }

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
        cleanUpProfilePhotos()
    }

    private fun resync() { lastStars = stars; lastLevel = level.number }

    /**
     * Credits each newly earned star item to the active player, and takes a
     * removed item away from whoever earned it. An item that was already
     * credited on this trip (e.g. redone after "reset trip") is not credited twice.
     */
    private fun onProgressChanged(old: Progress, new: Progress) {
        val before = starItems(old)
        val after = starItems(new)
        val m = activeMember
        val trip = activeTripId
        val tripCredits = (credits[trip] ?: emptyMap()).toMutableMap()
        var changed = false
        for (key in before.keys - after.keys) {
            if (tripCredits.remove(key) != null) changed = true
        }
        if (m != null) {
            val day = dayKey()
            for ((key, value) in after) if (key !in before && key !in tripCredits) {
                tripCredits[key] = Credit(m.id, day, value)
                changed = true
            }
        }
        if (changed) credits = credits + (trip to tripCredits)

        val s = after.values.sum()
        val delta = s - lastStars
        lastStars = s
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

    /** Today's date as written in the diary (also used on the trip summary). */
    fun journalDate(): String =
        today().format(DateTimeFormatter.ofPattern(if (Lang.isEnglish) "EEEE d MMMM" else "EEEE d. MMMM", Lang.locale))

    fun addJournal(text: String, mood: String, country: String) {
        val date = journalDate()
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

    /** Total stars for the active trip. Same items as the credits, so the two always agree. */
    val stars: Int get() = starItems(progress).values.sum()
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

    /**
     * Finishes the start page: creates the first player and marks the welcome as seen.
     * Returns false (and changes nothing) if the name is blank.
     */
    fun completeOnboarding(name: String, avatar: String, age: Int, photo: ByteArray? = null): Boolean {
        if (name.trim().isEmpty()) return false
        val id = UUID.randomUUID().toString()
        // A photo that can't be saved doesn't stop the start: the player keeps the emoji.
        val file = photo?.let { writeProfilePhoto(id, it) }
        return completeOnboardingWithPhotoFile(id, name, avatar, age, file)
    }

    /**
     * Main thread. Same as [completeOnboarding], for a photo already written off the main
     * thread by [writeProfilePhoto] for [memberId]. If it returns false, the file was discarded.
     */
    fun completeOnboardingWithPhotoFile(memberId: String, name: String, avatar: String, age: Int, photoFile: String?): Boolean {
        val n = name.trim()
        val file = photoFile?.takeIf { isOwnProfileFile(memberId, it) }
        if (n.isEmpty() || memberId.isBlank() || members.any { it.id == memberId }) {
            photoFile?.let { discardProfilePhoto(it) }
            return false
        }
        val a = if (avatar in avatarChoices) avatar else avatarChoices.first()
        addMember(n, a, age.coerceIn(3, 99), id = memberId, photo = file)
        playerName = n
        hasSeenWelcome = true
        return true
    }

    fun addMember(
        name: String, avatar: String, age: Int,
        id: String = UUID.randomUUID().toString(),
        photo: String? = null,
    ): FamilyMember {
        val m = FamilyMember(id, name, avatar, age, photo)
        members = members + m
        if (members.size == 1 || activeMemberId.isEmpty()) activeMemberId = m.id
        return m
    }
    /** Updates name, avatar and age. The photo is kept as stored: change it only with [setMemberPhoto] / [removeMemberPhoto]. */
    fun updateMember(m: FamilyMember) { members = members.map { if (it.id == m.id) m.copy(photo = it.photo) else it } }
    fun deleteMember(id: String) {
        if (members.size <= 1) return
        val old = members.firstOrNull { it.id == id }
        members = members.filterNot { it.id == id }
        if (activeMemberId == id) activeMemberId = members.firstOrNull()?.id ?: ""
        old?.photo?.let { discardProfilePhoto(it) }
    }

    // MARK: Profile photos (filesDir/profiles/)

    /** The app's own folder for profile photos, or null without storage (some unit tests). */
    val profilesDir: File?
        get() = filesDir?.let { File(it, PROFILES_DIR) }

    /** The member's photo file, or null if they have none (or it is missing). Remote players never have one. */
    fun photoFile(member: FamilyMember): File? {
        val name = member.photo ?: return null
        if (!isSafeFileName(name)) return null
        return profilesDir?.let { File(it, name) }?.takeIf { it.isFile }
    }

    /** Same format the stored photo will have (512 × 512 JPEG), or null if unreadable. Safe off the main thread. */
    fun normalizeProfilePhoto(bytes: ByteArray): ByteArray? = photoEncoder.encode(bytes)

    /**
     * Encodes [bytes] and writes them completely to a new, randomly named file for [memberId]
     * (temp file + rename). Touches no state, so it is safe off the main thread.
     * Returns the file name, or null if decoding or writing failed (nothing is left behind).
     */
    fun writeProfilePhoto(memberId: String, bytes: ByteArray): String? {
        val dir = profilesDir ?: return null
        if (memberId.isBlank() || !isSafeFileName(memberId)) return null
        val jpeg = runCatching { photoEncoder.encode(bytes) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        val name = "$memberId-${UUID.randomUUID()}.jpg"
        val tmp = File(dir, "$name$TMP_SUFFIX")
        val target = File(dir, name)
        return runCatching {
            dir.mkdirs()
            java.io.FileOutputStream(tmp).use { out ->
                out.write(jpeg)
                out.fd.sync()
            }
            check(tmp.renameTo(target)) { "rename failed" }
            name
        }.getOrElse {
            tmp.delete()
            target.delete()
            null
        }
    }

    /**
     * Main thread. Points [memberId] at a file written by [writeProfilePhoto], then deletes the
     * member's previous photo. Returns false (and discards the new file) if the member no longer
     * exists or the file isn't valid.
     */
    fun applyMemberPhoto(memberId: String, fileName: String): Boolean {
        val m = members.firstOrNull { it.id == memberId }
        if (m == null || !isOwnProfileFile(memberId, fileName)) {
            discardProfilePhoto(fileName)
            return false
        }
        if (m.photo == fileName) return true
        members = members.map { if (it.id == memberId) it.copy(photo = fileName) else it }
        m.photo?.let { discardProfilePhoto(it) }
        return true
    }

    /**
     * Saves a new profile photo: new file written first, then the member updated, then the old
     * file deleted. Returns false and changes nothing if the image can't be decoded or written.
     */
    fun setMemberPhoto(memberId: String, bytes: ByteArray): Boolean {
        if (members.none { it.id == memberId }) return false
        val file = writeProfilePhoto(memberId, bytes) ?: return false
        return applyMemberPhoto(memberId, file)
    }

    /** Back to the emoji: clears the field, then deletes the file. */
    fun removeMemberPhoto(memberId: String) {
        val old = members.firstOrNull { it.id == memberId }?.photo ?: return
        members = members.map { if (it.id == memberId) it.copy(photo = null) else it }
        discardProfilePhoto(old)
    }

    /** Deletes a profile photo file that no member uses (e.g. a save that was abandoned). */
    fun discardProfilePhoto(fileName: String) {
        if (!isSafeFileName(fileName)) return
        if (members.any { it.photo == fileName }) return
        profilesDir?.let { File(it, fileName).delete() }
    }

    private fun isSafeFileName(name: String): Boolean =
        name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name && '\u0000' !in name

    private fun isOwnProfileFile(memberId: String, fileName: String): Boolean =
        isSafeFileName(fileName) && fileName.startsWith("$memberId-") && fileName.endsWith(".jpg") &&
            profilesDir?.let { File(it, fileName).isFile } == true

    /** At start-up (before any save can be in flight): removes temp files and photos no member uses. */
    private fun cleanUpProfilePhotos() {
        val dir = profilesDir ?: return
        val used = members.mapNotNull { it.photo }.toSet()
        runCatching { dir.listFiles()?.forEach { f -> if (f.isFile && f.name !in used) f.delete() } }
    }

    fun rawPoints(m: FamilyMember, today: Boolean): Int =
        max(0, legacyPoints(m, today) + creditPoints(m, today))

    private fun legacyPoints(m: FamilyMember, today: Boolean): Int =
        if (today) legacyLedger[dayKey()]?.get(m.id) ?: 0
        else legacyLedger.values.sumOf { it[m.id] ?: 0 }

    private fun creditPoints(m: FamilyMember, today: Boolean): Int {
        val day = dayKey()
        return credits.values.sumOf { trip ->
            trip.values.sumOf { c -> if (c.memberId == m.id && (!today || c.day == day)) c.stars else 0 }
        }
    }
    fun fairPoints(m: FamilyMember, today: Boolean): Int = (rawPoints(m, today) * m.factor).roundToInt()
    /** This phone's players plus players imported from other phones, best first. */
    fun standings(today: Boolean): List<Standing> =
        (members.map { Standing(it, rawPoints(it, today), fairPoints(it, today)) } + remoteStandings(today))
            .sortedByDescending { it.fair }
    /** Average fair points per player, so a team with more players is not favoured. Includes remote players. */
    fun teamAverage(adults: Boolean, today: Boolean): TeamAverage {
        val team = (members.map { Standing(it, 0, fairPoints(it, today)) } + remoteStandings(today))
            .filter { it.member.isAdult == adults }
        if (team.isEmpty()) return TeamAverage(0.0, 0)
        return TeamAverage(team.sumOf { it.fair }.toDouble() / team.size, team.size)
    }

    // MARK: Sharing the leaderboard between phones (QR)

    /** Random id for this phone, created once and kept under "deviceId". */
    val deviceId: String
        get() = kv.getString("deviceId")?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().also { kv.putString("deviceId", it) }

    /**
     * Imported players as leaderboard rows. "Today" counts only if the snapshot was made
     * today (same dayKey); otherwise 0. Fair points use the same age factor as local players.
     */
    fun remoteStandings(today: Boolean): List<Standing> {
        val day = dayKey()
        return remoteDevices.values.sortedBy { it.deviceId }.flatMap { snap ->
            snap.members.map { rm ->
                val member = FamilyMember("remote:${snap.deviceId}:${rm.id}", rm.name, rm.avatar, rm.age)
                val raw = if (today) (if (snap.day == day) rm.today else 0) else rm.total
                Standing(member, raw, (raw * member.factor).roundToInt(), snap.name)
            }
        }
    }

    /** This phone's own players (never imported ones) as a snapshot for the QR code. */
    fun shareSnapshot(): DeviceSnapshot {
        val own = members.take(SharePayload.MAX_MEMBERS).map { m ->
            RemoteMember(
                id = m.id,
                name = SharePayload.sanitizedName(m.name, "?"),
                avatar = SharePayload.sanitizedAvatar(m.avatar),
                age = m.age.coerceIn(SharePayload.AGE_RANGE),
                today = rawPoints(m, today = true).coerceIn(SharePayload.POINTS_RANGE),
                total = rawPoints(m, today = false).coerceIn(SharePayload.POINTS_RANGE),
            )
        }
        val name = SharePayload.sanitizedName(members.firstOrNull()?.name ?: playerName, "Reisemester")
        return DeviceSnapshot(SharePayload.VERSION, deviceId, name, nowSeconds(), dayKey(), own)
    }

    /** The text to put in this phone's QR code. */
    fun sharePayload(): String = SharePayload.encode(shareSnapshot())

    /** Validates a scanned code and stores it in one state change. Newer snapshot wins. */
    fun importSharedLeaderboard(text: String): ShareImportResult =
        when (val r = SharePayload.decode(text, deviceId)) {
            ShareDecodeResult.Invalid -> ShareImportResult.INVALID
            ShareDecodeResult.OwnCode -> ShareImportResult.OWN_CODE
            is ShareDecodeResult.Valid -> {
                val (merged, result) = SharePayload.merge(remoteDevices, r.snapshot)
                if (merged !== remoteDevices) remoteDevices = merged
                result
            }
        }

    fun removeRemoteDevice(deviceId: String) {
        if (deviceId in remoteDevices) remoteDevices = remoteDevices - deviceId
    }

    // MARK: Audio quiz

    /** 10 shuffled questions from the same route-filtered set as the quiz tab. */
    fun audioQuizRound(random: Random = Random.Default): List<QuizQuestion> = audioQuizQuestions(quizCategories, random)

    // MARK: Trip summary

    /** Everything on the trip summary except the photo images, which the caller scales and encodes. */
    fun summaryData(photos: List<SummaryPhoto>): TripSummaryData {
        val p = progress
        val trip = activeTrip
        val ordered = routeIds.filter { it in p.countries } + p.countries.filterNot { it in routeIds }
        val distance = if (trip.from.name.isEmpty() && trip.to.name.isEmpty()) 0
            else haversineKm(trip.from.lat, trip.from.lon, trip.to.lat, trip.to.lon).roundToInt()
        return TripSummaryData(
            tripEmoji = trip.emoji, tripName = trip.name, from = trip.from.name, to = trip.to.name,
            distanceKm = distance, date = journalDate(), stars = stars,
            levelNumber = level.number, levelName = level.name,
            countryFlags = ordered.mapNotNull { AppData.country(it)?.flag }, countriesCount = p.countries.size,
            quizCorrect = p.quiz.values.count { it }, quizAnswered = p.quiz.size,
            bingoFound = p.bingo.values.sumOf { it.size }, platesFound = p.plates.size,
            missionsDone = p.missions.size, pausesDone = p.pauses.size,
            photosCount = p.photos.size, journalCount = p.journal.size,
            standings = standings(today = false).map { SummaryStanding(it.member.avatar, it.member.name, it.raw, it.fair) },
            photos = photos.take(TripSummary.MAX_PHOTOS), journal = p.journal,
        )
    }

    /** The newest photos for the summary (at most 12; the list is kept newest first). */
    val summaryPhotoEntries: List<PhotoEntry> get() = progress.photos.take(TripSummary.MAX_PHOTOS)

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
        const val PROFILES_DIR = "profiles"
        private const val TMP_SUFFIX = ".tmp"
        private val placeholderTrip = Trip(
            "none", "", "🧭", Place("", 0.0, 0.0), Place("", 0.0, 0.0), emptyList(), 150, false, TravelMode.CAR,
        )
    }
}

/**
 * Every star-earning item in a trip's progress, with its stars. The single
 * definition of how stars are counted: GameStore.stars is the sum, and each
 * key is credited to the player who earned it.
 */
fun starItems(p: Progress): Map<String, Int> {
    val items = LinkedHashMap<String, Int>()
    for ((cardId, cells) in p.bingo) {
        cells.forEach { items["b:$it"] = 1 }
        val sc = Bingo.score(cardId, cells.toSet())
        val marked = cells.toSet()
        fun full(line: List<Int>) = line.all { "$cardId-$it" in marked }
        Bingo.rows.forEachIndexed { i, l -> if (full(l)) items["bb:$cardId:r$i"] = 3 }
        Bingo.cols.forEachIndexed { i, l -> if (full(l)) items["bb:$cardId:c$i"] = 3 }
        Bingo.diagonals.forEachIndexed { i, l -> if (full(l)) items["bb:$cardId:d$i"] = 5 }
        if (sc.fullBoard) items["bb:$cardId:full"] = 15
    }
    p.quiz.forEach { (id, ok) -> if (ok) items["q:$id"] = 2 }
    p.countries.forEach { items["c:$it"] = 3 }
    p.missions.forEach { items["m:$it"] = 5 }
    p.plates.forEach { items["pl:$it"] = 2 }
    p.journal.forEach { items["j:${it.id}"] = 3 }
    p.flags.forEach { items["f:$it"] = 2 }
    p.achievements.forEach { items["a:$it"] = 4 }
    p.taste.keys.forEach { items["t:$it"] = 2 }
    p.photos.forEach { items["ph:${it.taskId}"] = 3 }
    p.pauses.forEach { items["pa:$it"] = 3 }
    return items
}

private fun List<String>.toggled(v: String): List<String> = if (v in this) this - v else this + v
