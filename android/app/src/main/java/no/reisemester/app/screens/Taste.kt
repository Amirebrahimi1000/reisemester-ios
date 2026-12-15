package no.reisemester.app.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard

data class Dish(val id: String, val emoji: String, val name: String, val note: String)

object TasteData {
    /** Getter so names and notes follow the chosen language. */
    val dishes: Map<String, List<Dish>> get() = mapOf(
        "no" to listOf(
            Dish("no-vaffel", "🧇", t("Vafler med brunost", "Waffles with brown cheese"), t("Søt og salt på en gang", "Sweet and salty at the same time")),
            Dish("no-kjottkaker", "🍔", t("Kjøttkaker", "Meatballs"), t("Med brun saus og poteter", "With brown gravy and potatoes")),
            Dish("no-lefse", "🥞", "Lefse", t("Tynn og myk, med smør og sukker", "Thin and soft, with butter and sugar")),
            Dish("no-brunost", "🧀", "Brunost", t("Karamellsmak av geitemelk", "Brown cheese that tastes like caramel")),
            Dish("no-polse", "🌭", t("Pølse i lompe", "Hot dog in lompe"), t("Norsk gatemat", "Norwegian street food")),
        ),
        "dk" to listOf(
            Dish("dk-polser", "🌭", t("Rød pølse", "Red hot dog"), t("Fra pølsevogna, med ristede løk", "From the hot dog stand, with crispy onions")),
            Dish("dk-wiener", "🥐", t("Wienerbrød", "Danish pastry"), t("Danskene kaller det «tebirkes» og «kanelsnurrer»", "The Danes call them «tebirkes» and «kanelsnurrer»")),
            Dish("dk-smorrebrod", "🥪", "Smørrebrød", t("Pent pyntet brødskive", "A fancy open sandwich")),
            Dish("dk-lakris", "🍬", t("Lakris", "Liquorice"), t("Salt eller søt, tør du?", "Salty or sweet – do you dare?")),
            Dish("dk-is", "🍦", t("Softis med chokolade", "Soft ice cream with chocolate"), t("Vaffel, krymmel og alt", "Cone, sprinkles and everything")),
        ),
        "de" to listOf(
            Dish("de-brezel", "🥨", t("Brezel", "Pretzel"), t("Salt og seig", "Salty and chewy")),
            Dish("de-currywurst", "🌭", "Currywurst", t("Pølse med krydret ketchup", "Sausage with spicy ketchup")),
            Dish("de-schnitzel", "🍖", "Schnitzel", t("Panert og stekt", "Breaded and fried")),
            Dish("de-apfel", "🥧", "Apfelstrudel", t("Eplekake med vaniljesaus", "Apple pastry with vanilla sauce")),
            Dish("de-spezi", "🥤", "Spezi", t("Cola og appelsinbrus", "Cola mixed with orange soda")),
        ),
        "be" to listOf(
            Dish("be-pommes", "🍟", t("Pommes frites", "French fries"), t("Belgierne har funnet dem opp", "The Belgians invented them")),
            Dish("be-vaffel", "🧇", t("Belgisk vaffel", "Belgian waffle"), t("Stor, luftig, med sukker", "Big, fluffy, with sugar")),
            Dish("be-sjokolade", "🍫", t("Belgisk sjokolade", "Belgian chocolate"), t("Praliner i fine esker", "Pralines in pretty boxes")),
            Dish("be-moules", "🦪", "Moules-frites", t("Blåskjell og pommes frites", "Mussels and fries")),
        ),
        "lu" to listOf(
            Dish("lu-judd", "🥓", "Judd mat Gaardebounen", t("Nasjonalretten, røkt svin med bønner", "The national dish: smoked pork with beans")),
            Dish("lu-quetsch", "🍑", "Quetschentaart", t("Plommekake", "Plum tart")),
            Dish("lu-gromper", "🥔", "Gromperekichelcher", t("Potetkaker", "Potato fritters")),
        ),
        "fr" to listOf(
            Dish("fr-croissant", "🥐", "Croissant", t("Smørbakst til frokost", "Buttery pastry for breakfast")),
            Dish("fr-baguette", "🥖", "Baguette", t("Lang og sprø", "Long and crunchy")),
            Dish("fr-crepe", "🥞", "Crêpe", t("Tynn pannekake med Nutella", "Thin pancake with Nutella")),
            Dish("fr-ost", "🧀", t("Fransk ost", "French cheese"), t("Camembert eller brie", "Camembert or brie")),
            Dish("fr-macaron", "🍪", "Macaron", t("Fargerik og søt", "Colourful and sweet")),
        ),
        "ch" to listOf(
            Dish("ch-fondue", "🫕", t("Ostefondue", "Cheese fondue"), t("Dypp brød i smeltet ost", "Dip bread in melted cheese")),
            Dish("ch-sjokolade", "🍫", t("Sveitsisk sjokolade", "Swiss chocolate"), t("Melkesjokolade fra fjellene", "Milk chocolate from the mountains")),
            Dish("ch-rosti", "🥔", "Rösti", t("Sprø potetkake", "Crispy potato cake")),
            Dish("ch-raclette", "🧀", "Raclette", t("Smeltet ost over poteter", "Melted cheese on potatoes")),
        ),
        "li" to listOf(
            Dish("li-kaesknopfle", "🧀", "Käsknöpfle", t("Osteknoppe-pasta", "Cheesy little dumplings")),
            Dish("li-ribel", "🌽", "Ribel", t("Mais-gryn, tradisjonell", "Traditional cornmeal dish")),
            Dish("li-hafalaab", "🍲", "Hafalaab", t("Kjøttgryte i leirkrukke", "Meat stew in a clay pot")),
        ),
        "it" to listOf(
            Dish("it-pizza", "🍕", "Pizza", t("Margherita er klassikeren", "Margherita is the classic")),
            Dish("it-gelato", "🍦", "Gelato", t("Italiensk is, velg to smaker", "Italian ice cream – pick two flavours")),
            Dish("it-pasta", "🍝", "Spaghetti", t("Med tomatsaus", "With tomato sauce")),
            Dish("it-tiramisu", "🍰", "Tiramisu", t("Kaffe, kjeks og krem", "Coffee, biscuits and cream")),
            Dish("it-cappuccino", "☕️", t("Varm sjokolade", "Hot chocolate"), t("Tykk som pudding", "Thick as pudding")),
        ),
    )
}

