package io.github.kail3.fhemgo.core.demo

/** A device of the demo house on the demo's dashboard; [wide] for a 2×1 tile, otherwise 1×1. */
data class DemoFavourite(val device: String, val wide: Boolean = false)
