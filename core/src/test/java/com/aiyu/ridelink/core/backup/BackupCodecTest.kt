package com.aiyu.ridelink.core.backup

import com.aiyu.ridelink.core.analytics.RideMath
import com.aiyu.ridelink.core.analytics.RideRows
import com.aiyu.ridelink.core.analytics.SampleRides
import com.aiyu.ridelink.core.care.CareRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@Suppress("UNCHECKED_CAST")
class BackupCodecTest {
    private val ride = RideRows(
        ride = mapOf("start" to 1_700_000_000_000L, "end_t" to 1_700_000_600_000L, "avg_speed" to 31.5, "name" to null, "starred" to 1L),
        samples = listOf(
            mapOf("t" to 1L, "speed" to 30L, "odo" to null),
            mapOf("t" to 2L, "speed" to 41L, "odo" to 12_345L),
        ),
        turns = listOf(mapOf("t" to 1L, "instruction" to "Turn left", "maneuver" to "LEFT", "to_turn" to 200L, "left_m" to 900L)),
    )
    private val care = CareRows(
        fills = listOf(mapOf("bike" to "AA:BB", "t" to 5L, "odo" to 100L, "litres" to 4.2, "cost" to null, "full" to 1L, "auto" to 0L)),
        items = listOf(mapOf("bike" to "AA:BB", "item" to "ENGINE_OIL", "every_km" to 3000L, "done_odo" to null, "due" to null)),
        readings = listOf(mapOf("bike" to "AA:BB", "odo" to 100L, "fuel" to 3L, "t" to 9L)),
    )
    private val bikes = listOf(mapOf("address" to "AA:BB", "name" to "TVS", "model" to null, "added" to 1L))
    private val prefs = mapOf<String, Any>("rider_name" to "Ayaan", "overspeed_kmh" to 80, "parked_lat" to 12.5, "message_muted" to setOf("SMS"), "show_music" to false)

    private fun docs() = BackupCodec.docs(listOf(ride), care, bikes, prefs)

    @Test
    fun paths_come_from_the_data() {
        assertEquals(
            setOf("rides/1700000000000", "fills/AA:BB_5", "care/AA:BB_ENGINE_OIL", "readings/AA:BB", "bikes/AA:BB", "settings/prefs"),
            docs().keys,
        )
    }

    @Test
    fun round_trips_through_the_cloud_form() {
        val cloud = docs().values.map { BackupCodec.fromCloud(it.path, BackupCodec.toCloud(it)) }
        val back = BackupCodec.local(cloud)
        assertEquals(listOf(ride), back.rides)
        assertEquals(care, back.care)
        assertEquals(bikes, back.bikes)
        assertEquals(prefs, back.prefs)
        // The restored data hashes the same, so the next backup uploads nothing.
        val again = BackupCodec.docs(back.rides, back.care, back.bikes, back.prefs!!)
        assertEquals(docs().mapValues { it.value.hash }, again.mapValues { it.value.hash })
    }

    @Test
    fun cloud_form_is_one_packed_field_and_the_hash() {
        val cloud = BackupCodec.toCloud(docs().getValue("rides/1700000000000"))
        assertEquals(setOf(BackupCodec.DATA, BackupCodec.HASH), cloud.keys)
        assertTrue(cloud[BackupCodec.DATA] is ByteArray)
    }

    @Test
    fun schema_1_documents_still_read() {
        val doc = docs().getValue("rides/1700000000000")
        val legacy = doc.fields + mapOf(
            "samples" to BackupCodec.gzip((doc.fields["samples"] as String).toByteArray()),
            BackupCodec.HASH to doc.hash,
        )
        assertEquals(doc, BackupCodec.fromCloud(doc.path, legacy))
        val noHash = BackupCodec.fromCloud(doc.path, legacy - BackupCodec.HASH)
        assertEquals(doc.hash, noHash.hash)
    }

