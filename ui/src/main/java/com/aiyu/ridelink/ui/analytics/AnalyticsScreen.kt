package com.aiyu.ridelink.ui.analytics

import com.aiyu.ridelink.ui.nav.BottomBarSpacer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.aiyu.ridelink.core.settings.Bike
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiyu.ridelink.core.analytics.Bucket
import com.aiyu.ridelink.core.analytics.Period
import com.aiyu.ridelink.core.analytics.PeriodStats
import com.aiyu.ridelink.core.analytics.RideMath
import com.aiyu.ridelink.core.analytics.RideRecord
import com.aiyu.ridelink.core.analytics.RideSummary
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.care.moneyWhole
import com.aiyu.ridelink.ui.ride.Tile
import com.aiyu.ridelink.ui.ride.TileGrid
import com.aiyu.ridelink.ui.ride.TileSpec
import com.aiyu.ridelink.ui.theme.Dimens
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListScope
import com.aiyu.ridelink.ui.nav.AdaptiveTopAppBar
import com.aiyu.ridelink.ui.nav.PaneRow
import com.aiyu.ridelink.ui.nav.isTwoPane

private val Period.label
    get() = when (this) {
        Period.TODAY -> R.string.period_today
        Period.WEEK -> R.string.period_week
        Period.MONTH -> R.string.period_month
        Period.YEAR -> R.string.period_year
        Period.ALL -> R.string.period_all
    }

/** "in the last 7 days" etc., used under the hero number and in the change line. */
private val Period.span
    get() = when (this) {
        Period.TODAY -> R.string.span_today
        Period.WEEK -> R.string.span_week
        Period.MONTH -> R.string.span_month
        Period.YEAR -> R.string.span_year
        Period.ALL -> R.string.span_all
    }

