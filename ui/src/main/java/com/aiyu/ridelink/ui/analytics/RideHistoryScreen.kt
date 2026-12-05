package com.aiyu.ridelink.ui.analytics

import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDateRangePickerState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiyu.ridelink.core.analytics.Period
import com.aiyu.ridelink.core.analytics.RideFilter
import com.aiyu.ridelink.core.analytics.RideRecord
import com.aiyu.ridelink.core.analytics.RideSort
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.theme.Dimens
import com.aiyu.ridelink.ui.update.BackButton
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.aiyu.ridelink.ui.nav.AdaptiveTopAppBar
import com.aiyu.ridelink.ui.nav.PaneRow
import com.aiyu.ridelink.ui.nav.isTwoPane
import com.aiyu.ridelink.ui.nav.adaptiveScrollBehavior

/** The rider's name for the ride, else "From A to B" / "Around A" from where it started and ended, else the date. */
@Composable
internal fun rideTitle(r: RideRecord): String {
    r.name?.let { return it }
    val from = r.fromPlace
    val to = r.toPlace
    return when {
        from != null && to != null && from != to -> stringResource(R.string.ride_from_to, from, to)
        from != null && to != null -> stringResource(R.string.ride_around, from)
        from != null -> stringResource(R.string.ride_from, from)
        to != null -> stringResource(R.string.ride_around, to)
        else -> Fmt.dateTime(r.summary.start)
    }
}

/** One ride in a list: title, date when the title is not the date, stats, sample tag and a star toggle. */
@Composable
internal fun RideRow(r: RideRecord, onStar: ((Boolean) -> Unit)?, onClick: () -> Unit) {
    val s = r.summary
    val title = rideTitle(r)
    val date = Fmt.dateTime(s.start)
    ListItem(
        overlineContent = if (title != date) ({ Text(date) }) else null,
        headlineContent = { Text(title, maxLines = 2) },
        supportingContent = {
            Text(stringResource(R.string.ride_row, Fmt.km(s.distanceKm), Fmt.duration(s.movingS.toLong()), Fmt.whole(s.avgMovingSpeedKmh), s.maxSpeedKmh))
        },
        leadingContent = { Icon(Icons.Rounded.TwoWheeler, contentDescription = null) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (r.demo) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            stringResource(R.string.analytics_sample),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                        )
                    }
                }
                if (onStar != null) StarToggle(r.starred, onStar)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
internal fun StarToggle(starred: Boolean, onChange: (Boolean) -> Unit) {
    IconToggleButton(checked = starred, onCheckedChange = onChange) {
        Icon(
            if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = stringResource(if (starred) R.string.ride_unstar else R.string.ride_star),
            tint = if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Every ride of the selected scooter, 20 at a time: search, quick filter chips (period, starred, with a Maps
 * route) and a Filters sheet for distance, top speed, sample rides and sort order.
 */
@Composable
fun RideHistoryScreen(onBack: () -> Unit, onOpenRide: (Long) -> Unit, vm: RideHistoryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val scroll = adaptiveScrollBehavior()

    // Next page when the last few rows come into view.
    val current by rememberUpdatedState(state)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= list.layoutInfo.totalItemsCount - PREFETCH && !current.endReached) vm.loadMore()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            AdaptiveTopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        val searchField: @Composable () -> Unit = {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { vm.setFilter(filter.copy(query = it)) },
                    placeholder = { Text(stringResource(R.string.history_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filter.query.isNotEmpty()) IconButton(onClick = { vm.setFilter(filter.copy(query = "")) }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.history_clear_search))
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter, vertical = Dimens.sm),
                )
        }
        val rows: LazyListScope.() -> Unit = {
            items(state.rides, key = { it.id }) { r ->
                RideRow(r, onStar = { vm.setStarred(r.id, it) }) { onOpenRide(r.id) }
            }
            when {
                state.loading -> item {
                    Row(Modifier.fillMaxWidth().padding(Dimens.xl), horizontalArrangement = Arrangement.Center) {
                        LoadingIndicator(Modifier.size(48.dp))
                    }
                }
                state.rides.isEmpty() -> item {
                    Column(Modifier.fillMaxWidth().padding(Dimens.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { vm.setFilter(RideFilter(bike = filter.bike)) }) { Text(stringResource(R.string.history_clear_filters)) }
                    }
                }
            }
            item { Spacer(Modifier.height(Dimens.xxl)) }
        }
        if (isTwoPane()) {
            PaneRow(Modifier.padding(padding)) {
                Column(Modifier.weight(2f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    searchField()
                    FilterChips(filter, vm::setFilter) { sheet = true }
                }
                LazyColumn(Modifier.weight(3f).fillMaxHeight(), state = list) { rows() }
            }
        } else LazyColumn(Modifier.padding(padding).fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = Dimens.contentMaxWidth).fillMaxWidth(), state = list) {
            item { searchField() }
            item { FilterChips(filter, vm::setFilter) { sheet = true } }
            rows()
        }
    }

    if (sheet) FilterSheet(filter, state.maxKm, onApply = { vm.setFilter(it); sheet = false }, onDismiss = { sheet = false })
}

