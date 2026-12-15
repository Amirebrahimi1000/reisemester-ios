//
//  ReisemesterTests.swift
//  ReisemesterTests
//
//  Scoring, fair points, rewards and persistence. Mirrors the Android
//  GameStoreTest so both apps are held to the same rules.
//

import Foundation
import Testing
@testable import Reisemester

/// Serialized: the language lives in a shared static (Lang), so tests must not run in parallel.
@MainActor
@Suite(.serialized)
struct GameStoreTests {
    private let trip = Trip(
        id: "t1", name: "Test", emoji: "🏖️",
        from: Place(name: "Skien", lat: 59.21, lon: 9.61), to: Place(name: "Gardasjøen", lat: 45.44, lon: 10.56),
        countryIds: ["no", "dk", "de", "ch", "it"], goalStars: 100, builtIn: false, mode: .car)

    /// A fresh, isolated storage area per test. Norwegian unless a test switches.
    private func freshDefaults() -> UserDefaults {
        let d = UserDefaults(suiteName: "test-\(UUID().uuidString)")!
        d.set("no", forKey: "appLanguage")
        return d
    }

    private final class Clock { var date = Date(timeIntervalSince1970: 1_782_900_000) } // 2026-07-01

    private func storeWithKidAndAdult(_ d: UserDefaults, clock: Clock = Clock()) -> (GameStore, FamilyMember, FamilyMember) {
        let s = GameStore(defaults: d, now: { clock.date })
        s.addMember(name: "Ida", avatar: "🦊", age: 6)
        s.addMember(name: "Pappa", avatar: "🐻", age: 40)
        s.playerName = "Ida"
        s.addTrip(trip)
        return (s, s.members[0], s.members[1])
    }

    // MARK: Bingo scoring

    @Test func bingoScoreLinesAndFullBoard() {
        #expect(Bingo.score(cardId: "c", marked: []).bonus == 0)
        #expect(Bingo.score(cardId: "c", marked: Set((0...3).map { "c-\($0)" })).bonus == 3)
        #expect(Bingo.score(cardId: "c", marked: Set([0, 4, 8, 12].map { "c-\($0)" })).bonus == 3)
        #expect(Bingo.score(cardId: "c", marked: Set([0, 5, 10, 15].map { "c-\($0)" })).bonus == 5)
        let full = Bingo.score(cardId: "c", marked: Set((0...15).map { "c-\($0)" }))
        #expect(full.fullBoard)
        #expect(full.bonus == 49) // 4 rows*3 + 4 cols*3 + 2 diagonals*5 + 15
        #expect(Bingo.score(cardId: "c", marked: Set((0...3).map { "x-\($0)" })).bonus == 0)
    }

    // MARK: Stars

    @Test func starsWeightEachActivity() {
        let (s, _, _) = storeWithKidAndAdult(freshDefaults())
        var p = Progress()
        p.bingo = ["c": (0...3).map { "c-\($0)" }]   // 4 + 3 bonus
        p.quiz = ["q1": true, "q2": false]           // 2
        p.countries = ["no"]                         // 3
        p.missions = ["m1"]                          // 5
        p.plates = ["D", "DK"]                       // 4
        p.flags = ["de"]                             // 2
        p.achievements = ["reaksjon"]                // 4
        p.taste = ["d1": 5]                          // 2
        p.pauses = ["p1"]                            // 3
        s.progress = p
        #expect(s.stars == 7 + 2 + 3 + 5 + 4 + 2 + 4 + 2 + 3)
        #expect(starItems(s.progress).values.reduce(0, +) == s.stars)
    }

    @Test func levelThresholds() {
        let (s, _, _) = storeWithKidAndAdult(freshDefaults())
        func missions(_ n: Int) { var p = Progress(); p.missions = (0..<n).map { "m\($0)" }; s.progress = p }
        missions(0); #expect(s.level.number == 1)
        missions(3); #expect(s.level.number == 2)    // 15/100
        missions(8); #expect(s.level.number == 3)    // 40/100
        missions(14); #expect(s.level.number == 4)   // 70/100
        missions(20); #expect(s.level.number == 5)   // 100/100
    }

    // MARK: Who earned what

    @Test func starsAreCreditedToTheActivePlayerOnly() {
        let (s, kid, adult) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id; s.toggleMission("m1")
        s.activeMemberId = adult.id; s.checkIn("no")
        #expect(s.rawPoints(kid, today: true) == 5)
        #expect(s.rawPoints(adult, today: true) == 3)
    }

    @Test func undoingSomeoneElsesItemTakesItFromThemNotYou() {
        let (s, kid, adult) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id; s.toggleMission("m1")
        s.activeMemberId = adult.id; s.toggleMission("m1")
        #expect(s.rawPoints(kid, today: false) == 0)
        #expect(s.rawPoints(adult, today: false) == 0)
    }

    @Test func bingoLineBonusGoesToWhoeverCompletesTheLine() {
        let (s, kid, adult) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id
        for i in 0...2 { s.toggleBingo(cardId: "c", cell: i) }
        s.activeMemberId = adult.id
        s.toggleBingo(cardId: "c", cell: 3)
        #expect(s.rawPoints(kid, today: true) == 3)
        #expect(s.rawPoints(adult, today: true) == 4)
        s.activeMemberId = kid.id
        s.toggleBingo(cardId: "c", cell: 0)
        #expect(s.rawPoints(kid, today: true) == 2)
        #expect(s.rawPoints(adult, today: true) == 1)
    }

    @Test func resetTripCannotBeUsedToEarnTheSameStarsTwice() {
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        s.resetTrip()
        s.toggleMission("m1")
        #expect(s.rawPoints(kid, today: false) == 5)
        #expect(s.balance(kid) == 5)
    }