@Composable
fun AnalyticsScreen(onOpenRide: (Long) -> Unit, onOpenHistory: () -> Unit, onOpenFuel: () -> Unit, vm: AnalyticsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val recording by vm.recording.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val bikes by vm.bikes.collectAsStateWithLifecycle()
    val bike by vm.bike.collectAsStateWithLifecycle()
    val fuel by vm.fuel.collectAsStateWithLifecycle()
    val daily by vm.daily.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri, context.contentResolver)
    }
    val s = state.stats
    val today = state.period == Period.TODAY

    Scaffold(
        topBar = {
            AdaptiveTopAppBar(
                title = { Text(stringResource(R.string.tab_analytics)) },
                // Stats are per scooter; name the one shown.
                subtitle = { bikes.firstOrNull { it.address == bike }?.let { Text(it.name ?: it.address) } },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.analytics_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.analytics_export)) },
                            enabled = state.hasAnyRide,
                            onClick = { menu = false; export.launch("ridelink-rides.csv") },
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.analytics_add_samples)) }, onClick = { menu = false; vm.addSampleRides() })
                        if (state.hasSamples) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.analytics_remove_samples)) }, onClick = { menu = false; vm.deleteSampleRides() })
                        }
                    }
                },
            )
        },
    ) { padding ->
        // Nothing ridden yet today: skip the empty charts and records, the list below says so.
        val hasCharts = state.hasAnyRide && !(today && s.rides == 0)
        val summary: LazyListScope.() -> Unit = {
            if (bikes.size > 1) item { BikePicker(bikes, bike, vm::pickBike) }
            item { PeriodPicker(state.period, vm::setPeriod) }
            if (recording) item { RecordingRow() }
            live?.let { l -> item { LiveRide(l) } }
            if (!state.hasAnyRide) {
                item { EmptyState(vm::addSampleRides) }
            } else {
                item { Hero(s, state.period, telemetry.odometerKm, live?.distanceKm?.takeIf { today && it > 0 }) }
                item { StatTiles(s) }
                fuel?.let { f -> item { FuelCard(f, onOpenFuel) } }
            }
        }
        val charts: LazyListScope.() -> Unit = {
            item { RidingCalendar(daily) }
            item {
                // One day has one bar per day; Today splits it by hour instead.
                if (today) ChartCard(stringResource(R.string.chart_distance_hours)) {
                    BarChart(
                        values = s.hourKm,
                        xLabels = (0 until 24).map { if (it % 6 == 0) hourLabel(it) else "" },
                        describe = { h -> stringResource(R.string.readout_distance, hourLabel(h), Fmt.km(s.hourKm[h])) },
                        idle = stringResource(R.string.readout_tap),
                        axisFormat = Fmt::tick,
                        description = stringResource(R.string.chart_distance_desc, Fmt.km(s.totalKm)),
                    )
                } else ChartCard(stringResource(R.string.chart_distance)) {
                    DistanceChart(s.buckets, state.period, state.rides, onOpenRide)
                }
            }
            // Oldest first, so each chart reads left to right; the newest 30 keep the bars tappable.
            val perRide = state.rides.take(RIDES_CHARTED).reversed()
            if (perRide.size >= 2) {
                item { ChartCard(stringResource(R.string.chart_each_ride)) { EachRideChart(perRide, onOpenRide) } }
                item {
                    RideTrend(R.string.chart_trend_mileage, stringResource(R.string.unit_kmpl), perRide, onOpenRide) { it.avgEconomy }
                }
                item {
                    RideTrend(R.string.chart_trend_speed, stringResource(R.string.dash_kmh), perRide, onOpenRide) { it.avgMovingSpeedKmh.takeIf { v -> v > 0 } }
                }
            }
            item {
                ChartCard(stringResource(R.string.chart_hours), stringResource(R.string.chart_hours_sub)) {
                    BarChart(
                        values = s.hourMinutes,
                        xLabels = (0 until 24).map { if (it % 6 == 0) hourLabel(it) else "" },
                        describe = { h -> stringResource(R.string.readout_hour, hourLabel(h), Fmt.minutes(s.hourMinutes[h])) },
                        idle = stringResource(R.string.readout_hour_idle, peakHour(s.hourMinutes)),
                        axisFormat = Fmt::tick,
                        description = stringResource(R.string.chart_hours_desc, peakHour(s.hourMinutes)),
                    )
                }
            }
            if (!today) item {
                ChartCard(stringResource(R.string.chart_weekdays)) {
                    val days = DayOfWeek.entries
                    val monday = LocalDate.now().with(DayOfWeek.MONDAY)
                    BarChart(
                        values = s.weekdayKm,
                        xLabels = days.map { Fmt.weekday(monday.plusDays(it.ordinal.toLong())) },
                        describe = { i -> stringResource(R.string.readout_weekday, Fmt.weekday(monday.plusDays(i.toLong())), Fmt.km(s.weekdayKm[i])) },
                        idle = stringResource(R.string.readout_tap),
                        axisFormat = Fmt::tick,
                        description = stringResource(R.string.chart_weekdays_desc),
                    )
                }
            }
            item {
                ChartCard(stringResource(R.string.chart_speed), stringResource(R.string.chart_speed_sub)) {
                    val labels = RideMath.SPEED_BANDS.mapIndexed { i, lo ->
                        RideMath.SPEED_BANDS.getOrNull(i + 1)?.let { "$lo-${it - 1}" } ?: "$lo+"
                    }
                    BarChart(
                        values = s.speedBandMinutes,
                        xLabels = labels,
                        describe = { i -> stringResource(R.string.readout_speed, labels[i], Fmt.minutes(s.speedBandMinutes[i])) },
                        idle = stringResource(R.string.readout_tap),
                        axisFormat = Fmt::tick,
                        description = stringResource(R.string.chart_speed_desc),
                    )
                }
            }
        }
        val rideList: LazyListScope.() -> Unit = {
            item {
                Text(
                    stringResource(if (today) R.string.todays_rides else R.string.recent_rides),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = Dimens.gutter, vertical = Dimens.sm),
                )
            }
            if (today && state.rides.isEmpty()) item {
                Text(
                    stringResource(R.string.today_none),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.gutter),
                )
            }
            items(if (today) state.rides else recent, key = { it.id }) { r -> RideRow(r, onStar = { vm.setStarred(r.id, it) }) { onOpenRide(r.id) } }
            item {
                FilledTonalButton(onClick = onOpenHistory, modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth()) {
                    Text(stringResource(R.string.see_all_rides))
                }
            }
        }
        val paneEnd: LazyListScope.() -> Unit = {
            item { Spacer(Modifier.height(Dimens.xl)) }
            item { BottomBarSpacer() }
        }
        if (isTwoPane() && hasCharts) {
            // Numbers and rides on the start side, every chart beside them.
            PaneRow(Modifier.padding(padding)) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
                    summary()
                    item { Records(s, onOpenRide) }
                    rideList()
                    paneEnd()
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
                    charts()
                    paneEnd()
                }
            }
        } else LazyColumn(
            Modifier.padding(padding).fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = Dimens.contentMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            summary()
            if (state.hasAnyRide) {
                if (hasCharts) {
                    charts()
                    item { Records(s, onOpenRide) }
                }
                rideList()
                paneEnd()
            }
        }
    }
}

