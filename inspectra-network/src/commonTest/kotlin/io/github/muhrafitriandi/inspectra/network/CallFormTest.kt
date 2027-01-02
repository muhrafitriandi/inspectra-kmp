package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class CallFormTest {
    private val headers = listOf("Content-Type" to "application/json", "Set-Cookie" to "•••")
    private val saved = SavedCall(call("POST", "https://a.b/orders/7?x=1", headers, bodyOf("""{"n":1}"""), 200, headers, bodyOf("""{"total":1.50}"""), id = 4), "Orders")

    private fun form(saved: SavedCall = this.saved) = CallForm(1, saved, saved.call, saved.group)

    @Test
    fun nothing_changes_when_nobody_changes_it() {
        assertFalse(form().isChanged())
        assertEquals(saved, form().toSaved())
        val lost = SavedCall(call(status = null, outcome = Outcome.Failed("timeout")))
        assertEquals(lost, form(lost).toSaved())
        val image = SavedCall(call(responseBody = NetworkBody(null, 900, "image/png isn't text")))
        assertEquals(image, form(image).toSaved())
    }

    @Test
    fun an_edit_keeps_what_was_there_first() {
        val once = assertNotNull(form().apply { response.body.text = """{"total":2}""" }.toSaved())
        assertEquals(saved.call, once.original)
        assertEquals("""{"total":2}""", once.call.responseBody?.text)
        assertEquals(saved.call.startedAt, once.call.startedAt)
        val twice = form(once).apply { status = "500" }.toSaved()
        assertEquals(saved.call to 500, twice?.original to twice?.call?.status)
        assertEquals(saved.copy(group = "New"), form().apply { group = " New " }.toSaved(), "another group is no edit")
    }

    @Test
    fun a_call_without_an_answer_can_get_one() {
        val form = form(SavedCall(call(status = null, outcome = Outcome.Failed("timeout"))))
        assertFalse(form.hasAnswer)
        form.hasAnswer = true
        form.status = "503"
        form.response.body.text = "{}"
        val call = assertNotNull(form.toSaved()).call
        assertEquals(Triple(503, Outcome.Done, "{}"), Triple(call.status, call.outcome, call.responseBody?.text))
    }

    @Test
    fun says_what_is_wrong() {
        fun problem(change: CallForm.() -> Unit) = form().apply(change).run { problem().also { assertEquals(it == null, toSaved() != null) } }
        assertNull(problem {})
        assertNotNull(problem { method = "" })
        assertNotNull(problem { method = "GE T" })
        assertNotNull(problem { url = "/orders" })
        assertNotNull(problem { url = "https://" })
        assertNotNull(problem { url = "https://a.b/x y" })
        assertNotNull(problem { status = "99" })
        assertNotNull(problem { request.headers = "nonsense" })
        assertNotNull(problem { response.headers = "nonsense" })
        // Only said, because someone may want exactly this.
        assertNull(problem { response.body.text = "{" })
    }

    @Test
    fun a_new_one_starts_on_the_server_of_the_others() {
        val form = newCallForm(CallCollection(1, "x", calls = listOf(saved)), emptyList())
        assertEquals("https://a.b/", form.url)
        val made = assertNotNull(form.apply { url = "https://a.b/favorites" }.toSaved())
        assertTrue(made.isHandmade)
        assertNull(CallForm(1, made, made.call).apply { status = "404" }.toSaved()?.original, "there was no recorded one")
        assertNotNull(newCallForm(CallCollection(1, "x"), emptyList()).problem(), "without any call, the server has to be typed")
    }

    @Test
    fun offers_what_was_recorded_since() {
        val older = saved.call.copy(id = 9, startedAt = saved.call.startedAt - 1.minutes)
        val newer = call("POST", "https://a.b/orders/8", status = 500, id = 10).copy(startedAt = saved.call.startedAt + 1.minutes)
        val form = form()
        assertNull(form.newer(listOf(older, newer.copy(isMocked = true), newer.copy(method = "GET"), newer.copy(url = "https://a.b/menu"))))
        assertEquals(newer, form.newer(listOf(newer, older)))
        form.take(newer)
        assertNull(form.newer(listOf(newer, older)))
        val taken = form.toSaved()
        assertEquals(saved.call to newer.copy(id = 4), taken?.original to taken?.call)
        assertEquals("Orders", taken?.group)
    }
}
