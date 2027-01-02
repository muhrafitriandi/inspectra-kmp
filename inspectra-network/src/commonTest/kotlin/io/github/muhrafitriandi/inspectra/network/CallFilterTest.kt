package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CallFilterTest {
    private val users = call(id = 1)
    private val order = call(
        "POST",
        "https://a.b/orders",
        listOf("X-Shop" to "Jakarta"),
        bodyOf("""{"item":"Kopi susu"}"""),
        404,
        listOf("X-Trace" to "t-77"),
        bodyOf("{\n\"message\":\"Kopi habis\"}"),
        id = 2,
    )
    private val slow = call(url = "https://a.b/slow", status = null, outcome = Outcome.Failed("SocketTimeoutException: slow"), id = 3)
    private val calls = listOf(users, order, slow)

    private fun find(
        query: String = "",
        methods: Set<String> = emptySet(),
        statuses: Set<String> = emptySet(),
    ) = CallFilter(query, methods, statuses).find(calls)

    private fun ids(found: List<Found>) = found.map { it.call.id }

    @Test
    fun without_a_filter_everything_shows_in_order() {
        assertEquals(listOf(1L, 2L, 3L), ids(find("  ")))
        assertFalse(CallFilter(" ").isOn)
    }

    @Test
    fun words_on_the_line_can_stand_in_any_order() {
        assertEquals(listOf(1L), ids(find("USERS get")))
        assertEquals(listOf(2L), ids(find("4xx orders")))
        assertEquals(listOf(2L), ids(find("not found")))
        assertEquals(emptyList(), ids(find("users 404")))
    }

    @Test
    fun says_where_else_it_found_the_text() {
        fun place(query: String) = find(query).single().run { call.id to place }
        assertEquals(1L to null, place("users"))
        assertEquals("address", CallFilter("page=7").find(listOf(call(url = "https://a.b/menu?page=7"))).single().place, "the row leaves it out")
        assertEquals(2L to "sent body", place("kopi SUSU"))
        assertEquals(2L to "received body", place("habis"))
        assertEquals(2L to "sent headers", place("x-shop: jak"))
        assertEquals(2L to "received headers", place("t-77"))
        assertEquals(3L to "error", place("timeout"))
        val around = find("habis").single().around
        assertTrue("Kopi habis" in around && '\n' !in around, around)
    }

    @Test
    fun filters_combine_and_several_of_one_kind_add_up() {
        assertEquals(listOf(1L, 3L), ids(find(methods = setOf("GET"))))
        assertEquals(listOf(1L, 2L), ids(find(statuses = setOf("200", "4xx"))))
        assertEquals(listOf(3L), ids(find(statuses = setOf(CallFilter.FAILED))))
        assertEquals(emptyList(), ids(find(methods = setOf("POST"), statuses = setOf("200"))))
        assertEquals(listOf(3L), ids(find("slow", methods = setOf("GET"))))
    }

    @Test
    fun toggling_twice_changes_nothing() {
        val filter = CallFilter("a", setOf("GET"), setOf("4xx"))
        assertEquals(filter, filter.toggleMethod("POST").toggleMethod("POST").toggleStatus("4xx").toggleStatus("4xx"))
    }

    @Test
    fun the_status_menu_offers_what_is_there() {
        val options = statusOptions(calls + call(status = 201) + call(status = 200) + call(status = null, outcome = Outcome.InProgress))
        assertEquals(listOf("2xx 3", "200 2", "201 1", "4xx 1", "404 1", "Failed, no answer 1", "Still running 1"), options.map { "${it.key} ${it.count}" })
        assertEquals(listOf("GET 2", "POST 1"), methodOptions(calls).map { "${it.key} ${it.count}" })
    }

    @Test
    fun a_mocked_call_counts_by_its_status_and_as_mocked() {
        val mocked = call(id = 4).copy(isMocked = true)
        assertEquals(listOf("200", "2xx", CallFilter.MOCKED), mocked.statusKeys())
        assertEquals(listOf(4L), CallFilter(statuses = setOf(CallFilter.MOCKED)).find(calls + mocked).map { it.call.id })
    }
}
