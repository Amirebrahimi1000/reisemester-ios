package no.reisemester.app

import no.reisemester.app.core.AppData
import no.reisemester.app.core.AppLanguage
import no.reisemester.app.core.AudioQuizDriver
import no.reisemester.app.core.AudioQuizMachine
import no.reisemester.app.core.DeviceSnapshot
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.Lang
import no.reisemester.app.core.MemoryStore
import no.reisemester.app.core.Place
import no.reisemester.app.core.Progress
import no.reisemester.app.core.QuizQuestion
import no.reisemester.app.core.RemoteMember
import no.reisemester.app.core.Reward
import no.reisemester.app.core.ShareDecodeResult
import no.reisemester.app.core.ShareImportResult
import no.reisemester.app.core.SharePayload
import no.reisemester.app.core.SummaryPhoto
import no.reisemester.app.core.TravelMode
import no.reisemester.app.core.Trip
import no.reisemester.app.core.TripSummary
import no.reisemester.app.core.graphemeCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.random.Random

class NewFeaturesTest {
    private var day = LocalDate.of(2026, 7, 1)
    private var now = 1_780_000_000L
    private lateinit var kv: MemoryStore
    private val res = File("../../Reisemester/Resources")

    private val trip = Trip(
        id = "t1", name = "Test", emoji = "🏖️",
        from = Place("Skien", 59.21, 9.61), to = Place("Gardasjøen", 45.44, 10.56),
        countryIds = listOf("no", "dk", "de", "ch", "it"), goalStars = 100, builtIn = false, mode = TravelMode.CAR,
    )

    @Before fun setUp() {
        Lang.current = AppLanguage.NO
        AppData.reader = { name -> File(res, name).takeIf { it.exists() }?.readText() }
        kv = MemoryStore().apply { putString("appLanguage", "no") }
    }

    private fun newStore(store: MemoryStore = kv) =
        GameStore(store, Files.createTempDirectory("rm").toFile(), today = { day }, nowSeconds = { now })

    private fun storeWithKidAndAdult(): GameStore {
        val s = newStore()
        s.addMember("Ida", "🦊", 6)
        s.addMember("Pappa", "🐻", 40)
        s.playerName = "Ida"
        s.addTrip(trip)
        return s
    }

    private fun member(id: String = "m1", name: String = "Ola", avatar: String = "🐼", age: Int = 8, td: Int = 10, tt: Int = 50) =
        RemoteMember(id, name, avatar, age, td, tt)

    private fun snapshot(
        deviceId: String = "other-phone", t: Long = 1000, dayKey: String = "2026-07-01",
        members: List<RemoteMember> = listOf(member()), name: String = "Ola",
    ) = DeviceSnapshot(1, deviceId, name, t, dayKey, members)

    private fun code(s: DeviceSnapshot) = SharePayload.encode(s)

    // MARK: QR payload codec

    @Test fun payloadEncodeDecodeRoundtrip() {
        val snap = snapshot(members = listOf(member(), member(id = "m2", name = "Kari 👧", avatar = "🦄", age = 41, td = 0, tt = 100_000)))
        val text = code(snap)
        assertTrue(text.startsWith("RM1:{"))
        assertTrue("compact JSON with wire names", text.contains("\"v\":1") && text.contains("\"td\":10") && text.contains("\"day\":\"2026-07-01\""))
        assertEquals(ShareDecodeResult.Valid(snap), SharePayload.decode(text, ownDeviceId = "me"))
    }

    @Test fun storeExportRoundtripsAndOnlyContainsOwnPlayers() {
        val s = storeWithKidAndAdult()
        s.toggleMission("m1") // 5 stars to Ida
        // An imported player must never be re-exported.
        assertEquals(ShareImportResult.ADDED, s.importSharedLeaderboard(code(snapshot())))
        val snap = (SharePayload.decode(s.sharePayload(), "someone-else") as ShareDecodeResult.Valid).snapshot
        assertEquals(s.deviceId, snap.deviceId)
        assertEquals(now, snap.timestamp)
        assertEquals("2026-07-01", snap.day)
        assertEquals("Ida", snap.name)
        assertEquals(listOf("Ida", "Pappa"), snap.members.map { it.name })
        assertEquals(5, snap.members[0].today); assertEquals(5, snap.members[0].total)
        assertEquals(6, snap.members[0].age)
    }

