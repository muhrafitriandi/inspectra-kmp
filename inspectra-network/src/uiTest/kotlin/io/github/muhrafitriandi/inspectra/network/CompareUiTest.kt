package io.github.muhrafitriandi.inspectra.network

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.core.ui.ToolFrame
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class CompareUiTest {
    private val files = mutableMapOf<String, String>()
    private val network = NetworkTool()
    private val shared = mutableListOf<SharedContent>()
    private val host = ToolHost(close = {}, leave = {}, onShare = { shared += it })
    private val json = listOf("Content-Type" to "application/json")

    private val storage = object : ToolStorage {
        override fun names() = files.keys.toList()

        override fun read(name: String) = files[name]

        override fun write(name: String, text: String) {
            files[name] = text
        }

        override fun delete(name: String) {
            files -= name
        }
    }

    private fun order(
        status: Int,
        sent: String,
        answer: String,
    ) = network.record("POST", "https://a.b/orders", json, sent.encodeToByteArray()).run {
        responded(status, json)
        received(answer.encodeToByteArray())
        finished()
    }

    private fun ComposeUiTest.start() {
        network.start(storage)
        order(201, """{"voucher":null,"phone":"0812","count":1}""", """{"id":7}""")
        order(422, """{"voucher":"OLD","phone":"0813","count":1}""", """{"field":"voucher"}""")
        waitUntil(timeoutMillis = 10_000) { network.calls.value.run { size == 2 && none { it.outcome == Outcome.InProgress } } && network.collections.all.value != null }
        setContent { ToolFrame(host) { network.Content() } }
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.scrollTo(text: String) = onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(text, substring = true))

    /** The failed one, which is the newer one. */
    private fun ComposeUiTest.compare() {
        onAllNodes(hasText("/orders")).onFirst().performClick()
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Compare").performClick()
        waitFor("201 became 422")
    }

    @Test
    fun compares_a_failed_call_with_the_one_that_worked() = runComposeUiTest {
        start()
        compare()
        waitFor("The error names voucher")
        scrollTo("Named in the error")
        onNodeWithContentDescription("Swap before and after").performClick()
        waitFor("422 became 201")
        host.back()
        waitFor("General")
    }

    @Test
    fun shows_it_line_by_line() = runComposeUiTest {
        start()
        compare()
        scrollTo("JSON, line by line")
        onNodeWithText("JSON, line by line").performClick()
        waitFor("\"voucher\": \"OLD\",")
        scrollTo("\"voucher\": null,")
        scrollTo("\"count\": 1")
    }

    @Test
    fun what_someone_leaves_out_stays_out() = runComposeUiTest {
        start()
        compare()
        scrollTo("phone")
        onNodeWithText("phone", substring = true).performClick()
        onNodeWithText("Leave out from now on").performClick()
        waitFor("phone is left out from now on")
        waitUntil { "phone" in files["left-out"].orEmpty() }
        assertFalse("0812" in files["left-out"].orEmpty(), "only the name is kept")
        scrollTo("Left out: changes every time")
        onNodeWithText("Undo").performClick()
        waitUntil { "phone" !in files["left-out"].orEmpty() }
    }

    @Test
    fun another_call_can_take_a_side() = runComposeUiTest {
        start()
        network.collections.add(CallCollection(0, "Sprint 10").plus(listOf(network.calls.value.first().copy(status = 500))))
        compare()
        onAllNodes(hasText("After") and hasText("Change")).onFirst().performClick()
        waitFor("Saved in a collection")
        onNodeWithText("Sprint 10", substring = true).performClick()
        waitFor("201 became 500")
        waitFor("Sprint 10")
    }

    @Test
    fun two_selected_calls_are_compared_and_shared_without_personal_data() = runComposeUiTest {
        start()
        onAllNodes(hasText("/orders")).onFirst().performTouchInput { longClick() }
        onNodeWithText("Compare").performClick()
        waitFor("Pick two calls to compare")
        onNodeWithText("1 selected").assertExists()
        onAllNodes(hasText("/orders")).onLast().performClick()
        onNodeWithText("Compare").performClick()
        waitFor("201 became 422")
        onNodeWithText("Share").performClick()
        waitFor("## POST /orders")
        onAllNodes(hasText("Share")).onLast().performClick()
        waitUntil { shared.isNotEmpty() }
        val file = shared.single().files.single()
        assertEquals("compare-post-orders-422-201.md", file.name)
        assertContains(file.text, "**voucher**")
        assertFalse("0813" in file.text, file.text)
    }

    @Test
    fun a_call_without_a_partner_says_so() = runComposeUiTest {
        network.start(storage)
        order(200, "{}", "{}")
        waitUntil(timeoutMillis = 10_000) { network.calls.value.any { it.outcome == Outcome.Done } }
        setContent { ToolFrame(host) { network.Content() } }
        onNodeWithText("/orders").performClick()
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Compare").performClick()
        waitFor("There is no other call yet")
        host.back()
        waitForIdle()
        onNodeWithText("There is no other call yet", substring = true).assertDoesNotExist()
    }
}
