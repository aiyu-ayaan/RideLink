package com.aiyu.ridelink.core.protocol

import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A scooter display in software, for the emulator (no Bluetooth passthrough) and for checking a model's frames
 * without the bike. It reads frames the way the real [model] does (its own XOR key, whatever model the app picked,
 * so a wrong pick garbles text exactly as on the road, issue #79) and notifies the `5A 10` / `5A 19` / `5A 13`
 * frames in the layouts DisplayTelemetry reads (checked against U507DataParser: speed [2], odometer [3..5], fuel [6] & 15,
 * trip [14..15]; the other families follow the receivers named in PROTOCOL.md), XORed with the display's key. Distance to empty stays 0, as on the displays that do not compute it, so the app's estimate shows.
 *
 * shortcut: SPP displays (ASCII lines) are not emulated; call buttons, ignition flags and 5A 11 / 18 are not sent.
 */
class VirtualDisplay(val model: ClusterModel) {

    /** What the scooter is doing. Distances in 0.1 km like the display; [metres] is the distance ridden. */
    data class Ride(
        val speedKmh: Int = 0,
        val odometerTenths: Int = 12_340,
        val fuelStep: Int = 5,
        val tripTenths: Int = 0,
        val economyKmpl: Int = 48,
        val tick: Int = 0,
        val metres: Int = 0,
        val topKmh: Int = 0,
    ) {
        /** One second later: speed swings between 5 and 65 km/h, the odometer and trip follow, a bar goes every 3 km. */
        fun next(): Ride {
            val t = tick + 1
            val speed = (35 + 30 * sin(t / 12.0)).roundToInt().coerceIn(0, 90)
            val m = metres + speed * 1000 / 3600
            val tenths = m / 100 - metres / 100
            val fuel = if (m / 3000 > metres / 3000) (fuelStep - 1).coerceAtLeast(1) else fuelStep
            return copy(
                speedKmh = speed, tick = t, metres = m, fuelStep = fuel, topKmh = maxOf(topKmh, speed),
                odometerTenths = odometerTenths + tenths, tripTenths = tripTenths + tenths,
            )
        }

        val averageKmh get() = if (tick == 0) 0 else (metres * 3.6 / tick).roundToInt()
    }

    /** The Console line for a frame the app wrote: decoded with the display's key, as the display would read it. */
    fun receive(wire: ByteArray): String? {
        val plain = when (model.family) {
            ClusterFamily.N360 -> if (FrameCrypto.did(wire) in FrameCrypto.RAIDER_MUSIC_DIDS) FrameCrypto.xor(wire, FrameCrypto.RAIDER_KEY) else wire
            else -> FrameCrypto.xor(wire, model.txXor)
        }
        return FrameDecoder.decode(plain, model.family)
    }

    /** Frames the display notifies for [r], on the wire (XORed with the display's key). */
    fun frames(r: Ride): List<ByteArray> {
        val fuel = if (model.fuelPercent) r.fuelStep * 100 / 6 else r.fuelStep
        val out = mutableListOf<ByteArray>()
        when (model.family) {
            // Raider, Apache and Ronin 5A 10: switch [11], average mileage [13], 2-byte trip [14..15].
            ClusterFamily.N360, ClusterFamily.APACHE, ClusterFamily.RONIN -> out += frame(0x10) {
                it[2] = r.speedKmh; put(it, 3, 3, r.odometerTenths); it[6] = fuel; it[7] = r.averageKmh; it[9] = r.topKmh
                it[13] = r.economyKmpl; put(it, 14, 2, r.tripTenths)
            }
            else -> {
                out += frame(0x10) {
                    it[2] = r.speedKmh; put(it, 3, 3, r.odometerTenths); it[6] = fuel; it[7] = r.averageKmh; it[9] = r.topKmh
                    put(it, 14, 3, r.tripTenths)
                }
                // Average economy [8]; distance to empty [11..12] left 0.
                if (model.capabilities.fuel) out += frame(0x19) { it[8] = r.economyKmpl }
            }
        }
        // iQube battery percent [2], distance to empty [3..4].
        if (model.family == ClusterFamily.IQUBE) out += frame(0x13) { it[2] = 60; put(it, 3, 2, 90) }
        return out.map { FrameCrypto.xor(it, model.rxXor) }
    }

    private fun frame(did: Int, fill: (IntArray) -> Unit): ByteArray {
        val v = IntArray(ClusterProtocol.FRAME_SIZE)
        v[0] = 0x5A; v[1] = did; v[ClusterProtocol.FRAME_SIZE - 1] = 0xFF
        fill(v)
        return ByteArray(v.size) { v[it].toByte() }
    }

    private fun put(v: IntArray, from: Int, len: Int, value: Int) {
        for (i in 0 until len) v[from + i] = (value shr (8 * (len - 1 - i))) and 0xFF
    }

    companion object {
        /**
         * Locally administered prefix no real display uses; the last byte is the model's ordinal.
         * shortcut: a model inserted mid-enum remaps saved virtual scooters; remove and re-add them after such a change.
         */
        private const val PREFIX = "02:52:4C:56:44:"

        fun address(model: ClusterModel) = PREFIX + "%02X".format(model.ordinal)
        fun isVirtual(address: String?) = address?.startsWith(PREFIX) == true
        fun modelOf(address: String?): ClusterModel? =
            address?.takeIf(::isVirtual)?.substring(PREFIX.length)?.toIntOrNull(16)?.let { ClusterModel.entries.getOrNull(it) }

        /** Name the virtual scooter shows in the garage. */
        const val NAME = "RideLink virtual display"
    }
}
