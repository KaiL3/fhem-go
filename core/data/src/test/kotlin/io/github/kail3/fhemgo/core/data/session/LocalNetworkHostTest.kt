package io.github.kail3.fhemgo.core.data.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class LocalNetworkHostTest {

    /** Resolves only literal addresses, so no test depends on a DNS server. */
    private val literalOnly: (String) -> List<InetAddress> = { host ->
        if (host.any { it.isLetter() && it !in 'a'..'f' && it !in 'A'..'F' }) throw UnknownHostException(host)
        listOf(InetAddress.getByName(host))
    }

    private fun local(host: String, resolve: (String) -> List<InetAddress> = literalOnly) =
        isLocalNetworkHost(host, resolve)

    @Test
    fun `counts private, link-local and unique local addresses`() {
        listOf("10.0.2.2", "172.16.0.1", "172.31.255.254", "192.168.1.10", "169.254.1.1")
            .plus(listOf("fd12:3456::1", "fe80::1"))
            .forEach { assertTrue(it, local(it)) }
    }

    @Test
    fun `leaves out loopback and public addresses`() {
        listOf("127.0.0.1", "::1", "172.32.0.1", "192.0.2.10", "2001:db8::1").forEach { assertFalse(it, local(it)) }
    }

    @Test
    fun `counts mDNS names without resolving them`() {
        assertTrue(local("fhem.local") { error("must not resolve") })
        assertTrue(local("FHEM.LOCAL.") { error("must not resolve") })
    }

    @Test
    fun `follows a name to its address`() {
        val home = byteArrayOf(192.toByte(), 168.toByte(), 2, 10)
        val public = byteArrayOf(192.toByte(), 0, 2, 10)
        assertTrue(local("fhem.example") { listOf(InetAddress.getByAddress(it, home)) })
        assertFalse(local("fhem.example") { listOf(InetAddress.getByAddress(it, public)) })
        assertFalse(local("fhem.example"))
    }
}
