package com.aiyu.ridelink.core.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer
import com.aiyu.ridelink.core.protocol.ClusterProtocol
import com.aiyu.ridelink.core.protocol.WeatherKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Weather, AQI and place name for the display. Open-Meteo needs no API key; location is the coarse
 * network fix, so no Play Services. Everything returns null when offline or without location access.
 */
@Singleton
class WeatherRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val executor = Executors.newSingleThreadExecutor()

    fun hasLocation() = hasPrecise() ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Precise location: the parked spot and check-in links need metres, not the ~2 km coarse fix. */
    fun hasPrecise() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * A fresh fix, else the newest last-known one. With precise access it asks the fused provider (Android 12+)
     * or GPS; [precise] = false (weather) keeps to the cheap network fix.
     */
    @SuppressLint("MissingPermission")
    suspend fun location(precise: Boolean = false): Location? {
        if (!hasLocation()) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val fresh = withTimeoutOrNull(if (precise) 30_000 else 15_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                val provider = when {
                    precise && hasPrecise() && android.os.Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                        LocationManager.FUSED_PROVIDER
                    precise && hasPrecise() && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                    else -> LocationManager.PASSIVE_PROVIDER
                }
                // android.os.CancellationSignal picks the non-deprecated overload (a bare null matches both).
                val cancel = CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                val done = Consumer<Location?> { location -> if (cont.isActive) cont.resume(location) }
                runCatching { LocationManagerCompat.getCurrentLocation(lm, provider, cancel, executor, done) }
                    .onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
        if (fresh != null) return fresh
        return listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Neighbourhood or town name, e.g. "Indiranagar". */
    @Suppress("DEPRECATION")
    suspend fun placeName(at: Location): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            Geocoder(context, Locale.getDefault()).getFromLocation(at.latitude, at.longitude, 1)?.firstOrNull()
                ?.let { it.subLocality ?: it.locality ?: it.subAdminArea }
        }.getOrNull()
    }

    suspend fun weather(at: Location): ClusterProtocol.Weather? = withContext(Dispatchers.IO) {
        runCatching {
            val lat = "%.4f".format(Locale.US, at.latitude)
            val lon = "%.4f".format(Locale.US, at.longitude)
            val forecast = JSONObject(get(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code,is_day&hourly=precipitation_probability&forecast_hours=1&timezone=auto",
            ))
            val current = forecast.getJSONObject("current")
            val rain = forecast.optJSONObject("hourly")?.optJSONArray("precipitation_probability")?.optInt(0) ?: 0
            // shortcut: Open-Meteo has US and European AQI only, not the Indian NAQI scale the stock app may show.
            val aqi = runCatching {
                JSONObject(get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon&current=us_aqi"))
                    .getJSONObject("current").optInt("us_aqi", 0)
            }.getOrDefault(0)
            val kind = WeatherKind.fromWmo(current.getInt("weather_code"), current.optInt("is_day", 1) == 1)
            ClusterProtocol.Weather(
                kind = kind,
                temperatureC = Math.round(current.getDouble("temperature_2m")).toInt(),
                aqi = aqi,
                rainPercent = rain,
                description = describe(kind),
            )
        }.getOrNull()
    }

    /**
     * Metres to the nearest fuel station within 5 km, from OpenStreetMap (Overpass, no key), else null. Stock asks
     * Mappls nearby for "petrol pump" with the same fix.
     */
    suspend fun nearestFuelMetres(at: Location): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val q = "[out:json][timeout:10];nwr(around:$PUMP_RADIUS_M,${"%.5f".format(Locale.US, at.latitude)},${"%.5f".format(Locale.US, at.longitude)})[amenity=fuel];out center 30;"
            nearestFuel(get("https://overpass-api.de/api/interpreter?data=" + java.net.URLEncoder.encode(q, "UTF-8")), at.latitude, at.longitude)
        }.getOrNull()
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "RideLink")
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        return try {
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Short English text for the display (13 bytes max); the display font is ASCII-only. */
    private fun describe(kind: WeatherKind) = when (kind) {
        WeatherKind.CLEAR -> "Sunny"
        WeatherKind.CLEAR_NIGHT -> "Clear"
        WeatherKind.CLOUDY -> "Cloudy"
        WeatherKind.FOG -> "Fog"
        WeatherKind.RAIN -> "Rain"
        WeatherKind.SNOW -> "Snow"
        WeatherKind.THUNDERSTORM -> "Thunderstorm"
        WeatherKind.HAIL -> "Hailstorm"
    }

    companion object {
        const val PUMP_RADIUS_M = 5_000

        /** Overpass JSON: nodes carry lat / lon, ways and relations a `center`. Great-circle metres to the closest. */
        fun nearestFuel(json: String, lat: Double, lng: Double): Int? {
            val elements = JSONObject(json).optJSONArray("elements") ?: return null
            return (0 until elements.length()).mapNotNull { i ->
                val e = elements.getJSONObject(i)
                val p = e.optJSONObject("center") ?: e
                if (!p.has("lat") || !p.has("lon")) null else metres(lat, lng, p.getDouble("lat"), p.getDouble("lon"))
            }.minOrNull()
        }

        private fun metres(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val a = Math.sin(dLat / 2).let { it * it } +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2).let { it * it }
            return Math.round(2 * 6_371_000 * Math.asin(Math.sqrt(a))).toInt()
        }
    }
}
