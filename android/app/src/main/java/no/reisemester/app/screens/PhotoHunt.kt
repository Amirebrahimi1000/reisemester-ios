package no.reisemester.app.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.reisemester.app.core.PhotoEntry
import no.reisemester.app.core.Toast
import no.reisemester.app.core.TravelMode
import no.reisemester.app.core.t
import no.reisemester.app.ui.LocalStore
import no.reisemester.app.ui.Page
import no.reisemester.app.ui.Sheet
import no.reisemester.app.ui.SignButton
import no.reisemester.app.ui.StarBadge
import no.reisemester.app.ui.Theme
import no.reisemester.app.ui.signCard
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max

data class PhotoTask(
    val id: String,
    val emoji: String,
    val title: String,
    /** null = every way of travelling */
    val modes: List<TravelMode>?,
)

object PhotoData {
    /** Getter so the titles follow the chosen language. */
    val tasks: List<PhotoTask> get() = listOf(
        PhotoTask("ukjent-ord", "🔤", t("Et skilt med et ord du ikke forstår", "A sign with a word you don't understand"), null),
        PhotoTask("kirke", "⛪", t("En kirke med løktårn", "A church with an onion dome"), null),
        PhotoTask("rar-bygning", "🏰", t("Den rareste bygningen du ser", "The weirdest building you can see"), null),
        PhotoTask("skilt", "🚗", t("Et bilskilt fra et annet land", "A number plate from another country"), listOf(TravelMode.CAR, TravelMode.BUS)),
        PhotoTask("stasjon", "🚉", t("En togstasjon", "A train station"), listOf(TravelMode.TRAIN, TravelMode.FOOT)),
        PhotoTask("tog", "🚆", t("Et tog – gjerne i fart!", "A train – moving, if you can!"), listOf(TravelMode.TRAIN)),
        PhotoTask("fly", "✈️", t("Et fly på himmelen eller bakken", "A plane in the sky or on the ground"), listOf(TravelMode.PLANE)),
        PhotoTask("flyplass", "🛫", t("Noe på flyplassen", "Something at the airport"), listOf(TravelMode.PLANE)),
        PhotoTask("havn", "⚓", t("En havn og en båt", "A harbour and a boat"), listOf(TravelMode.BOAT)),
        PhotoTask("bru", "🌉", t("Den lengste brua dere krysser", "The longest bridge you cross"), null),
        PhotoTask("mat", "🍽️", t("Noe godt dere spiser", "Something yummy you eat"), null),
        PhotoTask("dyr", "🐄", t("Et dyr som beiter eller går fritt", "An animal grazing or roaming free"), null),
        PhotoTask("utsikt", "🏔️", t("Utsikten dere stopper for", "A view you stop to look at"), null),
        PhotoTask("familien", "🤳", t("Hele familien – smil!", "The whole family – smile!"), null),
        PhotoTask("skilter", "🪧", t("Et morsomt eller rart skilt", "A funny or strange sign"), null),
    )

    fun tasks(mode: TravelMode): List<PhotoTask> = tasks.filter { it.modes == null || mode in it.modes }
}

// MARK: - Image helpers (all run off the main thread)

private const val PHOTO_MAX_SIDE = 1600
private const val PHOTO_QUALITY = 85

/** Largest power-of-two sample size that keeps both sides >= [target]. */
private fun photoSampleSize(width: Int, height: Int, target: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= target && height / (sample * 2) >= target) sample *= 2
    return sample
}

private fun photoRotation(orientation: Int): Float = when (orientation) {
    ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90f
    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
    ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270f
    else -> 0f
}

/**
 * Reads an image (camera file or picked photo), applies the EXIF rotation, scales it so the
 * longest side is at most 1600 px and returns JPEG bytes (quality 85). Null if it can't be read.
 */
