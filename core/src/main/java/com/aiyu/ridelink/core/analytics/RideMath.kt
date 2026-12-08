package com.aiyu.ridelink.core.analytics

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import kotlin.math.max

/** One reading of the display, taken every [RideMath.SAMPLE_MS] while a ride is recorded. */
data class RideSample(
    val t: Long,
    val speedKmh: Int? = null,
    val odometerTenths: Int? = null,
    val tripTenths: Int? = null,
    val fuel: Int? = null,
    val rangeKm: Int? = null,
    val rpm: Int? = null,
    val instantEconomy: Int? = null,
    val averageEconomy: Int? = null,
    /** Distance left on the Google Maps route, metres; null while not navigating. */
    val navLeftM: Int? = null,
)

/** One Google Maps instruction seen during a ride, kept for the ride's turn-by-turn timeline. */
data class RideTurn(
    val t: Long,
    val instruction: String,
    /** [com.aiyu.ridelink.core.protocol.Maneuver] name. */
    val maneuver: String,
    val distanceToTurnM: Int,
    val distanceLeftM: Int,
)

/** One stretch of a ride spent moving or standing still. */
data class MotionSpan(val from: Long, val to: Long, val moving: Boolean)

/** Where a ride's distance came from, largest share first. */
enum class DistanceSource { MAPS, ODOMETER, SPEED }

/** Everything Analytics needs about one ride, computed once when it ends. */
data class RideSummary(
    val start: Long,
    val end: Long,
    val distanceM: Int,
    val durationS: Int,
    val movingS: Int,
    val maxSpeedKmh: Int,
    val avgMovingSpeedKmh: Double,
    /** km/l as the display reports it; null when the display sent none. */
    val avgEconomy: Double?,
    /** Fuel gauge bars used over the ride, see [RideMath.fuelDrop]; null when the display sent no level. */
    val fuelUsed: Int?,
    val odometerStartTenths: Int?,
    val odometerEndTenths: Int?,
    /** Moving seconds in [RideMath.SPEED_BANDS]. */
    val speedBandS: List<Int>,
    /** Moving seconds per local hour of day, 24 entries. */
    val hourS: List<Int>,
    /** Parts of [distanceM]: Google Maps route progress, odometer, integrated speed. */
    val mapsM: Int = 0,
    val odometerM: Int = 0,
    val speedM: Int = 0,
    /** Seconds with a Google Maps route active. */
    val navigatedS: Int = 0,
) {
    val distanceKm get() = distanceM / 1000.0

    /** The source that gave most of the distance (older rides without the split: odometer if it moved). */
    val source: DistanceSource get() = when {
        mapsM == 0 && odometerM == 0 && speedM == 0 ->
            if (odometerStartTenths != null && odometerEndTenths != null && odometerEndTenths > odometerStartTenths) DistanceSource.ODOMETER else DistanceSource.SPEED
        mapsM >= odometerM && mapsM >= speedM -> DistanceSource.MAPS
        odometerM >= speedM -> DistanceSource.ODOMETER
        else -> DistanceSource.SPEED
    }
}

/** A stored ride: id, whether it is a demo/sample ride, and its summary. */
/** [bike] is the scooter's Bluetooth address (GarageStore); null for rides recorded with no scooter paired. */
/**
 * [name] is the rider's own title (null = the UI builds one from [fromPlace] / [toPlace], else the date);
 * the places are the neighbourhood where the ride started and ended, from the Geocoder.
 */
data class RideRecord(
    val id: Long,
    val demo: Boolean,
    val summary: RideSummary,
    val bike: String? = null,
    val name: String? = null,
    val starred: Boolean = false,
    val fromPlace: String? = null,
    val toPlace: String? = null,
)

enum class Period(val days: Int?) { TODAY(1), WEEK(7), MONTH(30), YEAR(365), ALL(null) }

/** One bar of the distance chart: a day, or a month for YEAR/ALL. */
data class Bucket(val start: LocalDate, val monthly: Boolean, val km: Double)

