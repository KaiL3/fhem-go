package io.github.kail3.fhemgo.core.fhem.icon

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SvgIconParserTest {

    private fun svg(body: String, root: String = """viewBox="0 0 100 50"""") =
        """<?xml version="1.0"?><svg xmlns="http://www.w3.org/2000/svg" $root>$body</svg>"""

    @Test
    fun `applies nested transforms like potrace output`() {
        val icon = SvgIconParser.parse(
            svg(
                """<g transform="translate(0,50) scale(0.5,-0.5)" fill="#000000" stroke="none">
                   <path d="M10 20 l10 0 h-5 v4 z"/></g>""",
            ),
        )!!

        assertEquals(100f, icon.viewportWidth)
        assertEquals(50f, icon.viewportHeight)
        assertEquals("M5 40 L10 40 L7.5 40 L7.5 38 Z", icon.paths.single().pathData)
    }

    @Test
    fun `applies translate before scale in the order written`() {
        val icon = SvgIconParser.parse(svg("""<path transform="translate(10,0) scale(2)" d="M1 1"/>"""))!!

        assertEquals("M12 2", icon.paths.single().pathData)
    }

    @Test
    fun `moves the content by the viewBox origin`() {
        val icon = SvgIconParser.parse(svg("""<path d="M10 10 L20 20"/>""", root = """viewBox="10 10 20 20""""))!!

        assertEquals("M0 0 L10 10", icon.paths.single().pathData)
    }

    @Test
    fun `turns shapes into paths and arcs into curves`() {
        val icon = SvgIconParser.parse(
            svg("""<rect x="1" y="2" width="3" height="4"/><circle cx="50" cy="25" r="10"/><polygon points="0,0 10,0 5,5"/>"""),
        )!!

        assertEquals(3, icon.paths.size)
        assertEquals("M1 2 L4 2 L4 6 L1 6 Z", icon.paths[0].pathData)
        assertEquals(4, icon.paths[1].pathData.count { it == 'C' })
        assertTrue(icon.paths[1].pathData.startsWith("M40 25 C"))
        assertEquals("M0 0 L10 0 L5 5 Z", icon.paths[2].pathData)
    }

    @Test
    fun `reads compact arc flags`() {
        val icon = SvgIconParser.parse(svg("""<path d="M0 0a5 5 0 015 5"/>"""))!!

        assertTrue(icon.paths.single().pathData.endsWith("5 5"))
    }

    @Test
    fun `takes fill and stroke from attributes, style and parents`() {
        val icon = SvgIconParser.parse(
            svg(
                """<g fill="none" stroke="#f00" stroke-width="2" transform="scale(2)">
                   <path d="M0 0 L1 1"/><path style="fill:#fff;stroke:none" d="M0 0 L1 0 L1 1 z"/></g>""",
            ),
        )!!

        val (line, shape) = icon.paths
        assertNull(line.fill)
        assertEquals(0xFFFF0000.toInt(), line.stroke)
        assertEquals(4f, line.strokeWidth)
        assertEquals(0xFFFFFFFF.toInt(), shape.fill)
        assertNull(shape.stroke)
    }

    @Test
    fun `skips definitions, metadata, scripts and invisible shapes`() {
        val icon = SvgIconParser.parse(
            svg(
                """<defs><path id="x" d="M0 0 L9 9"/></defs><metadata><path d="M1 1"/></metadata>
                   <script>alert(1)</script><path d="M2 2 L3 3" opacity="0"/><path d="M4 4 L5 5"/>""",
            ),
        )!!

        assertEquals(listOf("M4 4 L5 5"), icon.paths.map { it.pathData })
    }

    @Test
    fun `falls back to width and height without viewBox`() {
        val icon = SvgIconParser.parse(svg("""<path d="M0 0 L1 1"/>""", root = """width="468pt" height="334pt""""))!!

        assertEquals(468f, icon.viewportWidth)
        assertEquals(334f, icon.viewportHeight)
    }

    @Test
    fun `rejects what is no drawable SVG`() {
        assertNull(SvgIconParser.parse("<html><body>Not found</body></html>"))
        assertNull(SvgIconParser.parse(svg("")))
        assertNull(SvgIconParser.parse(svg("""<path d="M0 0 X 5"/>""")))
    }
}
