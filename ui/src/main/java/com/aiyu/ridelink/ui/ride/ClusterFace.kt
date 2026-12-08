package com.aiyu.ridelink.ui.ride

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiyu.ridelink.core.protocol.ClusterProtocol.NavStep
import com.aiyu.ridelink.ui.R
import com.aiyu.ridelink.ui.theme.Dimens
import com.aiyu.ridelink.ui.theme.DisplayTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.cos
import kotlin.math.sin

/** What the face shows; null values are left blank, like a display that never sent them. */
internal data class FaceData(
    val speedKmh: Int?,
    val rpm: Int?,
    val nav: NavStep?,
    val caller: String?,
    val name: String?,
    val tripKm: Double?,
    val odometerKm: Double?,
    /** Fuel or battery left, 0..1, as the display shows it; null when it sends none. */
    val energy: Float?,
    /** Segments of the gauge: the fuel gauge's bars, or 10 for a percent reading. */
    val energySegments: Int,
    /** Electric: battery icon instead of the pump. */
    val ev: Boolean,
    val rangeKm: Int?,
    val warning: Boolean,
    /** Gear on displays that send one; 0 = neutral. */
    val gear: Int? = null,
) {
    /** Low like the display's own warning: the last bar of a 5 or 6 bar gauge, or a fifth of a percent gauge. */
    val low get() = energy != null && energy <= 0.2f
}

private const val SEGMENTS = 32
/** The last share of the dial is drawn in the error role, like a redline. */
private const val RED_FROM = 0.8f
private const val SWEEP = 240f
private const val START = 150f

/**
 * A generic instrument cluster drawn while a scooter is connected: telltales on top, the turn or the scooter's name on
 * the left with trip and odometer, a segmented speedometer on the right with the fuel gauge. Dark in any app theme.
 * No maker's artwork: shapes and icons only.
 */
@Composable
internal fun ClusterFace(d: FaceData, modifier: Modifier = Modifier) = DisplayTheme {
    val c = MaterialTheme.colorScheme
    val lcd = FontFamily.Monospace
    val kmh = stringResource(R.string.dash_kmh)
    val summary = stringResource(R.string.face_desc, d.speedKmh?.toString() ?: "--", d.nav?.instruction ?: d.name.orEmpty())
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(c.surfaceContainerLowest)
            .border(2.dp, c.outlineVariant, MaterialTheme.shapes.extraLarge)
            .padding(Dimens.lg)
            .clearAndSetSemantics { contentDescription = summary; liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Telltale(Icons.Rounded.Bluetooth, true, c.primary)
            Telltale(Icons.Rounded.Navigation, d.nav != null, c.tertiary)
            Telltale(Icons.Rounded.Call, d.caller != null, c.tertiary)
            Telltale(Icons.Rounded.Warning, d.warning, c.error)
            Telltale(if (d.ev) Icons.Rounded.BatteryAlert else Icons.Rounded.LocalGasStation, d.low, c.error)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Clock(lcd)
                HorizontalDivider(color = c.primary)
                val nav = d.nav
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(72.dp)) {
                    Icon(
                        nav?.maneuver?.icon() ?: Icons.Rounded.TwoWheeler,
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(32.dp),
                    )
                    Column(Modifier.padding(start = Dimens.sm)) {
                        val top = when {
                            d.caller != null -> d.caller
                            nav != null -> meters(nav.distanceToTurnM)
                            else -> stringResource(R.string.face_ready)
                        }
                        val bottom = when {
                            d.caller != null -> stringResource(R.string.call_now)
                            nav != null -> nav.instruction
                            else -> d.name.orEmpty()
                        }
                        Text(top.uppercase(), fontFamily = lcd, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bottom.uppercase(), fontFamily = lcd, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (nav != null && d.caller == null) {
                            Text(
                                stringResource(R.string.face_eta, nav.etaSeconds / 60, meters(nav.distanceLeftM)),
                                fontFamily = lcd,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.tertiary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                HorizontalDivider(color = c.primary)
                // Wraps whole readings, never a number, on a narrow screen or at a large font size.
                FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Reading(d.tripKm?.let { "%.1f".format(it) }, stringResource(R.string.face_trip), lcd)
                    Reading(d.odometerKm?.let { "%,d".format(it.toInt()) }, stringResource(R.string.face_odo), lcd)
                }
            }
            Spacer(Modifier.width(Dimens.md))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Speedo(d.speedKmh, d.rpm, d.gear, kmh, lcd)
                EnergyBars(d, lcd)
            }
        }
    }
}