private fun hourLabel(h: Int): String = LocalTime.of(h, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

private fun peakHour(minutes: List<Double>): String =
    minutes.indices.maxByOrNull { minutes[it] }?.takeIf { minutes[it] > 0 }?.let(::hourLabel) ?: "--"

@Composable
internal fun PeriodPicker(current: Period, onPick: (Period) -> Unit) {
    // Five labels do not fit one screen at large font sizes: never wrap a label, scroll the row instead.
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        Period.entries.forEachIndexed { i, p ->
            ToggleButton(
                checked = p == current,
                onCheckedChange = { onPick(p) },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    Period.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(stringResource(p.label), maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun BikePicker(bikes: List<Bike>, current: String?, onPick: (String) -> Unit) {
    Row(
        Modifier.padding(horizontal = Dimens.gutter).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
    ) {
        bikes.forEach { b ->
            FilterChip(
                selected = b.address == current,
                onClick = { onPick(b.address) },
                label = { Text(b.name ?: b.address) },
                leadingIcon = { Icon(Icons.Rounded.TwoWheeler, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
    }
}

@Composable
private fun RecordingRow() {
    Row(Modifier.padding(horizontal = Dimens.gutter), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
        Text(stringResource(R.string.analytics_recording), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = Dimens.sm))
    }
}

@Composable
private fun EmptyState(onSamples: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.xl), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            Icon(Icons.Rounded.QueryStats, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Text(stringResource(R.string.analytics_empty_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.analytics_empty_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = onSamples, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.analytics_add_samples)) }
        }
    }
}

/** The one hero number per view: distance in the period, with the change against the period before. */
@Composable
private fun Hero(s: PeriodStats, period: Period, odometerKm: Double?, liveKm: Double?) {
    val on = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.xl)) {
            Text(stringResource(R.string.hero_distance, stringResource(period.span)), style = MaterialTheme.typography.labelLarge, color = on)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.km(s.totalKm + (liveKm ?: 0.0)), style = MaterialTheme.typography.displayMedium, color = on)
                Text(" " + stringResource(R.string.unit_km), style = MaterialTheme.typography.titleMedium, color = on, modifier = Modifier.padding(bottom = Dimens.sm))
            }
            Sparkline(
                if (period == Period.TODAY) s.hourKm else s.buckets.map { it.km },
                on,
                Modifier.padding(vertical = Dimens.sm),
            )
            s.change?.let { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Direction icon carries the sign; distance up is neither good nor bad, so no status color.
                    val icon = when {
                        c > 0.02 -> Icons.AutoMirrored.Rounded.TrendingUp
                        c < -0.02 -> Icons.AutoMirrored.Rounded.TrendingDown
                        else -> Icons.AutoMirrored.Rounded.TrendingFlat
                    }
                    Icon(icon, contentDescription = null, tint = on, modifier = Modifier.size(20.dp))
                    Text(
                        if (period == Period.TODAY) stringResource(R.string.hero_change_today, Fmt.percent(c))
                        else stringResource(R.string.hero_change, Fmt.percent(c), stringResource(period.span)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = on,
                        modifier = Modifier.padding(start = Dimens.xs),
                    )
                }
            }
            if (liveKm != null) {
                Text(stringResource(R.string.hero_live, Fmt.km(liveKm)), style = MaterialTheme.typography.bodyMedium, color = on)
            }
            if (odometerKm != null) {
                Text(stringResource(R.string.hero_odometer, Fmt.one(odometerKm)), style = MaterialTheme.typography.bodyMedium, color = on)
            }
        }
    }
}