private fun photoPrepareJpeg(context: Context, uri: Uri): ByteArray? = runCatching {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsStream = resolver.openInputStream(uri) ?: return null
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val longest = max(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest / (sample * 2) >= PHOTO_MAX_SIDE) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp: Bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

    val orientation = runCatching {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    val scale = minOf(1f, PHOTO_MAX_SIDE.toFloat() / max(bmp.width, bmp.height).toFloat())
    val rotation = photoRotation(orientation)
    if (scale < 1f || rotation != 0f) {
        val m = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotation != 0f) postRotate(rotation)
        }
        val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (out !== bmp) bmp.recycle()
        bmp = out
    }
    val stream = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, stream)
    bmp.recycle()
    stream.toByteArray()
}.getOrNull()

private fun photoDecodeFile(file: File, target: Int): ImageBitmap? = runCatching {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    val opts = BitmapFactory.Options().apply { inSampleSize = photoSampleSize(bounds.outWidth, bounds.outHeight, target) }
    BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()
}.getOrNull()

private fun photoDecodeBytes(data: ByteArray, target: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    if (bounds.outWidth <= 0) return null
    val opts = BitmapFactory.Options().apply { inSampleSize = photoSampleSize(bounds.outWidth, bounds.outHeight, target) }
    BitmapFactory.decodeByteArray(data, 0, data.size, opts)?.asImageBitmap()
}.getOrNull()

/** Thumbnail of a saved photo, decoded in the background. Keyed on the file, so a new photo reloads. */
@Composable
private fun PhotoThumb(entry: PhotoEntry, modifier: Modifier, targetPx: Int, fallback: @Composable () -> Unit = {}) {
    val store = LocalStore.current
    val file = store.photoFile(entry)
    val image by produceState<ImageBitmap?>(null, file?.path) {
        value = file?.let { f -> withContext(Dispatchers.IO) { photoDecodeFile(f, targetPx) } }
    }
    val img = image
    if (img != null) Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    else fallback()
}

private class PhotoCaptionRequest(val task: PhotoTask, val data: ByteArray)

// MARK: - Photo hunt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoHuntScreen() {
    val store = LocalStore.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks = PhotoData.tasks(store.activeTrip.displayMode)

    // Survive the activity being recreated while the camera app is open.
    var cameraTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pickTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var captioning by remember { mutableStateOf<PhotoCaptionRequest?>(null) }
    var showDiary by remember { mutableStateOf(false) }

    fun memberName(p: PhotoEntry): String = store.members.firstOrNull { it.id == p.memberId }?.name ?: ""
    fun findTask(id: String?): PhotoTask? = PhotoData.tasks.firstOrNull { it.id == id }

    fun prepare(uri: Uri, photoTask: PhotoTask, cleanup: File?) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                val b = photoPrepareJpeg(context.applicationContext, uri)
                cleanup?.delete()
                b
            }
            if (bytes != null) captioning = PhotoCaptionRequest(photoTask, bytes)
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val shotTask = findTask(cameraTaskId)
        val path = cameraPath
        cameraTaskId = null
        cameraPath = null
        val file = path?.let { File(it) }
        if (ok && shotTask != null && file != null && file.exists()) prepare(Uri.fromFile(file), shotTask, file)
        else file?.delete()
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val pickedTask = findTask(pickTaskId)
        pickTaskId = null
        if (uri != null && pickedTask != null) prepare(uri, pickedTask, null)
    }

    fun shoot(photoTask: PhotoTask) {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "shot-${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraTaskId = photoTask.id
        cameraPath = file.path
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            cameraTaskId = null
            cameraPath = null
            store.toast = Toast(t("Fant ingen kamera-app. Bruk «Velg fra bilder» i stedet.", "No camera app found. Use “Choose from photos” instead."))
        }
    }
    fun pick(photoTask: PhotoTask) {
        pickTaskId = photoTask.id
        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Page(title = t("Fotojakt", "Photo hunt"), actions = { StarBadge(store.stars) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                t("Ta bilder av ting på reisen. Hvert bilde gir 3 ⭐ og havner i fotodagboka. Bildene blir på telefonen.", "Take photos of things on your trip. Each photo gives 3 ⭐ and goes into the photo diary. The photos stay on the phone."),
                fontSize = 15.sp, color = Theme.muted,
            )
            val found = tasks.count { store.photo(it.id) != null }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t("$found av ${tasks.size} bilder", "$found of ${tasks.size} photos"), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Theme.ink,
                    modifier = Modifier.weight(1f))
                if (found > 0) {
                    TextButton(onClick = { showDiary = true }) {
                        Text(t("Se fotodagboka", "See the photo diary"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.alpine)
                    }
                }
            }
            tasks.forEach { pt ->
                val p = store.photo(pt.id)
                Row(
                    Modifier.fillMaxWidth()
                        .signCard(fill = if (p != null) Theme.sign.copy(alpha = 0.18f) else Theme.surface)
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val emojiBox: @Composable () -> Unit = { PhotoEmojiBox(pt.emoji, 64.dp) }
                    if (p != null) {
                        PhotoThumb(p, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), targetPx = 200, fallback = emojiBox)
                    } else {
                        emojiBox()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(pt.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
                        if (p != null) {
                            Text(
                                if (p.caption.isEmpty()) "${p.date} · ${memberName(p)}" else "${p.caption} · ${p.date}",
                                fontSize = 12.sp, color = Theme.muted,
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Button(
                                onClick = { shoot(pt) },
                                colors = ButtonDefaults.buttonColors(containerColor = Theme.alpine, contentColor = Color.White),
                            ) { Text(if (p == null) t("📷 Ta bilde", "📷 Take photo") else t("Ta på nytt", "Retake"), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { pick(pt) }) {
                                Text(t("Velg fra bilder", "Choose from photos"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.alpine)
                            }
                            if (p != null) {
                                TextButton(onClick = { store.deletePhoto(p) }) {
                                    Text(t("Slett", "Delete"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Theme.bad)
                                }
                            }
                        }
                    }
                    if (p != null) Icon(Icons.Filled.CheckCircle, null, tint = Theme.good)
                }
            }
        }
    }

    captioning?.let { c -> PhotoCaptionSheet(c.task, c.data, onDismiss = { captioning = null }) }
    if (showDiary) PhotoDiarySheet(onDismiss = { showDiary = false })
}

@Composable
private fun PhotoEmojiBox(emoji: String, size: Dp) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(size).clip(shape).background(Theme.surface, shape).border(2.dp, Theme.outline, shape),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = 34.sp) }
}

