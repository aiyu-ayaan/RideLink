package com.aiyu.ridelink.service

import android.companion.CompanionDeviceService
import android.util.Log
import androidx.annotation.RequiresApi
import com.aiyu.ridelink.core.ClusterController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Android binds this when an associated scooter starts advertising (ignition on), even after the app was killed
 * (#94). Companion presence lets RideLink start its foreground service from the background, so this works with
 * battery optimisation on as well. Android 13+ routes the AssociationInfo and presence-event callbacks here by default.
 */
@RequiresApi(31)
@AndroidEntryPoint
class ScooterCompanionService : CompanionDeviceService() {
    @Inject lateinit var controller: ClusterController

    @Deprecated("Kept for Android 12; newer versions forward to it")
    override fun onDeviceAppeared(address: String) {
        // Presence is only observed while a session is wanted (NearbyReceiver.watch); this guards a late callback.
        if (ClusterService.running || controller.userStopped.value) return
        Log.i(TAG, "companion scooter appeared, starting ride session")
        controller.note("Scooter nearby (companion link), starting the ride session")
        runCatching { ClusterService.start(this) }.onFailure {
            Log.w(TAG, "start failed", it)
            NearbyReceiver.promptToConnect(this)
        }
    }

    @Deprecated("Kept for Android 12; the session ends itself after its idle timeout")
    override fun onDeviceDisappeared(address: String) = Unit

    private companion object {
        const val TAG = "ScooterCompanion"
    }
}
