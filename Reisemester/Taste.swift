import SwiftUI

struct Dish: Identifiable, Hashable {
    let id: String
    let emoji: String
    let name: String
    let note: String
}

enum TasteData {
    static let dishes: [String: [Dish]] = [
        "no": [
            Dish(id: "no-vaffel", emoji: "🧇", name: "Vafler med brunost", note: "Søt og salt på en gang"),
            Dish(id: "no-kjottkaker", emoji: "🍔", name: "Kjøttkaker", note: "Med brun saus og poteter"),
            Dish(id: "no-lefse", emoji: "🥞", name: "Lefse", note: "Tynn og myk, med smør og sukker"),
            Dish(id: "no-brunost", emoji: "🧀", name: "Brunost", note: "Karamellsmak av geitemelk"),
            Dish(id: "no-polse", emoji: "🌭", name: "Pølse i lompe", note: "Norsk gatemat"),
        ],
        "dk": [
            Dish(id: "dk-polser", emoji: "🌭", name: "Rød pølse", note: "Fra pølsevogna, med ristede løk"),
            Dish(id: "dk-wiener", emoji: "🥐", name: "Wienerbrød", note: "Danskene kaller det «tebirkes» og «kanelsnurrer»"),
            Dish(id: "dk-smorrebrod", emoji: "🥪", name: "Smørrebrød", note: "Pent pyntet brødskive"),
            Dish(id: "dk-lakris", emoji: "🍬", name: "Lakris", note: "Salt eller søt, tør du?"),
            Dish(id: "dk-is", emoji: "🍦", name: "Softis med chokolade", note: "Vaffel, krymmel og alt"),
        ],
        "de": [
            Dish(id: "de-brezel", emoji: "🥨", name: "Brezel", note: "Salt og seig"),
            Dish(id: "de-currywurst", emoji: "🌭", name: "Currywurst", note: "Pølse med krydret ketchup"),
            Dish(id: "de-schnitzel", emoji: "🍖", name: "Schnitzel", note: "Panert og stekt"),
            Dish(id: "de-apfel", emoji: "🥧", name: "Apfelstrudel", note: "Eplekake med vaniljesaus"),
            Dish(id: "de-spezi", emoji: "🥤", name: "Spezi", note: "Cola og appelsinbrus"),
        ],
        "be": [
            Dish(id: "be-pommes", emoji: "🍟", name: "Pommes frites", note: "Belgierne har funnet dem opp"),
            Dish(id: "be-vaffel", emoji: "🧇", name: "Belgisk vaffel", note: "Stor, luftig, med sukker"),
            Dish(id: "be-sjokolade", emoji: "🍫", name: "Belgisk sjokolade", note: "Praliner i fine esker"),
            Dish(id: "be-moules", emoji: "🦪", name: "Moules-frites", note: "Blåskjell og pommes frites"),
        ],
        "lu": [
            Dish(id: "lu-judd", emoji: "🥓", name: "Judd mat Gaardebounen", note: "Nasjonalretten, røkt svin med bønner"),
            Dish(id: "lu-quetsch", emoji: "🍑", name: "Quetschentaart", note: "Plommekake"),
            Dish(id: "lu-gromper", emoji: "🥔", name: "Gromperekichelcher", note: "Potetkaker"),
        ],
        "fr": [
            Dish(id: "fr-croissant", emoji: "🥐", name: "Croissant", note: "Smørbakst til frokost"),
            Dish(id: "fr-baguette", emoji: "🥖", name: "Baguette", note: "Lang og sprø"),
            Dish(id: "fr-crepe", emoji: "🥞", name: "Crêpe", note: "Tynn pannekake med Nutella"),
            Dish(id: "fr-ost", emoji: "🧀", name: "Fransk ost", note: "Camembert eller brie"),
            Dish(id: "fr-macaron", emoji: "🍪", name: "Macaron", note: "Fargerik og søt"),
        ],
        "ch": [
            Dish(id: "ch-fondue", emoji: "🫕", name: "Ostefondue", note: "Dypp brød i smeltet ost"),
            Dish(id: "ch-sjokolade", emoji: "🍫", name: "Sveitsisk sjokolade", note: "Melkesjokolade fra fjellene"),
            Dish(id: "ch-rosti", emoji: "🥔", name: "Rösti", note: "Sprø potetkake"),
            Dish(id: "ch-raclette", emoji: "🧀", name: "Raclette", note: "Smeltet ost over poteter"),
        ],
        "li": [
            Dish(id: "li-kaesknopfle", emoji: "🧀", name: "Käsknöpfle", note: "Osteknoppe-pasta"),
            Dish(id: "li-ribel", emoji: "🌽", name: "Ribel", note: "Mais-gryn, tradisjonell"),
            Dish(id: "li-hafalaab", emoji: "🍲", name: "Hafalaab", note: "Kjøttgryte i leirkrukke"),
        ],
        "it": [
            Dish(id: "it-pizza", emoji: "🍕", name: "Pizza", note: "Margherita er klassikeren"),
            Dish(id: "it-gelato", emoji: "🍦", name: "Gelato", note: "Italiensk is, velg to smaker"),
            Dish(id: "it-pasta", emoji: "🍝", name: "Spaghetti", note: "Med tomatsaus"),
            Dish(id: "it-tiramisu", emoji: "🍰", name: "Tiramisu", note: "Kaffe, kjeks og krem"),
            Dish(id: "it-cappuccino", emoji: "☕️", name: "Varm sjokolade", note: "Tykk som pudding"),
        ],
    ]
}

