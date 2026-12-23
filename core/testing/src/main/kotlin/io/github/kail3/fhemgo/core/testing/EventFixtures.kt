package io.github.kail3.fhemgo.core.testing

/**
 * Hand-written event stream samples in FHEMWEB's JSON line format.
 *
 * They cover the line types the recordings in [Fixtures] do not contain
 * (attribute changes, `global` events, browser scripts). Recorded traffic is
 * in [Fixtures.EVENTS_SAMPLE] and [Fixtures.EVENTS_INITIAL_STATES].
 */
object EventFixtures {

    /** The example from docs/02-fhem-interface.md, section 2.6.2. */
    val SAMPLE_MESSAGE: String = listOf(
        """["Light_LR","on","<div class=\"col2\">on</div>"]""",
        """["Light_LR-state","on","on"]""",
        """["Light_LR-state-ts","2026-12-14 15:30:12","2026-12-14 15:30:12"]""",
        """["Thermo_LR-measured-temp","21.4","21.4"]""",
        """["Thermo_LR-measured-temp-ts","2026-12-14 15:30:15","2026-12-14 15:30:15"]""",
        """["Light_LR-a-room","LivingRoom,Lights","LivingRoom,Lights"]""",
        """["global-DEFINED","Sensor_new","Sensor_new"]""",
        """["#FHEMWEB:WEBapp","${'$'}('#saveCheck').css('visibility','visible')",""]""",
    ).joinToString("\n")
}
