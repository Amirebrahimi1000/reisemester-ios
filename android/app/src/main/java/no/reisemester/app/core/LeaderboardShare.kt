package no.reisemester.app.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.BreakIterator

/*
 * Sharing the leaderboard between phones with a QR code (docs/feature-spec.md §3).
 * Pure Kotlin (no android.*), so the codec, validation and merge rules run in JVM tests.
 */

/** One player in a shared snapshot. Field names are the compact wire names of format version 1. */
@Serializable
data class RemoteMember(
    @SerialName("i") val id: String,
    @SerialName("n") val name: String,
    @SerialName("a") val avatar: String,
    @SerialName("g") val age: Int,
    /** Raw points today (on [DeviceSnapshot.day]). */
    @SerialName("td") val today: Int,
    /** Raw points in total. */
    @SerialName("tt") val total: Int,
)

/** Everything one phone shares about its own players. */
@Serializable
data class DeviceSnapshot(
    @SerialName("v") val version: Int,
    @SerialName("d") val deviceId: String,
    @SerialName("n") val name: String,
    /** Unix seconds when the code was made. Newer snapshot wins. */
    @SerialName("t") val timestamp: Long,
    /** The phone's dayKey() when the code was made, yyyy-MM-dd. */
    @SerialName("day") val day: String,
    @SerialName("m") val members: List<RemoteMember>,
)

sealed interface ShareDecodeResult {
    data class Valid(val snapshot: DeviceSnapshot) : ShareDecodeResult
    /** Prefix missing, bad JSON, wrong version or values out of bounds. */
    data object Invalid : ShareDecodeResult
    /** The code was made by this phone. */
    data object OwnCode : ShareDecodeResult
}

/** Outcome of importing a scanned code into the store. */
enum class ShareImportResult { ADDED, UPDATED, IGNORED_OLDER, INVALID, OWN_CODE }

object SharePayload {
    const val PREFIX = "RM1:"
    const val VERSION = 1
    const val MAX_MEMBERS = 12
    const val MAX_NAME = 30
    const val MAX_AVATAR = 8
    val AGE_RANGE = 0..120
    val POINTS_RANGE = 0..100_000

    /** Strict parser: every field is required, unknown fields are ignored (forward compatible). */
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(snapshot: DeviceSnapshot): String = PREFIX + json.encodeToString(DeviceSnapshot.serializer(), snapshot)

    /** Decodes and validates a scanned text. Names are returned trimmed. */
    fun decode(text: String, ownDeviceId: String): ShareDecodeResult {
        val trimmed = text.trim()
        if (!trimmed.startsWith(PREFIX)) return ShareDecodeResult.Invalid
        val snap = runCatching { json.decodeFromString(DeviceSnapshot.serializer(), trimmed.removePrefix(PREFIX)) }
            .getOrNull() ?: return ShareDecodeResult.Invalid
        if (snap.version != VERSION) return ShareDecodeResult.Invalid
        val deviceId = snap.deviceId.trim()
        if (deviceId.isEmpty()) return ShareDecodeResult.Invalid
        if (deviceId == ownDeviceId) return ShareDecodeResult.OwnCode
        if (snap.members.size > MAX_MEMBERS) return ShareDecodeResult.Invalid
        if (snap.timestamp < 0) return ShareDecodeResult.Invalid
        val deviceName = snap.name.trim()
        if (!validName(deviceName)) return ShareDecodeResult.Invalid
        val members = snap.members.map { m ->
            val name = m.name.trim()
            val ok = m.id.isNotBlank() && validName(name) && graphemeCount(m.avatar) <= MAX_AVATAR &&
                m.age in AGE_RANGE && m.today in POINTS_RANGE && m.total in POINTS_RANGE
            if (!ok) return ShareDecodeResult.Invalid
            m.copy(name = name)
        }
        if (members.map { it.id }.toSet().size != members.size) return ShareDecodeResult.Invalid
        return ShareDecodeResult.Valid(snap.copy(deviceId = deviceId, name = deviceName, members = members))
    }

    private fun validName(name: String) = name.isNotEmpty() && graphemeCount(name) <= MAX_NAME

    /**
     * Newer snapshot wins: [incoming] replaces the stored one only if its timestamp is the
     * same or newer. Returns the new map (unchanged instance if the snapshot was older).
     */
    fun merge(current: Map<String, DeviceSnapshot>, incoming: DeviceSnapshot): Pair<Map<String, DeviceSnapshot>, ShareImportResult> {
        val existing = current[incoming.deviceId]
        return when {
            existing == null -> (current + (incoming.deviceId to incoming)) to ShareImportResult.ADDED
            incoming.timestamp < existing.timestamp -> current to ShareImportResult.IGNORED_OLDER
            else -> (current + (incoming.deviceId to incoming)) to ShareImportResult.UPDATED
        }
    }

    /** Trims and caps a value so the other phone never rejects our own export. */
    fun sanitizedName(name: String, fallback: String): String =
        takeGraphemes(name.trim(), MAX_NAME).trim().ifEmpty { fallback }
    fun sanitizedAvatar(avatar: String): String = takeGraphemes(avatar, MAX_AVATAR)
}

/** Number of user-perceived characters (like Swift's String.count), so 🦊 counts as one. */
fun graphemeCount(s: String): Int {
    if (s.isEmpty()) return 0
    val it = BreakIterator.getCharacterInstance()
    it.setText(s)
    var n = 0
    while (it.next() != BreakIterator.DONE) n++
    return n
}

private fun takeGraphemes(s: String, max: Int): String {
    if (s.isEmpty()) return s
    val it = BreakIterator.getCharacterInstance()
    it.setText(s)
    var end = 0
    var n = 0
    while (n < max) {
        val next = it.next()
        if (next == BreakIterator.DONE) break
        end = next; n++
    }
    return s.substring(0, end)
}
