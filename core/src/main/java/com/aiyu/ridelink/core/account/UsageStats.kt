package com.aiyu.ridelink.core.account

import android.content.Context
import com.aiyu.ridelink.core.settings.SettingsRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aiyuayaan.dwell.Dwell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts Dwell and keeps it and Firebase Analytics in line with Settings -> Analytics & feedback -> Usage statistics
 * (on by default). Dwell reads `assets/dwell-services.json`; without that file it records nothing.
 */
@Singleton
class UsageStats @Inject constructor(@ApplicationContext private val context: Context, private val settings: SettingsRepository) {
    /** Main thread, from Application.onCreate: Dwell asks to be started there. */
    fun start() {
        Dwell.start(context)
        // A build without google-services.json has no Firebase app and nothing to switch.
        val firebase = FirebaseApp.getApps(context).isNotEmpty()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            settings.settings.map { it.usageStats }.distinctUntilChanged().collect {
                if (firebase) FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(it)
                tellDwell(it)
            }
        }
    }

    /** Dwell wants the answer only when it changes, not at each start. Not backed up: a new phone tells it again. */
    private fun tellDwell(on: Boolean) {
        // Without the connect file the call goes nowhere and must not count as told.
        if (context.assets.list("")?.contains("dwell-services.json") != true) return
        val told = File(context.noBackupFilesDir, "dwell_consent")
        if (told.exists() && told.readText() == on.toString()) return
        Dwell.setConsent(on)
        told.writeText(on.toString())
    }
}
