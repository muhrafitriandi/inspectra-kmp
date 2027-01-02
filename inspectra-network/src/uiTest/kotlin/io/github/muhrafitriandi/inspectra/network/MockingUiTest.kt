package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.LocalToolBack
import io.github.muhrafitriandi.inspectra.core.ToolBack
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MockingUiTest {
    private val mocking = MockingTool()
    private val network = NetworkTool(mocking = mocking)
    private val back = ToolBack()

    private fun start() = mocking.start(
        object : ToolStorage {
            override fun read() = null

            override fun write(text: String) = Unit
        },
    )

    private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent { CompositionLocalProvider(LocalToolBack provides back, content = content) }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.type(label: String, text: String) = onNode(hasText(label, substring = true) and hasSetTextAction()).performScrollTo().performTextReplacement(text)

    private fun ComposeUiTest.openCall() {
        network.record("GET", "https://a.b/users?page=1", emptyList(), ByteArray(0)).run {
            responded(200, listOf("Content-Type" to "application/json"))
            received("""{"name":"Ana","pin":1}""".encodeToByteArray())
            finished()
        }
        waitUntil(timeoutMillis = 10_000) { network.calls.value.singleOrNull()?.outcome == Outcome.Done }
        show { network.Content() }
        onNodeWithText("/users", substring = true).performClick()
    }

    @Test
    fun writes_a_mock_from_scratch() = runComposeUiTest {
        start()
        show { mocking.Content() }
        waitFor("No mocks yet")
        onNodeWithText("New mock").performClick()
        type("URL", "/users")
        type("Status", "500")
        onNodeWithText("Save").performClick()
        onNodeWithText("Start with", substring = true).assertIsDisplayed()
        assertEquals(emptyList(), mocking.mocks.value)

        type("URL", "*/users")
        type("Delay", "250")
        onNodeWithText("Save").performClick()
        onNodeWithText("*/users").assertIsDisplayed()
        assertEquals(MockAnswer(status = 500, delayMillis = 250), mocking.mocks.value?.single()?.answer)

        onNode(isToggleable()).performClick()
        assertEquals(false, mocking.mocks.value?.single()?.isOn)
        onNodeWithText("*/users").performClick()
        onNodeWithText("Delete").performClick()
        onNodeWithText("No mocks yet", substring = true).assertIsDisplayed()
    }

    @Test
    fun back_leaves_a_mock_as_it_was() = runComposeUiTest {
        start()
        mocking.save(Mock(1, url = "*/users"))
        show { mocking.Content() }
        waitFor("*/users")
        onNodeWithText("*/users").performClick()
        type("URL", "*/other")
        assertTrue(back.handle())
        waitFor("*/users")
        onNodeWithText("New mock").assertIsDisplayed()
    }

    @Test
    fun a_failure_needs_no_status() = runComposeUiTest {
        start()
        show { mocking.Content() }
        waitFor("New mock")
        onNodeWithText("New mock").performClick()
        type("URL", "*")
        onNodeWithText("No connection").performScrollTo().performClick()
        onNodeWithText("Status").assertDoesNotExist()
        onNodeWithText("Save").performClick()
        waitFor("No connection")
        assertEquals(MockFailure.NoConnection, mocking.mocks.value?.single()?.answer?.failure)
    }

    @Test
    fun turns_a_call_into_a_mock() = runComposeUiTest {
        start()
        openCall()
        onNodeWithText("Mock this call").performClick()
        onNodeWithText("Masked values", substring = true).assertExists()
        type("Status", "503")
        onNodeWithText("Save").performClick()
        onNodeWithText("Mock this call").assertIsDisplayed()
        val mock = mocking.mocks.value?.single()
        assertEquals("https://a.b/users", mock?.url)
        assertEquals(503, mock?.answer?.status)
        assertEquals("{\n  \"name\": \"Ana\",\n  \"pin\": \"•••\"\n}", mock?.answer?.body)
    }

    @Test
    fun does_not_offer_what_would_do_nothing() = runComposeUiTest {
        openCall()
        onNodeWithText("Copy as cURL").assertIsDisplayed()
        onNodeWithText("Mock this call").assertDoesNotExist()
    }

    @Test
    fun marks_a_mocked_call() = runComposeUiTest {
        network.record("GET", "https://a.b/users", emptyList(), ByteArray(0), isMocked = true)
        waitUntil(timeoutMillis = 10_000) { network.calls.value.isNotEmpty() }
        show { network.Content() }
        onNodeWithText("Mocked", substring = true).assertIsDisplayed()
    }
}
