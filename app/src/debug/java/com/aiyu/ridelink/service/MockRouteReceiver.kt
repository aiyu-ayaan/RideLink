package com.aiyu.ridelink.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * Debug builds only. Plays `files/route.txt` ("lat,lng" per line, one fix a second) as mock GPS, so a Google Maps
 * route can be driven from the desk. Pick "RideLink Dev" under Developer options -> Select mock location app, then
 * `adb shell am broadcast -n com.aiyu.ridelink.debug/com.aiyu.ridelink.service.MockRouteReceiver --es op start`
 * (`--es op stop` ends it and removes the test providers).
 */
class MockRouteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val lm = context.getSystemService(LocationManager::class.java)
        player?.interrupt()
        player = null
        if (intent.getStringExtra("op") == "fix") return fix(lm, intent)
        if (intent.getStringExtra("op") != "start") return remove(lm)
        val points = File(context.getExternalFilesDir(null), "route.txt").readLines().mapNotNull { line ->
            line.split(',').takeIf { it.size == 2 }?.let { (a, b) -> a.toDoubleOrNull()?.let { la -> b.toDoubleOrNull()?.let { la to it } } }
        }
        val every = intent.getLongExtra("ms", 1000)
        player = Thread {
            try {
                PROVIDERS.forEach { p ->
                    runCatching { lm.removeTestProvider(p) }
                    lm.addTestProvider(p, false, false, false, false, true, true, true, ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE)
                    lm.setTestProviderEnabled(p, true)
                }
                points.forEachIndexed { i, (lat, lng) ->
                    val next = points.getOrNull(i + 1)
                    PROVIDERS.forEach { p ->
                        val l = Location(p).apply {
                            latitude = lat; longitude = lng; accuracy = 4f; altitude = 560.0
                            time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                            if (next != null) {
                                val r = FloatArray(2)
                                Location.distanceBetween(lat, lng, next.first, next.second, r)
                                speed = r[0] * 1000f / every; bearing = (r[1] + 360f) % 360f
                            }
                        }
                        lm.setTestProviderLocation(p, l)
                    }
                    if (i % 30 == 0) Log.i("NavProbe", "mock fix $i/${points.size}")
                    Thread.sleep(every)
                }
                Log.i("NavProbe", "mock route done")
            } catch (_: InterruptedException) {
            } catch (e: Exception) {
                Log.e("NavProbe", "mock route failed", e)
            }
        }.also { it.start() }
    }

    /** One fix from the PC (`--es op fix --es at lat,lng,speed,bearing`): survives the app being killed between fixes. */
    private fun fix(lm: LocationManager, intent: Intent) {
        val (lat, lng, speed, bearing) = intent.getStringExtra("at")?.split(',')?.map(String::toDouble) ?: return
        PROVIDERS.forEach { p ->
            // Never remove here: a re-added provider resets Maps' location feed. Adding an existing one throws.
            runCatching { lm.addTestProvider(p, false, false, false, false, true, true, true, ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE) }
            runCatching { lm.setTestProviderEnabled(p, true) }
            lm.setTestProviderLocation(p, Location(p).apply {
                latitude = lat; longitude = lng; accuracy = 4f; altitude = 560.0
                this.speed = speed.toFloat(); this.bearing = bearing.toFloat()
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
        }
    }

    private fun remove(lm: LocationManager) = PROVIDERS.forEach { runCatching { lm.removeTestProvider(it) } }

    private companion object {
        val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
        @Volatile var player: Thread? = null
    }
}
