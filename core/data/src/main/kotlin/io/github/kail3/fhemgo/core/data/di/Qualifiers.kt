package io.github.kail3.fhemgo.core.data.di

import javax.inject.Qualifier

/** Dispatcher for blocking work: network, Keystore. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Scope that lives as long as the process; for work that outlives a screen, such as the session. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
