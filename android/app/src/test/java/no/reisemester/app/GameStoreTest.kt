package no.reisemester.app

import no.reisemester.app.core.AppData
import no.reisemester.app.core.AppLanguage
import no.reisemester.app.core.Bingo
import no.reisemester.app.core.FamilyMember
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.Lang
import no.reisemester.app.core.MemoryStore
import no.reisemester.app.core.Place
import no.reisemester.app.core.Progress
import no.reisemester.app.core.Reward
import no.reisemester.app.core.TravelMode
import no.reisemester.app.core.Trip
import no.reisemester.app.core.appJson
import no.reisemester.app.core.starItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class GameStoreTest {
    private var day = LocalDate.of(2026, 7, 1)
    private lateinit var kv: MemoryStore

    private val trip = Trip(
        id = "t1", name = "Test", emoji = "🏖️",
        from = Place("Skien", 59.21, 9.61), to = Place("Gardasjøen", 45.44, 10.56),
        countryIds = listOf("no", "dk", "de", "ch", "it"), goalStars = 100, builtIn = false, mode = TravelMode.CAR,
    )

    @Before fun setUp() {
        Lang.current = AppLanguage.NO
        // Same JSON files the iPhone app ships (one source of truth).
        val res = File("../../Reisemester/Resources")
        AppData.reader = { name -> File(res, name).takeIf { it.exists() }?.readText() }
        kv = MemoryStore().apply { putString("appLanguage", "no") }
    }

    private fun newStore() = GameStore(kv, Files.createTempDirectory("rm").toFile(), today = { day })

    private fun storeWithKidAndAdult(): Pair<GameStore, Pair<FamilyMember, FamilyMember>> {
        val s = newStore()
        s.addMember("Ida", "🦊", 6)
        s.addMember("Pappa", "🐻", 40)
        s.playerName = "Ida"
        s.addTrip(trip)
        return s to (s.members[0] to s.members[1])
    }

    // MARK: Bingo scoring

    @Test fun bingoScoreEmptyBoard() {
        val s = Bingo.score("c", emptySet())
        assertEquals(0, s.bonus); assertFalse(s.fullBoard); assertTrue(s.lineCells.isEmpty())
    }

    @Test fun bingoScoreRowColumnDiagonalAndFullBoard() {
        val row = (0..3).map { "c-$it" }.toSet()
        assertEquals(3, Bingo.score("c", row).bonus)
        val col = listOf(0, 4, 8, 12).map { "c-$it" }.toSet()
        assertEquals(3, Bingo.score("c", col).bonus)
        val diag = listOf(0, 5, 10, 15).map { "c-$it" }.toSet()
        assertEquals(5, Bingo.score("c", diag).bonus)
        // Full board: 4 rows*3 + 4 cols*3 + 2 diagonals*5 + 15 = 49
        val full = (0..15).map { "c-$it" }.toSet()
        val f = Bingo.score("c", full)
        assertTrue(f.fullBoard); assertEquals(49, f.bonus); assertEquals(16, f.lineCells.size)
    }

    @Test fun bingoScoreIgnoresOtherCards() {
        val other = (0..3).map { "x-$it" }.toSet()
        assertEquals(0, Bingo.score("c", other).bonus)
    }

    // MARK: Stars

    @Test fun starsWeightEachActivityLikeTheIphoneApp() {
        val (s, _) = storeWithKidAndAdult()
        s.progress = Progress(
            bingo = mapOf("c" to (0..3).map { "c-$it" }),   // 4 cells + 3 row bonus = 7
            quiz = mapOf("q1" to true, "q2" to false),      // 1 correct * 2 = 2
            countries = listOf("no"),                       // 3
            missions = listOf("m1"),                        // 5
            plates = listOf("D", "DK"),                     // 4
            flags = listOf("de"),                           // 2
            achievements = listOf("reaksjon"),              // 4
            taste = mapOf("d1" to 5),                       // 2
            pauses = listOf("p1"),                          // 3
        )
        assertEquals(7 + 2 + 3 + 5 + 4 + 2 + 4 + 2 + 3, s.stars)
    }

    @Test fun levelThresholds() {
        val (s, _) = storeWithKidAndAdult()
        fun withMissions(n: Int) { s.progress = Progress(missions = (1..n).map { "m$it" }) } // 5 stars each
        withMissions(0); assertEquals(1, s.level.number)
        withMissions(3); assertEquals(2, s.level.number)   // 15/100
        withMissions(8); assertEquals(3, s.level.number)   // 40/100
        withMissions(14); assertEquals(4, s.level.number)  // 70/100
        withMissions(20); assertEquals(5, s.level.number)  // 100/100
    }

    // MARK: Ledger (who earned what)

    @Test fun starsAreCreditedToTheActivePlayerOnly() {
        val (s, members) = storeWithKidAndAdult()
        val (kid, adult) = members
        s.activeMemberId = kid.id
        s.toggleMission("m1")                 // +5 to kid
        s.activeMemberId = adult.id
        s.checkIn("no")                       // +3 to adult
        assertEquals(5, s.rawPoints(kid, today = true))
        assertEquals(3, s.rawPoints(adult, today = true))
    }

    @Test fun untogglingRemovesTheStarsAgain() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        s.toggleMission("m1"); s.toggleMission("m1")
        assertEquals(0, s.rawPoints(kid, today = true))
    }

    @Test fun switchingTripOrResettingDoesNotChangeTheLedger() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        s.addTrip(trip.copy(id = "t2"))       // new, empty trip
        s.setActiveTrip("t1")
        s.resetTrip()
        assertEquals(5, s.rawPoints(kid, today = false))
        assertEquals(0, s.stars)
    }

    @Test fun resetKeepsTheJournal() {
        val (s, _) = storeWithKidAndAdult()
        s.addJournal("Hei", "😀", "Norge")
        s.toggleMission("m1")
        s.resetTrip()
        assertEquals(1, s.progress.journal.size)
        assertTrue(s.progress.missions.isEmpty())
    }

    @Test fun todayVersusTotal() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        day = day.plusDays(1)
        s.toggleMission("m2")
        assertEquals(5, s.rawPoints(kid, today = true))
        assertEquals(10, s.rawPoints(kid, today = false))
    }

    @Test fun quizOnlyCountsTheFirstAnswer() {
        val (s, _) = storeWithKidAndAdult()
        s.answerQuiz("q1", correct = false)
        s.answerQuiz("q1", correct = true)
        assertEquals(false, s.progress.quiz["q1"])
        assertEquals(0, s.stars)
    }

    @Test fun rateDishTogglesOffWhenSameRating() {
        val (s, _) = storeWithKidAndAdult()
        s.rateDish("pizza", 4); assertEquals(4, s.progress.taste["pizza"])
        s.rateDish("pizza", 5); assertEquals(5, s.progress.taste["pizza"])
        s.rateDish("pizza", 5); assertNull(s.progress.taste["pizza"])
    }

    // MARK: Fair points and teams

    @Test fun ageFactors() {
        fun f(age: Int) = FamilyMember("x", "x", "🦊", age).factor
        assertEquals(1.6, f(6), 0.0); assertEquals(1.3, f(7), 0.0); assertEquals(1.3, f(9), 0.0)
        assertEquals(1.1, f(10), 0.0); assertEquals(1.1, f(12), 0.0); assertEquals(1.0, f(13), 0.0)
    }

    @Test fun fairPointsRoundAndStandingsSort() {
        val (s, members) = storeWithKidAndAdult()
        val (kid, adult) = members
        s.activeMemberId = kid.id; s.toggleMission("m1")              // 5 * 1.6 = 8
        s.activeMemberId = adult.id; s.toggleMission("m2"); s.checkIn("no") // 8 * 1.0 = 8
        assertEquals(8, s.fairPoints(kid, today = true))
        assertEquals(8, s.fairPoints(adult, today = true))
        s.checkIn("dk")                                               // adult 11
        assertEquals(adult.id, s.standings(today = true).first().member.id)
    }

    @Test fun teamAverageIsPerPlayer() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.addMember("Ola", "🐼", 9)
        val kid2 = s.members.last()
        s.activeMemberId = kid.id; s.toggleMission("m1")   // 8 fair
        s.activeMemberId = kid2.id; s.checkIn("no")        // 3 * 1.3 = 3.9 -> 4
        val kids = s.teamAverage(adults = false, today = true)
        assertEquals(2, kids.count)
        assertEquals(6.0, kids.avg, 0.0001)
        assertEquals(0, s.teamAverage(adults = true, today = true).avg.toInt())
    }

    @Test fun cannotDeleteTheLastPlayer() {
        val s = newStore()
        s.addMember("Ida", "🦊", 6)
        s.deleteMember(s.members.first().id)
        assertEquals(1, s.members.size)
    }

    // MARK: Rewards

    @Test fun redeemNeedsEnoughBalanceAndSubtracts() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        repeat(4) { s.toggleMission("m$it") }            // 20 raw stars
        val cheap = Reward("r", "🍬", "Snacks", 20)
        val dear = Reward("r2", "🍦", "Is", 50)
        assertFalse(s.redeem(dear, kid))
        assertTrue(s.redeem(cheap, kid))
        assertEquals(0, s.balance(kid))
        assertFalse(s.redeem(cheap, kid))                // can't go below zero
        assertEquals(1, s.redemptions.size)
    }

    @Test fun balanceUsesRawNotFairPoints() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        s.toggleMission("m1")                            // raw 5, fair 8
        assertEquals(5, s.balance(kid))
    }

    // MARK: Persistence

    @Test fun stateSurvivesARestart() {
        val (s, members) = storeWithKidAndAdult()
        s.activeMemberId = members.first.id
        s.toggleMission("m1")
        s.pin = "1234"
        val again = newStore()
        assertEquals(listOf("m1"), again.progress.missions)
        assertEquals(5, again.rawPoints(again.members.first(), today = true))
        assertEquals("1234", again.pin)
        assertEquals(2, again.members.size)
    }

    @Test fun oldSavesWithMissingFieldsStillLoad() {
        val p = appJson.decodeFromString(Progress.serializer(), """{"missions":["m1"],"futureField":1}""")
        assertEquals(listOf("m1"), p.missions)
        assertTrue(p.photos.isEmpty())
    }

    @Test fun photoIsReplacedPerTaskAndDeleted() {
        val (s, _) = storeWithKidAndAdult()
        s.addPhoto("task1", byteArrayOf(1, 2, 3), "first")
        val first = s.photo("task1")!!
        s.addPhoto("task1", byteArrayOf(4, 5), "second")
        assertEquals(1, s.progress.photos.size)
        assertFalse(s.photoFile(first)!!.exists())
        val second = s.photo("task1")!!
        assertTrue(s.photoFile(second)!!.exists())
        s.deletePhoto(second)
        assertTrue(s.progress.photos.isEmpty())
        assertFalse(s.photoFile(second)!!.exists())
    }

    // MARK: Content shared with the iPhone app

    @Test fun bundledContentLoadsInBothLanguages() {
        assertEquals(24, AppData.countries.size)
        assertTrue(AppData.quiz.isNotEmpty())
        assertTrue(AppData.bingo.all { it.items.size == 16 })
        assertTrue(AppData.quiz.flatMap { it.questions }.all { it.answer in it.options.indices })
        Lang.current = AppLanguage.EN
        assertEquals(24, AppData.countries.size)
        Lang.current = AppLanguage.NO
    }

    @Test fun contentIsFilteredToTheRoute() {
        val (s, _) = storeWithKidAndAdult()
        assertTrue(s.cards.all { c -> c.countryIds == null || c.countryIds!!.any { it in trip.countryIds } })
        assertTrue(s.quizCategories.flatMap { it.questions }.all { q -> q.countryIds == null || q.countryIds!!.any { it in trip.countryIds } })
        assertEquals(trip.countryIds.size, s.routeCountries.size)
    }

    // MARK: Language

    @Test fun defaultRewardsFollowLanguageUntilSaved() {
        val s = newStore()
        assertEquals("Is ved neste stopp", s.rewards.first().title)
        s.language = AppLanguage.EN
        assertEquals("Ice cream at the next stop", s.rewards.first().title)
        s.rewards = s.rewards + Reward("x", "🎁", "Custom", 10)   // parent saves their own
        s.language = AppLanguage.NO
        assertEquals("Ice cream at the next stop", s.rewards.first().title)
        Lang.current = AppLanguage.NO
    }

    @Test fun journalDateFollowsLanguage() {
        val s = newStore()
        s.language = AppLanguage.EN
        s.addJournal("Hi", "😀", "Norway")
        assertEquals("Wednesday 1 July", s.progress.journal.first().date)
        s.language = AppLanguage.NO
        s.addJournal("Hei", "😀", "Norge")
        assertEquals("onsdag 1. juli", s.progress.journal.first().date)
    }

    // MARK: Credits (who earned which star)

    @Test fun starItemsAlwaysSumToStars() {
        val (s, _) = storeWithKidAndAdult()
        s.progress = Progress(
            bingo = mapOf("c" to (0..15).map { "c-$it" }),
            quiz = mapOf("q1" to true), countries = listOf("no"), missions = listOf("m1"),
            plates = listOf("D"), flags = listOf("de"), achievements = listOf("anagram"),
            taste = mapOf("d" to 3), pauses = listOf("p"),
        )
        assertEquals(s.stars, starItems(s.progress).values.sum())
        assertEquals(16 + 49 + 2 + 3 + 5 + 2 + 2 + 4 + 2 + 3, s.stars)
    }

    @Test fun undoingSomeoneElsesItemTakesItFromThemNotYou() {
        val (s, members) = storeWithKidAndAdult()
        val (kid, adult) = members
        s.activeMemberId = kid.id
        s.toggleMission("m1")                       // kid earns 5
        s.activeMemberId = adult.id
        s.toggleMission("m1")                       // adult undoes it
        assertEquals(0, s.rawPoints(kid, today = false))
        assertEquals(0, s.rawPoints(adult, today = false))
    }

    @Test fun bingoLineBonusGoesToWhoeverCompletesTheLine() {
        val (s, members) = storeWithKidAndAdult()
        val (kid, adult) = members
        s.activeMemberId = kid.id
        (0..2).forEach { s.toggleBingo("c", it) }   // kid: 3 cells
        s.activeMemberId = adult.id
        s.toggleBingo("c", 3)                       // adult: 1 cell + 3 row bonus
        assertEquals(3, s.rawPoints(kid, today = true))
        assertEquals(4, s.rawPoints(adult, today = true))
        s.activeMemberId = kid.id
        s.toggleBingo("c", 0)                       // breaking the row removes the adult's bonus and the kid's cell
        assertEquals(2, s.rawPoints(kid, today = true))
        assertEquals(1, s.rawPoints(adult, today = true))
    }

    @Test fun resetTripCannotBeUsedToEarnTheSameStarsTwice() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        s.resetTrip()
        s.toggleMission("m1")                       // redo after reset
        assertEquals(5, s.rawPoints(kid, today = false))
        assertEquals(5, s.balance(kid))
    }

    @Test fun pointsFromBeforeTheUpgradeAreKept() {
        kv.putString("ledger", """{"2026-06-30":{"old":7}}""")
        val s = newStore()
        s.addMember("Ida", "🦊", 6)
        val ida = s.members.first().copy(id = "old")
        assertEquals(7, s.rawPoints(ida, today = false))
        assertEquals(0, s.rawPoints(ida, today = true))
    }

    @Test fun replacingAPhotoForTheSameTaskGivesNoExtraStars() {
        val (s, members) = storeWithKidAndAdult()
        val kid = members.first
        s.activeMemberId = kid.id
        s.addPhoto("t1", byteArrayOf(1), "a")
        s.addPhoto("t1", byteArrayOf(2), "b")
        assertEquals(3, s.rawPoints(kid, today = true))
    }

    // MARK: Start page

    @Test fun onboardingCreatesTheFirstPlayer() {
        val s = newStore()
        assertTrue(s.completeOnboarding("  Ida ", "🐼", 6))
        assertEquals("Ida", s.playerName)
        assertTrue(s.hasSeenWelcome)
        assertEquals(1, s.members.size)
        assertEquals("🐼", s.members[0].avatar)
        assertEquals(6, s.members[0].age)
        assertEquals(s.members[0].id, s.activeMemberId)
    }

    @Test fun onboardingNeedsANameAndKeepsValuesInRange() {
        val s = newStore()
        assertFalse(s.completeOnboarding("   ", "🐼", 6))
        assertEquals("", s.playerName)
        assertTrue(s.members.isEmpty())
        assertTrue(s.completeOnboarding("Ola", "not-an-avatar", 200))
        assertEquals("🦊", s.members[0].avatar)
        assertEquals(99, s.members[0].age)
    }
}