    @Test func switchingTripDoesNotChangePoints() {
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        var t2 = trip; t2.id = "t2"
        s.addTrip(t2)
        s.setActiveTrip("t1")
        #expect(s.rawPoints(kid, today: false) == 5)
    }

    @Test func todayVersusTotal() {
        let clock = Clock()
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults(), clock: clock)
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        clock.date = clock.date.addingTimeInterval(86_400)
        s.toggleMission("m2")
        #expect(s.rawPoints(kid, today: true) == 5)
        #expect(s.rawPoints(kid, today: false) == 10)
    }

    @Test func pointsFromBeforeTheUpgradeAreKept() throws {
        let d = freshDefaults()
        d.set(try JSONEncoder().encode(["2026-06-30": ["old": 7]]), forKey: "ledger")
        let s = GameStore(defaults: d, now: { Clock().date })
        let ida = FamilyMember(id: "old", name: "Ida", avatar: "🦊", age: 6)
        #expect(s.rawPoints(ida, today: false) == 7)
        #expect(s.rawPoints(ida, today: true) == 0)
    }

    @Test func quizOnlyCountsTheFirstAnswer() {
        let (s, _, _) = storeWithKidAndAdult(freshDefaults())
        s.answerQuiz("q1", correct: false)
        s.answerQuiz("q1", correct: true)
        #expect(s.progress.quiz["q1"] == false)
        #expect(s.stars == 0)
    }

    @Test func resetKeepsTheJournal() {
        let (s, _, _) = storeWithKidAndAdult(freshDefaults())
        s.addJournal(text: "Hei", mood: "😀", country: "Norge")
        s.toggleMission("m1")
        s.resetTrip()
        #expect(s.progress.journal.count == 1)
        #expect(s.progress.missions.isEmpty)
    }

    // MARK: Fair points and teams

    @Test func ageFactors() {
        func f(_ age: Int) -> Double { FamilyMember(id: "x", name: "x", avatar: "🦊", age: age).factor }
        #expect(f(6) == 1.6); #expect(f(7) == 1.3); #expect(f(9) == 1.3)
        #expect(f(10) == 1.1); #expect(f(12) == 1.1); #expect(f(13) == 1.0)
    }

    @Test func fairPointsAndTeamAverage() {
        let (s, kid, adult) = storeWithKidAndAdult(freshDefaults())
        s.addMember(name: "Ola", avatar: "🐼", age: 9)
        let kid2 = s.members.last!
        s.activeMemberId = kid.id; s.toggleMission("m1")      // 5 × 1.6 = 8
        s.activeMemberId = kid2.id; s.checkIn("no")           // 3 × 1.3 = 3.9 → 4
        s.activeMemberId = adult.id; s.toggleMission("m2")    // 5
        #expect(s.fairPoints(kid, today: true) == 8)
        #expect(s.fairPoints(kid2, today: true) == 4)
        let kids = s.teamAverage(adults: false, today: true)
        #expect(kids.count == 2)
        #expect(kids.avg == 6)
        #expect(s.standings(today: true).first?.member.id == kid.id)
    }

    @Test func cannotDeleteTheLastPlayer() {
        let s = GameStore(defaults: freshDefaults())
        s.addMember(name: "Ida", avatar: "🦊", age: 6)
        s.deleteMember(s.members[0].id)
        #expect(s.members.count == 1)
    }

    // MARK: Rewards

    @Test func redeemNeedsEnoughBalanceAndSubtracts() {
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id
        for i in 0..<4 { s.toggleMission("m\(i)") }       // 20 raw stars
        let cheap = Reward(id: "r", emoji: "🍬", title: "Snacks", cost: 20)
        let dear = Reward(id: "r2", emoji: "🍦", title: "Is", cost: 50)
        #expect(!s.redeem(dear, for: kid))
        #expect(s.redeem(cheap, for: kid))
        #expect(s.balance(kid) == 0)
        #expect(!s.redeem(cheap, for: kid))
        #expect(s.redemptions.count == 1)
    }

    @Test func balanceUsesRawNotFairPoints() {
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id
        s.toggleMission("m1")                              // raw 5, fair 8
        #expect(s.balance(kid) == 5)
    }

    // MARK: Persistence and language

    @Test func stateSurvivesARestart() {
        let d = freshDefaults()
        let (s, kid, _) = storeWithKidAndAdult(d)
        s.activeMemberId = kid.id
        s.toggleMission("m1")
        s.pin = "1234"
        let again = GameStore(defaults: d, now: { Clock().date })
        #expect(again.progress.missions == ["m1"])
        #expect(again.rawPoints(again.members[0], today: true) == 5)
        #expect(again.pin == "1234")
        #expect(again.members.count == 2)
    }

    @Test func defaultRewardsFollowLanguageUntilSaved() {
        let s = GameStore(defaults: freshDefaults())
        #expect(s.rewards.first?.title == "Is ved neste stopp")
        s.language = .en
        #expect(s.rewards.first?.title == "Ice cream at the next stop")
        s.rewards.append(Reward(id: "x", emoji: "🎁", title: "Custom", cost: 10))
        s.language = .no
        #expect(s.rewards.first?.title == "Ice cream at the next stop")
    }

    @Test func bundledContentLoadsInBothLanguages() {
        let s = GameStore(defaults: freshDefaults())
        #expect(AppData.countries.count == 24)
        #expect(AppData.bingo.allSatisfy { $0.items.count == 16 })
        #expect(AppData.quiz.flatMap(\.questions).allSatisfy { $0.options.indices.contains($0.answer) })
        s.language = .en
        #expect(AppData.countries.count == 24)
        #expect(AppData.quiz.flatMap(\.questions).count == 223)
        #expect(AppData.quiz.first?.title == "Norway")
        s.language = .no
    }
}
