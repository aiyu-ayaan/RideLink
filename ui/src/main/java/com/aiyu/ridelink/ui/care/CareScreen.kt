package com.aiyu.ridelink.ui.care

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiyu.ridelink.core.care.CareItem
import com.aiyu.ridelink.core.care.CareRecord
import com.aiyu.ridelink.core.care.CareStatus
import com.aiyu.ridelink.core.care.CareMath
import com.aiyu.ridelink.core.care.Fill
import com.aiyu.ridelink.core.care.Tank
import com.aiyu.ridelink.core.care.Urgency
import com.aiyu.ridelink.core.settings.Settings
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.analytics.BarChart
import com.aiyu.ridelink.ui.analytics.ChartCard
import com.aiyu.ridelink.ui.analytics.Fmt
import com.aiyu.ridelink.ui.analytics.LineChart
import com.aiyu.ridelink.ui.ride.Tile
import com.aiyu.ridelink.ui.ride.TileGrid
import com.aiyu.ridelink.ui.ride.TileSpec
import com.aiyu.ridelink.ui.ride.cardItemColors
import com.aiyu.ridelink.ui.theme.Dimens
import com.aiyu.ridelink.ui.update.BackButton
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListScope
import com.aiyu.ridelink.ui.nav.AdaptiveTopAppBar
import com.aiyu.ridelink.ui.nav.PaneRow
import com.aiyu.ridelink.ui.nav.isTwoPane
import com.aiyu.ridelink.ui.nav.adaptiveScrollBehavior

internal fun one(x: Double) = "%.1f".format(x)
internal fun km(tenths: Int) = one(tenths / 10.0)
/** Prices in rupees whatever the phone's region: the scooters are sold in India. */
internal val rupees: NumberFormat = NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("en").setRegion("IN").build())
internal fun money(x: Double) = rupees.format(x)
/** Totals: whole rupees read better than paise. */
internal fun moneyWhole(x: Double): String = (rupees.clone() as NumberFormat).apply { maximumFractionDigits = 0 }.format(x)
internal val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Typed numbers: a comma also works as the decimal mark. */
internal fun parse(s: String) = s.trim().replace(',', '.').toDoubleOrNull()

/** Fuel log with real mileage, service items by distance, paper expiry dates, and the alert switches. */
@Composable
fun CareScreen(onBack: () -> Unit, onOpenFuel: () -> Unit, vm: CareViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    var editingItem by remember { mutableStateOf<CareRecord?>(null) }
    var pickingDate by remember { mutableStateOf<CareRecord?>(null) }
    // null = closed; a Fill with id 0 = new stop.
    var editingFill by remember { mutableStateOf<Fill?>(null) }
    val scroll = adaptiveScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            AdaptiveTopAppBar(
                large = true,
                title = { Text(stringResource(R.string.care_title)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        val service: LazyListScope.() -> Unit = {
            // The fuel log has its own page; EVs have none.
            if (!ui.ev) item {
                FuelLinkCard(
                    ui,
                    onOpen = onOpenFuel,
                    onAdd = { editingFill = Fill(0, null, System.currentTimeMillis(), ui.odometerTenths ?: 0, null, null, full = true, auto = false) },
                    onEdit = { editingFill = it },
                )
            }
            item { Header(R.string.care_service) }
            item { Hint(stringResource(R.string.care_service_hint)) }
            items(ui.statuses.filter { !it.record.item.byDate }, key = { it.record.item.name }) { st ->
                ItemRow(st) { editingItem = st.record }
            }
        }
        val papers: LazyListScope.() -> Unit = {
            item { Header(R.string.care_papers) }
            items(ui.statuses.filter { it.record.item.byDate }, key = { it.record.item.name }) { st ->
                ItemRow(st) { pickingDate = st.record }
            }
            item { Header(R.string.care_options) }
            item { SwitchRow(R.string.care_reminders, R.string.care_reminders_hint, s.careReminders, vm::setCareReminders) }
        }
        if (isTwoPane()) {
            PaneRow(Modifier.padding(padding)) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    service()
                    item { Spacer(Modifier.height(Dimens.xxl)) }
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    papers()
                    item { Spacer(Modifier.height(Dimens.xxl)) }
                }
            }
        } else LazyColumn(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            service()
            papers()
            item { Spacer(Modifier.height(Dimens.xxl)) }
        }
    }

    editingFill?.let { e ->
        FillSheet(e, onDismiss = { editingFill = null }, onDelete = { vm.deleteFill(e.id); editingFill = null }) { saved ->
            if (saved.id == 0L) vm.addFill(saved) else vm.updateFill(saved)
            editingFill = null
        }
    }
    editingItem?.let { r ->
        ItemSheet(r, ui.odometerTenths, onDismiss = { editingItem = null }) { vm.save(it); editingItem = null }
    }
    pickingDate?.let { r ->
        ExpiryPicker(r.due, onDismiss = { pickingDate = null }) { vm.setDue(r.item, it); pickingDate = null }
    }
}