data class PeriodStats(
    val rides: Int,
    val totalKm: Double,
    /** Same-length period just before this one; null for ALL. */
    val previousKm: Double?,
    val durationS: Long,
    val movingS: Long,
    val avgSpeedKmh: Double,
    val topSpeedKmh: Int,
    val avgEconomy: Double?,
    val fuelUsed: Int?,
    val buckets: List<Bucket>,
    /** km per weekday, Monday first. */
    val weekdayKm: List<Double>,
    /** Riding minutes per hour of day. */
    val hourMinutes: List<Double>,
    /** km per hour of day; each ride's distance is split by its moving time in each hour. */
    val hourKm: List<Double>,
    /** Riding minutes per speed band. */
    val speedBandMinutes: List<Double>,
    val longestRide: RideRecord?,
    val fastestRide: RideRecord?,
    val bestEconomyRide: RideRecord?,
    val activeDays: Int,
    /** Longest run of consecutive days with a ride, within the period. */
    val longestStreakDays: Int,
) {
    /** Change against the previous period, e.g. 0.12 = +12%; null when there is nothing to compare. */
    val change: Double? get() = previousKm?.takeIf { it > 0 }?.let { (totalKm - it) / it }
}

object RideMath {
    const val SAMPLE_MS = 5_000L
    /** Below this the scooter counts as standing still. */
    const val MOVING_KMH = 3
    /** A gap longer than this between samples is not counted (app killed, display asleep). */
    const val MAX_GAP_MS = 30_000L
    private const val FUEL_SETTLE_MS = 60_000L
    /** Lower bounds of the speed bands, km/h: 0-19, 20-39, 40-59, 60-79, 80+. */
    val SPEED_BANDS = listOf(0, 20, 40, 60, 80)

    /** Lower bounds of the engine speed bands, rpm. */
    val RPM_BANDS = listOf(0, 2_000, 4_000, 6_000, 8_000)

    fun band(speed: Int) = SPEED_BANDS.indexOfLast { speed >= it }.coerceAtLeast(0)

    /** The ride as moving and stopped stretches, in order. A gap in the samples counts as stopped. */
    fun motionSpans(samples: List<RideSample>): List<MotionSpan> {
        val out = mutableListOf<MotionSpan>()
        samples.sortedBy { it.t }.zipWithNext { a, b ->
            val moving = (a.speedKmh ?: 0) >= MOVING_KMH && b.t - a.t <= MAX_GAP_MS
            val last = out.lastOrNull()
            if (last?.moving == moving) out[out.lastIndex] = last.copy(to = b.t) else out += MotionSpan(a.t, b.t, moving)
        }
        return out
    }

    /** Minutes with the engine running in each of [RPM_BANDS]. */
    fun rpmBandMinutes(samples: List<RideSample>): List<Double> {
        val minutes = DoubleArray(RPM_BANDS.size)
        samples.sortedBy { it.t }.zipWithNext { a, b ->
            val rpm = a.rpm?.takeIf { it > 0 } ?: return@zipWithNext
            if (b.t - a.t <= MAX_GAP_MS) minutes[RPM_BANDS.indexOfLast { rpm >= it }] += (b.t - a.t) / 60_000.0
        }
        return minutes.toList()
    }

    /** Average instant mileage while moving in each of [SPEED_BANDS]; 0 for a band with no reading. */
    fun economyBySpeedBand(samples: List<RideSample>): List<Double> {
        val moving = samples.filter { (it.speedKmh ?: 0) >= MOVING_KMH && (it.instantEconomy ?: 0) > 0 }
        return SPEED_BANDS.indices.map { i ->
            moving.filter { band(it.speedKmh!!) == i }.map { it.instantEconomy!! }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
        }
    }

