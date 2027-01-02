package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Tone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MockFormTest {
    private val answer = MockAnswer(status = 404, headers = listOf("X-A" to "1: 2", "X-B" to ""), body = "{}", delayMillis = 300)
    private val mock = Mock(5, isOn = false, method = "POST", url = "*/a?b=*", bodyContains = "x", answer = answer)

    private fun form(change: MockForm.() -> Unit) = MockForm(mock).apply(change)

    @Test
    fun saving_without_a_change_changes_nothing() = assertEquals(mock, MockForm(mock).toMock())

    @Test
    fun an_empty_method_is_any_method() {
        assertNull(form { method = " " }.toMock()?.method)
        assertEquals("PATCH", form { method = "patch " }.toMock()?.method)
    }

    @Test
    fun says_what_is_wrong_and_cannot_be_saved() {
        val mistakes = listOf<Pair<MockForm.() -> Unit, MockForm.() -> String?>>(
            Pair({ url = "" }, { urlNote(emptyList()).mistake() }),
            Pair({ url = "users" }, { urlNote(emptyList()).mistake() }),
            Pair({ url = "/a b" }, { urlNote(emptyList()).mistake() }),
            Pair({ method = "GET IT" }, { methodNote().mistake() }),
            Pair({ status = "" }, { statusNote().mistake() }),
            Pair({ status = "101" }, { statusNote().mistake() }),
            Pair({ status = "1000" }, { statusNote().mistake() }),
            Pair({ delay = "-1" }, { delayNote().mistake() }),
            Pair({ delay = "99999999999" }, { delayNote().mistake() }),
            Pair({ headers = "no colon" }, { headersNote().mistake() }),
            Pair({ headers = "two words: 1" }, { headersNote().mistake() }),
            Pair({ headers = "X: \u00e9" }, { headersNote().mistake() }),
        )
        mistakes.forEachIndexed { index, (mistake, error) ->
            val form = form(mistake)
            assertEquals(form.error(), form.problem(), "mistake $index")
            assertNotNull(form.problem(), "mistake $index")
            assertNull(form.toMock(), "mistake $index")
        }
    }

    @Test
    fun what_a_failure_does_not_use_cannot_stop_it() {
        val saved = form {
            failure = MockFailure.Timeout
            status = ""
        }.toMock()
        assertEquals(MockFailure.Timeout, saved?.answer?.failure)
    }

    @Test
    fun an_empty_delay_is_none() = assertEquals(0, form { delay = "" }.toMock()?.answer?.delayMillis)

    private fun FieldNote?.mistake() = this?.text?.takeIf { isMistake }

    @Test
    fun any_method_and_status_that_can_exist_is_allowed() {
        val saved = form {
            method = "purge-cache"
            status = "999"
        }.toMock()
        assertEquals("PURGE-CACHE", saved?.method)
        assertEquals(999, saved?.answer?.status)
        assertEquals("Custom status", form { status = "600" }.statusNote().text)
        assertEquals(FieldNote("Server error", Tone.Bad), form { status = "500" }.statusNote(), "red, but no mistake")
    }

    @Test
    fun says_which_recorded_calls_it_fits() {
        val calls = listOf(call("POST", "https://a.b/a?b=1", body = bodyOf("x")), call("GET", "https://a.b/a?b=1"), call("POST", "https://a.b/c"))
        assertEquals("Fits 1 of the recorded calls: POST /a", MockForm(mock).urlNote(calls).text)
        assertEquals(
            "Fits 3 of the recorded calls: POST /a, GET /a…",
            form {
                method = ""
                url = "*"
                bodyContains = ""
            }.urlNote(calls).text,
        )
        assertEquals("Fits none of the recorded calls. It can still fit a later one.", form { url = "/z" }.urlNote(calls).text)
    }

    @Test
    fun says_what_a_delay_means() {
        assertEquals("Answers at once", form { delay = "" }.delayNote()?.text)
        assertNull(form { delay = "300" }.delayNote())
        assertEquals("1 second", form { delay = "1000" }.delayNote()?.text)
        assertEquals("1.05 seconds", form { delay = "1050" }.delayNote()?.text)
        assertEquals("15 seconds. The app may give up first, if its own timeout is shorter", form { delay = "15000" }.delayNote()?.text)
    }

    @Test
    fun says_when_the_app_gets_another_body_than_it_shows() {
        assertNull(MockForm(mock).bodyNote())
        assertEquals("An answer with 204 never has a body. The app gets none.", form { status = "204" }.bodyNote()?.text)
        assertEquals("An answer to HEAD never has a body. The app gets none.", form { method = "head" }.bodyNote()?.text)
        assertEquals("Mistake in line 1: a name in quotes is missing. The app gets it exactly like this.", form { body.text = "{a}" }.bodyNote()?.text)
        assertNotNull(form { body.text = "{\"pin\": \"•••\"}" }.bodyNote())
        assertEquals("plain text", form { body.text = "plain text" }.toMock()?.answer?.body, "a wrong body can be what someone wants to see")
    }

    @Test
    fun a_situation_fills_the_form_in() {
        val form = MockForm(mock)
        assertEquals(listOf("Success", "Server error", "Signed out", "No connection", "Timeout"), form.choices().first.map { it.title })
        assertNull(form.choices().second)
        form.choose(Situation.ServerError)
        assertEquals(Situation.ServerError, form.choices().second)
        assertEquals("500", form.status)
        assertEquals("300", form.delay, "the delay has nothing to do with it")
        form.choose(Situation.Timeout)
        assertEquals(Situation.Timeout, form.choices().second)
        form.choose(Situation.SignedOut)
        assertNull(form.failure)
        assertEquals(401, form.toMock()?.answer?.status)
        form.status = "403"
        assertNull(form.choices().second, "changed by hand")
    }

    @Test
    fun a_mock_from_a_call_can_go_back_to_what_was_recorded() {
        val text = """{"items":[{"id":1}],"total":1.50}"""
        val form = call(responseHeaders = listOf("X" to "1"), responseBody = bodyOf(text)).toMockForm(1)
        assertEquals(listOf("As recorded", "Empty list"), form.choices().first.take(2).map { it.title })
        assertEquals(Situation.AsRecorded, form.choices().second)
        form.choose(Situation.EmptyList)
        assertEquals("{\n  \"items\": [],\n  \"total\": 1.50\n}", form.body.text)
        assertEquals(Situation.EmptyList, form.choices().second)
        form.choose(Situation.NoConnection)
        form.choose(Situation.AsRecorded)
        assertEquals(form.recorded, form.toMock()?.answer)
        assertNull(form.hint)
        assertNotNull(call(responseBody = NetworkBody(null, 9, "image")).toMockForm(1).hint)
    }

    @Test
    fun knows_whether_leaving_loses_something() {
        assertFalse(MockForm(mock).isChanged())
        assertTrue(form { url = "" }.isChanged())
    }
}
