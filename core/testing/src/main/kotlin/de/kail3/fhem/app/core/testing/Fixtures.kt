package de.kail3.fhem.app.core.testing

/**
 * Recorded FHEM responses, anonymised; see `src/main/resources/fixtures/README.md`
 * for their origin and the cases they cover.
 */
object Fixtures {

    /** `jsonlist2` response with 18 devices of a real installation. */
    const val JSONLIST2_SAMPLE = "fixtures/jsonlist2-sample.json"

    /** Two minutes of the event stream (`inform=type=status;fmt=JSON`), one JSON array per line. */
    const val EVENTS_SAMPLE = "fixtures/events-sample.txt"

    /** State lines FHEMWEB sends right after a stream is opened with `since=1`. */
    const val EVENTS_INITIAL_STATES = "fixtures/events-initial-states.txt"

    /** Reads a fixture from the classpath as UTF-8 text. */
    fun read(path: String): String {
        val stream = requireNotNull(Fixtures::class.java.classLoader.getResourceAsStream(path)) {
            "Fixture not found on the classpath: $path"
        }
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
