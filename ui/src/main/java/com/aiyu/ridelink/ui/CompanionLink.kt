package com.aiyu.ridelink.ui

import android.bluetooth.le.ScanFilter
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Android companion device link (#94). Once the scooter is associated and observed, Android starts
 * `ScooterCompanionService` when it advertises and lets RideLink start its foreground service from the background,
 * which outlasts OEM app killers better than the PendingIntent scan alone. Android 12+ (presence observing).
 */
internal fun Context.companionSupported() =
    Build.VERSION.SDK_INT >= 31 && packageManager.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)

@Suppress("DEPRECATION") // getAssociations: MAC strings on every supported version.
internal fun Context.companionLinked(address: String) =
    companionSupported() && getSystemService(CompanionDeviceManager::class.java)?.associations.orEmpty().any { it.equals(address, ignoreCase = true) }

/**
 * Returns a function that asks Android to associate an address; the system sheet finds the scooter while it
 * advertises (ignition on, not connected). [onResult] gets true once associated; the ride service arms presence
 * observing when its session runs (NearbyReceiver.watch), so linking never starts a session by itself.
 */
@Composable
internal fun rememberCompanionLinker(onResult: (Boolean) -> Unit): (String) -> Unit {
    val context = LocalContext.current
    val done = rememberUpdatedState(onResult)
    val pending = remember { arrayOfNulls<String>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        done.value(r.resultCode == android.app.Activity.RESULT_OK && pending[0] != null)
    }
    return remember(launcher) {
        { address ->
            pending[0] = address
            val request = AssociationRequest.Builder()
                .addDeviceFilter(BluetoothLeDeviceFilter.Builder().setScanFilter(ScanFilter.Builder().setDeviceAddress(address).build()).build())
                .setSingleDevice(true)
                .build()
            val callback = object : CompanionDeviceManager.Callback() {
                @Deprecated("Android 13+ calls onAssociationPending, which forwards here by default")
                override fun onDeviceFound(chooser: IntentSender) {
                    launcher.launch(IntentSenderRequest.Builder(chooser).build())
                }
                override fun onFailure(error: CharSequence?) = done.value(false)
            }
            val cdm = context.getSystemService(CompanionDeviceManager::class.java)
            @Suppress("DEPRECATION") // The Handler form works on every version; the Executor form needs 33.
            if (cdm == null) done.value(false) else cdm.associate(request, callback, Handler(Looper.getMainLooper()))
        }
    }
}
