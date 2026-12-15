package no.reisemester.app.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import no.reisemester.app.core.AppData
import no.reisemester.app.core.Lang
import no.reisemester.app.core.t
import kotlin.math.max
import kotlin.math.min

class ParsedRegion(val id: String, val path: Path, val bbox: Rect) {
    val center: Offset get() = bbox.center
    val area: Float get() = bbox.width * bbox.height
}

/** Offline Europe map: parses the bundled SVG outlines (only m/l/h/v/z commands) into Compose paths. */
object EuropeGeo {
    val regions: List<ParsedRegion> by lazy {
        AppData.regions.map { r ->
            val p = parse(r.path)
            ParsedRegion(r.id, p, p.getBounds())
        }
    }
    val byId: Map<String, ParsedRegion> by lazy { regions.associateBy { it.id } }

    /** Short map labels in the chosen language. */
    val names: Map<String, String> get() = if (Lang.isEnglish) namesEn else namesNo

    val namesNo: Map<String, String> = mapOf(
        "no" to "Norge", "se" to "Sverige", "fi" to "Finland", "dk" to "Danmark", "de" to "Tyskland",
        "nl" to "Nederl.", "be" to "Belgia", "lu" to "Lux.", "fr" to "Frankrike", "ch" to "Sveits",
        "li" to "Liecht.", "at" to "Østerrike", "it" to "Italia", "gb" to "Storbr.", "ie" to "Irland",
        "es" to "Spania", "pt" to "Portugal", "pl" to "Polen", "cz" to "Tsjekkia", "sk" to "Slovakia",
        "hu" to "Ungarn", "si" to "Slovenia", "hr" to "Kroatia", "ba" to "Bosnia", "rs" to "Serbia",
        "me" to "Monten.", "al" to "Albania", "mk" to "N-Maked.", "gr" to "Hellas", "ro" to "Romania",
        "bg" to "Bulgaria", "ee" to "Estland", "lv" to "Latvia", "lt" to "Litauen", "by" to "Hviteruss.",
        "ua" to "Ukraina", "md" to "Moldova", "is" to "Island", "ma" to "Marokko", "dz" to "Algerie", "tn" to "Tunisia",
    )

    val namesEn: Map<String, String> = mapOf(
        "no" to "Norway", "se" to "Sweden", "fi" to "Finland", "dk" to "Denmark", "de" to "Germany",
        "nl" to "Neth.", "be" to "Belgium", "lu" to "Lux.", "fr" to "France", "ch" to "Switz.",
        "li" to "Liecht.", "at" to "Austria", "it" to "Italy", "gb" to "UK", "ie" to "Ireland",
        "es" to "Spain", "pt" to "Portugal", "pl" to "Poland", "cz" to "Czechia", "sk" to "Slovakia",
        "hu" to "Hungary", "si" to "Slovenia", "hr" to "Croatia", "ba" to "Bosnia", "rs" to "Serbia",
        "me" to "Monten.", "al" to "Albania", "mk" to "N. Maced.", "gr" to "Greece", "ro" to "Romania",
        "bg" to "Bulgaria", "ee" to "Estonia", "lv" to "Latvia", "lt" to "Lithuania", "by" to "Belarus",
        "ua" to "Ukraine", "md" to "Moldova", "is" to "Iceland", "ma" to "Morocco", "dz" to "Algeria", "tn" to "Tunisia",
    )

    /** Frames the given countries with neighbours around them. */
    fun crop(ids: List<String>): Rect {
        val boxes = ids.mapNotNull { byId[it]?.bbox }
        var r = boxes.firstOrNull() ?: Rect(450f, 160f, 450f + 124f, 160f + 207f)
        for (b in boxes.drop(1)) {
            r = Rect(min(r.left, b.left), min(r.top, b.top), max(r.right, b.right), max(r.bottom, b.bottom))
        }
        val padX = max(r.width * 0.12f, 6f)
        val padY = max(r.height * 0.08f, 6f)
        return Rect(r.left - padX, r.top - padY, r.right + padX, r.bottom + padY)
    }

    private fun isLetter(c: Char) = c in 'A'..'Z' || c in 'a'..'z'
    private fun isDigit(c: Char) = c in '0'..'9'

