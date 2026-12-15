package no.reisemester.app.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.reisemester.app.core.Lang
import no.reisemester.app.core.ShareImportResult
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** QR code (error correction M) as a bitmap with one pixel per module; scaled up without smoothing. */
private fun qrBitmap(text: String): Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 2,
    )
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    val w = m.width
    val h = m.height
    val pixels = IntArray(w * h) { i -> if (m.get(i % w, i / w)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}.getOrNull()

/** Opens Google's code scanner (QR only, no camera permission). Callbacks arrive on the main thread. */
private fun scanQr(context: Context, onText: (String) -> Unit, onFailed: () -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    runCatching {
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { b -> onText(b.rawValue ?: "") }
            .addOnFailureListener { onFailed() }
    }.onFailure { onFailed() }
}

@Composable
fun ShareLeaderboardSheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    val context = LocalContext.current
    // Made once when the sheet opens: this phone's own players only.
    val payload = remember { store.sharePayload() }
    val qr by produceState<ImageBitmap?>(null, payload) {
        value = withContext(Dispatchers.Default) { qrBitmap(payload)?.asImageBitmap() }
    }
    var message by remember { mutableStateOf<String?>(null) }
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm", Lang.locale) }

    fun handle(text: String) {
        message = when (store.importSharedLeaderboard(text)) {
            ShareImportResult.ADDED, ShareImportResult.UPDATED -> t("Poengtavla er oppdatert! 🎉", "The leaderboard is updated! 🎉")
            ShareImportResult.IGNORED_OLDER -> t("Du har allerede en nyere kode fra denne telefonen.", "You already have a newer code from this phone.")
            ShareImportResult.OWN_CODE -> t("Dette er din egen kode", "This is your own code")
            ShareImportResult.INVALID -> t("Fant ingen gyldig Reisemester-kode", "No valid Reisemester code found")
        }
    }

    Sheet(title = t("Slå sammen poengtavla", "Combine leaderboards"), onDismiss = onDismiss, confirmLabel = t("Ferdig", "Done")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Always black on white, also in dark mode, so every camera can read it.
            Box(
                Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f)
                    .background(Color.White, RoundedCornerShape(16.dp)).padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                qr?.let {
                    Image(it, contentDescription = t("Telefonens QR-kode", "This phone's QR code"),
                        filterQuality = FilterQuality.None, modifier = Modifier.fillMaxSize())
                }
            }
            SignButton(t("Skann den andre telefonens kode", "Scan the other phone's code")) {
                message = null
                scanQr(
                    context,
                    onText = ::handle,
                    onFailed = { message = t("Skanneren kunne ikke startes. Prøv igjen senere.", "The scanner could not be started. Please try again later.") },
                )
            }
            message?.let { Text(it, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Theme.alpine, textAlign = TextAlign.Center) }
            Text(
                t("Skann hverandres koder, så ser begge telefonene hele familien.", "Scan each other's codes so both phones show the whole family."),
                fontSize = 15.sp, color = Theme.muted, textAlign = TextAlign.Center,
            )
            store.remoteDevices.values.sortedBy { it.name.lowercase() }.forEach { snap ->
                Row(
                    Modifier.fillMaxWidth().signCard().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("📱 ${snap.name}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        Text(snap.members.joinToString(" ") { it.avatar }, fontSize = 15.sp, color = Theme.ink)
                        val time = Instant.ofEpochSecond(snap.timestamp).atZone(ZoneId.systemDefault()).format(timeFormat)
                        Text("${t("Oppdatert", "Updated")} $time", fontSize = 12.sp, color = Theme.muted)
                    }
                    TextButton(onClick = { store.removeRemoteDevice(snap.deviceId) }) {
                        Text(t("Fjern", "Remove"), color = Theme.bad, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
