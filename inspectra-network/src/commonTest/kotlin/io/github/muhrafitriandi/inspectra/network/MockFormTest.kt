package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
            Pair({ url = "" }, { urlError }),
            Pair({ url = "/users" }, { urlError }),
            Pair({ status = "" }, { statusError }),
            Pair({ status = "101" }, { statusError }),
            Pair({ status = "600" }, { statusError }),
            Pair({ delay = "-1" }, { delayError }),
            Pair({ delay = "99999999999" }, { delayError }),
            Pair({ headers = "no colon" }, { headersError }),
            Pair({ headers = "two words: 1" }, { headersError }),
            Pair({ headers = "X: \u00e9" }, { headersError }),
        )
        mistakes.forEachIndexed { index, (mistake, error) ->
            val form = form(mistake)
            assertNotNull(form.error(), "mistake $index")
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
}
