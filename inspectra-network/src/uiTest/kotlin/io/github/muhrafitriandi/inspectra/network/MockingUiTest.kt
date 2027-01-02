package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.core.ui.ToolFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MockingUiTest {
    private val mocking = MockingTool()
    private val network = NetworkTool(mocking)
    private val host = ToolHost(close = {}, leave = {})
    private val mocks get() = mocking.mocks.value.orEmpty()

    private fun start(vararg mocks: Mock) {
        mocking.start(
            object : ToolStorage {
                override fun names() = emptyList<String>()

                override fun read(name: String) = null

                override fun write(name: String, text: String) = Unit

                override fun delete(name: String) = Unit
            },
        )
        mocks.reversed().forEach(mocking::save)
    }

    private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent { ToolFrame(host, content) }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun field(label: String) = hasContentDescription(label) and hasSetTextAction()

    /** The editor is one list, in which only the rows in sight exist. */
    private fun ComposeUiTest.scrollTo(matcher: SemanticsMatcher) = onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(matcher)

    private fun ComposeUiTest.type(label: String, text: String) {
        scrollTo(field(label))
        onNode(field(label)).performTextReplacement(text)
    }

    private fun ComposeUiTest.tap(text: String) {
        scrollTo(hasText(text))
        onNodeWithText(text).performClick()
    }

    private fun ComposeUiTest.openMock(vararg mocks: Mock) {
        start(*mocks)
        show { mocking.Content() }
        waitFor(mocks.first().url)
        onNodeWithText(mocks.first().url, substring = true).performClick()
    }

    private fun ComposeUiTest.openCall() {
        network.record("GET", "https://a.b/users?page=1", emptyList(), ByteArray(0)).run {
            responded(200, listOf("Content-Type" to "application/json"))
            received("""{"name":"Ana","pin":1}""".encodeToByteArray())
            finished()
        }
        waitUntil(timeoutMillis = 10_000) { network.calls.value.singleOrNull()?.outcome == Outcome.Done }
    }

    @Test
    fun writes_a_mock_from_scratch() = runComposeUiTest {
        start()
        show { mocking.Content() }
        waitFor("No mocks yet")
        onNodeWithText("New mock").performClick()
        onNodeWithText("Write one yourself").performClick()
        type("Address", "users")
        onNodeWithText("Save and turn on").performClick()
        onAllNodes(hasText("Start with /", substring = true)).onFirst().assertIsDisplayed()
        assertEquals(emptyList(), mocks)

        type("Address", "/users")
        type("Method", "purge")
        type("Status", "702")
        type("Delay in milliseconds", "250")
        onNodeWithText("Save and turn on").performClick()
        onNodeWithText("PURGE /users").assertIsDisplayed()
        onNodeWithText("702, after 250 ms").assertIsDisplayed()
        assertEquals(702, mocks.single().answer.status)

        onNode(isToggleable()).performClick()
        assertEquals(false, mocks.single().isOn)
    }

    @Test
    fun picks_the_usual_values_from_a_list() = runComposeUiTest {
        openMock(Mock(1, url = "/users"))
        type("Status", "not f")
        onNodeWithText("404").performClick()
        onNode(field("Status") and hasText("404")).assertExists()
        scrollTo(field("Method"))
        onNode(field("Method")).performClick()
        onNodeWithText("Create or act").performClick()
        onNodeWithText("Save").performClick()
        assertEquals("POST" to 404, mocks.single().run { method to answer.status })
    }

    @Test
    fun leaving_without_saving_can_be_taken_back() = runComposeUiTest {
        openMock(Mock(1, url = "/users"))
        type("Address", "/other")
        assertTrue(host.canGoBack)
        host.back()
        waitFor("Not saved")
        assertEquals("/users", mocks.single().url)
        onNodeWithText("Undo").performClick()
        onNode(field("Address") and hasText("/other")).assertExists()
    }

    @Test
    fun a_failure_needs_no_status() = runComposeUiTest {
        openMock(Mock(1, url = "/users"))
        tap("No connection")
        onNode(field("Status")).assertDoesNotExist()
        onNodeWithText("Save").performClick()
        waitFor("No connection")
        assertEquals(MockFailure.NoConnection, mocks.single().answer.failure)
    }

    @Test
    fun holding_a_mock_copies_or_deletes_it() = runComposeUiTest {
        start(Mock(1, url = "/users"), Mock(2, url = "/orders"))
        show { mocking.Content() }
        waitFor("/users")
        onNodeWithText("/users", substring = true).performTouchInput { longClick() }
        onNodeWithText("Duplicate").performClick()
        assertEquals(listOf("/users" to true, "/users" to false, "/orders" to true), mocks.map { it.url to it.isOn })

        onNodeWithText("/orders", substring = true).performTouchInput { longClick() }
        onNodeWithText("Delete").performClick()
        assertEquals(2, mocks.size)
        onNodeWithText("Undo").performClick()
        assertEquals("/orders", mocks.last().url)
    }

    @Test
    fun edits_the_body_as_fields_and_as_json() = runComposeUiTest {
        openMock(Mock(1, url = "/users", answer = MockAnswer(body = """{"name":"Ana","age":30}""")))
        type("name", "Budi")
        type("age", "3x")
        onNode(field("name")).performClick()
        waitFor("isn't a number")
        onNode(field("age") and hasText("30")).assertExists()

        scrollTo(hasText("Add field"))
        onNodeWithText("Add field").performClick()
        onNode(field("Name")).performTextReplacement("score")
        onNode(field("Value")).performTextReplacement("1.50")
        onNodeWithText("Number").assertIsSelected()
        onNodeWithText("Add").performClick()
        scrollTo(hasText("JSON"))
        onNodeWithText("JSON").performClick()
        scrollTo(field("Body"))
        onNode(field("Body") and hasText("{\n  \"name\": \"Budi\",\n  \"age\": 30,\n  \"score\": 1.50\n}")).assertExists()

        onNode(field("Body")).performTextReplacement("{\"name\": oops}")
        waitFor("Mistake in line 1")
        tap("Fields")
        scrollTo(hasText("Change it in JSON"))
        onNodeWithText("Save").performClick()
        assertEquals("{\"name\": oops}", mocks.single().answer.body, "the app may have to handle just that")
    }

    @Test
    fun turns_a_call_into_a_mock() = runComposeUiTest {
        start()
        openCall()
        show { network.Content() }
        onNodeWithText("/users?page=1").performClick()
        onNodeWithText("Mock").performClick()
        onNodeWithText("As recorded").assertIsSelected()
        waitFor("Fits 1 of the recorded calls")
        type("Status", "503")
        onNodeWithText("Save and turn on").performClick()
        onNodeWithText("Mock").assertIsDisplayed()
        val mock = mocks.single()
        assertEquals("/users", mock.url)
        assertEquals(503, mock.answer.status)
        assertEquals("{\n  \"name\": \"Ana\",\n  \"pin\": \"•••\"\n}", mock.answer.body)
    }

    @Test
    fun starts_a_mock_from_a_recorded_call() = runComposeUiTest {
        start()
        openCall()
        show { mocking.Content() }
        waitFor("New mock")
        onNodeWithText("New mock").performClick()
        onNodeWithText("/users?page=1").performClick()
        onNode(field("Address") and hasText("/users")).assertExists()
    }

    @Test
    fun does_not_offer_what_would_do_nothing() = runComposeUiTest {
        openCall()
        show { network.Content() }
        onNodeWithText("/users?page=1").performClick()
        onNodeWithText("Share").assertIsDisplayed()
        onNodeWithText("Mock").assertDoesNotExist()
        assertNull(mocking.mocks.value)
    }

    @Test
    fun marks_a_mocked_call() = runComposeUiTest {
        network.record("GET", "https://a.b/users", emptyList(), ByteArray(0), mock = MockAnswer())
        waitUntil(timeoutMillis = 10_000) { network.calls.value.isNotEmpty() }
        show { network.Content() }
        onNodeWithText("mock").assertIsDisplayed()
    }

    @Test
    fun mocks_all_selected_calls_at_once() = runComposeUiTest {
        start()
        openCall()
        show { network.Content() }
        onNodeWithText("/users?page=1").performTouchInput { longClick() }
        onNodeWithText("Mock").performClick()
        waitFor("1 mock on")
        assertEquals("/users", mocks.single().url)
        onNodeWithText("Undo").performClick()
        assertEquals(emptyList(), mocks)
    }
}