/** Quick filters in one scrolling row; the first chip opens the sheet and shows how many of its settings are on. */
@Composable
private fun FilterChips(filter: RideFilter, onChange: (RideFilter) -> Unit, onOpenSheet: () -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Dimens.gutter),
        modifier = Modifier.padding(bottom = Dimens.sm),
    ) {
        item {
            val n = filter.advancedCount
            FilterChip(
                selected = n > 0,
                onClick = onOpenSheet,
                label = { Text(stringResource(R.string.filter_more)) },
                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
                trailingIcon = if (n > 0) ({ Badge { Text(n.toString()) } }) else null,
            )
        }
        items(listOf(Period.TODAY, Period.WEEK, Period.MONTH, Period.YEAR)) { p ->
            val on = !filter.hasDates && filter.period == p
            Chip(
                stringResource(when (p) { Period.TODAY -> R.string.period_today; Period.WEEK -> R.string.period_week; Period.MONTH -> R.string.period_month; else -> R.string.period_year }),
                on,
            ) { onChange(filter.copy(period = if (on) Period.ALL else p, from = null, to = null)) }
        }
        // A day or a window of days; either replaces the period chips.
        item {
            val today = LocalDate.now()
            val yesterday = filter.from == today.minusDays(1) && filter.to == filter.from
            Chip(stringResource(R.string.filter_yesterday), yesterday) {
                onChange(if (yesterday) filter.copy(from = null, to = null) else RideFilter.yesterday(today, filter))
            }
        }
        item {
            var picking by rememberSaveable { mutableStateOf(false) }
            val custom = filter.hasDates && !(filter.from == LocalDate.now().minusDays(1) && filter.to == filter.from)
            FilterChip(
                selected = custom,
                onClick = { picking = true },
                label = { Text(if (custom) dateWindow(filter.from, filter.to) else stringResource(R.string.filter_dates)) },
                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
            if (picking) DateWindowPicker(filter.from, filter.to, onDismiss = { picking = false }) { a, b ->
                picking = false
                onChange(filter.copy(from = a, to = b))
            }
        }
        item { Chip(stringResource(R.string.filter_starred), filter.starred) { onChange(filter.copy(starred = !filter.starred)) } }
        item { Chip(stringResource(R.string.filter_route), filter.navigated) { onChange(filter.copy(navigated = !filter.navigated)) } }
    }
}

/** "5 Dec" for one day, "1 Dec – 5 Dec" for a window; the year shows only when it is not this year's. */
private fun dateWindow(from: LocalDate?, to: LocalDate?): String {
    val year = LocalDate.now().year
    fun f(d: LocalDate) = d.format(DateTimeFormatter.ofPattern(if (d.year == year) "d MMM" else "d MMM yyyy"))
    return when {
        from != null && to != null && from == to -> f(from)
        from != null && to != null -> "${f(minOf(from, to))} – ${f(maxOf(from, to))}"
        from != null -> "${f(from)} –"
        to != null -> "– ${f(to)}"
        else -> ""
    }
}

