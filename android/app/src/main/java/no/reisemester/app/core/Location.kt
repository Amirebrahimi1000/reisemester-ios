package no.reisemester.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    fun rad(d: Double) = d * Math.PI / 180
    val dLat = rad(lat2 - lat1)
    val dLon = rad(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) + cos(rad(lat1)) * cos(rad(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(a))
}

object Geo {
    /** The route country whose box contains the point (smallest box wins, so Luxembourg beats Germany). */
    fun detectCountry(lat: Double, lon: Double, among: List<Country>): Country? =
        among.filter { lat >= it.latMin && lat <= it.latMax && lon >= it.lonMin && lon <= it.lonMax }
            .minByOrNull { (it.latMax - it.latMin) * (it.lonMax - it.lonMin) }
}

/**
 * One-shot position lookup while the app is open. Uses the platform
 * LocationManager (works offline with GPS, no Google services needed).
 * The caller asks for the runtime permission first, then calls [request].
 */
class LocationFetcher(private val context: Context) {
    sealed interface State {
        data object Idle : State
        data object Working : State
        data class Got(val lat: Double, val lon: Double) : State
        data object Denied : State
        data object Failed : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    fun markDenied() { state = State.Denied }

    @SuppressLint("MissingPermission")
    fun request() {
        if (!hasPermission()) { state = State.Denied; return }
        state = State.Working
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (provider == null) { state = State.Failed; return }
        val done: (Location?) -> Unit = { loc ->
            state = if (loc != null) State.Got(loc.latitude, loc.longitude) else State.Failed
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(provider, CancellationSignal(), ContextCompat.getMainExecutor(context)) { done(it) }
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, { done(it) }, context.mainLooper)
            }
        } catch (e: Exception) {
            // Fall back to the last known fix, if any.
            done(runCatching { lm.getLastKnownLocation(provider) }.getOrNull())
        }
    }
}

/** Says "hello" in the country's language with the phone's text-to-speech. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Country? = null

    fun init(context: Context) {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) pending?.let { greet(it) }
            pending = null
        }
    }

    fun greet(c: Country) {
        val engine = tts ?: return
        if (!ready) { pending = c; return }
        engine.stop()
        engine.language = Locale.forLanguageTag(c.speechLang)
        engine.setSpeechRate(0.85f)
        engine.speak(c.speechPhrase, TextToSpeech.QUEUE_FLUSH, null, c.id)
    }
}
