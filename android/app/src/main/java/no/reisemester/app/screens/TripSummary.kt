package no.reisemester.app.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.reisemester.app.core.AppData
import no.reisemester.app.core.GameStore
import no.reisemester.app.core.Lang
import no.reisemester.app.core.PhotoEntry
import no.reisemester.app.core.SummaryPhoto
import no.reisemester.app.core.TripSummary
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import kotlin.math.max

/** Decodes a saved photo with its longest side at most [maxSide] px. */
private fun decodeScaled(file: File, maxSide: Int): Bitmap? = runCatching {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val longest = max(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) return null
    var sample = 1
    while (longest / (sample * 2) >= maxSide) sample *= 2
    val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val scale = maxSide.toFloat() / max(bmp.width, bmp.height).toFloat()
    if (scale >= 1f) return bmp
    val out = bmp.scale((bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1))
    if (out !== bmp) bmp.recycle()
    out
}.getOrNull()

/** Photo for the summary: max 800 px, JPEG quality 70, base64. */
private fun photoBase64(file: File): String? {
    val bmp = decodeScaled(file, TripSummary.PHOTO_MAX_SIDE) ?: return null
    val out = ByteArrayOutputStream()
    val ok = bmp.compress(Bitmap.CompressFormat.JPEG, TripSummary.PHOTO_QUALITY, out)
    bmp.recycle()
    return if (ok) Base64.getEncoder().encodeToString(out.toByteArray()) else null
}

/** The template in the chosen language, falling back to Norwegian. */
private fun summaryTemplate(ext: String): String? =
    (if (Lang.isEnglish) AppData.reader("summary_template_en.$ext") else null) ?: AppData.reader("summary_template.$ext")

/** Reads the photos off the main thread; [entries] is a snapshot taken on the main thread. */
private suspend fun summaryPhotos(store: GameStore, entries: List<PhotoEntry>): List<SummaryPhoto> {
    val files = entries.map { it to store.photoFile(it) }
    return withContext(Dispatchers.IO) {
        files.mapNotNull { (e, f) -> f?.let(::photoBase64)?.let { SummaryPhoto(it, e.caption) } }
    }
}

/** Keeps the WebView alive until the print job has been created. */
private class PrintHolder { var webView: WebView? = null }

private fun startPrint(context: Context, holder: PrintHolder, html: String, jobName: String) {
    val web = WebView(context)
    web.settings.javaScriptEnabled = false
    web.settings.allowFileAccess = false
    web.settings.allowContentAccess = false
    web.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        override fun onPageFinished(view: WebView, url: String?) {
            if (holder.webView !== view) return // an older print request, or already printed
            val pm = context.getSystemService(PrintManager::class.java) ?: return
            pm.print(jobName, view.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().build())
            // The job now holds the adapter; drop our reference only once printing has started.
            holder.webView = null
        }
    }
    holder.webView = web
    web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}

@Composable
fun TripSummaryScreen() {
    val store = LocalStore.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val holder = remember { PrintHolder() }
    var busy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { holder.webView = null } }

    val data = store.summaryData(emptyList())
    val photoEntries = store.summaryPhotoEntries

    fun print() {
        if (busy) return
        val template = summaryTemplate("html") ?: return
        busy = true
        val entries = photoEntries
        scope.launch {
            try {
                val photos = summaryPhotos(store, entries)
                val html = TripSummary.html(template, store.summaryData(photos))
                startPrint(context, holder, html, "Reisemester – ${store.activeTrip.name}")
            } finally {
                busy = false
            }
        }
    }

    fun share() {
        val template = summaryTemplate("txt") ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, TripSummary.text(template, store.summaryData(emptyList())))
        }
        runCatching { context.startActivity(Intent.createChooser(send, null)) }
    }

    Page(t("Reisen vår", "Our journey")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.fillMaxWidth().signCard().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${data.tripEmoji} ${data.tripName}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                Text("${data.from} → ${data.to} · ${data.distanceKm} km", fontSize = 15.sp, color = Theme.muted)
                Text(
                    "⭐ ${data.stars} ${t("stjerner", "stars")} · ${t("Nivå", "Level")} ${data.levelNumber}: ${data.levelName}",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink,
                )
                if (data.countryFlags.isNotEmpty()) Text(data.countryFlags.joinToString(" "), fontSize = 28.sp)
            }
            SignButton(if (busy) t("Lager oppsummeringen …", "Making the summary …") else t("Skriv ut / lagre PDF", "Print / save PDF"), enabled = !busy) { print() }
            SignButton(t("Del", "Share"), tint = Theme.sign, foreground = Theme.alpineDeep) { share() }

            SummaryHeader(t("Reisen i tall", "The journey in numbers"))
            val stats = listOf(
                "${data.countriesCount}" to t("land besøkt", "countries visited"),
                "${data.quizCorrect}/${data.quizAnswered}" to t("riktige quizsvar", "correct quiz answers"),
                "${data.bingoFound}" to t("bingoruter", "bingo squares"),
                "${data.platesFound}" to t("bilskilt funnet", "number plates found"),
                "${data.missionsDone}" to t("oppdrag fullført", "missions completed"),
                "${data.pausesDone}" to t("pauser tatt", "breaks taken"),
            )
            stats.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (value, label) ->
                        Column(
                            Modifier.weight(1f).signCard().padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink)
                            Text(label, fontSize = 12.sp, color = Theme.muted, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            SummaryHeader(t("Poengtavla", "Leaderboard"))
            if (data.standings.isEmpty()) SummaryEmpty()
            data.standings.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().signCard().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", fontWeight = FontWeight.ExtraBold, color = Theme.ink, modifier = Modifier.width(28.dp))
                    Text("${s.avatar} ${s.name}", fontSize = 16.sp, color = Theme.ink, modifier = Modifier.weight(1f))
                    Text("${s.fair} ⭐", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.ink)
                }
            }

            SummaryHeader("${t("Bilder", "Photos")} (${data.photosCount})")
            if (photoEntries.isEmpty()) SummaryEmpty()
            photoEntries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { e ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SummaryThumb(store, e)
                            if (e.caption.isNotEmpty()) Text(e.caption, fontSize = 13.sp, color = Theme.muted)
                        }
                    }
                    if (pair.size == 1) Column(Modifier.weight(1f)) {}
                }
            }

            SummaryHeader("${t("Dagbok", "Journal")} (${data.journalCount})")
            if (data.journal.isEmpty()) SummaryEmpty()
            data.journal.forEach { j ->
                Column(Modifier.fillMaxWidth().signCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${j.mood} ${j.date} · ${j.country}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.muted)
                    Text(j.text, fontSize = 16.sp, color = Theme.ink)
                }
            }
        }
    }
}

@Composable
private fun SummaryHeader(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun SummaryEmpty() {
    Text(t("Ingenting her ennå", "Nothing here yet"), fontSize = 15.sp, color = Theme.muted)
}

@Composable
private fun SummaryThumb(store: GameStore, entry: PhotoEntry) {
    val file = store.photoFile(entry)
    val image by produceState<ImageBitmap?>(null, file?.path) {
        value = file?.let { f -> withContext(Dispatchers.IO) { decodeScaled(f, 600)?.asImageBitmap() } }
    }
    val shape = RoundedCornerShape(12.dp)
    image?.let {
        Image(it, contentDescription = entry.caption, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape))
    }
}
