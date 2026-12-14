package de.kail3.fhem.app.core.testing

/**
 * Event stream samples in FHEMWEB's JSON line format.
 *
 * Phase 0 replaces these hand-written lines with recordings from a real FHEM
 * started from fhem-mirror with fhem.cfg.demo.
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
        """["global-DEFINED","Sensor_neu","Sensor_neu"]""",
        """["#FHEMWEB:WEBapp","${'$'}('#saveCheck').css('visibility','visible')",""]""",
    ).joinToString("\n")
}