    @Test
    fun samples_pack_back_to_the_same_text() {
        listOf(
            "t,speed\n5",
            "t,speed,odo,eco\n1,30,,1.5\n6,,100,2.0\n11,0,99,\n16,-4,,1.0E-4",
            "t\n" + (0..500).joinToString("\n") { (1_700_000_000_000L + it * 5_000L).toString() },
            "a,b\n,\n,",
        ).forEach { csv ->
            val packed = BackupCodec.packSamples(csv)
            if (packed != null) assertEquals(csv, BackupCodec.unpackSamples(BackupCodec.decode(BackupCodec.encode(packed)) as Map<String, Any?>))
            val doc = BackupDoc("rides/1", mapOf("start" to 1L, "samples" to csv))
            assertEquals(doc, BackupCodec.fromCloud(doc.path, BackupCodec.toCloud(doc)))
        }
        assertEquals(null, BackupCodec.packSamples(""))
    }

    @Test
    fun values_keep_their_type() {
        val v = mapOf("l" to Long.MIN_VALUE, "m" to Long.MAX_VALUE, "i" to -1, "d" to 2.5, "s" to "Ünïcode ✓", "n" to null, "b" to false, "list" to listOf(1L, "x", null))
        assertEquals(v + ("i" to -1L), BackupCodec.decode(BackupCodec.encode(v)))
    }

    @Test
    fun a_month_of_rides_is_small() {
        val zone = ZoneId.of("Asia/Kolkata")
        val rides = SampleRides.generate(LocalDate.of(2026, 12, 1), zone, days = 30).mapIndexed { i, samples ->
            val summary = RideMath.summarize(samples, zone)!!
            RideRows(
                ride = mapOf(
                    "start" to summary.start, "end_t" to summary.end, "demo" to 0L, "distance_m" to summary.distanceM.toLong(),
                    "duration_s" to summary.durationS.toLong(), "moving_s" to summary.movingS.toLong(), "max_speed" to summary.maxSpeedKmh.toLong(),
                    "avg_speed" to summary.avgMovingSpeedKmh, "bands" to summary.speedBandS.joinToString(","), "hours" to summary.hourS.joinToString(","),
                    "maps_m" to summary.mapsM.toLong(), "odo_m" to summary.odometerM.toLong(), "speed_m" to summary.speedM.toLong(),
                    "nav_s" to summary.navigatedS.toLong(), "bike" to "AA:BB", "name" to null, "starred" to 0L,
                    "from_place" to "Home", "to_place" to "Work $i",
                ),
                samples = samples.map { s ->
                    listOf("t" to s.t, "speed" to s.speedKmh, "odo" to s.odometerTenths, "trip" to s.tripTenths, "fuel" to s.fuel,
                        "range_km" to s.rangeKm, "rpm" to s.rpm, "inst_eco" to s.instantEconomy, "avg_eco" to s.averageEconomy, "nav_left" to s.navLeftM)
                        .associate { (k, v) -> k to v?.toLong() }
                },
                turns = SampleRides.turnsFor(samples).map { mapOf("t" to it.t, "instruction" to it.instruction, "maneuver" to it.maneuver, "to_turn" to it.distanceToTurnM.toLong(), "left_m" to it.distanceLeftM.toLong()) },
            )
        }
        val docs = BackupCodec.docs(rides, CareRows(emptyList(), emptyList(), emptyList()), emptyList(), emptyMap()).values.filter { it.kind == BackupCodec.RIDES }
        val now = docs.sumOf { BackupCodec.approxBytes(BackupCodec.toCloud(it)) }
        // Schema 1: plain fields (each one indexed), samples a gzipped CSV.
        val before = docs.sumOf { d ->
            BackupCodec.approxBytes(d.fields + ("samples" to BackupCodec.gzip((d.fields["samples"] as String).toByteArray())) + (BackupCodec.HASH to d.hash))
        }
        // Firestore keeps an ascending and a descending index entry per field: document name (~100 bytes with the
        // project path) + field name + value (Blob and text cut at 1500 bytes) + 32. Lists index every element too.
        fun index(cloud: Map<String, Any?>) = cloud.entries.sumOf { (k, v) ->
            val values = if (v is List<*>) v else listOf(v)
            values.sumOf { 2 * (100 + k.length + 1 + minOf(BackupCodec.approxBytes(it), 1500L) + 32) }
        }
        val beforeIndex = docs.sumOf { d -> index(d.fields + ("samples" to BackupCodec.gzip((d.fields["samples"] as String).toByteArray()))) }
        val nowIndex = docs.sumOf { index(BackupCodec.toCloud(it)) }
        val n = docs.size
        println("$n rides a ride: schema 1 ${before / n} B data + ${beforeIndex / n} B index, schema 2 ${now / n} B data + ${nowIndex / n} B index (0 with the exemptions)")
        assertTrue("data", now * 10 < before * 6)
        assertTrue("data + index", (now + nowIndex) * 2 < before + beforeIndex)
        docs.forEach { assertEquals(it, BackupCodec.fromCloud(it.path, BackupCodec.toCloud(it))) }
    }