/** Range picker for the ride history; one tapped day is a one-day window. Future days cannot be picked. */
@Composable
private fun DateWindowPicker(from: LocalDate?, to: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate?, LocalDate?) -> Unit) {
    fun utc(d: LocalDate?) = d?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    fun day(ms: Long?) = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    val todayMs = utc(LocalDate.now())!!
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = utc(from),
        initialSelectedEndDateMillis = utc(to),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMs
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = { day(state.selectedStartDateMillis).let { a -> onPick(a, day(state.selectedEndDateMillis) ?: a) } },
            ) { Text(stringResource(R.string.settings_date_ok)) }
        },
        dismissButton = { TextButton(onClick = { onPick(null, null) }) { Text(stringResource(R.string.settings_date_clear)) } },
    ) {
        DateRangePicker(
            state,
            title = { Text(stringResource(R.string.filter_dates_title), Modifier.padding(start = Dimens.xl, top = Dimens.lg)) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** M3 filter chip: a check replaces the leading space when selected. */
@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) ({ Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
    )
}

/** Advanced filters on a draft; nothing changes in the list until "Show rides". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(filter: RideFilter, maxKm: Double, onApply: (RideFilter) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(filter) }
    // Slider top: the longest ride rounded up to 5 km, at least 5.
    val top = (ceil(maxKm / 5.0) * 5).coerceAtLeast(5.0).toFloat()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Dimens.xl).padding(bottom = Dimens.xl), verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
            Text(stringResource(R.string.filter_more), style = MaterialTheme.typography.titleLargeEmphasized)

            val lo = (draft.minKm ?: 0.0).toFloat().coerceIn(0f, top)
            val hi = (draft.maxKm ?: top.toDouble()).toFloat().coerceIn(lo, top)
            Text(stringResource(R.string.filter_distance), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.filter_distance_value, Fmt.km(lo.toDouble()), Fmt.km(hi.toDouble())), color = MaterialTheme.colorScheme.onSurfaceVariant)
            RangeSlider(
                value = lo..hi,
                onValueChange = { r ->
                    draft = draft.copy(
                        minKm = r.start.toDouble().takeIf { it > 0.0 },
                        maxKm = r.endInclusive.toDouble().takeIf { it < top },
                    )
                },
                valueRange = 0f..top,
            )

            val speed = draft.minTopSpeedKmh ?: 0
            Text(stringResource(R.string.filter_top_speed), style = MaterialTheme.typography.titleSmall)
            Text(
                if (speed == 0) stringResource(R.string.filter_any) else "$speed ${stringResource(R.string.dash_kmh)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = speed.toFloat(),
                onValueChange = { draft = draft.copy(minTopSpeedKmh = (it / 10).roundToInt().times(10).takeIf { v -> v > 0 }) },
                valueRange = 0f..120f,
                steps = 11,
            )

            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Switch) { draft = draft.copy(samples = !draft.samples) }
                    .semantics { stateDescription = draft.samples.toString() }
                    .padding(vertical = Dimens.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.filter_samples), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = draft.samples, onCheckedChange = null)
            }

            Text(stringResource(R.string.filter_sort), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                RideSort.entries.forEach { s ->
                    Chip(
                        stringResource(
                            when (s) {
                                RideSort.NEWEST -> R.string.sort_newest
                                RideSort.OLDEST -> R.string.sort_oldest
                                RideSort.LONGEST -> R.string.sort_longest
                                RideSort.FASTEST -> R.string.sort_fastest
                                RideSort.LONGEST_TIME -> R.string.sort_longest_time
                            },
                        ),
                        draft.sort == s,
                    ) { draft = draft.copy(sort = s) }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.sm, Alignment.End)) {
                TextButton(onClick = {
                    draft = draft.copy(minKm = null, maxKm = null, minTopSpeedKmh = null, samples = true, sort = RideSort.NEWEST)
                }) { Text(stringResource(R.string.filter_reset)) }
                Button(onClick = { onApply(draft) }) { Text(stringResource(R.string.filter_apply)) }
            }
        }
    }
}

/** Ride name dialog; an empty name goes back to the automatic one. */
@Composable
internal fun RenameDialog(
    current: String?,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
    title: Int = R.string.ride_rename,
    label: Int = R.string.ride_name,
    hint: Int = R.string.ride_name_hint,
) {
    var text by rememberSaveable { mutableStateOf(current.orEmpty()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(NAME_MAX) },
                label = { Text(stringResource(label)) },
                supportingText = { Text(stringResource(hint)) },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim().ifEmpty { null }) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val PREFETCH = 5
private const val NAME_MAX = 60
