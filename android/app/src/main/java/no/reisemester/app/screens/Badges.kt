package no.reisemester.app.screens

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import no.reisemester.app.clickableNoRipple
import no.reisemester.app.core.AppData
import no.reisemester.app.core.Bingo
import no.reisemester.app.core.Country
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.Lang
import no.reisemester.app.core.appJson
import no.reisemester.app.core.haversineKm
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class Medal(val raw: String) {
    BRONZE("bronze"), SILVER("silver"), GOLD("gold");
    val emoji: String get() = when (this) { BRONZE -> "🥉"; SILVER -> "🥈"; GOLD -> "🥇" }
}

data class BadgeProgress(val cur: Int, val max: Int)

data class BadgeDef(
    val emoji: String,
    /** Stable Norwegian name, used for id and the stored "seen" keys. Never translate. */
    val name: String,
    /** Name shown to the player, in the chosen language. */
    val title: String,
    val done: Boolean,
    val hint: String,
    val progress: BadgeProgress? = null,
    val tier: Medal? = null,
) {
    val id: String get() = name
    /** Tier-aware, so bronze to silver counts as new. */
    val key: String get() = tier?.let { "$name:${it.raw}" } ?: name
}

private fun goldHint(value: Int, unit: String) = t("Gull! $value $unit 🏆", "Gold! $value $unit 🏆")

private val gameAchievements = listOf(
    "reaksjon", "skiltmatte", "anagram", "avstand", "reiserute", "ordsok", "hovedstad", "husk-lett", "husk-vanskelig",
)

val GameStore.bingoLines: Int
    get() = cards.sumOf { c ->
        val s = Bingo.score(c.id, marked(c.id))
        s.rows + s.cols + s.diagonals
    }

val GameStore.badges: List<BadgeDef>
    get() {
        fun tiered(emoji: String, name: String, title: String, value: Int, t: Triple<Int, Int, Int>, unit: String): BadgeDef {
            val tier = when {
                value >= t.third -> Medal.GOLD
                value >= t.second -> Medal.SILVER
                value >= t.first -> Medal.BRONZE
                else -> null
            }
            val next = when {
                value < t.first -> t.first
                value < t.second -> t.second
                value < t.third -> t.third
                else -> null
            }
            return BadgeDef(
                emoji, name, title, done = value >= t.first,
                hint = next?.let { "$value/$it $unit" } ?: goldHint(value, unit),
                progress = BadgeProgress(min(value, t.third), t.third), tier = tier,
            )
        }
        fun goal(emoji: String, name: String, title: String, cur: Int, total: Int, hint: String): BadgeDef {
            val done = total > 0 && cur >= total
            return BadgeDef(emoji, name, title, done, if (done) t("Klart! ✓", "Done! ✓") else "$cur/$total · $hint", BadgeProgress(cur, max(total, 1)))
        }
        val p = progress
        val lines = bingoLines
        val cardList = cards
        val cardsDone = cardList.count { (p.bingo[it.id]?.size ?: 0) == it.items.size }
        val codes = routeCountries.map { it.plate }.toSet()
        val routePlates = AppData.plates.filter { it.code in codes }
        val gotPlates = routePlates.count { it.code in p.plates }
        val games = gameAchievements.count { it in p.achievements }
        val st = stars
        return listOf(
            BadgeDef("🌟", "God start", t("God start", "Good start"), st >= 1, t("Få din første stjerne", "Get your first star")),
            BadgeDef("🧭", "På vei", t("På vei", "On the way"), p.countries.isNotEmpty(), t("Besøk ditt første land", "Visit your first country")),
            BadgeDef("✨", "Første linje", t("Første linje", "First line"), lines >= 1, t("Fullfør én bingolinje", "Complete one bingo line")),
            tiered("❓", "Quizmester", t("Quizmester", "Quiz master"), quizCorrect, Triple(10, 25, 50), t("riktige", "correct")),
            tiered("🚩", "Flaggekspert", t("Flaggekspert", "Flag expert"), p.flags.size, Triple(5, 12, 20), t("flagg", "flags")),
            tiered("📐", "Linjejeger", t("Linjejeger", "Line hunter"), lines, Triple(3, 10, 25), t("linjer", "lines")),
            tiered("📔", "Dagbokskribent", t("Dagbokskribent", "Diary writer"), p.journal.size, Triple(1, 3, 7), t("sider", "pages")),
            tiered("🎮", "Spillmester", t("Spillmester", "Game master"), games, Triple(3, 6, 9), t("spill", "games")),
            goal("🌍", "Grensekrysser", t("Grensekrysser", "Border crosser"), p.countries.size, routeCountries.size, t("Besøk alle land", "Visit every country")),
            goal("🧩", "Bingomester", t("Bingomester", "Bingo master"), cardsDone, cardList.size, t("Fullfør alle bingokort", "Complete all bingo cards")),
            goal("🚗", "Skiltsamler", t("Skiltsamler", "Plate collector"), gotPlates, routePlates.size, t("Samle rute-skilt", "Collect the route's plates")),
            goal("🏖️", "Framme!", t("Framme!", "We're there!"), min(st, goalStars), goalStars, t("Kjør helt fram", "Go all the way")),
        )
    }