/**
 * The fuel log at a glance: mileage, distance on the current fill and this month's spend, the last three stops, and
 * a button to log one. The header opens the Fuel page.
 */
@Composable
private fun FuelLinkCard(ui: CareUi, onOpen: () -> Unit, onAdd: () -> Unit, onEdit: (Fill) -> Unit) {
    val content = MaterialTheme.colorScheme.onPrimaryContainer
    val month = CareMath.monthlySpend(ui.fills, YearMonth.now(), 1, ZoneId.systemDefault()).first().second
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter),
    ) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.fuel_title), style = MaterialTheme.typography.titleMediumEmphasized) },
            supportingContent = { if (ui.fills.isEmpty()) Text(stringResource(R.string.care_card_empty_fuel)) },
            leadingContent = { Icon(Icons.Rounded.LocalGasStation, contentDescription = null) },
            trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.fuel_see_all)) },
            colors = cardItemColors(content),
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpen),
        )
        Column(Modifier.padding(horizontal = Dimens.lg).padding(bottom = Dimens.lg), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            ui.pendingRefuel?.let { p ->
                Text(
                    stringResource(R.string.care_card_refuel, km(p.odometerTenths)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.clickable(role = Role.Button) { onEdit(p) },
                )
            }
            TileGrid(
                listOf(
                    TileSpec(stringResource(R.string.care_mileage), ui.averageKmpl?.let(::one), stringResource(R.string.unit_kmpl)),
                    TileSpec(stringResource(R.string.care_since_fill), ui.sinceFillKm?.let(Fmt::km), stringResource(R.string.unit_km)),
                    TileSpec(stringResource(R.string.fuel_this_month), month.takeIf { it > 0 }?.let(::moneyWhole)),
                ),
                content,
                perRow = 3,
            )
            ui.tanks.take(3).forEach { t -> RecentStop(t, content) { onEdit(t.fill) } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.sm, Alignment.End)) {
                if (ui.fills.size > 3) TextButton(onClick = onOpen) { Text(stringResource(R.string.fuel_see_all)) }
                FilledTonalButton(onClick = onAdd) { Text(stringResource(R.string.care_add_fill)) }
            }
        }
    }
}

/** One recent stop on one line: date, litres and price, and the km ridden on it. */
@Composable
private fun RecentStop(t: Tank, content: Color, onClick: () -> Unit) {
    val f = t.fill
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                f.litres?.let { stringResource(R.string.care_fill_line, one(it), f.cost?.let(::money) ?: "--") } ?: stringResource(R.string.care_fill_line_unknown),
                style = MaterialTheme.typography.bodyLarge,
                color = content,
            )
            Text(
                Instant.ofEpochMilli(f.t).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat),
                style = MaterialTheme.typography.bodySmall,
                color = content.copy(alpha = 0.8f),
            )
        }
        t.km?.let { km ->
            Text(
                stringResource(if (t.open) R.string.fuel_km_so_far else R.string.fuel_km_ridden, Fmt.km(km)),
                style = MaterialTheme.typography.labelLarge,
                color = content,
            )
        }
    }
}

/** Ride screen entry: the one thing that needs attention, else the mileage. */
@Composable
fun CareCard(onOpen: () -> Unit, vm: CareViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val due = ui.statuses.filter { it.urgency == Urgency.OVERDUE || it.urgency == Urgency.SOON }
        .minByOrNull { if (it.urgency == Urgency.OVERDUE) 0 else 1 }
    // EVs have no fuel log: no refuel prompt or km/l summary.
    val pending = ui.pendingRefuel.takeUnless { ui.ev }
    val avg = ui.averageKmpl.takeUnless { ui.ev }
    val (text, attention) = when {
        pending != null -> stringResource(R.string.care_card_refuel, km(pending.odometerTenths)) to true
        due != null -> statusLine(due) to true
        avg != null -> stringResource(R.string.care_card_mileage, one(avg)) to false
        else -> stringResource(R.string.care_card_empty) to false
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (attention) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen),
    ) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.care_title)) },
            supportingContent = { Text(text) },
            leadingContent = { Icon(Icons.Rounded.LocalGasStation, contentDescription = null) },
            colors = cardItemColors(if (attention) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface),
        )
    }
}

