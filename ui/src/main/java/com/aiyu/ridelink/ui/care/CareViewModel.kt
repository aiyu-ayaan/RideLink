package com.aiyu.ridelink.ui.care

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aiyu.ridelink.core.ClusterController
import com.aiyu.ridelink.core.analytics.Period
import com.aiyu.ridelink.core.care.CareItem
import com.aiyu.ridelink.core.care.CareMath
import com.aiyu.ridelink.core.care.CareRecord
import com.aiyu.ridelink.core.care.CareStatus
import com.aiyu.ridelink.core.care.CareStore
import com.aiyu.ridelink.core.care.Fill
import com.aiyu.ridelink.core.care.FuelSummary
import com.aiyu.ridelink.core.care.Tank
import com.aiyu.ridelink.core.settings.Settings
import com.aiyu.ridelink.core.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** Everything the Fuel and service page and the Ride screen card show. */
data class CareUi(
    val fills: List<Fill> = emptyList(),
    val spans: List<CareMath.Span> = emptyList(),
    /** Distance ridden on each fill, newest first like [fills]. */
    val tanks: List<Tank> = emptyList(),
    val summary: FuelSummary = CareMath.summary(emptyList(), emptyList()),
    val statuses: List<CareStatus> = emptyList(),
    /** Live from the display, else the last saved reading of this bike. */
    val odometerTenths: Int? = null,
    /** Electric scooter: no fuel log or fuel alerts, EV care items only. */
    val ev: Boolean = false,
) {
    val averageKmpl get() = CareMath.averageKmpl(spans)
    val lastKmpl get() = spans.lastOrNull()?.kmpl
    /** km on the newest fill so far. */
    val sinceFillKm get() = tanks.firstOrNull()?.km
    val costPerKm get() = CareMath.costPerKm(spans)
    /** A refuel RideLink found that still has no litres. */
    val pendingRefuel get() = fills.firstOrNull { it.auto && it.litres == null }
}

/** The Fuel page for one period: stops made in it, with their distances and the mileage spans they close. */
data class FuelView(
    val period: Period = Period.MONTH,
    val tanks: List<Tank> = emptyList(),
    val spans: List<CareMath.Span> = emptyList(),
    val summary: FuelSummary = CareMath.summary(emptyList(), emptyList()),
    /** Money per month, oldest first: 12 months for Year and All, else 6. */
    val spend: List<Pair<YearMonth, Double>> = emptyList(),
) {
    val averageKmpl get() = CareMath.averageKmpl(spans)
    val costPerKm get() = CareMath.costPerKm(spans)
}

@HiltViewModel
class CareViewModel @Inject constructor(
    private val store: CareStore,
    private val controller: ClusterController,
    private val repo: SettingsRepository,
) : ViewModel() {
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    val ui: StateFlow<CareUi> = combine(store.fills, store.records, store.reading, controller.telemetry) { fills, records, reading, t ->
        val odo = t.odometerTenths ?: reading?.odometerTenths
        val ev = !controller.currentModel().capabilities.fuel
        val tanks = CareMath.tanks(fills, odo)
        CareUi(
            fills = fills,
            spans = CareMath.spans(fills),
            tanks = tanks,
            summary = CareMath.summary(fills, tanks),
            statuses = records.filter { !ev || it.item.forEv }.map { CareMath.status(it, odo, LocalDate.now()) },
            odometerTenths = odo,
            ev = ev,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CareUi())

    private val period = MutableStateFlow(Period.MONTH)
    fun setPeriod(p: Period) { period.value = p }

    val fuel: StateFlow<FuelView> = combine(ui, period) { u, p -> fuelView(u, p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FuelView())

    private fun fuelView(u: CareUi, p: Period): FuelView {
        val zone = ZoneId.systemDefault()
        val first = p.days?.let { LocalDate.now(zone).minusDays(it - 1L) }
        // Distances come from the whole log (a stop ends at the next one), then the period picks the stops.
        val tanks = u.tanks.filter { first == null || !Instant.ofEpochMilli(it.fill.t).atZone(zone).toLocalDate().isBefore(first) }
        val ends = tanks.map { it.fill.odometerTenths }.toSet()
        return FuelView(
            period = p,
            tanks = tanks,
            spans = u.spans.filter { it.toTenths in ends },
            summary = CareMath.summary(tanks.map { it.fill }, tanks),
            spend = CareMath.monthlySpend(u.fills, YearMonth.now(zone), if (p == Period.YEAR || p == Period.ALL) 12 else 6, zone),
        )
    }

    fun addFill(f: Fill) = viewModelScope.launch { store.addFill(f.odometerTenths, f.litres, f.cost, f.full, auto = false, t = f.t) }

    fun updateFill(f: Fill) = viewModelScope.launch { store.updateFill(f) }
    fun deleteFill(id: Long) = viewModelScope.launch { store.deleteFill(id) }
    fun save(r: CareRecord) = viewModelScope.launch { store.saveRecord(r) }
    fun setDue(item: CareItem, date: LocalDate?) = viewModelScope.launch {
        val r = store.records.value.first { it.item == item }
        store.saveRecord(r.copy(due = date))
    }

    fun setRefuelDetect(on: Boolean) = viewModelScope.launch { repo.setRefuelDetect(on) }
    fun setLowFuelAlert(on: Boolean) = viewModelScope.launch { repo.setLowFuelAlert(on) }
    fun setLowFuelKm(km: Int) = viewModelScope.launch { repo.setLowFuelKm(km) }
    fun setCareReminders(on: Boolean) = viewModelScope.launch { repo.setCareReminders(on) }
}