@Composable
private fun Telltale(icon: ImageVector, on: Boolean, color: androidx.compose.ui.graphics.Color) {
    // Off lamps stay faintly visible, as on a real panel.
    Icon(icon, contentDescription = null, tint = if (on) color else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), modifier = Modifier.size(18.dp))
}

@Composable
private fun Clock(lcd: FontFamily) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(10_000); now = LocalTime.now() } }
    Text(
        now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
        fontFamily = lcd,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun Reading(value: String?, unit: String, lcd: FontFamily) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value ?: "--", fontFamily = lcd, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
        Text(" $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
    }
}

/** Segmented dial: lit segments follow the speed (scale 120, or 160 past it), a thin inner arc the RPM. */
@Composable
private fun Speedo(speed: Int?, rpm: Int?, gear: Int?, unit: String, lcd: FontFamily) {
    val c = MaterialTheme.colorScheme
    val scale = if ((speed ?: 0) > 120) 160f else 120f
    val shown by animateFloatAsState(((speed ?: 0) / scale).coerceIn(0f, 1f), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "speed")
    val rev by animateFloatAsState(((rpm ?: 0) / 10_000f).coerceIn(0f, 1f), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "rpm")
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        // The number follows the dial, not the font scale, so it fits on a small phone and stays big on a tablet.
        val digits = with(LocalDensity.current) { (maxWidth * 0.30f).toSp() }
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension / 2
            val center = Offset(size.width / 2, size.height / 2)
            val seg = SWEEP / SEGMENTS
            for (i in 0 until SEGMENTS) {
                val f = (i + 1f) / SEGMENTS
                val a = Math.toRadians((START + seg * i + seg / 2).toDouble())
                val lit = f <= shown + 0.001f && shown > 0
                val color = when {
                    !lit -> c.onSurface.copy(alpha = 0.10f)
                    f > RED_FROM -> c.error
                    else -> c.primary
                }
                val outer = r * 0.98f
                val inner = r * (if (i % 4 == 0) 0.80f else 0.85f)
                drawLine(
                    color,
                    Offset(center.x + inner * cos(a).toFloat(), center.y + inner * sin(a).toFloat()),
                    Offset(center.x + outer * cos(a).toFloat(), center.y + outer * sin(a).toFloat()),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            if (rpm != null) {
                val inset = r * 0.30f
                val arc = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(c.onSurface.copy(alpha = 0.08f), START, SWEEP, false, Offset(inset, inset), arc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                if (rev > 0) drawArc(c.tertiary, START, SWEEP * rev, false, Offset(inset, inset), arc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                speed?.toString() ?: "--",
                fontFamily = lcd,
                fontStyle = FontStyle.Italic,
                style = MaterialTheme.typography.displayMedium.copy(fontSize = digits, lineHeight = digits),
                color = c.onSurface,
                maxLines = 1,
            )
            Text(unit, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1)
            if (gear != null) {
                Text(
                    if (gear == 0) "N" else stringResource(R.string.face_gear, gear),
                    fontFamily = lcd,
                    style = MaterialTheme.typography.labelLarge,
                    color = c.tertiary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EnergyBars(d: FaceData, lcd: FontFamily) {
    val c = MaterialTheme.colorScheme
    val level = d.energy
    if (level == null && d.rangeKm == null) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(
            if (d.ev) Icons.Rounded.BatteryChargingFull else Icons.Rounded.LocalGasStation,
            contentDescription = null,
            tint = c.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        if (level != null) {
            // Segments share the width left beside the range, so the row fits any dial size.
            Row(Modifier.padding(start = Dimens.xs).weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(d.energySegments) { i ->
                    val lit = level > 0 && i < Math.round(level * d.energySegments).coerceAtLeast(1)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(12.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(
                                when {
                                    !lit -> c.onSurface.copy(alpha = 0.12f)
                                    d.low -> c.error
                                    else -> c.primary
                                },
                            ),
                    )
                }
            }
        }
        if (d.rangeKm != null) {
            Text(
                " ${d.rangeKm} ${stringResource(R.string.unit_km)}",
                fontFamily = lcd,
                style = MaterialTheme.typography.labelMedium,
                color = c.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