@Composable
private fun PhotoCaptionSheet(task: PhotoTask, data: ByteArray, onDismiss: () -> Unit) {
    val store = LocalStore.current
    var caption by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val preview by produceState<ImageBitmap?>(null, data) {
        value = withContext(Dispatchers.Default) { photoDecodeBytes(data, 900) }
    }

    Sheet(title = t("Fotojakt", "Photo hunt"), onDismiss = onDismiss, cancelLabel = t("Avbryt", "Cancel")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            preview?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(16.dp)))
            }
            Text(task.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Theme.ink)
            OutlinedTextField(
                value = caption, onValueChange = { caption = it },
                placeholder = { Text(t("Hva er på bildet? (valgfritt)", "What's in the photo? (optional)")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(Theme.radius),
                colors = parentFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            SignButton(t("Lagre i fotodagboka (+3 ⭐)", "Save to the photo diary (+3 ⭐)")) {
                if (!saved) {
                    saved = true
                    store.addPhoto(task.id, data, caption.trim())
                    onDismiss()
                }
            }
        }
    }
}

// MARK: - Photo diary (linked to the journal)

@Composable
fun PhotoDiarySheet(onDismiss: () -> Unit) {
    val store = LocalStore.current
    Sheet(title = t("Fotodagbok", "Photo diary"), onDismiss = onDismiss, confirmLabel = t("Lukk", "Close")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (store.progress.photos.isEmpty()) {
                Text(t("Ingen bilder ennå.", "No photos yet."), color = Theme.muted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                store.progress.photos.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { p ->
                            Column(
                                Modifier.weight(1f).signCard().padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PhotoThumb(p, Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)), targetPx = 500)
                                Text(PhotoData.tasks.firstOrNull { it.id == p.taskId }?.title ?: "", fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold, color = Theme.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (p.caption.isNotEmpty()) {
                                    Text(p.caption, fontSize = 11.sp, color = Theme.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${p.date} · ${store.members.firstOrNull { it.id == p.memberId }?.name ?: ""}",
                                    fontSize = 11.sp, color = Theme.muted)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