    @Test
    fun incremental_sends_only_changes_and_deletions() {
        val local = docs()
        val synced = local.mapValues { it.value.hash } + ("rides/1" to "x") - "bikes/AA:BB"
        val plan = BackupCodec.incremental(local, synced)
        assertEquals(listOf("bikes/AA:BB"), plan.upload.map { it.path })
        assertEquals(listOf("rides/1"), plan.delete)
        assertEquals(0, BackupCodec.incremental(local, local.mapValues { it.value.hash }).size)
    }

    @Test
    fun merge_keeps_both_and_the_phone_wins_a_tie() {
        val local = docs()
        val renamed = BackupDoc("bikes/AA:BB", bikes.first() + ("name" to "Cloud name"))
        val other = BackupDoc("rides/42", mapOf("start" to 42L))
        val merged = BackupCodec.merge(local, mapOf(renamed.path to renamed, other.path to other))
        assertEquals(local.size + 1, merged.size)
        assertEquals("TVS", merged.getValue("bikes/AA:BB").fields["name"])
        val plan = BackupCodec.mirror(merged, mapOf(renamed.path to renamed.hash, other.path to other.hash))
        assertTrue(plan.delete.isEmpty())
        assertEquals(local.size, plan.upload.size)
    }

    @Test
    fun mirror_deletes_what_the_phone_lacks() {
        val plan = BackupCodec.mirror(docs(), mapOf("rides/9" to "h"))
        assertEquals(listOf("rides/9"), plan.delete)
        assertEquals(docs().size, plan.upload.size)
    }

    @Test
    fun ids_are_firestore_safe() {
        assertEquals("a_b", BackupCodec.id("a/b"))
        assertEquals("_..", BackupCodec.id(".."))
        assertEquals("_", BackupCodec.id(""))
    }

    @Test
    fun merge_on_a_fresh_phone_keeps_the_backed_up_settings() {
        val fresh = BackupCodec.docs(emptyList(), CareRows(emptyList(), emptyList(), emptyList()), emptyList(), mapOf("backup_wifi_only" to true))
        val cloud = docs()
        val merged = BackupCodec.merge(fresh, cloud)
        val back = BackupCodec.local(merged.values)
        assertEquals(prefs + ("backup_wifi_only" to true), back.prefs)
        assertEquals(listOf(ride), back.rides)
    }

    @Test
    fun merge_takes_the_newer_reading() {
        val older = BackupDoc("readings/AA:BB", mapOf("bike" to "AA:BB", "odo" to 1L, "fuel" to 1L, "t" to 1L))
        val newer = BackupDoc("readings/AA:BB", mapOf("bike" to "AA:BB", "odo" to 2L, "fuel" to 2L, "t" to 2L))
        assertEquals(newer, BackupCodec.merge(mapOf(older.path to older), mapOf(newer.path to newer))[older.path])
        assertEquals(newer, BackupCodec.merge(mapOf(newer.path to newer), mapOf(older.path to older))[older.path])
    }
}
