package io.github.kail3.fhemgo.core.designsystem.component

import androidx.compose.runtime.compositionLocalOf

/**
 * True while the values shown are not live but from the cache or the last
 * connection (INS-05); device tiles are then drawn muted (docs/05-ui-ux.md, 5.1).
 */
val LocalDataStale = compositionLocalOf { false }

/** Opacity of tiles whose values are not live. */
internal const val STALE_ALPHA = 0.6f