    /**
     * Distance per ride, interval by interval:
     *  - while a Google Maps route is active, the drop in its distance-left (route progress; a reroute that adds
     *    distance is not counted as Maps);
     *  - everything else from the odometer (0.1 km steps), unless it went backwards or disagrees with speed by more
     *    than 2x (1 km slack for its steps and a stalled reading), then from integrated speed.
     * Moving time, bands and hours only count gaps up to [MAX_GAP_MS].
     */
    fun summarize(samples: List<RideSample>, zone: ZoneId): RideSummary? {
        val s = samples.sortedBy { it.t }
        if (s.isEmpty()) return null
        var mapsM = 0.0
        var restSpeedM = 0.0
        var restOdoTenths = 0
        var restOdoSeen = false
        var movingS = 0.0
        var navigatedS = 0.0
        val bands = DoubleArray(SPEED_BANDS.size)
        val hours = DoubleArray(24)
        for (i in 1 until s.size) {
            val a = s[i - 1]
            val b = s[i]
            val dtMs = b.t - a.t
            if (dtMs <= 0) continue
            val inGap = dtMs <= MAX_GAP_MS
            val dt = dtMs / 1000.0
            val v = a.speedKmh?.takeIf { inGap && it >= MOVING_KMH }
            if (v != null) {
                movingS += dt
                bands[band(v)] += dt
                hours[Instant.ofEpochMilli(a.t).atZone(zone).hour] += dt
            }
            val navDrop = navDrop(a, b, dtMs)
            if (navDrop != null) {
                mapsM += navDrop
                navigatedS += dt
                continue
            }
            if (v != null) restSpeedM += v / 3.6 * dt
            if (a.odometerTenths != null && b.odometerTenths != null) {
                restOdoTenths += b.odometerTenths - a.odometerTenths
                restOdoSeen = true
            }
        }
        val odoM = if (restOdoSeen) restOdoTenths * 100 else null
        val plausible = odoM != null && odoM >= 0 && odoM <= restSpeedM * 2 + 1_000 && odoM >= restSpeedM / 2 - 1_000
        val restOdometerM = if (plausible) odoM!! else 0
        val restSpeed = if (plausible) 0 else restSpeedM.toInt()
        val distanceM = mapsM.toInt() + restOdometerM + restSpeed
        val odoStart = s.firstNotNullOfOrNull { it.odometerTenths }
        val odoEnd = s.lastOrNull { it.odometerTenths != null }?.odometerTenths
        val eco = s.mapNotNull { it.instantEconomy?.takeIf { e -> e > 0 } }.takeIf { it.isNotEmpty() }?.average()
            ?: s.lastOrNull { (it.averageEconomy ?: 0) > 0 }?.averageEconomy?.toDouble()
        return RideSummary(
            start = s.first().t,
            end = s.last().t,
            distanceM = distanceM,
            durationS = ((s.last().t - s.first().t) / 1000).toInt(),
            movingS = movingS.toInt(),
            maxSpeedKmh = s.maxOf { it.speedKmh ?: 0 },
            avgMovingSpeedKmh = if (movingS > 0) distanceM / 1000.0 / (movingS / 3600.0) else 0.0,
            avgEconomy = eco,
            fuelUsed = fuelDrop(s),
            odometerStartTenths = odoStart,
            odometerEndTenths = odoEnd,
            speedBandS = bands.map { it.toInt() },
            hourS = hours.map { it.toInt() },
            mapsM = mapsM.toInt(),
            odometerM = restOdometerM,
            speedM = restSpeed,
            navigatedS = navigatedS.toInt(),
        )
    }

    /**
     * Bars used over the ride: the usual level of the first minute minus that of the last, so a slosh does not count.
     * Zero readings are left out (the gauge reports 0 while it wakes up). Null when the display sent no level.
     */
    fun fuelDrop(samples: List<RideSample>): Int? {
        val s = samples.filter { (it.fuel ?: 0) > 0 }.sortedBy { it.t }
        if (s.isEmpty()) return null
        fun usual(part: List<RideSample>) = part.groupingBy { it.fuel!! }.eachCount().maxBy { it.value }.key
        val start = usual(s.filter { it.t <= s.first().t + FUEL_SETTLE_MS })
        val end = usual(s.filter { it.t >= s.last().t - FUEL_SETTLE_MS })
        return (start - end).coerceAtLeast(0)
    }

