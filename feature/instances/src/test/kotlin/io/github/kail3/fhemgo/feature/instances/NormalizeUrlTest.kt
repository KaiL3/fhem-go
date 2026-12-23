package io.github.kail3.fhemgo.feature.instances

import io.github.kail3.fhemgo.core.demo.DemoFhem
import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeUrlTest {

    @Test
    fun `adds http to a private address and keeps port and webname`() {
        assertEquals("http://192.168.1.10:8083/fhem", normalizeUrl("192.168.1.10:8083/fhem"))
        assertEquals("http://fhem.local:8083/fhem", normalizeUrl("fhem.local:8083/fhem/"))
    }

    @Test
    fun `adds neither port nor webname, so an address without them stays valid`() {
        assertEquals("http://192.168.1.10", normalizeUrl("192.168.1.10"))
        assertEquals("http://fhem.local", normalizeUrl("fhem.local/"))
        assertEquals("https://fhem.example", normalizeUrl("https://fhem.example/"))
        assertEquals("http://fhem.example:8083", normalizeUrl("http://fhem.example:8083"))
    }

    @Test
    fun `suggests https for a public address and keeps its path`() {
        assertEquals("https://fhem.example/home/fhem", normalizeUrl("fhem.example/home/fhem"))
    }

    @Test
    fun `keeps the demo address without webname and port`() {
        assertEquals(DemoFhem.URL, normalizeUrl(DemoFhem.URL))
        assertEquals(DemoFhem.URL, normalizeUrl("demo.invalid"))
        assertEquals(DemoFhem.URL, normalizeUrl("http://demo.invalid/fhem"))
    }
}
