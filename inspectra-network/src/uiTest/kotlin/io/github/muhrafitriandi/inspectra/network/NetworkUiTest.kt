package io.github.muhrafitriandi.inspectra.network

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ui.ToolFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NetworkUiTest {
    private val network = NetworkTool()
    private val shared = mutableListOf<SharedContent>()
    private val host = ToolHost(close = {}, leave = {}, onShare = { shared += it })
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
        setContent { ToolFrame(host) { network.Content() } }
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.scrollTo(text: String) = onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))

    private fun ComposeUiTest.back() {
        assertTrue(host.canGoBack)
        host.back()
        waitForIdle()
    }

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
        waitFor("1 of 2 calls")
        onNodeWithText("/orders").assertDoesNotExist()
        search.performTextReplacement("nothing like it")
        waitFor("No call matches")
        onNodeWithText("Clear search and filters").performClick()

        onNodeWithText("/users").performClick()
        waitFor("Response body")
        scrollTo("token")
        onNodeWithText("abc", substring = true).assertDoesNotExist()
        scrollTo("\"Ana\"")
        scrollTo("\"•••\"")
        back()
        onNodeWithText("/orders").performClick()
        waitFor("Request body")
        scrollTo("item")
        back()
        assertFalse(host.canGoBack, "back on the list leaves the tool")
    }

    @Test
    fun a_search_says_where_in_a_call_it_found_the_text() = runComposeUiTest {
        call("https://a.b/users", answer = """{"name":"Ana"}""")
        show(1)
        onNode(hasSetTextAction()).performTextInput("ana")
        waitFor("In the received body: ")
    }

    @Test
    fun filters_by_status_and_takes_the_filter_off_again() = runComposeUiTest {
        call("https://a.b/users")
        call("https://a.b/orders", status = 503)
        show(2)
        onNodeWithText("Status").performClick()
        onNode(isToggleable() and hasText("5xx")).performClick()
        // The menu stays, for more than one status.
        back()
        waitFor("1 of 2 calls")
        onNodeWithText("/users").assertDoesNotExist()
        onNodeWithContentDescription("Clear the status filter").performClick()
        waitFor("/users")
        onNodeWithText("2 calls").assertExists()
    }

    @Test
    fun finds_a_text_inside_a_call() = runComposeUiTest {
        // Not only a number: the time of the call could have it too.
        val items = List(300) { """{"id":"n$it"}""" }
        call("https://a.b/many", answer = items.joinToString(",", "[", "]"))
        show(1)
        onNodeWithText("/many").performClick()
        onNode(isToggleable() and hasText("JSON")).performClick()
        waitFor("Find in this call")
        onNodeWithText("Find in this call").performClick()
        onNode(hasSetTextAction()).performTextInput("id  n299")
        waitFor("None")
        onNode(hasSetTextAction()).performTextReplacement("n299")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("n299", substring = true) and !hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        back()
        onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun shows_all_of_it_as_json() = runComposeUiTest {
        call("https://a.b/users?page=2", answer = """{"name":"Ana"}""")
        show(1)
        onNodeWithText("/users").performClick()
        onNode(isToggleable() and hasText("JSON")).performClick()
        waitFor("\"page\": \"2\"")
        scrollTo("\"name\": \"Ana\"")
    }

    @Test
    fun shows_why_a_call_failed() = runComposeUiTest {
        network.record("GET", "https://a.b/slow", emptyList(), ByteArray(0)).failed(IllegalStateException("too slow"))
        show(1)
        onNodeWithText("Failed").assertIsDisplayed()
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
        scrollTo("/large")
        onNodeWithText("/large").performClick()
        waitFor("Response body")
        // Not with scrollTo: that looks at every page on the way, which takes a slow emulator a minute.
        onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(6_000)
        waitUntil(timeoutMillis = 10_000) { farthestItem() > 1_000 }
    }

    private fun ComposeUiTest.farthestItem() = onAllNodes(hasText("id ", substring = true) and hasClickAction()).fetchSemanticsNodes().maxOfOrNull { node ->
        node.config[SemanticsProperties.Text].joinToString("").substringAfter("id ").toIntOrNull() ?: 0
    } ?: 0

    @Test
    fun a_call_that_is_cleared_while_open_closes() = runComposeUiTest {
        call("https://a.b/gone")
        show(1)
        onNodeWithText("/gone").performClick()
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Copy as cURL").performClick()
        waitFor("cURL copied")
        network.clear()
        waitFor("No calls yet")
        assertFalse(host.canGoBack)
    }

    @Test
    fun the_menu_pauses_and_clears() = runComposeUiTest {
        call("https://a.b/one")
        show(1)
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Pause recording").performClick()
        onNodeWithText("Paused").assertIsDisplayed()
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Record again").assertIsDisplayed()
        onNodeWithText("Clear the calls").performClick()
        waitFor("No calls yet")
    }

    @Test
    fun selects_calls_across_searches_and_shares_them() = runComposeUiTest {
        call("https://a.b/users")
        call("https://a.b/orders")
        call("https://a.b/menu")
        show(3)
        onNodeWithText("/orders").performTouchInput { longClick() }
        onNodeWithText("1 selected").assertIsDisplayed()
        onNode(hasSetTextAction()).performTextInput("users")
        waitFor("1 of 3 calls")
        onNodeWithText("1 more selected outside this search").assertIsDisplayed()
        onNodeWithText("All 1 shown").performClick()
        onNodeWithText("2 selected").assertIsDisplayed()
        onNodeWithText("Share").performClick()
        onNodeWithText("Share 2 calls").assertIsDisplayed()
        onNodeWithText("HAR").performClick()
        onNode(hasText("Share") and hasClickAction() and isEnabled()).assertExists()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("\"log\"", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasText("Share")).onLast().performClick()
        assertEquals("selected-calls.har", shared.single().files.single().name)
        // Until the sheet is gone, Back belongs to it.
        onNodeWithText("Share 2 calls").assertDoesNotExist()
        back()
        onNodeWithText("2 selected").assertDoesNotExist()
    }

    @Test
    fun shares_one_call_as_a_message_without_personal_data() = runComposeUiTest {
        call("https://a.b/users", answer = """{"email":"ana@x.id","age":3}""")
        show(1)
        onNodeWithText("/users").performClick()
        onNodeWithText("Share").performClick()
        waitFor("Looks personal")
        onNodeWithText("Message").performClick()
        onAllNodes(hasText("Share")).onLast().performClick()
        val text = shared.single().text.orEmpty()
        assertTrue("\"age\": 3" in text, text)
        assertFalse("ana@x.id" in text, text)
    }

    @Test
    fun reports_a_problem_with_the_calls_before_it() = runComposeUiTest {
        call("https://a.b/users")
        call("https://a.b/orders", status = 500)
        show(2)
        onNodeWithText("/orders").performClick()
        onNodeWithText("Report").performClick()
        onNodeWithText("Report a problem").assertIsDisplayed()
        onNode(hasContentDescription("What did you expect?") and hasSetTextAction()).performTextInput("It works")
        onAllNodes(hasText("Share")).onLast().performClick()
        waitUntil(timeoutMillis = 10_000) { shared.isNotEmpty() }
        val (report, collection) = shared.single().files
        assertTrue("**Expected:** It works" in report.text && "GET /users: 200" in report.text, report.text)
        assertTrue(collection.name.endsWith(".inspectra.json") && "/users" in collection.text, collection.text)
    }
}