    /** Same tokenizer and command handling as EuropeMap.swift. */
    fun parse(d: String): Path {
        val tokens = ArrayList<String>()
        var i = 0
        while (i < d.length) {
            val c = d[i]
            if (isLetter(c)) {
                tokens.add(c.toString()); i += 1
            } else if (isDigit(c) || c == '-' || c == '.') {
                val s = StringBuilder().append(c); i += 1
                var seenDot = c == '.'
                while (i < d.length) {
                    val n = d[i]
                    if (isDigit(n)) { s.append(n); i += 1 }
                    else if (n == '.' && !seenDot) { seenDot = true; s.append(n); i += 1 }
                    else if ((n == 'e' || n == 'E') && i + 1 < d.length &&
                        (isDigit(d[i + 1]) || (d[i + 1] == '-' && i + 2 < d.length && isDigit(d[i + 2])))
                    ) {
                        s.append(n); i += 1
                        s.append(d[i]); i += 1
                    } else break
                }
                tokens.add(s.toString())
            } else i += 1
        }
        val path = Path()
        var x = 0.0; var y = 0.0; var sx = 0.0; var sy = 0.0
        var cmd = "m"
        var k = 0
        fun num(): Double {
            val v = if (k < tokens.size) tokens[k].toDoubleOrNull() ?: 0.0 else 0.0
            k += 1
            return v
        }
        fun isCmd(t: String) = t.isNotEmpty() && isLetter(t[0])
        while (k < tokens.size) {
            if (isCmd(tokens[k])) { cmd = tokens[k]; k += 1 }
            val rel = cmd == cmd.lowercase()
            when (cmd.uppercase()) {
                "M" -> {
                    val nx = num(); val ny = num()
                    x = if (rel) x + nx else nx; y = if (rel) y + ny else ny; sx = x; sy = y
                    path.moveTo(x.toFloat(), y.toFloat()); cmd = if (rel) "l" else "L"
                }
                "L" -> {
                    val nx = num(); val ny = num()
                    x = if (rel) x + nx else nx; y = if (rel) y + ny else ny
                    path.lineTo(x.toFloat(), y.toFloat())
                }
                "H" -> { val nx = num(); x = if (rel) x + nx else nx; path.lineTo(x.toFloat(), y.toFloat()) }
                "V" -> { val ny = num(); y = if (rel) y + ny else ny; path.lineTo(x.toFloat(), y.toFloat()) }
                "Z" -> { path.close(); x = sx; y = sy }
                else -> k += 1
            }
        }
        return path
    }
}

private val SeaColor = Color(0.647f, 0.847f, 0.937f)
private val ActiveLand = Color(0.133f, 0.773f, 0.369f)
private val OtherLand = Color(0.906f, 0.863f, 0.753f)
private val ActiveLabel = Color(0.02f, 0.37f, 0.27f)
private val OtherLabel = Color(0.2f, 0.25f, 0.33f)
private val PinRed = Color(0.86f, 0.15f, 0.15f)
private val SilhouetteFill = Color(0.055f, 0.455f, 0.565f)

/** Europe locator map framed on the trip's countries; the given country is green and pinned. */
@Composable
fun CountryMapView(id: String, routeIds: List<String>, modifier: Modifier = Modifier) {
    val crop = EuropeGeo.crop(routeIds)
    val names = EuropeGeo.names
    val mapLabel = t("Kart over Europa der landet er markert", "Map of Europe with the country marked")
    val measurer = rememberTextMeasurer()
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .aspectRatio(crop.width / crop.height)
                .clip(RoundedCornerShape(14.dp))
                .semantics { contentDescription = mapLabel },
        ) {
            // s converts map units to pixels (Swift's s is in points; density is folded in where Swift used points).
            val s = size.width / crop.width
            drawRect(SeaColor, topLeft = Offset.Zero, size = size)
            val strokePx = max(0.5f * density, 0.4f * s)
            scale(s, s, pivot = Offset.Zero) {
                translate(-crop.left, -crop.top) {
                    for (r in EuropeGeo.regions) {
                        if (!r.bbox.overlaps(crop)) continue
                        drawPath(r.path, if (r.id == id) ActiveLand else OtherLand)
                        drawPath(r.path, Color.White, style = Stroke(width = strokePx / s))
                    }
                }
            }
            for (r in EuropeGeo.regions) {
                val name = names[r.id] ?: continue
                if (r.area <= 8f || !crop.contains(r.center)) continue
                val active = r.id == id
                val pt = Offset((r.center.x - crop.left) * s, (r.center.y - crop.top - (if (active) 6f else 0f)) * s)
                val fsPx = (if (active) 5.5f else 4.4f) * s
                val weight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold
                val base = TextStyle(fontSize = fsPx.toSp(), fontWeight = weight)
                val halo = measurer.measure(name, base.copy(color = Color.White))
                val w = halo.size.width / 2f
                val h = halo.size.height / 2f
                for ((dx, dy) in listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f)) {
                    drawText(halo, topLeft = Offset(pt.x + dx * s * 0.5f - w, pt.y + dy * s * 0.5f - h))
                }
                val main = measurer.measure(name, base.copy(color = if (active) ActiveLabel else OtherLabel))
                drawText(main, topLeft = Offset(pt.x - w, pt.y - h))
            }
            EuropeGeo.byId[id]?.let { me ->
                val c = Offset((me.center.x - crop.left) * s, (me.center.y - crop.top) * s)
                val r = 3.4f * s
                drawCircle(PinRed, radius = r, center = c)
                drawCircle(Color.White, radius = r, center = c, style = Stroke(width = 1.1f * s))
                drawCircle(Color.White, radius = s, center = c)
            }
        }
    }
}

/** The country's real outline, e.g. Italy's boot. */
@Composable
fun SilhouetteView(id: String, modifier: Modifier = Modifier) {
    val r = EuropeGeo.byId[id] ?: return
    val b = r.bbox
    val pad = max(b.width, b.height) * 0.12f
    val box = Rect(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad)
    Canvas(modifier.semantics { contentDescription = t("Landets form", "The country's shape") }) {
        val s = min(size.width / box.width, size.height / box.height)
        val ox = (size.width - box.width * s) / 2
        val oy = (size.height - box.height * s) / 2
        translate(ox, oy) {
            scale(s, s, pivot = Offset.Zero) {
                translate(-box.left, -box.top) {
                    drawPath(r.path, SilhouetteFill)
                    drawPath(r.path, Color.White, style = Stroke(width = max(b.width, b.height) * 0.012f))
                }
            }
        }
    }
}