/** Totals of the ride being recorded, refreshed every sample (5 s). */
@Composable
private fun LiveRide(l: RideSummary) {
    val kmh = stringResource(R.string.dash_kmh)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.lg), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            Text(stringResource(R.string.live_title), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Text(stringResource(R.string.live_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
            TileGrid(
                listOf(
                    TileSpec(stringResource(R.string.chart_distance), Fmt.km(l.distanceKm), stringResource(R.string.unit_km)),
                    TileSpec(stringResource(R.string.stat_time), Fmt.duration(l.movingS.toLong())),
                    TileSpec(stringResource(R.string.stat_avg_speed), Fmt.whole(l.avgMovingSpeedKmh), kmh),
                    TileSpec(stringResource(R.string.stat_top_speed), l.maxSpeedKmh.toString(), kmh),
                ),
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun StatTiles(s: PeriodStats) {
    val c = MaterialTheme.colorScheme.onSurface
    val km = stringResource(R.string.unit_km)
    val kmh = stringResource(R.string.dash_kmh)
    Column(Modifier.padding(horizontal = Dimens.gutter), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
        TileGrid(
            listOf(
                TileSpec(stringResource(R.string.stat_rides), s.rides.toString(), icon = Icons.Rounded.TwoWheeler),
                TileSpec(stringResource(R.string.stat_time), Fmt.duration(s.movingS), icon = Icons.Rounded.Schedule),
                TileSpec(stringResource(R.string.stat_avg_speed), Fmt.whole(s.avgSpeedKmh), kmh, Icons.Rounded.Speed),
                TileSpec(stringResource(R.string.stat_top_speed), s.topSpeedKmh.toString(), kmh, Icons.Rounded.Bolt),
                TileSpec(stringResource(R.string.stat_mileage), s.avgEconomy?.let(Fmt::one), stringResource(R.string.unit_kmpl), Icons.Rounded.LocalGasStation),
                TileSpec(stringResource(R.string.stat_per_ride), if (s.rides > 0) Fmt.km(s.totalKm / s.rides) else null, km, Icons.Rounded.Straighten),
            ),
            c,
        )
    }
}

/** The period's fuel stops from the fuel log; opens the Fuel page. */
@Composable
private fun FuelCard(f: PeriodFuel, onOpen: () -> Unit) {
    val on = MaterialTheme.colorScheme.onSecondaryContainer
    val s = f.summary
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(Dimens.lg), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalGasStation, contentDescription = null, tint = on)
                Text(
                    stringResource(R.string.fuel_title),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = on,
                    modifier = Modifier.weight(1f).padding(start = Dimens.sm),
                )
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = on)
            }
            if (s.fills == 0) Text(stringResource(R.string.fuel_none_in_period), style = MaterialTheme.typography.bodyMedium, color = on)
            TileGrid(
                listOf(
                    TileSpec(stringResource(R.string.care_stat_spent), s.spent.takeIf { it > 0 }?.let(::moneyWhole)),
                    TileSpec(stringResource(R.string.care_stat_litres), s.litres.takeIf { it > 0 }?.let(Fmt::one), stringResource(R.string.unit_litre)),
                    TileSpec(stringResource(R.string.care_stat_fills), s.fills.takeIf { it > 0 }?.toString()),
                    TileSpec(stringResource(R.string.care_mileage), f.kmpl?.let(Fmt::one), stringResource(R.string.unit_kmpl)),
                ),
                on,
            )
        }
    }
}

