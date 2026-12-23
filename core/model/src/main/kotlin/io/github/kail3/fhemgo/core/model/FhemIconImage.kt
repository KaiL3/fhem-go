package io.github.kail3.fhemgo.core.model

/** A FHEM icon as FHEMWEB serves it (`/icons/<name>`, docs/02-fhem-interface.md, 2.10). */
sealed interface FhemIconImage {

    /**
     * An SVG reduced to absolute paths: transformations are already applied,
     * arcs are converted to curves, scripts and references are dropped.
     */
    data class Vector(
        val viewportWidth: Float,
        val viewportHeight: Float,
        val paths: List<VectorPath>,
    ) : FhemIconImage

    /** A PNG or other bitmap. */
    class Raster(val bytes: ByteArray) : FhemIconImage
}

/**
 * One shape of a [FhemIconImage.Vector].
 *
 * @property fill ARGB fill colour, null for none.
 * @property stroke ARGB stroke colour, null for none.
 */
data class VectorPath(
    val pathData: String,
    val fill: Int?,
    val stroke: Int?,
    val strokeWidth: Float,
    val evenOdd: Boolean,
)
