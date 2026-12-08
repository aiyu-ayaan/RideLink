package com.aiyu.ridelink.ui.analytics

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aiyu.ridelink.core.ClusterController
import com.aiyu.ridelink.core.protocol.DisplayTelemetry
import com.aiyu.ridelink.core.analytics.Period
import com.aiyu.ridelink.core.analytics.PeriodStats
import com.aiyu.ridelink.core.analytics.RideMath
import com.aiyu.ridelink.core.analytics.RideRecord
import com.aiyu.ridelink.core.analytics.RideRecorder
import com.aiyu.ridelink.core.analytics.RideSample
import com.aiyu.ridelink.core.analytics.RideStore
import com.aiyu.ridelink.core.analytics.RideSummary
import com.aiyu.ridelink.core.analytics.RideTurn
import com.aiyu.ridelink.core.care.CareMath
import com.aiyu.ridelink.core.care.CareStore
import com.aiyu.ridelink.core.care.FuelSummary
import com.aiyu.ridelink.core.settings.GarageStore
import com.aiyu.ridelink.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Everything the Analytics tab shows for the chosen period. */
data class AnalyticsState(
    val period: Period,
    val stats: PeriodStats,
    /** Rides in the period, newest first. */
    val rides: List<RideRecord>,
    val hasAnyRide: Boolean,
    val hasSamples: Boolean,
)

/** Fuel log of the period: [summary] of its fuel stops, [kmpl] the log's real mileage over all time. */
data class PeriodFuel(val summary: FuelSummary, val kmpl: Double?)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val store: RideStore,
    private val recorder: RideRecorder,
    private val controller: ClusterController,
    private val garage: GarageStore,
    private val settings: SettingsRepository,
    care: CareStore,
) : ViewModel() {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val period = MutableStateFlow(Period.WEEK)

    val bikes = garage.bikes

    /** Picked on the Analytics tab; null follows the scooter selected on the Ride tab. */
    private val picked = MutableStateFlow<String?>(null)

    /** The scooter whose rides are shown; null when none is paired (then every ride shows). */
    val bike: StateFlow<String?> = combine(settings.settings.map { it.deviceAddress }, picked) { selected, p -> p ?: selected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pickBike(address: String) { picked.value = address }

    private fun RideRecord.shown(bike: String?) = bike == null || this.bike == null || this.bike == bike

    val telemetry = controller.telemetry
    val recording = recorder.recording

    /** The ride being recorded, when it belongs to the scooter shown here. */
    val live: StateFlow<RideSummary?> = combine(recorder.live, bike, settings.settings.map { it.deviceAddress }) { l, b, selected ->
        l.takeIf { b == null || b == selected }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val state: StateFlow<AnalyticsState> = combine(store.rides, period, bike) { all, p, b -> build(all.filter { it.shown(b) }, p) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), build(emptyList(), Period.WEEK))

    private fun build(all: List<RideRecord>, p: Period): AnalyticsState {
        val today = LocalDate.now(zone)
        val first = p.days?.let { today.minusDays(it - 1L) }
        val inPeriod = all.filter { r ->
            first == null || !Instant.ofEpochMilli(r.summary.start).atZone(zone).toLocalDate().isBefore(first)
        }
        return AnalyticsState(p, RideMath.stats(all, p, today, zone), inPeriod, all.isNotEmpty(), all.any { it.demo })
    }

    /** km per day over all rides of the shown scooter, for the riding calendar. */
    val daily: StateFlow<Map<LocalDate, Double>> = combine(store.rides, bike) { all, b -> RideMath.dailyKm(all.filter { it.shown(b) }, zone) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * Fuel stops in the period. The fuel log is kept for the selected scooter only, so null while another one is shown,
     * for an EV, or with nothing logged.
     */
    val fuel: StateFlow<PeriodFuel?> = combine(care.fills, period, bike, settings.settings) { fills, p, b, s ->
        if (fills.isEmpty() || b != s.deviceAddress || !controller.currentModel().capabilities.fuel) return@combine null
        val first = p.days?.let { LocalDate.now(zone).minusDays(it - 1L) }
        val inPeriod = fills.filter { first == null || !Instant.ofEpochMilli(it.t).atZone(zone).toLocalDate().isBefore(first) }
        PeriodFuel(CareMath.summary(inPeriod, emptyList()), CareMath.averageKmpl(CareMath.spans(fills)))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPeriod(p: Period) { period.value = p }
    fun addSampleRides() = recorder.addSampleRides()
    fun deleteSampleRides() = viewModelScope.launch { store.deleteDemo() }
    fun delete(id: Long) = viewModelScope.launch { store.delete(id) }
    fun rename(id: Long, name: String?) = viewModelScope.launch { store.rename(id, name) }
    fun setStarred(id: Long, starred: Boolean) = viewModelScope.launch { store.setStarred(id, starred) }

    /** The newest rides of the shown scooter, for the "Recent rides" list under the stats. */
    val recent: StateFlow<List<RideRecord>> = combine(store.rides, bike) { all, b -> all.filter { it.shown(b) }.take(RECENT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Samples store raw fuel steps (older rides the raw display byte); both become the display's 5-bar gauge. */
    suspend fun samples(id: Long): List<RideSample> {
        val bike = store.rides.value.firstOrNull { it.id == id }?.bike
        val model = garage.bikes.value.firstOrNull { it.address == bike }?.model ?: controller.currentModel()
        val bars = settings.current().fuelGaugeBars ?: model.fuelGaugeBars
        return store.samples(id).map { s -> s.copy(fuel = DisplayTelemetry(fuelLevel = s.fuel).fuelGauge(model, bars)) }
    }
    suspend fun turns(id: Long): List<RideTurn> = store.turns(id)

    /** Every stored ride, unfiltered by period: a ride opened from the records may be older than the period. */
    val allRides = store.rides

    private companion object {
        const val RECENT = 5
    }

    fun exportCsv(uri: Uri, resolver: ContentResolver) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            val b = bike.value
            resolver.openOutputStream(uri)?.bufferedWriter()?.use { out -> store.exportCsv(out, zone) { it.shown(b) } }
        }
    }
}