/** The last 18 weeks of riding as a day grid; not tied to the period, so habits show at any zoom. */
@Composable
private fun RidingCalendar(days: Map<LocalDate, Double>) {
    val today = LocalDate.now()
    val weeks = 18
    val start = today.with(DayOfWeek.MONDAY).minusWeeks(weeks - 1L)
    val active = days.count { (d, km) -> d >= start && km > 0 }
    val monday = today.with(DayOfWeek.MONDAY)
    ChartCard(stringResource(R.string.chart_calendar), stringResource(R.string.chart_calendar_sub)) {
        CalendarHeatmap(
            days = days,
            today = today,
            weeks = weeks,
            describe = { d, km ->
                if (km > 0) stringResource(R.string.readout_distance, Fmt.day(d), Fmt.km(km)) else stringResource(R.string.readout_no_ride, Fmt.day(d))
            },
            idle = stringResource(R.string.readout_calendar_idle, active),
            description = stringResource(R.string.chart_calendar_desc, active, weeks),
            rowLabel = { Fmt.weekday(monday.plusDays(it.toLong())) },
            monthLabel = { Fmt.monthShort(it) },
        )
    }
}

@Composable
internal fun ChartCard(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.lg)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Dimens.md))
            content()
        }
    }
}

/** Tapping a bar offers that day's (or month's) rides. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DistanceChart(buckets: List<Bucket>, period: Period, rides: List<RideRecord>, onOpenRide: (Long) -> Unit) {
    val values = buckets.map { it.km }
    val labels = buckets.mapIndexed { i, b ->
        when {
            b.monthly -> if (buckets.size <= 12 || i % 3 == 0) Fmt.monthShort(b.start) else ""
            period == Period.WEEK -> Fmt.weekday(b.start)
            else -> if ((buckets.size - 1 - i) % 7 == 0) Fmt.dayNumber(b.start) else ""
        }
    }
    fun ridesIn(b: Bucket) = rides.filter { r ->
        val day = Instant.ofEpochMilli(r.summary.start).atZone(ZoneId.systemDefault()).toLocalDate()
        if (b.monthly) YearMonth.from(day) == YearMonth.from(b.start) else day == b.start
    }
    var opened by remember { mutableStateOf<Bucket?>(null) }
    val best = buckets.maxByOrNull { it.km }?.takeIf { it.km > 0 }
    BarChart(
        values = values,
        xLabels = labels,
        describe = { i ->
            val b = buckets[i]
            stringResource(R.string.readout_distance, if (b.monthly) Fmt.monthYear(b.start) else Fmt.day(b.start), Fmt.km(b.km))
        },
        idle = best?.let {
            stringResource(R.string.readout_best, if (it.monthly) Fmt.monthYear(it.start) else Fmt.day(it.start), Fmt.km(it.km))
        } ?: stringResource(R.string.readout_tap),
        axisFormat = Fmt::tick,
        description = stringResource(R.string.chart_distance_desc, Fmt.km(values.sum())),
        valueLabel = { i -> Fmt.km(values[i]) },
        footer = { i ->
            if (ridesIn(buckets[i]).isNotEmpty()) {
                TextButton(onClick = { opened = buckets[i] }) { Text(stringResource(R.string.chart_see_rides)) }
            }
        },
    )
    opened?.let { b ->
        ModalBottomSheet(onDismissRequest = { opened = null }) {
            LazyColumn {
                items(ridesIn(b), key = { it.id }) { r ->
                    RideRow(r, onStar = null) {
                        opened = null
                        onOpenRide(r.id)
                    }
                }
                item { Spacer(Modifier.height(Dimens.xl)) }
            }
        }
    }
}

/** Distance of each ride in the period; the selected bar opens its ride. */
@Composable
private fun EachRideChart(rides: List<RideRecord>, onOpenRide: (Long) -> Unit) {
    val values = rides.map { it.summary.distanceKm }
    val zone = ZoneId.systemDefault()
    fun date(r: RideRecord) = Fmt.dayNumber(Instant.ofEpochMilli(r.summary.start).atZone(zone).toLocalDate())
    BarChart(
        values = values,
        xLabels = rides.mapIndexed { i, r -> if (i == 0 || i == rides.lastIndex) date(r) else "" },
        describe = { i -> stringResource(R.string.readout_distance, Fmt.dateTime(rides[i].summary.start), Fmt.km(values[i])) },
        idle = stringResource(R.string.readout_tap),
        axisFormat = Fmt::tick,
        description = stringResource(R.string.chart_distance_desc, Fmt.km(values.sum())),
        valueLabel = { i -> Fmt.km(values[i]) },
        footer = { i -> TextButton(onClick = { onOpenRide(rides[i].id) }) { Text(stringResource(R.string.chart_open_ride)) } },
    )
}