    /**
     * Distance on the display's trip meter (`5A 10` [14..16]) during the ride, in 0.1 km steps. A step too large for the
     * time between two samples is a reset or the rider switching trips, and is skipped. Null when the meter never moved.
     */
    fun tripCoveredTenths(samples: List<RideSample>): Int? {
        val s = samples.filter { it.tripTenths != null }.sortedBy { it.t }
        val covered = s.zipWithNext { a, b ->
            val step = b.tripTenths!! - a.tripTenths!!
            step.takeIf { it > 0 && it * 100 <= 60 * (b.t - a.t) / 1000 + 100 } ?: 0
        }.sum()
        return covered.takeIf { it > 0 }
    }

    /** Route progress between two samples, or null when this interval is not a plausible Maps interval. */
    private fun navDrop(a: RideSample, b: RideSample, dtMs: Long): Int? {
        val from = a.navLeftM ?: return null
        val to = b.navLeftM ?: return null
        if (dtMs > MAX_GAP_MS) return null
        val drop = from - to
        // Faster than 60 m/s is a new route, not progress.
        return drop.takeIf { it >= 0 && it <= 60 * dtMs / 1000 + 100 }
    }

    /**
     * Distance covered since the start, km, for the ride chart. Same per-interval rules as [summarize] without the
     * whole-ride odometer check: Maps progress, else odometer step, else speed.
     */
    fun distanceSeries(samples: List<RideSample>): List<Pair<Long, Double>> {
        val s = samples.sortedBy { it.t }
        if (s.isEmpty()) return emptyList()
        var m = 0.0
        val out = ArrayList<Pair<Long, Double>>(s.size)
        out += s[0].t to 0.0
        for (i in 1 until s.size) {
            val a = s[i - 1]
            val b = s[i]
            val dtMs = b.t - a.t
            val odo = if (a.odometerTenths != null && b.odometerTenths != null) (b.odometerTenths - a.odometerTenths) * 100 else null
            m += navDrop(a, b, dtMs)?.toDouble()
                ?: odo?.takeIf { it >= 0 && it <= 60 * dtMs / 1000 + 100 }?.toDouble()
                ?: if (dtMs in 1..MAX_GAP_MS) (a.speedKmh ?: 0) / 3.6 * dtMs / 1000 else 0.0
            out += b.t to m / 1000
        }
        return out
    }

    /** Rides shorter than this are dropped (ignition on in the parking lot). */
    fun worthKeeping(r: RideSummary) = r.distanceM >= 200 || r.movingS >= 60

