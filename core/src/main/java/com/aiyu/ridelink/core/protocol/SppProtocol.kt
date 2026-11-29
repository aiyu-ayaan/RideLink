package com.aiyu.ridelink.core.protocol

/**
 * First-generation Ntorq over classic Bluetooth (vehicle 8 `N251Spp`, non-TI vehicle 9). Frames are ASCII lines with
 * `#` between fields and no terminator (development/docs/vehicles/NTORQ.md, "Classic Bluetooth (SPP)";
 * SppSendDataToCluster, TVSMMapActivity.N251SppsendNavigationData, BluetoothSPP). The BLE encoder's binary frames are
 * translated in [translate]; the status lines come from [status].
 */
object SppProtocol {
    private fun line(s: String) = s.toByteArray(Charsets.US_ASCII)

    /** Fields must not carry the separator. */
    private fun field(s: String) = ClusterProtocol.displayText(s)

    /**
     * Signal in dBm as stock sends it (`gsmSignalStrength * 2 - 113`); RideLink has the 0..4 level, so each bar maps
     * to the dBm at the middle of its range. shortcut: confirm what the display shows against a real cluster.
     */
    fun signalDbm(level: Int) = when (level.coerceIn(0, 4)) { 0 -> -113; 1 -> -105; 2 -> -97; 3 -> -89; else -> -75 }

    private fun two(n: Int) = "%02d".format(n)
    private fun clock(s: ClusterProtocol.PhoneStatus) = two(s.hour12) + two(s.minute) + two(s.second) + if (s.isPm) "01" else "00"

    /** `M#<signal dBm>#<battery %>#<missed calls>` then `N1#<rider>#<hhmmss ampm>#<overspeed>#`, 100 ms apart in stock. */
    fun status(s: ClusterProtocol.PhoneStatus, rider: String): List<ByteArray> = listOf(
        line("M#${signalDbm(s.signalLevel)}#${s.batteryPercent.coerceIn(0, 100)}#${s.missedCalls.coerceAtLeast(0)}"),
        line("N1#${field(rider.ifBlank { "Rider" })}#${clock(s)}#${s.overSpeedKmh ?: 120}#"),
    )

    /**
     * `G#<instruction>#<distance, 50 m steps>#After#<left m>#<minutes>`; under 65 m the chevrons
     * `G#<instruction>##<- <- <-#…` (`-> -> ->` for right turns); over 1 km `G#Stay Same Rd#<d>#For#…`;
     * arrived `G#You Arrived###…`. A stopped route that did not arrive sends nothing.
     */
    fun navigation(step: ClusterProtocol.NavStep): ByteArray? {
        val left = step.distanceLeftM.coerceAtLeast(0)
        val min = Math.round(step.etaSeconds / 60.0)
        val tail = "$left#$min"
        if (step.stopped) return if (step.maneuver == Maneuver.DESTINATION) line("G#You Arrived###$tail") else null
        val text = ClusterProtocol.directionText(step.maneuver)
        val d = step.distanceToTurnM.coerceAtLeast(0)
        val rounded = Math.round(d / 50.0) * 50
        return line(
            when {
                d < 65 && "right" in text -> "G#$text##-> -> ->#$tail"
                d < 65 -> "G#$text##<- <- <-#$tail"
                d > 1000 || step.maneuver == Maneuver.STRAIGHT -> "G#Stay Same Rd#$rounded#For#$tail"
                else -> "G#$text#$rounded#After#$tail"
            },
        )
    }

    /**
     * The SPP line for a frame the BLE encoder built: caller `5B 43` -> `C<name>#`, SMS sender `5B 53` -> `I<name>#`,
     * place `5B 5C` -> `H#<place>##`. Other binary frames have no SPP form and are dropped (empty list); anything that
     * is already an SPP line (no `5A` / `5B` start byte) passes through.
     */
    fun translate(frame: ByteArray): List<ByteArray> {
        val start = frame.firstOrNull()?.toInt()?.and(0xFF) ?: return emptyList()
        if (start != 0x5A && start != 0x5B || frame.size != ClusterProtocol.FRAME_SIZE) return listOf(frame)
        val text = frame.copyOfRange(2, frame.size - 1).takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8).trim()
        return when (if (start == 0x5B) frame[1].toInt() and 0xFF else -1) {
            ClusterProtocol.DID_CALLER -> listOf(line("C${field(text)}#"))
            ClusterProtocol.DID_SMS -> listOf(line("I${field(text)}#"))
            ClusterProtocol.DID_LOCATION -> listOf(line("H#${field(text)}##"))
            else -> emptyList()
        }
    }
}
