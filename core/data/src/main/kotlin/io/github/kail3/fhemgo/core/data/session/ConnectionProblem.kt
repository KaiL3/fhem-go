package io.github.kail3.fhemgo.core.data.session

import io.github.kail3.fhemgo.core.fhem.FhemAuthException
import io.github.kail3.fhemgo.core.fhem.FhemHttpException
import io.github.kail3.fhemgo.core.fhem.FhemProtocolException
import io.github.kail3.fhemgo.core.fhem.FhemRedirectException
import io.github.kail3.fhemgo.core.fhem.tls.untrustedCertificate
import io.github.kail3.fhemgo.core.model.CertificateInfo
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
 * @property certificate the certificate the user can decide to trust, for
 *   [Kind.Certificate] and [Kind.CertificateChanged] (SEC-03).
 */
data class ConnectionProblem(
    val kind: Kind,
    val detail: String? = null,
    val certificate: CertificateInfo? = null,
) {

    enum class Kind {
        /** Host unknown or the port does not answer. */
        Unreachable,
        Timeout,

        /**
         * Android keeps the app out of the local network, where the server
         * is (docs/04-security.md, 4.3); the server itself may be fine.
         */
        LocalNetworkBlocked,

        /** HTTPS failed: certificate not trusted, name mismatch, protocol error. */
        Certificate,

        /** The certificate's public key is not the pinned one: renewed with a new key, or an attack. */
        CertificateChanged,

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

    /**
     * This problem, or [Kind.LocalNetworkBlocked] if Android keeping the app
     * out of the local network explains it: a dropped connection looks like
     * a server that does not answer.
     */
    suspend fun explainedBy(localNetwork: LocalNetworkAccess, hosts: Collection<String>): ConnectionProblem =
        if ((kind == Kind.Timeout || kind == Kind.Unreachable) && hosts.any { localNetwork.blocks(it) }) {
            copy(kind = Kind.LocalNetworkBlocked)
        } else {
            this
        }

    companion object {
        fun of(error: Throwable): ConnectionProblem {
            error.untrustedCertificate()?.let { untrusted ->
                val kind = if (untrusted.pinMismatch) Kind.CertificateChanged else Kind.Certificate
                return ConnectionProblem(kind, untrusted.cause?.message, untrusted.certificate)
            }
            return classify(error)
        }

        private fun classify(error: Throwable): ConnectionProblem = when (error) {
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
                else -> classify(cause)
            }
            else -> ConnectionProblem(Kind.Other, error.javaClass.simpleName)
        }
    }
}
