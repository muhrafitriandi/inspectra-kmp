package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.LocalToolBack
import io.github.muhrafitriandi.inspectra.core.ToolBack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NetworkUiTest {
    private val network = NetworkTool()
    private val back = ToolBack()
    private val json = listOf("Content-Type" to "application/json")

    private fun call(
        url: String,
        status: Int = 200,
        answer: String = "{}",
        body: String = "",
    ) = network.record(if (body.isEmpty()) "GET" else "POST", url, json, body.encodeToByteArray()).run {
        responded(status, json)
        received(answer.encodeToByteArray())
        finished()
    }

    private fun ComposeUiTest.show(calls: Int) {
        // The log is written on a thread of its own, which takes its time on an emulator.
        waitUntil(timeoutMillis = 10_000) { network.calls.value.run { size == calls && none { it.outcome == Outcome.InProgress } } }
        setContent { CompositionLocalProvider(LocalToolBack provides back) { network.Content() } }
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun says_what_to_do_when_there_is_nothing() = runComposeUiTest {
        show(0)
        onNodeWithText("No calls yet", substring = true).assertIsDisplayed()
    }

    @Test
    fun finds_a_call_and_shows_it_without_its_secrets() = runComposeUiTest {
        call("https://a.b/users?token=abc", answer = """{"name":"Ana","pin":"1234"}""")
        call("https://a.b/orders", status = 500, body = """{"item":7}""")
        show(2)
        val search = onNode(hasSetTextAction())
        search.performTextInput("users")
        onNodeWithText("/orders").assertDoesNotExist()
        search.performTextReplacement("nothing like it")
        onNodeWithText("No call matches", substring = true).assertIsDisplayed()
        search.performTextReplacement("")

        onNodeWithText("/users?token=•••").performClick()
        waitFor("\"name\": \"Ana\"")
        onNodeWithText("\"pin\": \"•••\"", substring = true).assertExists()

        assertTrue(back.handle())
        waitForIdle()
        onNodeWithText("/orders").performClick()
        onNodeWithText("Request").performClick()
        waitFor("\"item\": 7")
        assertTrue(back.handle())
        waitForIdle()
        assertFalse(back.handle(), "back on the list leaves the tool")
    }

    @Test
    fun shows_why_a_call_failed() = runComposeUiTest {
        network.record("GET", "https://a.b/slow", emptyList(), ByteArray(0)).failed(IllegalStateException("too slow"))
        show(1)
        onNodeWithText("Failed", substring = true).assertIsDisplayed()
        onNodeWithText("/slow").performClick()
        onNodeWithText("IllegalStateException: too slow").assertIsDisplayed()
    }

    @Test
    fun a_long_list_and_a_large_answer_stay_usable() = runComposeUiTest {
        val items = List(8_000) { """{"id":$it,"name":"n"}""" }
        call("https://a.b/large", answer = items.joinToString(",", "[", "]"))
        repeat(150) { call("https://a.b/call/$it") }
        show(151)
        onNodeWithText("/call/149").assertIsDisplayed()
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("/large"))
        onNodeWithText("/large").performClick()
        waitFor("\"id\": 0")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("\"id\": 2000", substring = true))
    }

    @Test
    fun a_call_that_is_cleared_while_open_closes() = runComposeUiTest {
        call("https://a.b/gone")
        show(1)
        onNodeWithText("/gone").performClick()
        onNodeWithText("Copy as cURL").performClick()
        waitFor("Copied")
        network.clear()
        waitFor("No calls yet")
        assertEquals(false, back.handle())
    }
}
