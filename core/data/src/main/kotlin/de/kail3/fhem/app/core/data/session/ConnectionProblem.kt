package de.kail3.fhem.app.core.data.session

import de.kail3.fhem.app.core.fhem.FhemAuthException
import de.kail3.fhem.app.core.fhem.FhemHttpException
import de.kail3.fhem.app.core.fhem.FhemProtocolException
import de.kail3.fhem.app.core.fhem.FhemRedirectException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException

/**
 * Why connecting failed, in terms the UI can explain (INS-02).
 *
 * @property detail technical detail for the expert, e.g. the HTTP status or
 *   the redirect target; never contains credentials.
 */
data class ConnectionProblem(val kind: Kind, val detail: String? = null) {

    enum class Kind {
        /** Host unknown or the port does not answer. */
        Unreachable,
        Timeout,

        /** HTTPS failed: certificate not trusted, name mismatch, protocol error. */
        Certificate,

        /** FHEM's `allowed` device rejected user name or password. */
        LoginRejected,

        /** The server redirects: the path (webname) is wrong. */
        WrongPath,

        /** The server answered with an HTTP error. */
        HttpError,

        /** The server answered, but not like FHEMWEB. */
        NotFhem,
        Other,
    }

    companion object {
        fun of(error: Throwable): ConnectionProblem = when (error) {
            is FhemAuthException -> ConnectionProblem(Kind.LoginRejected, error.realm)
            is FhemRedirectException -> ConnectionProblem(Kind.WrongPath, error.location)
            is FhemHttpException -> ConnectionProblem(Kind.HttpError, "HTTP ${error.code}")
            is FhemProtocolException -> ConnectionProblem(Kind.NotFhem, error.message)
            is SocketTimeoutException -> ConnectionProblem(Kind.Timeout)
            is SSLException -> ConnectionProblem(Kind.Certificate, error.message)
            is UnknownHostException, is ConnectException -> ConnectionProblem(Kind.Unreachable, error.message)
            is IOException -> when (val cause = error.cause) {
                is CertificateException, is SSLException -> ConnectionProblem(Kind.Certificate, cause.message)
                null -> ConnectionProblem(Kind.Unreachable, error.message)
                else -> of(cause)
            }
            else -> ConnectionProblem(Kind.Other, error.javaClass.simpleName)
        }
    }
}
