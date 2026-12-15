package no.reisemester.app.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Euro
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.clickableNoRipple
import no.reisemester.app.core.Country
import no.reisemester.app.core.Geo
import no.reisemester.app.core.LocationFetcher
import no.reisemester.app.core.Speaker
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import kotlin.math.max
import kotlin.random.Random

@Composable
fun CountriesScreen() {
    val store = LocalStore.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val fetcher = remember { LocationFetcher(context) }
    var selected by remember { mutableStateOf<Country?>(null) }
    var message by remember { mutableStateOf("") }

    fun handle(s: LocationFetcher.State) {
        when (s) {
            is LocationFetcher.State.Got -> {
                val c = Geo.detectCountry(s.lat, s.lon, store.routeCountries)
                if (c != null) {
                    val first = c.id !in store.progress.countries
                    store.checkIn(c.id)
                    store.unlockAchievement("gps-${c.id}")
                    message = if (first) t("Velkommen til ${c.name}! ${c.flag} Du er sjekket inn.", "Welcome to ${c.name}! ${c.flag} You're checked in.")
                    else t("Du er i ${c.name} ${c.flag} – allerede sjekket inn.", "You're in ${c.name} ${c.flag} – already checked in.")
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                } else {
                    message = t("Du er utenfor ruta vår akkurat nå. Prøv igjen når dere har krysset en grense!", "You're outside our route right now. Try again once you've crossed a border!")
                }
            }
            LocationFetcher.State.Denied -> message = t("Posisjon er avslått. Slå på i Innstillinger, eller sjekk inn manuelt under.", "Location is turned off. Turn it on in Settings, or check in by hand below.")
            LocationFetcher.State.Failed -> message = t("Fant ikke posisjonen. Prøv igjen, eller sjekk inn manuelt.", "Couldn't find your position. Try again, or check in by hand.")
            else -> Unit
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) fetcher.request()
        else {
            fetcher.markDenied()
            handle(LocationFetcher.State.Denied) // also covers a repeated denial (state unchanged)
        }
    }
    // Swift: .onChange(of: fetcher.state). A new request always passes through Working, so each result is seen once.
    var lastHandled by remember { mutableStateOf<LocationFetcher.State>(fetcher.state) }
    LaunchedEffect(fetcher.state) {
        val s = fetcher.state
        if (s != lastHandled) { lastHandled = s; handle(s) }
    }

    val working = fetcher.state == LocationFetcher.State.Working
    Page(t("Grenseland", "Border countries"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SignButtonWithIcon(
                    Icons.Filled.LocationOn,
                    if (working) t("Finner posisjonen …", "Finding your position…") else t("📍 Jeg er her nå!", "📍 I'm here now!"),
                    enabled = !working,
                ) {
                    message = ""
                    if (fetcher.hasPermission()) fetcher.request()
                    else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (message.isNotEmpty()) {
                    Text(message, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, textAlign = TextAlign.Center)
                }
            }
            Text(
                t("Sjekk inn i hvert land dere kjører gjennom og få 3 ⭐ for hvert!", "Check in to every country you pass through and get 3 ⭐ for each!"),
                fontSize = 15.sp, color = Theme.muted, modifier = Modifier.fillMaxWidth(),
            )
            store.routeCountries.forEach { c ->
                val done = c.id in store.progress.countries
                Row(
                    Modifier.fillMaxWidth().signCard().clickableNoRipple { selected = c }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(c.flag, fontSize = 40.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(c.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(t("Hovedstad: ${c.capital}", "Capital: ${c.capital}"), fontSize = 15.sp, color = Theme.muted)
                    }
                    Icon(
                        if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                        tint = if (done) Theme.good else Theme.muted, modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
    selected?.let { c -> CountryDetailSheet(c, onDismiss = { selected = null }) }
}

private val countryScenes: Map<String, String> = mapOf(
    "no" to "🏔️⛴️🌲🦌", "dk" to "🚲🧜‍♀️🌭🧱", "de" to "🏰🚗🥨🎄", "be" to "🍟🍫🧇🎨", "lu" to "🏰🌉🚈💶",
    "fr" to "🗼🥐🧀🚴", "ch" to "🏔️🍫🐄🧀", "li" to "🏰👑🏔️🎿", "it" to "🍕🍦🏛️🌅",
)

@Composable
fun CountryDetailSheet(country: Country, onDismiss: () -> Unit) {
    val store = LocalStore.current
    val haptics = LocalHapticFeedback.current
    val done = country.id in store.progress.countries
    var factIndex by remember(country.id) { mutableIntStateOf(Random.nextInt(max(country.facts.size, 1))) }

    Sheet(title = "", onDismiss = onDismiss, confirmLabel = t("Lukk", "Close")) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(country.flag, fontSize = 90.sp)
            countryScenes[country.id]?.let { Text(it, fontSize = 34.sp) }
            Text(country.name, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink, textAlign = TextAlign.Center)
            Column(Modifier.fillMaxWidth().signCard()) {
                InfoRow(t("Hovedstad", "Capital"), country.capital, Icons.Filled.AccountBalance)
                InfoRow(t("Språk", "Language"), country.language, Icons.Filled.Translate)
                InfoRow(t("Valuta", "Currency"), country.currency, Icons.Filled.Euro)
                InfoRow(t("Spis", "Eat"), country.eat, Icons.Filled.Restaurant)
                InfoRow(t("Skilt", "Number plate"), country.plate, Icons.Filled.DirectionsCar)
            }
            Column(
                Modifier.fillMaxWidth().signCard().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(country.hello, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Theme.alpine, textAlign = TextAlign.Center)
                Text(country.helloTip, fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center)
            }
            SignButtonWithIcon(Icons.AutoMirrored.Filled.VolumeUp, t("Hør hilsenen", "Hear the greeting"), tint = Theme.sign, foreground = Theme.alpineDeep) {
                Speaker.greet(country)
            }
            Column(
                Modifier.fillMaxWidth().signCard().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(t("Her ligger ${country.name} i Europa", "This is where ${country.name} is in Europe"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                CountryMapView(country.id, store.activeTrip.countryIds, Modifier.fillMaxWidth().height(220.dp))
                Text(t("Landets form", "The country's shape"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                SilhouetteView(country.id, Modifier.fillMaxWidth().height(120.dp))
            }
            Column(
                Modifier.fillMaxWidth().signCard().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(t("Visste du at …", "Did you know…"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                AnimatedContent(factIndex, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "fact") { idx ->
                    Text(
                        country.facts.getOrNull(idx % max(country.facts.size, 1)) ?: "",
                        fontSize = 17.sp, color = Theme.ink, modifier = Modifier.fillMaxWidth(),
                    )
                }
                SignButton(t("Nytt fakta", "New fact"), tint = Theme.sign, foreground = Theme.alpineDeep) { factIndex += 1 }
            }
            SignButton(
                if (done) t("Du har sjekket inn ✓", "You're checked in ✓") else t("Sjekk inn her (+3 ⭐)", "Check in here (+3 ⭐)"),
                tint = if (done) Theme.good else Theme.alpineDeep,
                enabled = !done,
            ) {
                store.checkIn(country.id)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
}

@Composable
private fun InfoRow(k: String, v: String, icon: ImageVector) {
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Theme.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(k, fontSize = 15.sp, color = Theme.muted)
        Spacer(Modifier.width(12.dp))
        Text(v, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
