package no.reisemester.app.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.reisemester.app.clickableNoRipple
import no.reisemester.app.core.AppData
import no.reisemester.app.core.LocationFetcher
import no.reisemester.app.core.haversineKm
import no.reisemester.app.core.t
import no.reisemester.app.ui.MemberAvatarInline
import no.reisemester.app.ui.LocalNav
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.MascotView
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun HomeScreen() {
    val store = LocalStore.current
    val nav = LocalNav.current
    val context = LocalContext.current
    BadgeSeenStore.init(context)
    var showTrips by remember { mutableStateOf(false) }
    var showWho by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var showPause by remember { mutableStateOf(false) }
    val fetcher = remember { LocationFetcher(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) fetcher.request() else fetcher.markDenied()
    }

    Page("Reisemester", actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Hero(onWho = { showWho = true }, onTrips = { showTrips = true })
            RouteMeter()
            NextUpCard()

            val badges = store.badges
            val tiles = listOf<@Composable (Modifier) -> Unit>(
                { m -> Tile(m, Icons.Filled.SportsEsports, t("Spill", "Games"), t("10 spill", "10 games"), Theme.coral) { nav.push { GamesScreen() } } },
                { m -> Tile(m, Icons.Filled.EmojiEvents, t("Poengtavle", "Leaderboard"), t("Dagens vinner", "Today's winner"), Theme.grape) { nav.push { LeaderboardScreen() } } },
                { m -> Tile(m, Icons.Filled.Public, t("Land", "Countries"), "${store.progress.countries.size} ${t("av", "of")} ${store.routeCountries.size}", Theme.mint) { nav.push { CountriesScreen() } } },
                { m ->
                    Tile(
                        m, Icons.Filled.MilitaryTech, t("Merker", "Badges"), "${badges.count { it.done }} ${t("av", "of")} ${badges.size}",
                        Theme.sign, dark = true, badge = store.hasNewBadges,
                    ) { nav.push { BadgesScreen() } }
                },
                { m -> Tile(m, Icons.Filled.Flag, t("Oppdrag", "Missions"), "${store.progress.missions.size} ${t("av", "of")} ${AppData.missions.size}", Theme.sky) { nav.push { MissionsScreen() } } },
                { m ->
                    if (store.activeTrip.displayMode.isCar) {
                        Tile(m, Icons.Filled.DirectionsCar, t("Skiltjakt", "Sign hunt"), "${store.progress.plates.size} ${t("av", "of")} ${AppData.plates.size}", Theme.alpineDeep) { nav.push { PlatesScreen() } }
                    } else {
                        Tile(m, Icons.Filled.PhotoCamera, t("Finn-lista", "Spot list"), t("Fotojakt på turen", "Photo hunt on the trip"), Theme.alpineDeep) { nav.push { PhotoHuntScreen() } }
                    }
                },
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tiles.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
            Tile(
                Modifier.fillMaxWidth(), Icons.Filled.PhotoCamera, t("Fotojakt", "Photo hunt"),
                "${store.progress.photos.size} " + t("bilder", "photos"), Theme.grape,
            ) { nav.push { PhotoHuntScreen() } }

            Row(
                Modifier.fillMaxWidth().signCard().clickableNoRipple { showPause = true }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconSquare(Icons.Filled.Park, Theme.mint, Color.White)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(t("Vi tar pause", "Time for a break"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    Text(t("Utendørsutfordringer for stoppene", "Outdoor challenges for your stops"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
                }
                Text("${store.progress.pauses.size} " + t("gjort", "done"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Theme.muted)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.muted, modifier = Modifier.size(20.dp))
            }
            Row(
                Modifier.fillMaxWidth().signCard().clickableNoRipple { nav.push { JournalScreen() } }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconSquare(Icons.AutoMirrored.Filled.MenuBook, Theme.coral.copy(alpha = 0.9f), Color.White)
                Text(t("Reisedagbok", "Travel diary"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, modifier = Modifier.weight(1f))
                Text("${store.progress.journal.size} " + t("sider", "pages"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.muted)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.muted, modifier = Modifier.size(20.dp))
            }
            Visited()
            DistanceCard(fetcher) {
                if (fetcher.hasPermission()) fetcher.request()
                else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            TextButton(onClick = { confirmReset = true }, modifier = Modifier.padding(top = 6.dp)) {
                Text(t("Nullstill denne turen", "Reset this trip"), fontSize = 13.sp, color = Theme.bad)
            }
        }
    }

    if (showTrips) TripPickerSheet(onDismiss = { showTrips = false })
    if (showWho) WhoPlaysSheet(onDismiss = { showWho = false })
    if (showPause) PauseSheet(onDismiss = { showPause = false })
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = {
                Text(
                    t("Nullstille stjerner og spillframgang", "Reset stars and game progress") + " ${store.activeTrip.name}? " +
                        t("Reisedagboka og poengtavla beholdes.", "Your diary and leaderboard are kept."),
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; store.resetTrip() }) {
                    Text(t("Nullstill", "Reset"), color = Theme.bad, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(t("Avbryt", "Cancel"), color = Theme.alpine) }
            },
        )
    }
}

// MARK: Hero

@Composable
private fun mascotLine(): String {
    val store = LocalStore.current
    val n = store.activeName
    val stars = store.stars
    if (stars == 0) return t("Hei", "Hi") + " $n! " + t("Jeg er Rasmus Rev. Skal vi samle den første stjernen sammen?", "I'm Rasmus the Fox. Shall we earn our first star together?")
    if (store.progress.countries.size == store.routeCountries.size && store.routeCountries.isNotEmpty()) return "Wow, $n! " + t("Dere har vært i alle landene! 🌍", "You've visited every country! 🌍")
    if (stars >= store.goalStars) return t("Dere er framme! Du er en ekte Reisemester", "You've arrived! You're a true Travel Master") + ", $n! 🏆"
    val lines = listOf(
        t("Kjempebra", "Great going") + ", $n! " + t("Vi har", "We have") + " $stars " + t("stjerner nå ⭐", "stars now ⭐"),
        t("Hva skal vi finne på nå", "What shall we do next") + ", $n?",
        t("Lurer på hva som venter i neste land? 🤔", "Wonder what's waiting in the next country? 🤔"),
    )
    // Swift's % keeps the sign; stars can't be negative here, but floorMod keeps the index valid regardless.
    return lines[Math.floorMod(stars, 3)]
}

@Composable
private fun Hero(onWho: () -> Unit, onTrips: () -> Unit) {
    val store = LocalStore.current
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Theme.alpineDeep, Color(0.2f, 0.5f, 0.85f))), shape)
            .border(2.dp, Theme.outline, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MascotView(size = 70.dp)
            Text(
                mascotLine(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.fixedInk,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(12.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickableNoRipple(onWho)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MemberAvatarInline(store.activeMember, size = 28.dp, emojiSize = 22.sp, fallbackEmoji = "🦊")
                Text(t("Hei", "Hi") + ", ${store.activeName}!", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Filled.UnfoldMore, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clickableNoRipple(onTrips).weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "${store.activeTrip.emoji} ${store.activeTrip.name}", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
    }
}

// MARK: Progress

@Composable
private fun RouteMeter() {
    val store = LocalStore.current
    val stars = store.stars
    val pct = min(1.0, stars.toDouble() / max(store.goalStars, 1).toDouble())
    val animPct by animateFloatAsState(pct.toFloat(), spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow), label = "meter")
    Column(
        Modifier.fillMaxWidth().signCard().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$stars", fontSize = 60.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.Star, null, tint = Theme.sign, modifier = Modifier.size(30.dp))
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(t("Nivå", "Level") + " ${store.level.number}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Theme.muted)
                Text(store.level.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(36.dp)) {
            val w = maxWidth
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(18.dp).clip(CircleShape).background(Theme.canvas))
            Box(
                Modifier.align(Alignment.BottomStart).width(maxDp(18.dp, w * animPct)).height(18.dp).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Theme.sign, Theme.coral))),
            )
            val x: Dp = (w * animPct - 30.dp).coerceIn(0.dp, maxDp(0.dp, w - 30.dp))
            Text(
                store.activeTrip.displayMode.emoji, fontSize = 22.sp,
                modifier = Modifier.align(Alignment.TopStart).offset(x = x, y = (-6).dp),
            )
        }
        Row {
            Text("🏁 ${store.activeTrip.from.name}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
            Spacer(Modifier.weight(1f))
            Text("${store.activeTrip.to.name} 🏖️", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
        }
        Text(
            if (pct < 1) "${(pct * 100).toInt()} % " + t("framme – samle stjerner så kommer dere nærmere!", "there – earn stars to get closer!")
            else "🎉 " + t("Framme ved", "Arrived at") + " ${store.activeTrip.to.name}!",
            fontSize = 15.sp, color = Theme.ink,
        )
    }
}

private fun maxDp(a: Dp, b: Dp): Dp = if (a >= b) a else b

// MARK: Next up

private class HomeNextUp(val emoji: String, val title: String, val sub: String, val dest: @Composable () -> Unit)

@Composable
private fun NextUpCard() {
    val store = LocalStore.current
    val nav = LocalNav.current
    val p = store.progress
    val n = when {
        p.countries.isEmpty() -> HomeNextUp("📍", t("Sjekk inn i første land", "Check in to your first country"), t("Trykk når dere krysser grensa! +3 ⭐", "Tap when you cross the border! +3 ⭐")) { CountriesScreen() }
        p.bingo.isEmpty() -> HomeNextUp("🎯", t("Start reisebingo", "Start travel bingo"), t("Finn ting ute av vinduet", "Spot things out of the window")) { BingoListScreen() }
        store.quizAnswered == 0 -> HomeNextUp("❓", t("Ta en quiz", "Take a quiz"), t("2 ⭐ for hvert riktige svar", "2 ⭐ for every correct answer")) { QuizListScreen() }
        p.missions.isEmpty() -> HomeNextUp("🏁", t("Prøv et oppdrag", "Try a mission"), t("5 ⭐ for hvert", "5 ⭐ each")) { MissionsScreen() }
        else -> HomeNextUp("🎮", t("Spill noe sammen", "Play something together"), t("Hvem vinner i dag?", "Who wins today?")) { GamesScreen() }
    }
    val shape = RoundedCornerShape(Theme.radius)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Theme.sign, shape).border(2.dp, Theme.fixedInk, shape)
            .clickableNoRipple { nav.push(n.dest) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(n.emoji, fontSize = 44.sp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(t("NESTE TING Å GJØRE", "NEXT THING TO DO"), fontSize = 11.sp, fontWeight = FontWeight.Black, color = Theme.fixedInk, modifier = Modifier.alpha(0.7f))
            Text(n.title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Theme.fixedInk)
            Text(n.sub, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Theme.fixedInk)
        }
        Box(Modifier.size(32.dp).clip(CircleShape).background(Theme.fixedInk), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Theme.sign, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun IconSquare(icon: ImageVector, bg: Color, fg: Color) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Tile(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    sub: String,
    color: Color,
    dark: Boolean = false,
    badge: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier.signCard().clickableNoRipple(onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box {
            Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(color), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (dark) Theme.fixedInk else Color.White, modifier = Modifier.size(26.dp))
            }
            if (badge) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp).size(14.dp)
                        .clip(CircleShape).background(Theme.bad).border(2.dp, Color.White, CircleShape),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            Text(sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
        }
    }
}

@Composable
private fun Visited() {
    val store = LocalStore.current
    Column(
        Modifier.fillMaxWidth().signCard().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "🌍 " + t("Vi har vært i", "We've visited") + " ${store.progress.countries.size} ${t("av", "of")} ${store.routeCountries.size} " + t("land", "countries"),
            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.ink,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            store.routeCountries.forEach { c ->
                Text(c.flag, fontSize = 34.sp, modifier = Modifier.alpha(if (c.id in store.progress.countries) 1f else 0.25f))
            }
        }
    }
}

@Composable
private fun DistanceCard(fetcher: LocationFetcher, onRequest: () -> Unit) {
    val store = LocalStore.current
    val working = fetcher.state == LocationFetcher.State.Working
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SignButtonWithIcon(
            Icons.Filled.NearMe,
            if (working) t("Finner posisjonen …", "Finding your position…") else t("Hvor langt igjen?", "How far to go?"),
            tint = Theme.sign, foreground = Theme.fixedInk, enabled = !working, onClick = onRequest,
        )
        when (val s = fetcher.state) {
            is LocationFetcher.State.Got -> {
                val dest = store.activeTrip.to
                val km = haversineKm(s.lat, s.lon, dest.lat, dest.lon).roundToInt()
                val text = if (km < 5) "🎉 " + t("Dere er framme ved", "You've arrived at") + " ${dest.name}!"
                else "${t("Ca.", "About")} $km km ${t("luftlinje til", "as the crow flies to")} ${dest.name}"
                Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
            }
            LocationFetcher.State.Denied ->
                Text(t("Posisjon er avslått i Innstillinger.", "Location is turned off in Settings."), fontSize = 13.sp, color = Theme.muted)
            LocationFetcher.State.Failed ->
                Text(t("Fant ikke posisjonen. Prøv igjen.", "Couldn't find your position. Try again."), fontSize = 13.sp, color = Theme.muted)
            else -> Unit
        }
    }
}

/** SignButton with a leading icon (SwiftUI `Label` inside SignButtonStyle). Shared by the screens in this package. */
@Composable
internal fun SignButtonWithIcon(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = Theme.alpineDeep,
    foreground: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(Theme.radius)
    val fg = if (enabled) foreground else foreground.copy(alpha = 0.6f)
    Row(
        modifier
            .fillMaxWidth()
            .scale(if (pressed) 0.97f else 1f)
            .clip(shape)
            .background(if (enabled) tint else tint.copy(alpha = 0.5f), shape)
            .border(2.dp, Theme.outline, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}