/**
 * Which badges the player has already seen, per trip ("badgesSeen.<tripId>"),
 * kept in the app's SharedPreferences file like UserDefaults on iPhone.
 * Call [init] (done by HomeScreen/BadgesScreen via LocalContext) before reading.
 * The [version] counter is Compose state, so `hasNewBadges` recomposes after [add].
 */
object BadgeSeenStore {
    private var prefs: SharedPreferences? = null
    private var version by mutableIntStateOf(0)
    private val ser = ListSerializer(String.serializer())

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences("reisemester", Context.MODE_PRIVATE)
    }

    val isReady: Boolean get() = prefs != null

    fun get(key: String): Set<String> {
        @Suppress("UNUSED_VARIABLE") val v = version // register a state read
        val raw = prefs?.getString(key, null) ?: return emptySet()
        return runCatching { appJson.decodeFromString(ser, raw).toSet() }.getOrDefault(emptySet())
    }

    fun add(key: String, keys: Collection<String>) {
        val p = prefs ?: return
        val merged = get(key) + keys
        p.edit().putString(key, appJson.encodeToString(ser, merged.toList())).apply()
        version += 1
    }
}

private val GameStore.seenKey: String get() = "badgesSeen.$activeTripId"
val GameStore.seenBadges: Set<String> get() = BadgeSeenStore.get(seenKey)
fun GameStore.markBadgesSeen(keys: List<String>) = BadgeSeenStore.add(seenKey, keys)
/** False until BadgeSeenStore is initialised, so a red dot is never shown by mistake. */
val GameStore.hasNewBadges: Boolean
    get() {
        if (!BadgeSeenStore.isReady) return false
        val seen = seenBadges
        return badges.filter { it.done }.any { it.key !in seen }
    }

