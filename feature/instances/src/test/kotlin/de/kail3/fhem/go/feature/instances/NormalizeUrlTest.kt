package de.kail3.fhem.go.feature.instances

import de.kail3.fhem.go.core.demo.DemoFhem
import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeUrlTest {

    @Test
    fun `completes scheme, port and webname of a private address`() {
        assertEquals("http://192.168.1.10:8083/fhem", normalizeUrl("192.168.1.10"))
        assertEquals("http://fhem.local:8083/fhem", normalizeUrl("fhem.local/"))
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
