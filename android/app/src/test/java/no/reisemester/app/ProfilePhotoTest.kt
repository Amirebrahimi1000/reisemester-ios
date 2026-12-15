package no.reisemester.app

import no.reisemester.app.core.AppData
import no.reisemester.app.core.AppLanguage
import no.reisemester.app.core.FamilyMember
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.Lang
import no.reisemester.app.core.MemoryStore
import no.reisemester.app.core.ProfilePhotoEncoder
import no.reisemester.app.core.ShareDecodeResult
import no.reisemester.app.core.SharePayload
import no.reisemester.app.core.appJson
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class ProfilePhotoTest {
    private val day = LocalDate.of(2026, 7, 1)
    private lateinit var kv: MemoryStore
    private lateinit var dir: File

    /** Stands in for BitmapFactory: "IMG…" decodes, anything else is not an image. */
    private val fakeEncoder = ProfilePhotoEncoder { bytes ->
        val s = String(bytes)
        if (s.startsWith("IMG")) "JPEG512:$s".toByteArray() else null
    }

    @Before fun setUp() {
        Lang.current = AppLanguage.NO
        val res = File("../../Reisemester/Resources")
        AppData.reader = { name -> File(res, name).takeIf { it.exists() }?.readText() }
        kv = MemoryStore().apply { putString("appLanguage", "no") }
        dir = Files.createTempDirectory("rm").toFile()
    }

    private fun newStore(encoder: ProfilePhotoEncoder = fakeEncoder) =
        GameStore(kv, dir, today = { day }, nowSeconds = { 1_780_000_000L }, photoEncoder = encoder)

    private fun storeWithTwo(): GameStore = newStore().apply {
        addMember("Ida", "🦊", 6)
        addMember("Pappa", "🐻", 40)
        playerName = "Ida"
    }

    private fun GameStore.member(name: String): FamilyMember = members.first { it.name == name }
    private fun profileFiles(): List<String> = File(dir, "profiles").listFiles()?.map { it.name }?.sorted() ?: emptyList()

    @Test fun setPhotoWritesFileAndSetsField() {
        val s = storeWithTwo()
        val ida = s.member("Ida")
        assertTrue(s.setMemberPhoto(ida.id, "IMG-1".toByteArray()))
        val name = s.member("Ida").photo
        assertNotNull(name)
        assertTrue(name!!.startsWith("${ida.id}-") && name.endsWith(".jpg"))
        val file = s.photoFile(s.member("Ida"))!!
        assertEquals(File(File(dir, "profiles"), name), file)
        assertArrayEquals("JPEG512:IMG-1".toByteArray(), file.readBytes())
        assertEquals(listOf(name), profileFiles()) // no temp file left behind
        assertNull(s.member("Pappa").photo)
        assertNull(s.photoFile(s.member("Pappa")))
        // Saved with the members, so it survives a restart.
        val again = newStore()
        assertEquals(name, again.member("Ida").photo)
        assertNotNull(again.photoFile(again.member("Ida")))
    }

    @Test fun replacingDeletesOldFileAndUsesNewName() {
        val s = storeWithTwo()
        val id = s.member("Ida").id
        assertTrue(s.setMemberPhoto(id, "IMG-1".toByteArray()))
        val first = s.member("Ida").photo!!
        assertTrue(s.setMemberPhoto(id, "IMG-2".toByteArray()))
        val second = s.member("Ida").photo!!
        assertNotEquals(first, second)
        assertFalse(File(File(dir, "profiles"), first).exists())
        assertEquals(listOf(second), profileFiles())
        assertArrayEquals("JPEG512:IMG-2".toByteArray(), s.photoFile(s.member("Ida"))!!.readBytes())
        // Same bytes again still gets a new file (a displayed file is never overwritten).
        assertTrue(s.setMemberPhoto(id, "IMG-2".toByteArray()))
        assertNotEquals(second, s.member("Ida").photo)
        assertEquals(1, profileFiles().size)
    }

    @Test fun removeDeletesFile() {
        val s = storeWithTwo()
        val id = s.member("Ida").id
        s.setMemberPhoto(id, "IMG-1".toByteArray())
        s.removeMemberPhoto(id)
        assertNull(s.member("Ida").photo)
        assertTrue(profileFiles().isEmpty())
        assertNull(newStore().member("Ida").photo)
        s.removeMemberPhoto(id) // no photo: nothing happens
        assertEquals(2, s.members.size)
    }

    @Test fun deleteMemberDeletesFile() {
        val s = storeWithTwo()
        val idaId = s.member("Ida").id
        val pappaId = s.member("Pappa").id
        s.setMemberPhoto(idaId, "IMG-ida".toByteArray())
        s.setMemberPhoto(pappaId, "IMG-pappa".toByteArray())
        val pappaFile = s.member("Pappa").photo!!
        s.deleteMember(idaId)
        assertEquals(listOf(pappaFile), profileFiles())
        // The last player can't be deleted, and keeps the photo.
        s.deleteMember(pappaId)
        assertEquals(listOf(pappaFile), profileFiles())
    }

    @Test fun invalidBytesReturnFalseAndChangeNothing() {
        val s = storeWithTwo()
        val id = s.member("Ida").id
        assertFalse(s.setMemberPhoto(id, "not an image".toByteArray()))
        assertFalse(s.setMemberPhoto(id, ByteArray(0)))
        assertNull(s.member("Ida").photo)
        assertTrue(profileFiles().isEmpty())

        assertTrue(s.setMemberPhoto(id, "IMG-1".toByteArray()))
        val before = s.members
        val savedJson = kv.getString("members")
        assertFalse(s.setMemberPhoto(id, "garbage".toByteArray()))
        assertEquals(before, s.members)
        assertEquals(savedJson, kv.getString("members"))
        assertEquals(listOf(before.first { it.id == id }.photo), profileFiles())

        // Unknown player, or an encoder that throws: also false and nothing written.
        assertFalse(s.setMemberPhoto("nobody", "IMG-1".toByteArray()))
        val throwing = GameStore(kv, dir, today = { day }, photoEncoder = { error("boom") })
        assertFalse(throwing.setMemberPhoto(id, "IMG-1".toByteArray()))
        assertEquals(1, profileFiles().size)
        // No storage at all: false.
        val noDisk = GameStore(MemoryStore(), null, today = { day }, photoEncoder = fakeEncoder)
        noDisk.addMember("Ola", "🐼", 8)
        assertFalse(noDisk.setMemberPhoto(noDisk.members[0].id, "IMG-1".toByteArray()))
        assertNull(noDisk.members[0].photo)
    }

    @Test fun oldJsonWithoutPhotoDecodes() {
        val old = """[{"id":"a","name":"Ida","avatar":"🦊","age":6},{"id":"b","name":"Pappa","avatar":"🐻","age":40}]"""
        val decoded = appJson.decodeFromString(ListSerializer(FamilyMember.serializer()), old)
        assertEquals(listOf(FamilyMember("a", "Ida", "🦊", 6), FamilyMember("b", "Pappa", "🐻", 40)), decoded)
        assertTrue(decoded.all { it.photo == null })
        kv.putString("members", old)
        val s = newStore()
        assertEquals(listOf("Ida", "Pappa"), s.members.map { it.name })
        assertNull(s.photoFile(s.members[0]))
        // And the new field round-trips.
        val withPhoto = FamilyMember("a", "Ida", "🦊", 6, "a-x.jpg")
        assertEquals(withPhoto, appJson.decodeFromString(FamilyMember.serializer(), appJson.encodeToString(FamilyMember.serializer(), withPhoto)))
    }

    @Test fun completeOnboardingWithPhoto() {
        val s = newStore()
        assertTrue(s.completeOnboarding("  Ida ", "🦊", 6, photo = "IMG-me".toByteArray()))
        val ida = s.members.single()
        assertEquals("Ida", ida.name)
        assertEquals("Ida", s.playerName)
        assertTrue(s.hasSeenWelcome)
        assertTrue(ida.photo!!.startsWith("${ida.id}-"))
        assertArrayEquals("JPEG512:IMG-me".toByteArray(), s.photoFile(ida)!!.readBytes())
    }

    @Test fun completeOnboardingWithBadPhotoKeepsEmojiAndBlankNameWritesNothing() {
        val s = newStore()
        assertFalse(s.completeOnboarding("   ", "🦊", 6, photo = "IMG-me".toByteArray()))
        assertTrue(s.members.isEmpty())
        assertTrue(profileFiles().isEmpty())
        assertTrue(s.completeOnboarding("Ida", "🦊", 6, photo = "broken".toByteArray()))
        assertNull(s.members.single().photo)
        assertTrue(profileFiles().isEmpty())
    }

    @Test fun preparedPhotoIsAppliedOnlyToItsLivingMember() {
        val s = storeWithTwo()
        val ida = s.member("Ida")
        val pappa = s.member("Pappa")
        // Written in the background, then the player was deleted before it was applied.
        val file = s.writeProfilePhoto(pappa.id, "IMG-1".toByteArray())!!
        s.deleteMember(pappa.id)
        assertFalse(s.applyMemberPhoto(pappa.id, file))
        assertTrue(profileFiles().isEmpty())
        // A file made for someone else (or a path) is refused and nothing changes.
        val other = s.writeProfilePhoto("someone", "IMG-1".toByteArray())!!
        assertFalse(s.applyMemberPhoto(ida.id, other))
        assertFalse(s.applyMemberPhoto(ida.id, "../members.json"))
        assertNull(s.member("Ida").photo)
        assertTrue(profileFiles().isEmpty())
    }

    @Test fun updateMemberNeverChangesThePhoto() {
        val s = storeWithTwo()
        val stale = s.member("Ida") // e.g. held by an open editor
        s.setMemberPhoto(stale.id, "IMG-1".toByteArray())
        val photo = s.member("Ida").photo!!
        s.updateMember(stale.copy(name = "Ida Marie", age = 7))
        assertEquals("Ida Marie", s.member("Ida Marie").name)
        assertEquals(photo, s.member("Ida Marie").photo)
        s.updateMember(s.member("Ida Marie").copy(photo = "evil.jpg"))
        assertEquals(photo, s.member("Ida Marie").photo)
        assertTrue(s.photoFile(s.member("Ida Marie"))!!.exists())
    }

    @Test fun startUpRemovesUnusedAndTempFiles() {
        val s = storeWithTwo()
        s.setMemberPhoto(s.member("Ida").id, "IMG-1".toByteArray())
        val kept = s.member("Ida").photo!!
        val profiles = File(dir, "profiles")
        File(profiles, "orphan.jpg").writeText("x")
        File(profiles, "half-written.jpg.tmp").writeText("x")
        newStore()
        assertEquals(listOf(kept), profileFiles())
    }

    @Test fun qrSnapshotAndPayloadContainNoPhoto() {
        val s = storeWithTwo()
        s.members.forEach { s.setMemberPhoto(it.id, "IMG-${it.name}".toByteArray()) }
        val payload = s.sharePayload()
        assertFalse(payload.contains("photo"))
        assertFalse(payload.contains(".jpg"))
        s.members.forEach { assertFalse(payload.contains(it.photo!!)) }
        assertFalse(payload.contains("JPEG512"))
        val snap = (SharePayload.decode(payload, "other") as ShareDecodeResult.Valid).snapshot
        assertEquals(listOf("🦊", "🐻"), snap.members.map { it.avatar })
        assertEquals(snap, s.shareSnapshot().copy())
        // Imported players are always emoji-only.
        val other = GameStore(MemoryStore(), Files.createTempDirectory("rm2").toFile(), today = { day }, photoEncoder = fakeEncoder)
        other.importSharedLeaderboard(payload)
        assertTrue(other.remoteStandings(today = false).isNotEmpty())
        other.remoteStandings(today = false).forEach {
            assertNull(it.member.photo)
            assertNull(other.photoFile(it.member))
        }
    }
}