@Composable
private fun statusLine(st: CareStatus): String {
    val name = stringResource(st.record.item.label)
    val kmLeft = st.kmLeft
    val days = st.daysLeft
    return when {
        kmLeft != null && kmLeft < 0 -> stringResource(R.string.care_overdue_km, name, -kmLeft)
        kmLeft != null -> stringResource(R.string.care_left_km, name, kmLeft)
        days != null && days < 0 -> stringResource(R.string.care_expired, name)
        days != null -> stringResource(R.string.care_left_days, name, days.toInt())
        else -> name
    }
}

@Composable
private fun ItemRow(st: CareStatus, onClick: () -> Unit) {
    val r = st.record
    val c = MaterialTheme.colorScheme
    val statusColor = when (st.urgency) {
        Urgency.OVERDUE -> c.error
        Urgency.SOON -> c.tertiary
        else -> c.onSurfaceVariant
    }
    val kmLeft = st.kmLeft
    val days = st.daysLeft
    val status = when {
        kmLeft != null && kmLeft < 0 -> stringResource(R.string.care_status_overdue, -kmLeft)
        kmLeft != null -> stringResource(R.string.care_status_km, kmLeft)
        days != null && days < 0 -> stringResource(R.string.care_status_expired)
        days != null -> stringResource(R.string.care_status_days, days.toInt())
        else -> null
    }
    val detail = when {
        r.item.byDate -> r.due?.let { stringResource(R.string.care_expires, it.format(dateFormat)) } ?: stringResource(R.string.care_date_none)
        r.doneOdometerTenths == null -> stringResource(R.string.care_not_set)
        else -> stringResource(R.string.care_every, r.everyKm ?: 0)
    }
    ListItem(
        headlineContent = { Text(stringResource(r.item.label)) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(detail)
                // How much of the interval is used; full and error-tinted once overdue.
                st.used?.let { used ->
                    LinearProgressIndicator(
                        progress = { used.toFloat().coerceIn(0f, 1f) },
                        color = if (st.urgency == Urgency.OK) c.primary else statusColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        trailingContent = { status?.let { Text(it, color = statusColor, style = MaterialTheme.typography.labelLarge) } },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun ItemSheet(record: CareRecord, odometerTenths: Int?, onDismiss: () -> Unit, onSave: (CareRecord) -> Unit) {
    var every by remember { mutableStateOf(record.everyKm?.toString().orEmpty()) }
    var done by remember { mutableStateOf(record.doneOdometerTenths?.let { (it / 10).toString() }.orEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Dimens.gutter).padding(bottom = Dimens.xl), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            Text(stringResource(record.item.label), style = MaterialTheme.typography.headlineSmall)
            NumberField(every, R.string.care_interval) { every = it }
            NumberField(done, R.string.care_done_at) { done = it }
            if (odometerTenths != null) {
                OutlinedButton(onClick = { done = (odometerTenths / 10).toString() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.care_done_now, km(odometerTenths)))
                }
            }
            Button(
                onClick = {
                    onSave(
                        record.copy(
                            everyKm = parse(every)?.roundToInt()?.takeIf { it > 0 } ?: record.item.defaultEveryKm,
                            doneOdometerTenths = parse(done)?.let { (it * 10).roundToInt() },
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.care_save)) }
        }
    }
}

@Composable
private fun ExpiryPicker(current: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate?) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = current?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPick(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: current)
            }) { Text(stringResource(R.string.settings_date_ok)) }
        },
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.settings_date_clear)) } },
    ) { DatePicker(state) }
}

@Composable
internal fun NumberField(value: String, label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }.take(9)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun Header(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Dimens.gutter, top = Dimens.xl, bottom = Dimens.xs),
    )
}

@Composable
internal fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Dimens.gutter, vertical = Dimens.xs),
    )
}

@Composable
internal fun SwitchRow(title: Int, hint: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(hint)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}