@Composable
fun BadgesScreen() {
    val store = LocalStore.current
    val context = LocalContext.current
    BadgeSeenStore.init(context)
    var fresh by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDiploma by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        val keys = store.badges.filter { it.done }.map { it.key }
        fresh = keys.toSet() - store.seenBadges
        store.markBadgesSeen(keys)
        if (fresh.isNotEmpty()) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val badges = store.badges
    val earned = badges.filter { it.done }
    Page(t("Merker", "Badges"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().signCard().clickableNoRipple { showDiploma = true }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Theme.sign),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.School, null, tint = Theme.alpineDeep, modifier = Modifier.size(26.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(t("Reisediplom", "Travel diploma"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                    Text(t("Se og del diplomet ditt", "See and share your diploma"), fontSize = 15.sp, color = Theme.muted)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.muted, modifier = Modifier.size(20.dp))
            }

            Text(
                t("🏅 ${earned.size} av ${badges.size} merker", "🏅 ${earned.size} of ${badges.size} badges"),
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink, modifier = Modifier.fillMaxWidth(),
            )

            badges.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { b -> BadgeTile(b, isNew = b.key in fresh, modifier = Modifier.weight(1f).fillMaxHeight()) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (showDiploma) DiplomaSheet(onDismiss = { showDiploma = false })
}

private val grayscaleFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun BadgeTile(b: BadgeDef, isNew: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight()
                .signCard(fill = if (b.done) Theme.sign.copy(alpha = 0.25f) else Theme.surface)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box {
                Text(
                    b.emoji, fontSize = 42.sp,
                    modifier = Modifier.drawWithContent {
                        if (b.done) drawContent()
                        else {
                            // Grayscale + 35 % opacity, like .grayscale(1).opacity(0.35).
                            val paint = androidx.compose.ui.graphics.Paint().apply {
                                colorFilter = grayscaleFilter
                                alpha = 0.35f
                            }
                            drawContext.canvas.saveLayer(
                                androidx.compose.ui.geometry.Rect(Offset.Zero, size), paint,
                            )
                            drawContent()
                            drawContext.canvas.restore()
                        }
                    },
                )
                b.tier?.let {
                    Text(it.emoji, fontSize = 20.sp, modifier = Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 6.dp))
                }
            }
            Text(b.title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink, textAlign = TextAlign.Center)
            b.progress?.let { pr ->
                if (pr.cur < pr.max) {
                    LinearProgressIndicator(
                        progress = { pr.cur.toFloat() / pr.max.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = Theme.sign, trackColor = Theme.muted.copy(alpha = 0.25f),
                    )
                }
            }
            Text(b.hint, fontSize = 12.sp, color = Theme.muted, textAlign = TextAlign.Center)
        }
        if (isNew) {
            Text(
                t("Nytt!", "New!"), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp)
                    .clip(CircleShape).background(Theme.bad, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

// MARK: - Diploma

data class DiplomaData(
    val name: String,
    val rankEmoji: String,
    val rankTitle: String,
    val from: String,
    val to: String,
    val stats: List<Pair<String, String>>,
    val stamps: List<Country>,
    val medals: List<String>,
    val date: String,
)

val GameStore.diploma: DiplomaData
    get() {
        val ranks = listOf(
            Triple(1.0, t("Storreisende", "Globetrotter"), "👑"), Triple(0.75, t("Reisemester", "Travel Master"), "🚗"),
            Triple(0.5, t("Eventyrer", "Adventurer"), "🗺️"), Triple(0.25, t("Oppdager", "Explorer"), "🧭"),
            Triple(0.0, t("Reisenybegynner", "Beginner traveller"), "🌱"),
        )
        // Labels are looked up before the local `t` (the trip) below shadows the t() helper.
        val en = Lang.isEnglish
        val defaultName = t("Reisende", "Traveller")
        val statLabels = listOf(
            t("land besøkt", "countries visited"), t("stjerner", "stars"), t("bingolinjer", "bingo lines"),
            t("dagboksider", "diary pages"), t("km luftlinje", "km as the crow flies"),
        )
        val st = stars
        val ratio = if (goalStars > 0) st.toDouble() / goalStars.toDouble() else 0.0
        val rank = ranks.firstOrNull { ratio >= it.first } ?: ranks.last()
        val visited = routeCountries.filter { it.id in progress.countries }
        val t = activeTrip
        // Swift's .rounded() rounds half away from zero; distances are never negative, so roundToLong matches.
        val km = haversineKm(t.from.lat, t.from.lon, t.to.lat, t.to.lon).roundToLong()
        val loc = Lang.locale
        return DiplomaData(
            name = playerName.ifEmpty { defaultName }, rankEmoji = rank.third, rankTitle = rank.second,
            from = t.from.name, to = t.to.name,
            stats = listOf(
                "${visited.size}" to statLabels[0], "$st" to statLabels[1], "$bingoLines" to statLabels[2],
                "${progress.journal.size}" to statLabels[3], NumberFormat.getIntegerInstance(loc).format(km) to statLabels[4],
            ),
            stamps = visited,
            medals = badges.filter { it.done }.map { it.emoji + (it.tier?.emoji ?: "") },
            date = LocalDate.now().format(DateTimeFormatter.ofPattern(if (en) "d MMMM yyyy" else "d. MMMM yyyy", loc)),
        )
    }

private val DipNavy = Color(0.12f, 0.31f, 0.47f)
private val DipInk = Color(0.114f, 0.169f, 0.227f)
private val DipGold = Color(0.95f, 0.72f, 0.02f)
private val DipPaper = Color(0.957f, 0.922f, 0.851f)

/** One-line text that shrinks down to [minScale] of [fontSize] instead of overflowing (minimumScaleFactor). */
@Composable
private fun ShrinkText(
    text: String,
    fontSize: TextUnit,
    minScale: Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    var ready by remember(text) { mutableStateOf(false) }
    Text(
        text, style = style, fontSize = fontSize * scale, maxLines = 1, softWrap = false,
        overflow = TextOverflow.Clip, textAlign = textAlign,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && scale > minScale) scale = max(minScale, scale * 0.9f) else ready = true
        },
        modifier = modifier.drawWithContent { if (ready) drawContent() },
    )
}

@Composable
fun DiplomaCard(d: DiplomaData, modifier: Modifier = Modifier) {
    val outer = RoundedCornerShape(22.dp)
    Box(modifier.clip(outer).background(DipPaper)) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("🎓", fontSize = 46.sp)
            Text(t("Reisediplom", "Travel diploma"), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif, color = DipNavy)
            Text("${d.rankEmoji} ${d.rankTitle}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = DipInk)
            ShrinkText(d.name, 36.sp, 0.5f, TextStyle(fontWeight = FontWeight.ExtraBold, color = DipInk))
            Text(
                t("har vært på reise fra 🏁 ${d.from} til 🏖️ ${d.to}!", "has been on a journey from 🏁 ${d.from} to 🏖️ ${d.to}!"),
                fontSize = 15.sp, color = DipInk, textAlign = TextAlign.Center,
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DipGold.copy(alpha = 0.25f))
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                d.stats.forEach { (value, label) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ShrinkText(value, 17.sp, 0.6f, TextStyle(fontWeight = FontWeight.ExtraBold, color = DipNavy))
                        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = DipInk.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                    }
                }
            }
            if (d.stamps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    d.stamps.chunked(4).forEachIndexed { rowIdx, row ->
                        val s = rowIdx * 4
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { i, c ->
                                Column(
                                    Modifier
                                        .rotate(((s + i) % 3 - 1) * 4f)
                                        .width(70.dp)
                                        .drawBehind {
                                            val w = 2.dp.toPx()
                                            drawRoundRect(
                                                DipNavy.copy(alpha = 0.7f),
                                                topLeft = Offset(w / 2, w / 2),
                                                size = Size(size.width - w, size.height - w),
                                                cornerRadius = CornerRadius(6.dp.toPx()),
                                                style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 2.dp.toPx()))),
                                            )
                                        }
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(c.flag, fontSize = 22.sp)
                                    ShrinkText(c.name, 9.sp, 0.6f, TextStyle(fontWeight = FontWeight.Bold, color = DipNavy))
                                }
                            }
                        }
                    }
                }
            }
            if (d.medals.isNotEmpty()) {
                Text(d.medals.joinToString(" "), fontSize = 20.sp, textAlign = TextAlign.Center)
            }
            Text(d.date, fontSize = 12.sp, color = DipInk.copy(alpha = 0.7f))
        }
        // Gold inner frame, then navy outer frame on top (like the two overlays in Swift).
        Box(Modifier.matchParentSize().padding(4.dp).border(6.dp, DipGold, RoundedCornerShape(18.dp)))
        Box(Modifier.matchParentSize().border(3.dp, DipNavy, outer))
    }
}

@Composable
fun DiplomaSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    val context = LocalContext.current
    val data = store.diploma
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }

    Sheet(title = t("Diplom", "Diploma"), onDismiss = onDismiss, confirmLabel = t("Lukk", "Close")) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DiplomaCard(
                data,
                Modifier.widthIn(max = 400.dp).fillMaxWidth().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme.radius)).background(Theme.alpineDeep)
                    .clickableNoRipple {
                        if (sharing) return@clickableNoRipple
                        sharing = true
                        scope.launch {
                            runCatching {
                                val bmp = layer.toImageBitmap().asAndroidBitmap()
                                val file = withContext(Dispatchers.IO) { saveDiplomaPng(context, bmp) }
                                shareDiploma(context, file, t("Reisediplom – ${data.name}", "Travel diploma – ${data.name}"))
                            }
                            sharing = false
                        }
                    }
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Share, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Del diplomet", "Share the diploma"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/** Writes the PNG into the cache folder the app's FileProvider already exposes (res/xml/file_paths.xml). */
private fun saveDiplomaPng(context: Context, bmp: Bitmap): File {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "reisediplom.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return file
}

private fun shareDiploma(context: Context, file: File, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
