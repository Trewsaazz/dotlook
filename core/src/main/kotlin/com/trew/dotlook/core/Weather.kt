package com.trew.dotlook.core

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.CancellationSignal
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class Day(val date: LocalDate, val code: Int, val max: Int, val min: Int, val rain: Int)
data class Hour(val time: LocalDateTime, val temp: Int, val code: Int)
data class Weather(
    val place: String, val fetched: Long, val temp: Int, val feels: Int, val code: Int, val isDay: Boolean,
    val wind: Int, val humidity: Int, val hours: List<Hour>, val days: List<Day>, val fahrenheit: Boolean,
) {
    val glyph get() = Weather.glyph(code, isDay)

    companion object {
        /** WMO weather code to glyph name. */
        fun glyph(code: Int, day: Boolean = true) = when (code) {
            0 -> if (day) "sun" else "moon"
            1, 2 -> if (day) "partly" else "cloud"
            3 -> "cloud"
            45, 48 -> "fog"
            in 71..77, 85, 86 -> "snow"
            in 95..99 -> "storm"
            else -> "rain"
        }

        fun label(code: Int) = when (code) {
            0 -> R.string.wx_clear; 1, 2 -> R.string.wx_partly; 3 -> R.string.wx_cloudy; 45, 48 -> R.string.wx_fog
            in 51..57 -> R.string.wx_drizzle; in 71..77, 85, 86 -> R.string.wx_snow; in 95..99 -> R.string.wx_storm; else -> R.string.wx_rain
        }

        internal fun parse(json: JSONObject, place: String, fetched: Long, fahrenheit: Boolean): Weather {
            fun Double.r() = roundToInt()
            val c = json.getJSONObject("current"); val h = json.getJSONObject("hourly"); val d = json.getJSONObject("daily")
            val hours = h.getJSONArray("time").let { t -> (0 until t.length()).map {
                Hour(LocalDateTime.parse(t.getString(it)), h.getJSONArray("temperature_2m").optDouble(it, 0.0).r(), h.getJSONArray("weather_code").optInt(it))
            } }
            val days = d.getJSONArray("time").let { t -> (0 until t.length()).map {
                Day(LocalDate.parse(t.getString(it)), d.getJSONArray("weather_code").optInt(it), d.getJSONArray("temperature_2m_max").optDouble(it, 0.0).r(),
                    d.getJSONArray("temperature_2m_min").optDouble(it, 0.0).r(), d.getJSONArray("precipitation_probability_max").optInt(it))
            } }
            return Weather(place, fetched, c.getDouble("temperature_2m").r(), c.getDouble("apparent_temperature").r(), c.getInt("weather_code"),
                c.optInt("is_day", 1) == 1, c.getDouble("wind_speed_10m").r(), c.getInt("relative_humidity_2m"), hours, days, fahrenheit)
        }
    }
}

data class Place(val name: String, val lat: Double, val lon: Double)

/** Weather from Open-Meteo. Does nothing at all while the weather feature is off. */
@Singleton
class WeatherSource @Inject constructor(@param:ApplicationContext private val context: Context, private val store: SettingsStore) {
    val current: Flow<Weather?> = store.flow(CACHE).map { read(it) }
    fun now(): Weather? = read(store.now(CACHE))

    private fun read(text: String): Weather? = runCatching {
        if (text.isEmpty()) return null
        val o = JSONObject(text)
        Weather.parse(o.getJSONObject("data"), o.getString("place"), o.getLong("time"), o.getBoolean("f"))
    }.getOrNull()

    /** Downloads new data when the cache is older than [maxAgeMinutes]. Returns an error text, or null when all is well. */
    suspend fun refresh(maxAgeMinutes: Int = 60): String? = withContext(Dispatchers.IO) {
        if (!store.now(Feature.WEATHER.switch)) return@withContext context.getString(R.string.wx_off)
        val age = System.currentTimeMillis() - (now()?.fetched ?: 0)
        if (age < maxAgeMinutes * 60_000L) return@withContext null
        val place = place() ?: return@withContext context.getString(R.string.wx_no_place)
        val f = store.now(FAHRENHEIT)
        try {
            val json = get("https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
                "&hourly=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=7" + if (f) "&temperature_unit=fahrenheit" else "")
            Weather.parse(json, place.name, 0, f) // throws when the answer is incomplete, before it reaches the cache
            store.set(CACHE, JSONObject().put("data", json).put("place", place.name).put("time", System.currentTimeMillis()).put("f", f).toString())
            DataEvents.send(context, DataEvents.WEATHER)
            null
        } catch (_: Exception) { context.getString(R.string.wx_offline) }
    }

    suspend fun search(name: String): List<Place> = withContext(Dispatchers.IO) {
        if (!store.now(Feature.WEATHER.switch)) return@withContext emptyList()
        val lang = if (Locale.getDefault().language == "es") "es" else "en"
        val results = get("https://geocoding-api.open-meteo.com/v1/search?count=8&language=$lang&name=" + URLEncoder.encode(name, "UTF-8")).optJSONArray("results")
        (0 until (results?.length() ?: 0)).map { i ->
            val o = results!!.getJSONObject(i)
            Place(listOf(o.getString("name"), o.optString("admin1"), o.optString("country_code")).filter { it.isNotBlank() }.distinct().joinToString(), o.getDouble("latitude"), o.getDouble("longitude"))
        }
    }

    /** Null means "use my location". */
    suspend fun setPlace(place: Place?) {
        store.set(PLACE, place?.let { "${it.lat}|${it.lon}|${it.name}" }.orEmpty())
        store.set(CACHE, "")
    }

    private suspend fun place(): Place? {
        val p = store.now(PLACE).split('|', limit = 3)
        if (p.size == 3) return Place(p[2], p[0].toDouble(), p[1].toDouble())
        return locate()
    }

    @SuppressLint("MissingPermission") // checked in the first line
    private suspend fun locate(): Place? {
        if (!Permission.LOCATION.granted(context)) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { it in manager.allProviders && manager.isProviderEnabled(it) } ?: return null
        val fix = manager.getLastKnownLocation(provider) ?: withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                manager.getCurrentLocation(provider, cancel, context.mainExecutor) { cont.resume(it) }
            }
        } ?: return null
        // Two decimals are about one kilometre: enough for weather, and nothing more precise leaves the phone.
        fun Double.round() = (this * 100).roundToInt() / 100.0
        return Place(context.getString(R.string.wx_here), fix.latitude.round(), fix.longitude.round())
    }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        return try { JSONObject(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
    }

    companion object {
        private val CACHE = pref("weather_cache", "")
        val PLACE = pref("weather_place", "")
        val FAHRENHEIT = pref("weather_fahrenheit", false)
    }
}
