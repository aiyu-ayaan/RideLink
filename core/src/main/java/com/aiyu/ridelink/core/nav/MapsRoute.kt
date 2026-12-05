package com.aiyu.ridelink.core.nav

import com.aiyu.ridelink.core.protocol.ClusterProtocol
import com.aiyu.ridelink.core.protocol.ClusterProtocol.NavStep
import com.aiyu.ridelink.core.protocol.Maneuver

/**
 * Follows one Google Maps route across its notification posts. Maps 26.49 (Android 16+ Live Update, ProgressStyle)
 * puts metres driven in `progress` and the route length in `progressMax`, and drops the distance from the title for
 * the last ~50 m before a turn ("Turn right onto X" alone). Captured on a Pune route, 2026-12-05:
 * ```
 * 60 m · Turn right onto Someshwar Wadi Rd   prog 235/19787
 * Turn right onto Someshwar Wadi Rd           prog 250/19787   (turn at ~295)
 * Rerouting...                                prog 0/20141, no large icon
 * ```
 * So each turn is anchored at `progress + distance`; a post without a distance counts down from that anchor instead of
 * jumping to 0 m. A new `progressMax` is a new route (Maps reroutes), which drops the anchor.
 */
class MapsRoute {
    private var length = -1
    private var instruction: String? = null
    private var turnAt = -1
    private var last: NavStep? = null

    /**
     * [step] from [MapsNotificationParser.parse] with the same post's [progress] / [progressMax]; [hasIcon] is whether
     * the post had a large icon. Returns the step to show, or null to ignore the post.
     */
    fun update(step: NavStep?, progress: Int, progressMax: Int, hasIcon: Boolean): NavStep? {
        if (progressMax > 0 && progressMax != length) {
            length = progressMax
            instruction = null
            turnAt = -1
        }
        if (step == null) {
            // "Rerouting...": no turn icon and progress back to 0. Works in any Maps language.
            if (last == null || progressMax <= 0 || hasIcon || progress != 0) return null
            instruction = null
            turnAt = -1
            return NavStep(0, last?.etaSeconds ?: 0, last?.distanceLeftM ?: 0, Maneuver.STRAIGHT, ClusterProtocol.REROUTING, rerouting = true)
        }
        return anchored(step, progress, progressMax).also { last = it }
    }

    private fun anchored(step: NavStep, progress: Int, progressMax: Int): NavStep {
        if (progressMax <= 0) return step
        val left = (progressMax - progress).coerceAtLeast(0)
        if (step.distanceToTurnM > 0) {
            instruction = step.instruction
            turnAt = progress + step.distanceToTurnM
            return step.copy(distanceLeftM = left)
        }
        val toTurn = if (step.instruction == instruction && turnAt >= 0) (turnAt - progress).coerceAtLeast(0) else 0
        return step.copy(distanceToTurnM = toTurn, distanceLeftM = left)
    }

    fun reset() {
        length = -1
        instruction = null
        turnAt = -1
        last = null
    }
}