@Composable
fun TasteScreen() {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    val countries = store.routeCountries.filter { TasteData.dishes[it.id] != null }

    Page(title = t("Smak landet", "Taste the country"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(
                t("Smak på lokal mat og drikke, og gi hver rett fra 1 til 5 stjerner. 2 ⭐ for hver rett dere har smakt!", "Taste local food and drinks, and give each dish 1 to 5 stars. 2 ⭐ for every dish you try!"),
                fontSize = 15.sp, color = Theme.muted,
            )
            countries.forEach { c ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${c.flag} ${c.name}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                    (TasteData.dishes[c.id] ?: emptyList()).forEach { d ->
                        val rating = store.progress.taste[d.id] ?: 0
                        Column(
                            Modifier.fillMaxWidth()
                                .signCard(fill = if (rating > 0) Theme.sign.copy(alpha = 0.18f) else Theme.surface)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(d.emoji, fontSize = 34.sp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(d.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                                    Text(d.note, fontSize = 12.sp, color = Theme.muted)
                                }
                                if (rating > 0) Icon(Icons.Filled.CheckCircle, null, tint = Theme.good)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (n in 1..5) {
                                    Box(
                                        Modifier.weight(1f).heightIn(min = 40.dp).clickable {
                                            store.rateDish(d.id, n)
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (n <= rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                                            contentDescription = t("$n stjerner", "$n stars"),
                                            tint = if (n <= rating) Theme.sign else Theme.muted,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (countries.isEmpty()) {
                Text(t("Ingen matretter for landene på denne turen ennå.", "No dishes for the countries on this trip yet."), fontSize = 15.sp, color = Theme.muted)
            }
        }
    }
}
