package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DetailRowsTest {
    private val call = call(
        "POST",
        "https://a.b/orders?size=large+one",
        listOf("X-B" to "2", "x-a" to "1"),
        bodyOf("""{"item":{"id":7}}"""),
        201,
        listOf("Set-Cookie" to "a", "Set-Cookie" to "b"),
        bodyOf("name=Ana+B&x=1"),
    )

    private fun heads(rows: List<DetailRow>) = rows.filterIsInstance<DetailRow.Head>().associate { it.part to it.isOpen }

    @Test
    fun shows_only_the_parts_that_are_there() {
        assertEquals(CallPart.entries, heads(call.detailRows(DetailView())).keys.toList())
        assertEquals(listOf(CallPart.General), heads(call(url = "https://a.b").detailRows(DetailView())).keys.toList())
    }

    @Test
    fun a_closed_part_opens_for_a_search() {
        val rows = call.detailRows(DetailView())
        assertEquals(false, heads(rows)[CallPart.ResponseHeaders])
        assertTrue(rows.none { "Set-Cookie" in it.text })
        assertTrue(heads(call.detailRows(DetailView(), isSearching = true)).values.all { it })
        assertEquals(true, heads(call.detailRows(DetailView(toggled = setOf(CallPart.ResponseHeaders))))[CallPart.ResponseHeaders])
    }

    @Test
    fun a_group_closes_in_its_own_body_only() {
        val both = call.copy(responseBody = call.requestBody)
        val rows = both.detailRows(DetailView(groups = setOf("RequestBody /item"))).filterIsInstance<DetailRow.Tree>()
        assertEquals(listOf("/item"), rows.filter { it.part == CallPart.RequestBody }.map { it.row.path })
        assertEquals(listOf("/item", "/item/id"), rows.filter { it.part == CallPart.ResponseBody }.map { it.row.path })
    }

    @Test
    fun a_form_shows_as_names_and_values_and_other_text_as_it_is() {
        val form = call.detailRows(DetailView()).filterIsInstance<DetailRow.Pair>()
        assertTrue(DetailRow.Pair("name", "Ana B") in form, "$form")
    }

    @Test
    fun everything_can_show_as_json() {
        val lines = call.detailRows(DetailView(asJson = true, toggled = setOf(CallPart.ResponseHeaders))).filterIsInstance<DetailRow.Line>().map { it.text }
        assertTrue("  \"size\": \"large one\"" in lines)
        assertTrue("  \"Set-Cookie\": [" in lines)
        assertTrue("    \"id\": 7" in lines)
    }

    @Test
    fun a_long_text_comes_in_pieces_that_add_up() {
        val long = "x".repeat(4_500)
        val lines = call.copy(responseBody = bodyOf("""["$long"]""")).detailRows(DetailView(asJson = true)).filterIsInstance<DetailRow.Line>()
        val pieces = lines.filter { 'x' in it.line.value }
        assertEquals("\"$long\"", pieces.joinToString("") { it.line.value })
        assertTrue(pieces.all { it.line.value.length <= 2_000 })
        assertEquals(listOf(2, null, null), pieces.map { it.number })
    }

    @Test
    fun says_why_a_body_is_not_there() {
        val rows = call.copy(responseBody = NetworkBody(null, 9_000, "Too large to keep")).detailRows(DetailView())
        assertEquals(DetailRow.Note("Too large to keep"), rows.last())
        assertFalse((rows[rows.lastIndex - 1] as DetailRow.Head).canCopy)
    }

    @Test
    fun a_part_copies_as_text_or_as_json() {
        assertEquals("x-a: 1\nX-B: 2", call.textOf(CallPart.RequestHeaders))
        assertEquals("{\n  \"x-a\": \"1\",\n  \"X-B\": \"2\"\n}", call.textOf(CallPart.RequestHeaders, asJson = true))
        assertEquals("{\n  \"item\": {\n    \"id\": 7\n  }\n}", call.textOf(CallPart.RequestBody))
        assertEquals("name=Ana+B&x=1", call.textOf(CallPart.ResponseBody))
        assertNull(call(url = "https://a.b").textOf(CallPart.Query))
        assertEquals(listOf("POST https://a.b/orders?size=large+one", "Status: 201 Created"), call.textOf(CallPart.General)?.lines()?.take(2))
    }
}