    fun stats(all: List<RideRecord>, period: Period, today: LocalDate, zone: ZoneId): PeriodStats {
        fun day(r: RideRecord) = Instant.ofEpochMilli(r.summary.start).atZone(zone).toLocalDate()
        val firstDay = when (period.days) {
            null -> all.minOfOrNull { day(it) } ?: today
            else -> today.minusDays(period.days - 1L)
        }
        val rides = all.filter { day(it) in firstDay..today }
        val previousKm = period.days?.let { d ->
            val prevStart = firstDay.minusDays(d.toLong())
            all.filter { day(it) >= prevStart && day(it) < firstDay }.sumOf { it.summary.distanceKm }
        }
        val monthly = period == Period.YEAR || period == Period.ALL
        val buckets = if (monthly) {
            val from = if (period == Period.YEAR) YearMonth.from(today).minusMonths(11) else YearMonth.from(firstDay)
            val months = generateSequence(from) { it.plusMonths(1) }.takeWhile { !it.isAfter(YearMonth.from(today)) }.toList()
            val byMonth = rides.groupBy { YearMonth.from(day(it)) }
            months.map { m -> Bucket(m.atDay(1), true, byMonth[m].orEmpty().sumOf { it.summary.distanceKm }) }
        } else {
            val byDay = rides.groupBy { day(it) }
            generateSequence(firstDay) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }
                .map { d -> Bucket(d, false, byDay[d].orEmpty().sumOf { it.summary.distanceKm }) }.toList()
        }
        val moving = rides.sumOf { it.summary.movingS.toLong() }
        val km = rides.sumOf { it.summary.distanceKm }
        val ecoRides = rides.filter { it.summary.avgEconomy != null && it.summary.distanceM > 0 }
        val days = rides.map { day(it) }.toSortedSet()
        return PeriodStats(
            rides = rides.size,
            totalKm = km,
            previousKm = previousKm,
            durationS = rides.sumOf { it.summary.durationS.toLong() },
            movingS = moving,
            avgSpeedKmh = if (moving > 0) km / (moving / 3600.0) else 0.0,
            topSpeedKmh = rides.maxOfOrNull { it.summary.maxSpeedKmh } ?: 0,
            // Distance-weighted, so a long ride counts more than a 500 m hop.
            avgEconomy = ecoRides.takeIf { it.isNotEmpty() }?.let { list ->
                list.sumOf { it.summary.avgEconomy!! * it.summary.distanceM } / list.sumOf { it.summary.distanceM.toDouble() }
            },
            fuelUsed = rides.mapNotNull { it.summary.fuelUsed }.takeIf { it.isNotEmpty() }?.sum(),
            buckets = buckets,
            weekdayKm = DayOfWeek.entries.map { dow -> rides.filter { day(it).dayOfWeek == dow }.sumOf { it.summary.distanceKm } },
            hourMinutes = (0 until 24).map { h -> rides.sumOf { it.summary.hourS.getOrElse(h) { 0 }.toDouble() } / 60.0 },
            hourKm = hourKm(rides.map { it.summary }, zone),
            speedBandMinutes = SPEED_BANDS.indices.map { b -> rides.sumOf { it.summary.speedBandS.getOrElse(b) { 0 }.toDouble() } / 60.0 },
            longestRide = rides.maxByOrNull { it.summary.distanceM },
            fastestRide = rides.maxByOrNull { it.summary.maxSpeedKmh },
            bestEconomyRide = ecoRides.filter { it.summary.distanceM >= 1_000 }.maxByOrNull { it.summary.avgEconomy!! },
            activeDays = days.size,
            longestStreakDays = longestStreak(days.toList()),
        )
    }

    /** km ridden on each local day that has a ride, for the riding calendar. */
    fun dailyKm(all: List<RideRecord>, zone: ZoneId): Map<LocalDate, Double> =
        all.groupBy { Instant.ofEpochMilli(it.summary.start).atZone(zone).toLocalDate() }.mapValues { (_, r) -> r.sumOf { it.summary.distanceKm } }

    /** km per hour of day: moving time per hour sets the share; a ride with none counts at its start hour. */
    fun hourKm(rides: List<RideSummary>, zone: ZoneId): List<Double> {
        val out = DoubleArray(24)
        for (r in rides) {
            val moving = r.hourS.sum()
            if (moving > 0) r.hourS.forEachIndexed { h, sec -> if (h < 24) out[h] += r.distanceKm * sec / moving }
            else out[Instant.ofEpochMilli(r.start).atZone(zone).hour] += r.distanceKm
        }
        return out.toList()
    }

    fun longestStreak(sortedDays: List<LocalDate>): Int {
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in sortedDays) {
            run = if (prev != null && d == prev.plusDays(1)) run + 1 else 1
            best = max(best, run)
            prev = d
        }
        return best
    }

    /** At most [maxPoints] (time, value) points for a line chart; each is the mean of its slice. */
    fun downsample(points: List<Pair<Long, Double>>, maxPoints: Int): List<Pair<Long, Double>> {
        if (points.size <= maxPoints || maxPoints < 2) return points
        val size = points.size.toDouble() / maxPoints
        return (0 until maxPoints).map { i ->
            val slice = points.subList((i * size).toInt(), ((i + 1) * size).toInt().coerceAtMost(points.size).coerceAtLeast((i * size).toInt() + 1))
            slice[slice.size / 2].first to slice.sumOf { it.second } / slice.size
        }
    }
}
