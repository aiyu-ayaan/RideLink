package com.aiyu.ridelink.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.aiyu.ridelink.core.ClusterController
import com.aiyu.ridelink.core.analytics.RideRecorder
import com.aiyu.ridelink.core.analytics.RideStore
import com.aiyu.ridelink.core.care.CareItem
import com.aiyu.ridelink.core.care.CareRecord
import com.aiyu.ridelink.core.care.CareStore
import com.aiyu.ridelink.core.protocol.ClusterModel
import com.aiyu.ridelink.core.protocol.VirtualDisplay
import com.aiyu.ridelink.core.settings.Bike
import com.aiyu.ridelink.core.settings.GarageStore
import com.aiyu.ridelink.core.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Debug builds only. Populates realistic demo data (connected cluster face, sample rides, fuel log, and care items)
 * so screenshots and manual testing on an emulator show a populated app without touching release builds.
 *
 * Usage:
 * `adb shell am broadcast -n com.aiyu.ridelink.debug/com.aiyu.ridelink.service.DemoSeedReceiver --es op seed`
 * (`--es op clear` turns off demo mode and deletes demo rides).
 */
@AndroidEntryPoint
class DemoSeedReceiver : BroadcastReceiver() {
    @Inject lateinit var controller: ClusterController
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var garage: GarageStore
    @Inject lateinit var recorder: RideRecorder
    @Inject lateinit var rides: RideStore
    @Inject lateinit var care: CareStore

    override fun onReceive(context: Context, intent: Intent) {
        val op = intent.getStringExtra("op") ?: "seed"
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                when (op) {
                    "seed" -> seed()
                    "clear" -> clear()
                    else -> Log.w(TAG, "Unknown op: $op")
                }
            }.onFailure { Log.e(TAG, "DemoSeedReceiver($op) failed", it) }
            pending.finish()
        }
    }

    private suspend fun seed() {
        val model = ClusterModel.NTORQ_SMARTXONNECT
        val address = VirtualDisplay.address(model)
        val name = "NTORQ 125 Race XP"
        val bike = garage.bikes.value.find { it.address == address }
            ?: Bike(address, name, model = model)
        garage.add(bike)
        garage.rename(address, name)
        settings.setWelcomeDone()
        settings.setOemHintDone()
        settings.setModel(model)
        settings.setDevice(address, name)
        kotlinx.coroutines.delay(250)

        // Populate sample rides for Analytics, Ride History, Riding Calendar, and Ride Detail charts.
        if (rides.rides.value.none { it.demo && (it.bike == null || it.bike == address) }) {
            recorder.addSampleRides().join()
        }

        // Populate fuel stops (newest odometer ~12,290 tenths = 1,229.0 km, matching VirtualDisplay).
        val existingFills = care.fills.value
        if (existingFills.count { it.litres != null && it.cost != null } < 2) {
            existingFills.forEach { care.deleteFill(it.id) }
            val now = LocalDate.now()
            val zone = ZoneId.systemDefault()
            fun daysAgoMs(days: Long): Long =
                now.minusDays(days).atTime(9, 15).atZone(zone).toInstant().toEpochMilli()

            val sampleFills = listOf(
                Triple(daysAgoMs(42), 6_320, Pair(4.2, 435.0)),
                Triple(daysAgoMs(34), 8_150, Pair(4.0, 414.0)),
                Triple(daysAgoMs(25), 9_980, Pair(3.9, 405.0)),
                Triple(daysAgoMs(16), 10_890, Pair(2.1, 218.0)), // partial top-up
                Triple(daysAgoMs(9), 11_760, Pair(3.7, 384.0)),
                Triple(daysAgoMs(2), 12_290, Pair(1.1, 114.0)),
            )
            sampleFills.forEachIndexed { i, (t, odo, pair) ->
                val full = i != 3
                care.addFill(
                    odometerTenths = odo,
                    litres = pair.first,
                    cost = pair.second,
                    full = full,
                    auto = false,
                    t = t,
                )
            }
        }

        // Populate service records & paper expiry dates so CareScreen shows realistic progress bars.
        val today = LocalDate.now()
        care.saveRecord(CareRecord(CareItem.ENGINE_OIL, everyKm = 3_000, doneOdometerTenths = 0))
        care.saveRecord(CareRecord(CareItem.BRAKES, everyKm = 6_000, doneOdometerTenths = 0))
        care.saveRecord(CareRecord(CareItem.AIR_FILTER, everyKm = 12_000, doneOdometerTenths = 0))
        care.saveRecord(CareRecord(CareItem.INSURANCE, everyKm = null, due = today.plusDays(142)))
        care.saveRecord(CareRecord(CareItem.PUC, everyKm = null, due = today.plusDays(48)))

        // Start live demo telemetry + navigation + weather + music so RideScreen renders ClusterFace.
        controller.setDemo(true)
        Log.i(TAG, "Demo state seeded at ${Instant.now()}")
    }

    private suspend fun clear() {
        controller.setDemo(false)
        rides.deleteDemo()
        Log.i(TAG, "Demo state cleared")
    }

    private companion object {
        const val TAG = "DemoSeed"
    }
}
