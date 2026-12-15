//
//  ReisemesterTests.swift
//  ReisemesterTests
//
//  Scoring, fair points, rewards and persistence. Mirrors the Android
//  GameStoreTest so both apps are held to the same rules.
//

import Foundation
import Testing
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers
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

    // MARK: Shared leaderboard (QR)

    private func snapshot(_ device: String = "other-phone", t: Int = 1_782_900_000, day: String = "2026-07-01",
                          members: [RemoteMember]? = nil) -> RemoteSnapshot {
        RemoteSnapshot(v: 1, d: device, n: "Mamma", t: t, day: day,
                       m: members ?? [RemoteMember(i: "m1", n: "Ola", a: "🐼", g: 8, td: 10, tt: 30),
                                      RemoteMember(i: "m2", n: "Mamma", a: "🦉", g: 41, td: 4, tt: 20)])
    }

    @Test func shareCodeRoundtrip() {
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id; s.toggleMission("m1")
        let code = s.shareCode()
        #expect(code.hasPrefix("RM1:"))
        let decoded = try? ShareCode.decode(code, ownDeviceId: "someone-else").get()
        #expect(decoded == s.makeShareSnapshot())
        #expect(decoded?.d == s.deviceId)
        #expect(decoded?.n == "Ida")
        #expect(decoded?.day == "2026-07-01")
        #expect(decoded?.m.count == 2)
        #expect(decoded?.m.first?.td == 5)
        #expect(decoded?.m.first?.tt == 5)
        // A snapshot made elsewhere survives too, with unicode names.
        let other = snapshot(members: [RemoteMember(i: "x", n: "Åse Ærø", a: "🦄", g: 0, td: 0, tt: 100_000)])
        #expect((try? ShareCode.decode(ShareCode.encode(other), ownDeviceId: "me").get()) == other)
    }

    @Test func deviceIdIsCreatedOnceAndPersisted() {
        let d = freshDefaults()
        let s = GameStore(defaults: d, now: { Clock().date })
        let id = s.deviceId
        #expect(!id.isEmpty)
        #expect(s.deviceId == id)
        #expect(GameStore(defaults: d, now: { Clock().date }).deviceId == id)
        #expect(d.string(forKey: "deviceId") == id)
    }

    @Test func shareCodeRejectsBadInput() {
        func decode(_ text: String) -> ShareCode.Failure? {
            if case .failure(let f) = ShareCode.decode(text, ownDeviceId: "me") { return f }
            return nil
        }
        func code(_ s: RemoteSnapshot) -> String { ShareCode.encode(s) }
        func member(n: String = "Ola", a: String = "🐼", g: Int = 8, td: Int = 1, tt: Int = 1) -> [RemoteMember] {
            [RemoteMember(i: "m", n: n, a: a, g: g, td: td, tt: tt)]
        }
        #expect(decode(code(snapshot())) == nil)
        #expect(decode(String(code(snapshot()).dropFirst(4))) == .invalid)          // no prefix
        #expect(decode("RM2:" + code(snapshot()).dropFirst(4)) == .invalid)         // wrong prefix
        #expect(decode("RM1:{not json") == .invalid)
        var v2 = snapshot(); v2.v = 2
        #expect(decode(code(v2)) == .invalid)
        #expect(decode(code(snapshot("me"))) == .ownCode)
        #expect(decode(code(snapshot(" "))) == .invalid)
        let thirteen = (0..<13).map { RemoteMember(i: "m\($0)", n: "P\($0)", a: "🦊", g: 9, td: 0, tt: 0) }
        #expect(decode(code(snapshot(members: thirteen))) == .invalid)
        #expect(decode(code(snapshot(members: Array(thirteen.prefix(12))))) == nil)
        #expect(decode(code(snapshot(members: member(n: "   ")))) == .invalid)
        #expect(decode(code(snapshot(members: member(n: String(repeating: "a", count: 31))))) == .invalid)
        #expect(decode(code(snapshot(members: member(n: String(repeating: "a", count: 30))))) == nil)
        #expect(decode(code(snapshot(members: member(a: "123456789")))) == .invalid)
        #expect(decode(code(snapshot(members: member(g: -1)))) == .invalid)
        #expect(decode(code(snapshot(members: member(g: 121)))) == .invalid)
        #expect(decode(code(snapshot(members: member(td: -1)))) == .invalid)
        #expect(decode(code(snapshot(members: member(tt: 100_001)))) == .invalid)
        #expect(decode(code(snapshot(members: member(a: "🦊🐼🦁🐯🐸🐵🦄🐙")))) == nil)   // 8 characters
        var blankId = snapshot(); blankId.m[0].i = " "
        #expect(decode(code(blankId)) == .invalid)
        var dupId = snapshot(); dupId.m[1].i = dupId.m[0].i
        #expect(decode(code(dupId)) == .invalid)
        var negative = snapshot(); negative.t = -1
        #expect(decode(code(negative)) == .invalid)
        var noName = snapshot(); noName.n = ""
        #expect(decode(code(noName)) == .invalid)
        // Names are stored trimmed.
        #expect((try? ShareCode.decode(code(snapshot(members: member(n: "  Ola "))), ownDeviceId: "me").get())?.m[0].n == "Ola")
    }

    @Test func importRejectsOwnCodeAndInvalidWithoutChangingState() {
        let (s, _, _) = storeWithKidAndAdult(freshDefaults())
        #expect(s.importShareCode(s.shareCode()) == .ownCode)
        #expect(s.importShareCode("hello") == .invalid)
        #expect(s.remoteDevices.isEmpty)
    }

    @Test func newerSnapshotWinsOlderIsIgnored() {
        let d = freshDefaults()
        let (s, _, _) = storeWithKidAndAdult(d)
        #expect(s.importShareCode(ShareCode.encode(snapshot(t: 100))) == .saved(deviceName: "Mamma"))
        var older = snapshot(t: 99); older.m[0].tt = 999
        #expect(s.importShareCode(ShareCode.encode(older)) == .olderIgnored)
        #expect(s.remoteDevices["other-phone"]?.t == 100)
        #expect(s.remoteDevices["other-phone"]?.m[0].tt == 30)
        var same = snapshot(t: 100); same.m[0].tt = 31
        #expect(s.importShareCode(ShareCode.encode(same)).isSuccess)
        #expect(s.remoteDevices["other-phone"]?.m[0].tt == 31)
        var newer = snapshot(t: 101); newer.m[0].tt = 40
        s.importShareCode(ShareCode.encode(newer))
        #expect(s.remoteDevices["other-phone"]?.m[0].tt == 40)
        // Scanning the same code again changes nothing.
        s.importShareCode(ShareCode.encode(newer))
        #expect(s.remoteDevices.count == 1)
        #expect(s.remoteDevices["other-phone"] == newer)
        // Persisted, and removable.
        let again = GameStore(defaults: d, now: { Clock().date })
        #expect(again.remoteDevices["other-phone"] == newer)
        again.removeRemoteDevice("other-phone")
        #expect(again.remoteDevices.isEmpty)
        #expect(GameStore(defaults: d, now: { Clock().date }).remoteDevices.isEmpty)
    }

    @Test func remoteTodayCountsOnlyOnTheSameDay() {
        let clock = Clock()
        let (s, _, _) = storeWithKidAndAdult(freshDefaults(), clock: clock)
        s.importShareCode(ShareCode.encode(snapshot(day: "2026-07-01")))
        func ola(_ today: Bool) -> Int? { s.standings(today: today).first { $0.member.name == "Ola" }?.raw }
        #expect(ola(true) == 10)
        #expect(ola(false) == 30)
        clock.date = clock.date.addingTimeInterval(86_400)
        #expect(ola(true) == 0)
        #expect(ola(false) == 30)
    }

    @Test func remotePlayersOnlyInStandingsAndTeams() {
        let (s, kid, adult) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id; s.toggleMission("m1")        // Ida raw 5 → fair 8
        s.activeMemberId = adult.id; s.toggleMission("m2")      // Pappa raw 5 → fair 5
        s.importShareCode(ShareCode.encode(snapshot()))       // Ola (8) 10 today → 13; Mamma (41) 4 → 4

        let rows = s.standings(today: true)
        #expect(rows.count == 4)
        let ola = rows.first { $0.member.name == "Ola" }
        #expect(ola?.raw == 10)
        #expect(ola?.fair == 13)
        #expect(ola?.device == "Mamma")
        #expect(rows.first { $0.member.id == kid.id }?.device == nil)
        #expect(rows.first?.member.name == "Ola")
        #expect(rows.map(\.fair) == [13, 8, 5, 4])

        let kids = s.teamAverage(adults: false, today: true)
        #expect(kids.count == 2)
        #expect(kids.avg == 10.5)                            // (8 + 13) / 2
        let adults = s.teamAverage(adults: true, today: true)
        #expect(adults.count == 2)
        #expect(adults.avg == 4.5)                           // (5 + 4) / 2
        let total = s.teamAverage(adults: false, today: false)
        #expect(total.avg == 23.5)                           // (8 + Ola total 30 × 1.3 = 39) / 2

        // Never members, never in balance or redeem.
        #expect(s.members.count == 2)
        #expect(!s.members.contains { $0.name == "Ola" })
        #expect(s.balance(kid) == 5)
        #expect(s.balance(ola!.member) == 0)
        #expect(!s.redeem(Reward(id: "r", emoji: "🍬", title: "Snacks", cost: 1), for: ola!.member))
        #expect(s.redemptions.isEmpty)
        // Not exported again from this phone.
        #expect(s.makeShareSnapshot().m.map(\.n) == ["Ida", "Pappa"])
    }

    // MARK: Trip summary

    @Test func summaryTemplatesFillEverythingAndEscapeUserText() {
        let (s, kid, _) = storeWithKidAndAdult(freshDefaults())
        s.activeMemberId = kid.id
        s.checkIn("de"); s.checkIn("no")
        s.answerQuiz("q1", correct: true); s.answerQuiz("q2", correct: false)
        s.toggleBingo(cardId: "c", cell: 0); s.toggleBingo(cardId: "c", cell: 1)
        s.togglePlate("D"); s.toggleMission("m1"); s.completePause("p1")
        s.addJournal(text: "<b>&", mood: "😀", country: "🇳🇴")
        s.updateMember(FamilyMember(id: kid.id, name: "Ida \"<x>\" 'y'", avatar: "🦊", age: 6))
        s.importShareCode(ShareCode.encode(snapshot()))

        for english in [false, true] {
            let tpl = SummaryTemplate.bundled("html", english: english)
            #expect(tpl.contains("{{STANDINGS_ROWS}}"))
            let html = SummaryTemplate.html(tpl, s.summaryData())
            #expect(!html.contains("{{"))
            #expect(html.contains("<p>&lt;b&gt;&amp;</p>"))
            #expect(!html.contains("<b>&"))
            #expect(html.contains("Ida &quot;&lt;x&gt;&quot; &#39;y&#39;"))
            #expect(html.contains("🇳🇴 🇩🇪"))                       // route order, not check-in order
            #expect(html.contains("<b>1/2</b>"))
            #expect(html.contains("<td class=\"num\">"))

            let txtTpl = SummaryTemplate.bundled("txt", english: english)
            let txt = SummaryTemplate.text(txtTpl, s.summaryData())
            #expect(!txt.contains("{{"))
            #expect(txt.contains("1. 🐼 Ola – 13 ⭐\n") == false)   // standings are total
            #expect(txt.contains("1. 🐼 Ola – 39 ⭐\n"))
        }
        let d = s.summaryData()
        #expect(d.distanceKm == Int(haversineKm(59.21, 9.61, 45.44, 10.56).rounded()))
        #expect(d.countriesCount == 2)
        #expect(d.quizCorrect == 1 && d.quizAnswered == 2)
        #expect(d.bingoFound == 2 && d.platesFound == 1 && d.missionsDone == 1 && d.pausesDone == 1)
        #expect(d.journalCount == 1 && d.photosCount == 0)
        #expect(d.standings.map(\.rank) == [1, 2, 3, 4])
        #expect(d.date == s.progress.journal[0].date)
    }

    @Test func summaryFillIsSinglePassAndEmptyListsAreEmpty() {
        #expect(SummaryTemplate.fill("a{{X}}b{{UNKNOWN}}c", ["X": "{{X}}"]) == "a{{X}}bc")
        #expect(SummaryTemplate.escape("&<>\"'") == "&amp;&lt;&gt;&quot;&#39;")
        let html = SummaryTemplate.html("[{{STANDINGS_ROWS}}][{{PHOTOS_HTML}}][{{JOURNAL_HTML}}]", SummaryData())
        #expect(html == "[][][]")
        var d = SummaryData()
        d.photos = (0..<15).map { .init(jpegBase64: "AA", caption: "c\($0) <i>") }
        let photos = SummaryTemplate.html("{{PHOTOS_HTML}}", d)
        #expect(photos.components(separatedBy: "<figure>").count - 1 == 12)
        #expect(photos.contains("<figcaption>c0 &lt;i&gt;</figcaption>"))
    }

    // MARK: Audio quiz

    @Test func audioQuizPicksTenRouteQuestions() {
        let (s, _, _) = storeWithKidAndAdult(freshDefaults())
        let allowed = Set(s.quizCategories.flatMap(\.questions).map(\.id))
        #expect(allowed.count > 10)
        let picked = AudioQuizSequencer.pickQuestions(from: s.quizCategories)
        #expect(picked.count == 10)
        #expect(Set(picked.map(\.id)).count == 10)
        #expect(picked.allSatisfy { allowed.contains($0.id) })
        let routeIds = Set(s.routeIds)
        #expect(picked.allSatisfy { $0.countryIds == nil || !Set($0.countryIds!).isDisjoint(with: routeIds) })
        // Short routes give what there is.
        let few = [QuizCategory(id: "c", title: "C", flag: "", questions: Array(picked.prefix(3)), countryIds: nil)]
        #expect(AudioQuizSequencer.pickQuestions(from: few).count == 3)
    }

    @Test func audioQuizSequenceAndStaleCallbacks() {
        let q1 = QuizQuestion(id: "1", q: "Hva?", options: ["Oslo", "Bergen", "Roma", "Bern"], answer: 1, fact: "Fakta.", countryIds: nil)
        let q2 = QuizQuestion(id: "2", q: "Hvor?", options: ["A1", "B1", "C1", "D1"], answer: 0, fact: "Mer.", countryIds: nil)
        var s = AudioQuizSequencer(questions: [q1, q2])
        var c = s.start()
        #expect(c.step == .speak("Spørsmål 1. Hva?"))
        c = s.stepFinished(generation: c.generation)!
        #expect(c.step == .speak("A: Oslo. B: Bergen. C: Roma. D: Bern."))
        c = s.stepFinished(generation: c.generation)!
        #expect(c.step == .wait(8))
        #expect(s.phase == .thinking)
        // A stale callback (older generation) is ignored.
        #expect(s.stepFinished(generation: c.generation - 1) == nil)
        #expect(s.phase == .thinking)
        c = s.stepFinished(generation: c.generation)!
        #expect(c.step == .speak("Svaret er B: Bergen. Fakta."))
        c = s.stepFinished(generation: c.generation)!
        #expect(c.step == .wait(2))
        c = s.stepFinished(generation: c.generation)!
        #expect(c.step == .speak("Spørsmål 2. Hvor?"))

        // Repeat reads the current question again; the old callback no longer counts.
        let old = c.generation
        c = s.repeatQuestion()
        #expect(c.step == .speak("Spørsmål 2. Hvor?"))
        #expect(s.stepFinished(generation: old) == nil)

        // Pause ignores the in-flight callback; resume redoes the current part.
        let beforePause = c.generation
        s.pause()
        #expect(s.isPaused)
        #expect(s.stepFinished(generation: beforePause) == nil)
        c = s.resume()
        #expect(c.step == .speak("Spørsmål 2. Hvor?"))

        // Next past the last question finishes the round.
        c = s.next()
        #expect(s.phase == .finished)
        #expect(c.step == .speak("Det var siste spørsmål. Godt jobbet!"))
        c = s.stepFinished(generation: c.generation)!
        #expect(c.step == .none)
        #expect(!s.isRunning)
        #expect(s.stepFinished(generation: c.generation) == nil)
    }

    // MARK: Start page

    @Test func onboardingCreatesTheFirstPlayer() {
        let s = GameStore(defaults: freshDefaults())
        #expect(s.completeOnboarding(name: "  Ida ", avatar: "🐼", age: 6))
        #expect(s.playerName == "Ida")
        #expect(s.hasSeenWelcome)
        #expect(s.members.count == 1)
        #expect(s.members.first?.avatar == "🐼")
        #expect(s.members.first?.age == 6)
        #expect(s.activeMemberId == s.members.first?.id)
    }

    @Test func onboardingNeedsANameAndKeepsValuesInRange() {
        let s = GameStore(defaults: freshDefaults())
        #expect(!s.completeOnboarding(name: "   ", avatar: "🐼", age: 6))
        #expect(s.playerName.isEmpty)
        #expect(s.members.isEmpty)
        #expect(s.completeOnboarding(name: "Ola", avatar: "not-an-avatar", age: 200))
        #expect(s.members.first?.avatar == "🦊")
        #expect(s.members.first?.age == 99)
    }

    // MARK: Profile photos

    /// A store whose profile photos go to a fresh temp folder.
    private func photoStore() -> (GameStore, URL) {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("profiles-\(UUID().uuidString)", isDirectory: true)
        return (GameStore(defaults: freshDefaults(), profilesDir: dir), dir)
    }
    /// A real, non-square PNG image.
    private func imageData(width: Int = 800, height: Int = 600) -> Data {
        let ctx = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
                            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
        ctx.setFillColor(red: 0.2, green: 0.5, blue: 0.9, alpha: 1)
        ctx.fill(CGRect(x: 0, y: 0, width: width, height: height))
        let out = NSMutableData()
        let dest = CGImageDestinationCreateWithData(out, UTType.png.identifier as CFString, 1, nil)!
        CGImageDestinationAddImage(dest, ctx.makeImage()!, nil)
        CGImageDestinationFinalize(dest)
        return out as Data
    }
    private func files(_ dir: URL) -> [String] {
        ((try? FileManager.default.contentsOfDirectory(atPath: dir.path)) ?? []).sorted()
    }

    @Test func settingAPhotoWritesTheFileAndSetsTheField() throws {
        let (s, dir) = photoStore()
        let id = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        #expect(s.setMemberPhoto(memberId: id, data: imageData()))
        let m = try #require(s.members.first)
        let name = try #require(m.photo)
        #expect(name.hasPrefix("\(id)-") && name.hasSuffix(".jpg"))
        #expect(files(dir) == [name])
        let url = try #require(s.photoURL(for: m))
        #expect(FileManager.default.fileExists(atPath: url.path))
        #expect(m.avatar == "🦊") // the emoji stays as the fallback
    }

    @Test func replacingAPhotoUsesANewNameAndDeletesTheOldFile() throws {
        let (s, dir) = photoStore()
        let id = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        #expect(s.setMemberPhoto(memberId: id, data: imageData()))
        let first = try #require(s.members[0].photo)
        #expect(s.setMemberPhoto(memberId: id, data: imageData(width: 300, height: 900)))
        let second = try #require(s.members[0].photo)
        #expect(first != second)
        #expect(files(dir) == [second])
    }

    @Test func removingAPhotoDeletesTheFile() {
        let (s, dir) = photoStore()
        let id = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        s.setMemberPhoto(memberId: id, data: imageData())
        s.removeMemberPhoto(memberId: id)
        #expect(s.members[0].photo == nil)
        #expect(s.photoURL(for: s.members[0]) == nil)
        #expect(files(dir).isEmpty)
    }

    @Test func deletingAPlayerDeletesTheirPhoto() {
        let (s, dir) = photoStore()
        let keep = s.addMember(name: "Pappa", avatar: "🐻", age: 40)
        let gone = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        s.setMemberPhoto(memberId: keep, data: imageData())
        s.setMemberPhoto(memberId: gone, data: imageData())
        let kept = s.members[0].photo!
        s.deleteMember(gone)
        #expect(s.members.map(\.id) == [keep])
        #expect(files(dir) == [kept])
    }

    @Test func invalidImageChangesNothing() throws {
        let (s, dir) = photoStore()
        let id = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        #expect(!s.setMemberPhoto(memberId: id, data: Data("not an image".utf8)))
        #expect(s.members[0].photo == nil)
        #expect(files(dir).isEmpty)
        // With a photo already set, a bad replacement keeps the old one.
        #expect(s.setMemberPhoto(memberId: id, data: imageData()))
        let before = try #require(s.members[0].photo)
        #expect(!s.setMemberPhoto(memberId: id, data: Data()))
        #expect(!s.setMemberPhoto(memberId: "no-such-player", data: imageData()))
        #expect(s.members[0].photo == before)
        #expect(files(dir) == [before])
    }

    @Test func updatingAPlayerKeepsTheStoredPhoto() throws {
        let (s, _) = photoStore()
        let id = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        var stale = s.members[0] // copy taken before the photo was set (e.g. an open editor)
        s.setMemberPhoto(memberId: id, data: imageData())
        let photo = try #require(s.members[0].photo)
        stale.name = "Ida Marie"
        s.updateMember(stale)
        #expect(s.members[0].name == "Ida Marie")
        #expect(s.members[0].photo == photo)
    }

    @Test func oldSavedPlayersWithoutPhotoStillLoad() throws {
        let json = #"[{"id":"a","name":"Ida","avatar":"🦊","age":6}]"#
        let decoded = try JSONDecoder().decode([FamilyMember].self, from: Data(json.utf8))
        #expect(decoded == [FamilyMember(id: "a", name: "Ida", avatar: "🦊", age: 6)])
        #expect(decoded[0].photo == nil)
        // And through the store, as after an app update.
        let d = freshDefaults()
        d.set(Data(json.utf8), forKey: "members")
        let s = GameStore(defaults: d, profilesDir: FileManager.default.temporaryDirectory)
        #expect(s.members.first?.name == "Ida")
        #expect(s.members.first?.photo == nil)
    }

    @Test func photoSurvivesARestart() throws {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("profiles-\(UUID().uuidString)", isDirectory: true)
        let d = freshDefaults()
        let s1 = GameStore(defaults: d, profilesDir: dir)
        let id = s1.addMember(name: "Ida", avatar: "🦊", age: 6)
        s1.setMemberPhoto(memberId: id, data: imageData())
        let s2 = GameStore(defaults: d, profilesDir: dir)
        #expect(s2.members[0].photo == s1.members[0].photo)
        #expect(s2.photoURL(for: s2.members[0]) != nil)
    }

    @Test func onboardingWithAPhoto() throws {
        let (s, dir) = photoStore()
        #expect(s.completeOnboarding(name: "Ida", avatar: "🐼", age: 6, photo: imageData()))
        let m = try #require(s.members.first)
        #expect(m.avatar == "🐼")
        let name = try #require(m.photo)
        #expect(files(dir) == [name])
        // A photo that can't be used still creates the player, with the emoji.
        let (s2, dir2) = photoStore()
        #expect(s2.completeOnboarding(name: "Ola", avatar: "🐼", age: 8, photo: Data("x".utf8)))
        #expect(s2.members.first?.photo == nil)
        #expect(files(dir2).isEmpty)
    }

    @Test func shareCodeNeverContainsThePhoto() throws {
        let (s, _) = photoStore()
        let id = s.addMember(name: "Ida", avatar: "🦊", age: 6)
        s.setMemberPhoto(memberId: id, data: imageData())
        let photo = try #require(s.members[0].photo)
        let code = s.shareCode()
        #expect(!code.contains(photo))
        #expect(!code.contains(".jpg"))
        #expect(!code.contains("photo"))
        #expect(s.makeShareSnapshot().m.first?.a == "🦊")
        // Remote players come back emoji-only.
        let other = GameStore(defaults: freshDefaults(), profilesDir: FileManager.default.temporaryDirectory)
        #expect(other.importShareCode(code).isSuccess)
        let remote = try #require(other.remotePlayers(today: false).first)
        #expect(remote.member.photo == nil)
        #expect(other.photoURL(for: remote.member) == nil)
    }

    @Test func photoIsCroppedTo512SquareJPEG() throws {
        for (w, h) in [(800, 600), (300, 1200), (100, 100)] {
            let out = try #require(ProfilePhoto.normalized(imageData(width: w, height: h)))
            let src = try #require(CGImageSourceCreateWithData(out as CFData, nil))
            #expect(CGImageSourceGetType(src) as String? == UTType.jpeg.identifier)
            let props = try #require(CGImageSourceCopyPropertiesAtIndex(src, 0, nil) as? [CFString: Any])
            #expect(props[kCGImagePropertyPixelWidth] as? Int == 512)
            #expect(props[kCGImagePropertyPixelHeight] as? Int == 512)
        }
        #expect(ProfilePhoto.normalized(Data("nope".utf8)) == nil)
    }

    @Test func photoURLRejectsPaths() {
        let (s, _) = photoStore()
        var m = FamilyMember(id: "a", name: "Ida", avatar: "🦊", age: 6)
        m.photo = "../secret.jpg"
        #expect(s.photoURL(for: m) == nil)
        m.photo = "a-1.jpg"
        #expect(s.photoURL(for: m)?.lastPathComponent == "a-1.jpg")
    }
}