    @Test fun deviceIdIsCreatedOnceAndKept() {
        val s = newStore()
        val id = s.deviceId
        assertTrue(id.isNotBlank())
        assertEquals(id, s.deviceId)
        assertEquals(id, kv.getString("deviceId"))
        assertEquals(id, newStore().deviceId)
    }

    @Test fun rejectsOwnCode() {
        assertEquals(ShareDecodeResult.OwnCode, SharePayload.decode(code(snapshot(deviceId = "me")), ownDeviceId = "me"))
        val s = storeWithKidAndAdult()
        assertEquals(ShareImportResult.OWN_CODE, s.importSharedLeaderboard(s.sharePayload()))
        assertTrue(s.remoteDevices.isEmpty())
    }

    @Test fun rejectsWrongPrefixVersionAndBadJson() {
        val json = code(snapshot()).removePrefix("RM1:")
        fun bad(text: String) = assertEquals(text, ShareDecodeResult.Invalid, SharePayload.decode(text, "me"))
        bad(json)
        bad("RM2:$json")
        bad("rm1:$json")
        bad("RM1:")
        bad("RM1:{not json")
        bad("https://example.com")
        bad(code(snapshot().copy(version = 2)))
        bad("RM1:" + json.replace("\"v\":1", "\"v\":0"))
        bad("RM1:" + json.replace("\"day\":\"2026-07-01\",", "")) // missing field
        bad(code(snapshot(deviceId = "")))
        bad(code(snapshot(deviceId = "   ")))
    }

    @Test fun rejectsOutOfBoundsValues() {
        fun bad(m: RemoteMember) = assertEquals(m.toString(), ShareDecodeResult.Invalid, SharePayload.decode(code(snapshot(members = listOf(m))), "me"))
        fun ok(m: RemoteMember) = assertTrue(m.toString(), SharePayload.decode(code(snapshot(members = listOf(m))), "me") is ShareDecodeResult.Valid)
        bad(member(name = "")); bad(member(name = "   "))
        bad(member(name = "x".repeat(31))); ok(member(name = "x".repeat(30)))
        ok(member(name = "  ${"x".repeat(30)}  ")) // trimmed first
        bad(member(avatar = "123456789")); ok(member(avatar = "12345678"))
        ok(member(avatar = "👨‍👩‍👧‍👦")) // one emoji, many code units
        bad(member(age = -1)); bad(member(age = 121)); ok(member(age = 0)); ok(member(age = 120))
        bad(member(td = -1)); bad(member(td = 100_001)); bad(member(tt = -5)); bad(member(tt = 100_001))
        ok(member(td = 0, tt = 100_000))
        // Device name follows the same rules.
        assertEquals(ShareDecodeResult.Invalid, SharePayload.decode(code(snapshot(name = "")), "me"))
        assertEquals(ShareDecodeResult.Invalid, SharePayload.decode(code(snapshot(name = "y".repeat(31))), "me"))
    }

    @Test fun decodedNamesAreTrimmed() {
        val r = SharePayload.decode(code(snapshot(name = "  Ola ", members = listOf(member(name = " Kari  ")))), "me")
        val snap = (r as ShareDecodeResult.Valid).snapshot
        assertEquals("Ola", snap.name); assertEquals("Kari", snap.members[0].name)
    }

    @Test fun rejectsMoreThanTwelveMembers() {
        val twelve = (1..12).map { member(id = "m$it") }
        assertTrue(SharePayload.decode(code(snapshot(members = twelve)), "me") is ShareDecodeResult.Valid)
        val thirteen = (1..13).map { member(id = "m$it") }
        assertEquals(ShareDecodeResult.Invalid, SharePayload.decode(code(snapshot(members = thirteen)), "me"))
    }

    @Test fun graphemesCountLikeSwift() {
        assertEquals(1, graphemeCount("🦊")); assertEquals(1, graphemeCount("⚽️")); assertEquals(1, graphemeCount("👨‍👩‍👧"))
        assertEquals(3, graphemeCount("Ida")); assertEquals(0, graphemeCount(""))
    }

