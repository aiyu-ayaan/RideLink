package com.aiyu.ridelink.core.account

import com.aiyu.ridelink.core.protocol.ClusterModel
import com.aiyu.ridelink.core.settings.Settings
import io.github.aiyuayaan.dwell.Dwell

/**
 * Every Dwell event and field, in one place; each one is described in the Dwell admin app. Only app usage goes out:
 * never distances, speeds, places, addresses, names or numbers. Nothing is recorded without consent ([UsageStats]).
 */
object Track {
    fun screen(name: String) = send("screen_viewed", "screen" to name)

    fun scooterPaired(model: ClusterModel?, virtual: Boolean) = send("scooter_paired", *scooter(model, virtual))

    fun scooterConnected(model: ClusterModel?, virtual: Boolean, s: Settings, savedScooters: Int) = send(
        "scooter_connected",
        *scooter(model, virtual),
        "navigation" to s.forwardNavigation,
        "calls" to s.forwardCalls,
        "messages" to s.messageAlerts,
        "weather" to s.showWeather,
        "music" to s.showMusic,
        "ride_recording" to s.recordRides,
        "saved_scooters" to savedScooters,
        "backup_frequency" to s.backupFrequency.name,
        "language" to (s.languageTag ?: "system"),
    )

    fun navigationStarted(model: ClusterModel?, virtual: Boolean) = send("navigation_started", *scooter(model, virtual))

    fun callShown(model: ClusterModel?, virtual: Boolean) = send("call_shown", *scooter(model, virtual))

    fun rideRecorded(model: ClusterModel?, virtual: Boolean) = send("ride_recorded", *scooter(model, virtual))

    fun backupFinished(result: String, mode: String) = send("backup_finished", "result" to result, "mode" to mode)

    fun signedIn() = send("signed_in")

    fun feedbackSent(kind: String, score: Int?) =
        send("feedback_sent", *listOfNotNull("kind" to kind, score?.let { "score" to it }).toTypedArray())

    private fun scooter(model: ClusterModel?, virtual: Boolean): Array<Pair<String, Any>> =
        arrayOf("model" to (model?.name ?: "unknown"), "family" to (model?.family?.name ?: "unknown"), "virtual" to virtual)

    private fun send(name: String, vararg fields: Pair<String, Any>) = Dwell.track(name, mapOf(*fields))
}
