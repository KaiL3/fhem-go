package io.github.kail3.fhemgo.core.fhem.session

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Timing of endpoint selection and reconnection (docs/03-architecture.md, 3.5 and 3.6). */
data class SessionTimings(
    /** How long an endpoint may take to answer the connection check. */
    val probeTimeout: Duration = 3.seconds,
    /** After this delay without an answer, the next endpoint is tried in parallel. */
    val staggerDelay: Duration = 300.milliseconds,
    /** First wait after a failed connection; doubled with every further failure. */
    val initialBackoff: Duration = 1.seconds,
    val maxBackoff: Duration = 60.seconds,
    /** Random deviation of each wait, as a fraction (0.2 = ±20 %). */
    val jitter: Double = 0.2,
) {
    init {
        require(jitter in 0.0..1.0) { "jitter must be between 0 and 1" }
        require(initialBackoff.isPositive() && maxBackoff >= initialBackoff) { "Invalid backoff range" }
    }
}