    // MARK: Merge rules

    @Test fun olderSnapshotIsIgnoredSameOrNewerReplaces() {
        val s = newStore()
        assertEquals(ShareImportResult.ADDED, s.importSharedLeaderboard(code(snapshot(t = 1000, members = listOf(member(tt = 50))))))
        assertEquals(ShareImportResult.IGNORED_OLDER, s.importSharedLeaderboard(code(snapshot(t = 999, members = listOf(member(tt = 1))))))
        assertEquals(50, s.remoteDevices["other-phone"]!!.members[0].total)
        assertEquals(ShareImportResult.UPDATED, s.importSharedLeaderboard(code(snapshot(t = 1000, members = listOf(member(tt = 60))))))
        assertEquals(60, s.remoteDevices["other-phone"]!!.members[0].total)
        assertEquals(ShareImportResult.UPDATED, s.importSharedLeaderboard(code(snapshot(t = 2000, members = listOf(member(tt = 70))))))
        assertEquals(70, s.remoteDevices["other-phone"]!!.members[0].total)
        assertEquals(1, s.remoteDevices.size)
    }

    @Test fun scanningTheSameCodeTwiceChangesNothing() {
        val s = newStore()
        val c = code(snapshot())
        s.importSharedLeaderboard(c)
        val before = s.remoteDevices
        s.importSharedLeaderboard(c)
        assertEquals(before, s.remoteDevices)
        assertEquals(1, s.standings(today = false).count { it.isRemote })
    }

    @Test fun invalidImportLeavesStateUntouched() {
        val s = newStore()
        s.importSharedLeaderboard(code(snapshot()))
        val before = kv.getString("remoteDevices")
        assertEquals(ShareImportResult.INVALID, s.importSharedLeaderboard(code(snapshot(t = 5000, members = listOf(member(), member(id = "x", age = 300))))))
        assertEquals(before, kv.getString("remoteDevices"))
        assertEquals(1000L, s.remoteDevices["other-phone"]!!.timestamp)
    }

    @Test fun remoteDevicesSurviveRestartAndCanBeRemoved() {
        val s = newStore()
        s.importSharedLeaderboard(code(snapshot(deviceId = "a")))
        s.importSharedLeaderboard(code(snapshot(deviceId = "b")))
        val again = newStore()
        assertEquals(setOf("a", "b"), again.remoteDevices.keys)
        again.removeRemoteDevice("a")
        assertEquals(setOf("b"), again.remoteDevices.keys)
        assertEquals(setOf("b"), newStore().remoteDevices.keys)
    }

    // MARK: Remote players in scoring

    @Test fun remoteTodayCountsOnlyWhenSnapshotIsFromToday() {
        val s = newStore()
        s.importSharedLeaderboard(code(snapshot(dayKey = "2026-07-01", members = listOf(member(age = 40, td = 10, tt = 50)))))
        assertEquals(10, s.standings(today = true).single().raw)
        assertEquals(50, s.standings(today = false).single().raw)
        day = LocalDate.of(2026, 7, 2) // next morning, no new scan
        assertEquals(0, s.standings(today = true).single().raw)
        assertEquals(50, s.standings(today = false).single().raw)
        s.importSharedLeaderboard(code(snapshot(t = 2000, dayKey = "2026-07-02", members = listOf(member(age = 40, td = 3, tt = 53)))))
        assertEquals(3, s.standings(today = true).single().raw)
    }