/** One number per ride over the period; left out until two rides have it. The selected point opens its ride. */
@Composable
private fun RideTrend(title: Int, unit: String, rides: List<RideRecord>, onOpenRide: (Long) -> Unit, value: (RideSummary) -> Double?) {
    val points = rides.mapNotNull { r -> value(r.summary)?.let { r.summary.start to it } }
    if (points.size < 2) return
    val name = stringResource(title)
    val peak = points.maxOf { it.second }
    val zone = ZoneId.systemDefault()
    ChartCard(name) {
        LineChart(
            points = points,
            xLabel = { t -> Fmt.dayNumber(Instant.ofEpochMilli(t).atZone(zone).toLocalDate()) },
            describe = { t, v -> stringResource(R.string.readout_series, Fmt.dateTime(t), Fmt.one(v), unit) },
            idle = stringResource(R.string.readout_series_idle, Fmt.one(peak), unit),
            axisFormat = Fmt::tick,
            description = stringResource(R.string.chart_trend_desc, name, Fmt.one(peak), unit),
            ring = MaterialTheme.colorScheme.surfaceContainerLow,
            valueLabel = { v -> "${Fmt.one(v)} $unit" },
            footer = { t ->
                rides.firstOrNull { it.summary.start == t }?.let { r ->
                    TextButton(onClick = { onOpenRide(r.id) }) { Text(stringResource(R.string.chart_open_ride)) }
                }
            },
        )
    }
}

@Composable
private fun Records(s: PeriodStats, onOpen: (Long) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(horizontal = Dimens.gutter).fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = Dimens.sm)) {
            Text(
                stringResource(R.string.records_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.padding(horizontal = Dimens.lg, vertical = Dimens.sm),
            )
            s.longestRide?.let { r ->
                RecordRow(Icons.Rounded.Straighten, stringResource(R.string.record_longest), "${Fmt.km(r.summary.distanceKm)} ${stringResource(R.string.unit_km)}", Fmt.dateTime(r.summary.start)) { onOpen(r.id) }
            }
            s.fastestRide?.let { r ->
                RecordRow(Icons.Rounded.Speed, stringResource(R.string.record_fastest), "${r.summary.maxSpeedKmh} ${stringResource(R.string.dash_kmh)}", Fmt.dateTime(r.summary.start)) { onOpen(r.id) }
            }
            s.bestEconomyRide?.let { r ->
                RecordRow(Icons.Rounded.LocalGasStation, stringResource(R.string.record_mileage), "${Fmt.one(r.summary.avgEconomy ?: 0.0)} ${stringResource(R.string.unit_kmpl)}", Fmt.dateTime(r.summary.start)) { onOpen(r.id) }
            }
            RecordRow(
                Icons.Rounded.LocalFireDepartment,
                stringResource(R.string.record_streak),
                stringResource(R.string.record_streak_value, s.longestStreakDays),
                stringResource(R.string.record_active_days, s.activeDays),
                null,
            )
        }
    }
}

@Composable
private fun RecordRow(icon: ImageVector, title: String, value: String, detail: String, onClick: (() -> Unit)?) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Text(value, style = MaterialTheme.typography.titleMedium) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

/** Bars stay wide enough to tap at this many rides. */
private const val RIDES_CHARTED = 30
