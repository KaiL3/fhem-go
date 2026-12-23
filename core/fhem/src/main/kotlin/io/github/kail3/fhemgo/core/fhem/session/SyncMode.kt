package io.github.kail3.fhemgo.core.fhem.session

/** How a [FhemSession] keeps its devices up to date (docs/03-architecture.md, 3.6). */
enum class SyncMode {
    /** Event stream: changes arrive at once. */
    Live,

    /** One `jsonlist2` per load, without an event stream; loads again on request. */
    Manual,
}