    @Test fun remotePlayersAreInStandingsAndTeamAverageButNotBalanceOrMembers() {
        val s = storeWithKidAndAdult() // Ida 6 (×1.6), Pappa 40
        s.toggleMission("m1") // Ida: 5 raw -> 8 fair
        s.activeMemberId = s.members[1].id
        s.toggleMission("m2") // Pappa: 5 raw -> 5 fair
        val remoteKid = member(id = "k", name = "Ola", avatar = "🐼", age = 8, td = 10, tt = 10) // ×1.3 -> 13
        val remoteAdult = member(id = "a", name = "Mamma", avatar = "🐸", age = 38, td = 7, tt = 20)
        s.importSharedLeaderboard(code(snapshot(name = "Mamma", members = listOf(remoteKid, remoteAdult))))

        // Members, picker and balance are local only.
        assertEquals(listOf("Ida", "Pappa"), s.members.map { it.name })
        assertEquals(5, s.balance(s.members[0]))
        assertEquals(5, s.balance(s.members[1]))

        val today = s.standings(today = true)
        assertEquals(listOf("Ola", "Ida", "Mamma", "Pappa"), today.map { it.member.name })
        assertEquals(listOf(13, 8, 7, 5), today.map { it.fair })
        assertEquals(listOf(10, 5, 7, 5), today.map { it.raw })
        assertEquals(listOf("Mamma", null, "Mamma", null), today.map { it.deviceName })

        val total = s.standings(today = false)
        assertEquals(20, total.first { it.member.name == "Mamma" }.raw)

        // Kids: (8 + 13) / 2, grown-ups: (5 + 7) / 2 today, (5 + 20) / 2 in total.
        assertEquals(10.5, s.teamAverage(adults = false, today = true).avg, 1e-9)
        assertEquals(2, s.teamAverage(adults = false, today = true).count)
        assertEquals(6.0, s.teamAverage(adults = true, today = true).avg, 1e-9)
        assertEquals(12.5, s.teamAverage(adults = true, today = false).avg, 1e-9)

        // A remote player can never be used to redeem.
        assertFalse(s.redeem(Reward("r", "🍦", "Is", 6), s.members[0]))
        assertTrue(s.redemptions.isEmpty())
    }

    @Test fun localScoringUnchangedWithoutRemotePlayers() {
        val s = storeWithKidAndAdult()
        s.toggleMission("m1")
        assertTrue(s.standings(today = false).none { it.isRemote })
        assertEquals(8.0, s.teamAverage(adults = false, today = false).avg, 1e-9)
    }

    // MARK: Trip summary

    private val htmlTemplate get() = File(res, "summary_template.html").readText()

    @Test fun summaryTemplatesAreFullyFilled() {
        val s = storeWithKidAndAdult()
        s.progress = Progress(countries = listOf("de", "no"), quiz = mapOf("a" to true, "b" to false), missions = listOf("m1"))
        s.addJournal("Vi så en elg", "😀", "🇳🇴")
        s.importSharedLeaderboard(code(snapshot()))
        val data = s.summaryData(listOf(SummaryPhoto("QUJD", "Fjellet")))
        assertEquals(listOf("🇳🇴", "🇩🇪"), data.countryFlags) // route order
        assertEquals(2, data.countriesCount)
        assertEquals(1, data.quizCorrect); assertEquals(2, data.quizAnswered)
        assertEquals(1, data.journalCount); assertEquals(1, data.missionsDone)
        assertEquals(3, data.standings.size)
        assertTrue(data.distanceKm in 1500..1700)
        for (lang in listOf("", "_en")) {
            val html = TripSummary.html(File(res, "summary_template$lang.html").readText(), data)
            assertFalse("html$lang", html.contains("{{"))
            assertTrue(html.contains("<td>1</td>"))
            assertTrue(html.contains("<figure><img src=\"data:image/jpeg;base64,QUJD\" alt=\"\"><figcaption>Fjellet</figcaption></figure>"))
            assertTrue(html.contains("🇳🇴 🇩🇪"))
            val text = TripSummary.text(File(res, "summary_template$lang.txt").readText(), data)
            assertFalse("txt$lang", text.contains("{{"))
            assertTrue(text.contains("1. "))
        }
    }