extension GameStore {
    func rateDish(_ id: String, stars: Int) {
        if progress.taste[id] == stars { progress.taste[id] = nil } else { progress.taste[id] = stars }
    }
}

struct TasteView: View {
    @Environment(GameStore.self) private var store

    var body: some View {
        let countries = store.routeCountries.filter { TasteData.dishes[$0.id] != nil }
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Text("Smak på lokal mat og drikke, og gi hver rett fra 1 til 5 stjerner. 2 ⭐ for hver rett dere har smakt!")
                    .font(.subheadline).foregroundStyle(Theme.muted)
                ForEach(countries) { c in
                    VStack(alignment: .leading, spacing: 10) {
                        Text("\(c.flag) \(c.name)").font(.title3.weight(.heavy)).foregroundStyle(Theme.ink)
                        ForEach(TasteData.dishes[c.id] ?? []) { d in
                            let rating = store.progress.taste[d.id] ?? 0
                            VStack(alignment: .leading, spacing: 8) {
                                HStack(spacing: 12) {
                                    Text(d.emoji).font(.system(size: 34))
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(d.name).font(.headline)
                                        Text(d.note).font(.caption).foregroundStyle(Theme.muted)
                                    }
                                    Spacer()
                                    if rating > 0 { Image(systemName: "checkmark.circle.fill").foregroundStyle(Theme.good) }
                                }
                                HStack(spacing: 6) {
                                    ForEach(1...5, id: \.self) { n in
                                        Button { withAnimation(.snappy) { store.rateDish(d.id, stars: n) } } label: {
                                            Image(systemName: n <= rating ? "star.fill" : "star")
                                                .font(.title2).foregroundStyle(n <= rating ? Theme.sign : Theme.muted)
                                                .frame(maxWidth: .infinity, minHeight: 40)
                                        }.buttonStyle(.plain)
                                    }
                                }
                            }
                            .foregroundStyle(Theme.ink).padding(14).signCard(fill: rating > 0 ? Theme.sign.opacity(0.18) : Theme.surface)
                            .sensoryFeedback(.selection, trigger: rating)
                        }
                    }
                }
                if countries.isEmpty {
                    Text("Ingen matretter for landene på denne turen ennå.").font(.subheadline).foregroundStyle(Theme.muted)
                }
            }.padding(20)
        }
        .screenBackground().navigationTitle("Smak landet")
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
}
