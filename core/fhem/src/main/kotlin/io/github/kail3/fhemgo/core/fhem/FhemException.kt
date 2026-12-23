package io.github.kail3.fhemgo.core.fhem

import java.io.IOException

/**
 * Errors reported by FHEMWEB itself. Network problems stay plain
 * [IOException]s, so that callers can tell "try again later" from "the user
 * has to change something".
 */
sealed class FhemException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** `401`: wrong or missing login. [realm] is FHEM's `basicAuthMsg`, if sent. */
class FhemAuthException(val realm: String?) : FhemException("Login rejected by FHEM (HTTP 401)")

/**
 * `3xx`: the base URL does not point to a FHEMWEB instance. FHEMWEB redirects
 * unknown paths to `/<webname>`, so [location] usually names the right path.
 */
class FhemRedirectException(val location: String?) :
    FhemException("FHEMWEB redirects to ${location ?: "an unknown location"}; check the webname in the URL")

/** Any other unexpected HTTP status. */
class FhemHttpException(val code: Int, message: String) : FhemException("HTTP $code: $message")

/** The response could not be understood, e.g. `jsonlist2` returned no JSON. */
class FhemProtocolException(message: String, cause: Throwable? = null) : FhemException(message, cause)

/** The event stream ended although it is meant to run until it is cancelled. */
class EventStreamClosedException(message: String) : IOException(message)
