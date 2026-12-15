import SwiftUI

struct Dish: Identifiable, Hashable {
    let id: String
    let emoji: String
    let name: String
    let note: String
}

enum TasteData {
    /// Computed so names and notes follow the chosen language.
    static var dishes: [String: [Dish]] { [
        "no": [
            Dish(id: "no-vaffel", emoji: "🧇", name: t("Vafler med brunost", "Waffles with brown cheese"), note: t("Søt og salt på en gang", "Sweet and salty at the same time")),
            Dish(id: "no-kjottkaker", emoji: "🍔", name: t("Kjøttkaker", "Meatballs"), note: t("Med brun saus og poteter", "With brown gravy and potatoes")),
            Dish(id: "no-lefse", emoji: "🥞", name: "Lefse", note: t("Tynn og myk, med smør og sukker", "Thin and soft, with butter and sugar")),
            Dish(id: "no-brunost", emoji: "🧀", name: "Brunost", note: t("Karamellsmak av geitemelk", "Brown cheese that tastes like caramel")),
            Dish(id: "no-polse", emoji: "🌭", name: t("Pølse i lompe", "Hot dog in lompe"), note: t("Norsk gatemat", "Norwegian street food")),
        ],
        "dk": [
            Dish(id: "dk-polser", emoji: "🌭", name: t("Rød pølse", "Red hot dog"), note: t("Fra pølsevogna, med ristede løk", "From the hot dog stand, with crispy onions")),
            Dish(id: "dk-wiener", emoji: "🥐", name: t("Wienerbrød", "Danish pastry"), note: t("Danskene kaller det «tebirkes» og «kanelsnurrer»", "The Danes call them «tebirkes» and «kanelsnurrer»")),
            Dish(id: "dk-smorrebrod", emoji: "🥪", name: "Smørrebrød", note: t("Pent pyntet brødskive", "A fancy open sandwich")),
            Dish(id: "dk-lakris", emoji: "🍬", name: t("Lakris", "Liquorice"), note: t("Salt eller søt, tør du?", "Salty or sweet – do you dare?")),
            Dish(id: "dk-is", emoji: "🍦", name: t("Softis med chokolade", "Soft ice cream with chocolate"), note: t("Vaffel, krymmel og alt", "Cone, sprinkles and everything")),
        ],
        "de": [
            Dish(id: "de-brezel", emoji: "🥨", name: t("Brezel", "Pretzel"), note: t("Salt og seig", "Salty and chewy")),
            Dish(id: "de-currywurst", emoji: "🌭", name: "Currywurst", note: t("Pølse med krydret ketchup", "Sausage with spicy ketchup")),
            Dish(id: "de-schnitzel", emoji: "🍖", name: "Schnitzel", note: t("Panert og stekt", "Breaded and fried")),
            Dish(id: "de-apfel", emoji: "🥧", name: "Apfelstrudel", note: t("Eplekake med vaniljesaus", "Apple pastry with vanilla sauce")),
            Dish(id: "de-spezi", emoji: "🥤", name: "Spezi", note: t("Cola og appelsinbrus", "Cola mixed with orange soda")),
        ],
        "be": [
            Dish(id: "be-pommes", emoji: "🍟", name: t("Pommes frites", "French fries"), note: t("Belgierne har funnet dem opp", "The Belgians invented them")),
            Dish(id: "be-vaffel", emoji: "🧇", name: t("Belgisk vaffel", "Belgian waffle"), note: t("Stor, luftig, med sukker", "Big, fluffy, with sugar")),
            Dish(id: "be-sjokolade", emoji: "🍫", name: t("Belgisk sjokolade", "Belgian chocolate"), note: t("Praliner i fine esker", "Pralines in pretty boxes")),
            Dish(id: "be-moules", emoji: "🦪", name: "Moules-frites", note: t("Blåskjell og pommes frites", "Mussels and fries")),
        ],
        "lu": [
            Dish(id: "lu-judd", emoji: "🥓", name: "Judd mat Gaardebounen", note: t("Nasjonalretten, røkt svin med bønner", "The national dish: smoked pork with beans")),
            Dish(id: "lu-quetsch", emoji: "🍑", name: "Quetschentaart", note: t("Plommekake", "Plum tart")),
            Dish(id: "lu-gromper", emoji: "🥔", name: "Gromperekichelcher", note: t("Potetkaker", "Potato fritters")),
        ],
        "fr": [
            Dish(id: "fr-croissant", emoji: "🥐", name: "Croissant", note: t("Smørbakst til frokost", "Buttery pastry for breakfast")),
            Dish(id: "fr-baguette", emoji: "🥖", name: "Baguette", note: t("Lang og sprø", "Long and crunchy")),
            Dish(id: "fr-crepe", emoji: "🥞", name: "Crêpe", note: t("Tynn pannekake med Nutella", "Thin pancake with Nutella")),
            Dish(id: "fr-ost", emoji: "🧀", name: t("Fransk ost", "French cheese"), note: t("Camembert eller brie", "Camembert or brie")),
            Dish(id: "fr-macaron", emoji: "🍪", name: "Macaron", note: t("Fargerik og søt", "Colourful and sweet")),
        ],
        "ch": [
            Dish(id: "ch-fondue", emoji: "🫕", name: t("Ostefondue", "Cheese fondue"), note: t("Dypp brød i smeltet ost", "Dip bread in melted cheese")),
            Dish(id: "ch-sjokolade", emoji: "🍫", name: t("Sveitsisk sjokolade", "Swiss chocolate"), note: t("Melkesjokolade fra fjellene", "Milk chocolate from the mountains")),
            Dish(id: "ch-rosti", emoji: "🥔", name: "Rösti", note: t("Sprø potetkake", "Crispy potato cake")),
            Dish(id: "ch-raclette", emoji: "🧀", name: "Raclette", note: t("Smeltet ost over poteter", "Melted cheese on potatoes")),
        ],
        "li": [
            Dish(id: "li-kaesknopfle", emoji: "🧀", name: "Käsknöpfle", note: t("Osteknoppe-pasta", "Cheesy little dumplings")),
            Dish(id: "li-ribel", emoji: "🌽", name: "Ribel", note: t("Mais-gryn, tradisjonell", "Traditional cornmeal dish")),
            Dish(id: "li-hafalaab", emoji: "🍲", name: "Hafalaab", note: t("Kjøttgryte i leirkrukke", "Meat stew in a clay pot")),
        ],
        "it": [
            Dish(id: "it-pizza", emoji: "🍕", name: "Pizza", note: t("Margherita er klassikeren", "Margherita is the classic")),
            Dish(id: "it-gelato", emoji: "🍦", name: "Gelato", note: t("Italiensk is, velg to smaker", "Italian ice cream – pick two flavours")),
            Dish(id: "it-pasta", emoji: "🍝", name: "Spaghetti", note: t("Med tomatsaus", "With tomato sauce")),
            Dish(id: "it-tiramisu", emoji: "🍰", name: "Tiramisu", note: t("Kaffe, kjeks og krem", "Coffee, biscuits and cream")),
            Dish(id: "it-cappuccino", emoji: "☕️", name: t("Varm sjokolade", "Hot chocolate"), note: t("Tykk som pudding", "Thick as pudding")),
        ],
    ] }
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
                Text(t("Smak på lokal mat og drikke, og gi hver rett fra 1 til 5 stjerner. 2 ⭐ for hver rett dere har smakt!", "Taste local food and drinks, and give each dish 1 to 5 stars. 2 ⭐ for every dish you try!"))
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
                    Text(t("Ingen matretter for landene på denne turen ennå.", "No dishes for the countries on this trip yet.")).font(.subheadline).foregroundStyle(Theme.muted)
                }
            }.padding(20)
        }
        .screenBackground().navigationTitle(t("Smak landet", "Taste the country"))
        .toolbar { ToolbarItem(placement: .topBarTrailing) { StarBadge(count: store.stars) } }
    }
}