    @Test fun summaryEscapesUserTextInHtml() {
        val s = storeWithKidAndAdult()
        s.addJournal("<b>&", "😀", "\"x'")
        s.updateMember(s.members[0].copy(name = "<script>"))
        val data = s.summaryData(listOf(SummaryPhoto("AAAA", "<img onerror=x>")))
        val html = TripSummary.html(htmlTemplate, data)
        assertTrue(html.contains("<p>&lt;b&gt;&amp;</p>"))
        assertFalse(html.contains("<b>&"))
        assertTrue(html.contains("&quot;x&#39;"))
        assertTrue(html.contains("&lt;script&gt;"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("<figcaption>&lt;img onerror=x&gt;</figcaption>"))
        // Plain text is not escaped.
        val text = TripSummary.text(File(res, "summary_template.txt").readText(), data)
        assertTrue(text.contains("<script>"))
    }

    @Test fun summaryFillIsSinglePassAndEmptyListsAreEmpty() {
        assertEquals("a{{X}}b", TripSummary.fill("a{{A}}b", mapOf("A" to "{{X}}")))
        assertEquals("ab", TripSummary.fill("a{{UNKNOWN}}b", emptyMap()))
        val s = storeWithKidAndAdult()
        val html = TripSummary.html(htmlTemplate, s.summaryData(emptyList()))
        assertTrue(html.contains("<div class=\"photos\"></div>"))
        assertTrue(html.contains("<div class=\"journal\"></div>"))
    }

    @Test fun summaryStandingsRowFormat() {
        val s = storeWithKidAndAdult()
        s.toggleMission("m1") // Ida 5 raw, 8 fair
        val html = TripSummary.html(htmlTemplate, s.summaryData(emptyList()))
        assertTrue(html.contains("<tr><td>1</td><td>🦊 Ida</td><td class=\"num\">5</td><td class=\"num\">8</td></tr><tr><td>2</td><td>🐻 Pappa</td>"))
        val text = TripSummary.text(File(res, "summary_template.txt").readText(), s.summaryData(emptyList()))
        assertTrue(text.contains("1. 🦊 Ida – 8 ⭐\n2. 🐻 Pappa – 0 ⭐\n"))
    }

    @Test fun summaryShowsAtMostTwelvePhotos() {
        val s = storeWithKidAndAdult()
        val photos = (1..15).map { SummaryPhoto("AA$it", "c$it") }
        val html = TripSummary.html(htmlTemplate, s.summaryData(photos))
        assertEquals(12, Regex("<figure>").findAll(html).count())
    }

    // MARK: Audio quiz

    @Test fun audioQuizPicksTenRouteFilteredQuestions() {
        val s = storeWithKidAndAdult()
        val allowed = s.quizCategories.flatMap { it.questions }.map { it.id }.toSet()
        val round = s.audioQuizRound(Random(1))
        assertEquals(10, round.size)
        assertEquals(10, round.map { it.id }.toSet().size)
        assertTrue(round.all { it.id in allowed })
        assertTrue(round.all { q -> q.countryIds == null || q.countryIds!!.any { it in trip.countryIds } })
        // Questions only about countries off the route never appear.
        val offRoute = AppData.quiz.flatMap { c -> c.questions.filter { q -> c.countryIds?.none { it in trip.countryIds } == true } }.map { it.id }
        assertTrue(round.none { it.id in offRoute })
        assertNotEquals(round.map { it.id }, s.audioQuizRound(Random(2)).map { it.id })
    }

    private class FakeDriver : AudioQuizDriver {
        val spoken = mutableListOf<Pair<String, String>>()
        val timers = mutableListOf<Pair<Long, () -> Unit>>()
        var stops = 0
        override fun speak(text: String, utteranceId: String) { spoken += text to utteranceId }
        override fun stopSpeaking() { stops++ }
        override fun schedule(delayMs: Long, action: () -> Unit) { timers += delayMs to action }
        fun lastId() = spoken.last().second
        fun runTimers() { val t = timers.toList(); timers.clear(); t.forEach { it.second() } }
    }

    private fun q(i: Int) = QuizQuestion("q$i", "Spørsmål nummer $i?", listOf("En", "To", "Tre", "Fire"), i % 4, "Fakta $i")

    @Test fun audioQuizReadsEachStepAfterThePreviousFinishes() {
        val d = FakeDriver()
        val m = AudioQuizMachine(listOf(q(1), q(2)), d)
        m.start()
        assertEquals("Spørsmål 1. Spørsmål nummer 1?", d.spoken.last().first)
        assertTrue(d.timers.isEmpty())
        m.onUtteranceDone(d.lastId())
        assertEquals("A: En. B: To. C: Tre. D: Fire.", d.spoken.last().first)
        m.onUtteranceDone(d.lastId())
        assertEquals(AudioQuizMachine.Phase.THINKING, m.phase)
        assertEquals(8, m.countdown)
        repeat(8) { assertEquals(1, d.timers.size); assertEquals(1000L, d.timers[0].first); d.runTimers() }
        assertEquals("Svaret er B: To. Fakta 1", d.spoken.last().first)
        m.onUtteranceDone(d.lastId())
        assertEquals(AudioQuizMachine.Phase.PAUSE, m.phase)
        assertEquals(2000L, d.timers.single().first)
        d.runTimers()
        assertEquals(1, m.index)
        assertEquals("Spørsmål 2. Spørsmål nummer 2?", d.spoken.last().first)
        m.next()
        assertEquals(AudioQuizMachine.Phase.FINISHED, m.phase)
        assertEquals("Det var siste spørsmål. Godt jobbet!", d.spoken.last().first)
        m.onUtteranceDone(d.lastId())
        assertFalse(m.running)
    }

    @Test fun audioQuizIgnoresStaleCallbacksAndTimers() {
        val d = FakeDriver()
        val m = AudioQuizMachine(listOf(q(1), q(2), q(3)), d)
        m.start()
        val staleQuestion = d.lastId()
        m.onUtteranceDone(staleQuestion)
        m.onUtteranceDone(d.lastId()) // options done -> thinking, one timer pending
        val staleTimers = d.timers.toList(); d.timers.clear()
        m.next() // new generation, question 2
        assertEquals(1, m.index)
        val spokenBefore = d.spoken.size
        staleTimers.forEach { it.second() } // old countdown tick
        m.onUtteranceDone(staleQuestion) // late callback from question 1
        assertEquals(spokenBefore, d.spoken.size)
        assertEquals(AudioQuizMachine.Phase.QUESTION, m.phase)
        assertEquals(8, m.countdown)

        // Pause: the in-flight utterance's callback is ignored; resume re-reads the step.
        val inFlight = d.lastId()
        m.pause()
        m.onUtteranceDone(inFlight)
        assertEquals(AudioQuizMachine.Phase.QUESTION, m.phase)
        m.start()
        assertEquals("Spørsmål 2. Spørsmål nummer 2?", d.spoken.last().first)
        assertNotEquals(inFlight, d.lastId())

        // Repeat restarts the question; the previous id is now stale.
        m.onUtteranceDone(d.lastId()) // -> options
        val optionsId = d.lastId()
        m.repeat()
        m.onUtteranceDone(optionsId)
        assertEquals(AudioQuizMachine.Phase.QUESTION, m.phase)
        assertEquals("Spørsmål 2. Spørsmål nummer 2?", d.spoken.last().first)

        // After dispose nothing reacts any more.
        val id = d.lastId()
        m.dispose()
        val n = d.spoken.size
        m.onUtteranceDone(id); m.start(); d.runTimers()
        assertEquals(n, d.spoken.size)
    }

    @Test fun audioQuizNewRoundStartsOver() {
        val d = FakeDriver()
        val m = AudioQuizMachine(listOf(q(1)), d)
        m.start(); m.next()
        assertEquals(AudioQuizMachine.Phase.FINISHED, m.phase)
        m.newRound(listOf(q(5), q(6)))
        assertEquals(0, m.index); assertTrue(m.running)
        assertEquals("Spørsmål 1. Spørsmål nummer 5?", d.spoken.last().first)
    }

    @Test fun audioQuizSpeaksEnglishWhenChosen() {
        Lang.current = AppLanguage.EN
        val d = FakeDriver()
        val m = AudioQuizMachine(listOf(q(1)), d)
        m.start()
        assertTrue(d.spoken.last().first.startsWith("Question 1. "))
        assertTrue(AudioQuizMachine.answerText(q(1)).startsWith("The answer is B: To."))
        assertEquals("That was the last question. Well done!", AudioQuizMachine.endText)
    }
}
