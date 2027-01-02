package io.github.muhrafitriandi.inspectra.network

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.core.ui.ToolFrame
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CollectionsUiTest {
    private val mocking = MockingTool()
    private val network = NetworkTool(mocking)
    private val shared = mutableListOf<SharedContent>()
    private var file = PickedFile("", "")
    private val host = ToolHost(close = {}, leave = {}, onShare = { shared += it }, onPickFile = { it(file) })
    private val collections get() = network.collections.all.value.orEmpty()
    private val mocks get() = mocking.mocks.value.orEmpty()
    private val json = listOf("Content-Type" to "application/json")

    private object NoStorage : ToolStorage {
        override fun names() = emptyList<String>()

        override fun read(name: String) = null

        override fun write(name: String, text: String) = Unit

        override fun delete(name: String) = Unit
    }

    private fun record(path: String, status: Int = 200) = network.record("GET", "https://a.b$path", json, ByteArray(0)).run {
        responded(status, json)
        received("""{"id":1,"total":1.50}""".encodeToByteArray())
        finished()
    }

    private fun ComposeUiTest.start(vararg paths: String, isMocking: Boolean = false) {
        network.start(NoStorage)
        mocking.start(NoStorage)
        paths.forEach(::record)
        waitUntil(timeoutMillis = 10_000) {
            network.calls.value.run { size == paths.size && none { it.outcome == Outcome.InProgress } } && network.collections.all.value != null && mocking.mocks.value != null
        }
        setContent { ToolFrame(host) { if (isMocking) mocking.Content() else network.Content() } }
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun field(label: String) = hasContentDescription(label) and hasSetTextAction()

    private fun ComposeUiTest.scrollTo(matcher: SemanticsMatcher) = onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(matcher)

    private fun ComposeUiTest.hold(text: String) = onNodeWithText(text, substring = true).performTouchInput { longClick() }

    @Test
    fun saves_calls_and_finds_them_again() = runComposeUiTest {
        start("/menu/1", "/menu/2", "/orders")
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Save all calls shown").performClick()
        onNode(field("Name of the collection")).performTextReplacement("Sprint 10")
        onNode(field("Group")).performScrollTo().performTextReplacement("Checkout")
        onNodeWithText("3 selected, 2 saved").assertExists()
        onNodeWithText("Save").performClick()
        waitFor("2 calls saved in Sprint 10")
        onNodeWithText("Collections").performClick()
        onNodeWithText("Sprint 10").performClick()
        onNodeWithText("Checkout").assertIsDisplayed()
        onNodeWithText("/orders").performClick()
        waitFor("Saved in")
        host.back()
        waitForIdle()
        host.back()
        waitFor("Hold a collection")
        // The recorded call knows it too.
        onNodeWithText("Calls").performClick()
        onNodeWithText("/orders").performClick()
        waitFor("Saved in")
        // The group in which the same endpoint is already.
        onNodeWithText("Save").performClick()
        onNode(field("Group") and hasText("Checkout")).assertExists()
    }

    @Test
    fun a_saved_call_can_be_edited_and_taken_back() = runComposeUiTest {
        start("/orders")
        network.collections.add(CallCollection(0, "Sprint 10").plus(network.calls.value))
        onNodeWithText("Collections").performClick()
        onNodeWithText("Sprint 10").performClick()
        onNodeWithText("/orders").performClick()
        onNodeWithText("Edit").performClick()
        scrollTo(field("Status"))
        onNode(field("Status")).performTextReplacement("503")
        onNodeWithText("Save").performClick()
        waitFor("Edited after it was saved")
        val edited = collections.single().calls.single()
        assertEquals(503 to 200, edited.call.status to edited.original?.status)
        assertContains(edited.call.responseBody?.text.orEmpty(), "1.50")
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Undo my changes").performClick()
        waitUntil { collections.single().calls.single().original == null }
        assertEquals(200, collections.single().calls.single().call.status)
    }

    @Test
    fun leaving_the_editor_loses_nothing() = runComposeUiTest {
        start("/orders")
        network.collections.add(CallCollection(0, "Sprint 10").plus(network.calls.value))
        onNodeWithText("Collections").performClick()
        onNodeWithText("Sprint 10").performClick()
        onNodeWithText("Add").performClick()
        onNodeWithText("Write one yourself").performClick()
        onNode(field("Address")).performTextReplacement("https://a.b/favorites")
        host.back()
        waitFor("Not saved")
        onNodeWithText("Undo").performClick()
        onNode(field("Address")).assertExists()
        onNodeWithText("Add to Sprint 10").performClick()
        waitFor("Written by hand")
        assertEquals("https://a.b/favorites", collections.single().calls.last().call.url)
    }

    @Test
    fun collects_while_the_app_is_used() = runComposeUiTest {
        start()
        onNodeWithText("Collections").performClick()
        onNodeWithText("New").performClick()
        onNode(field("Name")).performTextReplacement("Sprint 10")
        onNodeWithText("Create").performClick()
        waitFor("No calls yet")
        onNode(hasContentDescription("Collect while I use the app") and isToggleable()).performClick()
        waitUntil { collections.single().isCollecting }
        record("/menu/7")
        waitFor("/menu/7")
    }

    @Test
    fun selects_groups_and_removes_saved_calls() = runComposeUiTest {
        start("/menu", "/orders")
        network.collections.add(CallCollection(0, "Sprint 10").plus(network.calls.value))
        onNodeWithText("Collections").performClick()
        onNodeWithText("Sprint 10").performClick()
        hold("/menu")
        onNodeWithText("Group").performClick()
        onNode(field("Group")).performTextReplacement("Home")
        onNodeWithText("Move").performClick()
        waitFor("Not grouped")
        assertEquals(setOf("/menu" to "Home", "/orders" to ""), collections.single().calls.map { it.call.address.path to it.group }.toSet())
        hold("/orders")
        onNodeWithText("Remove").performClick()
        waitFor("1 call removed")
        assertEquals(1, collections.single().calls.size)
        onNodeWithText("Undo").performClick()
        waitUntil { collections.single().calls.size == 2 }
    }

    @Test
    fun holding_a_collection_shares_or_deletes_it() = runComposeUiTest {
        start("/menu")
        network.collections.add(CallCollection(0, "Sprint 10", "For the release", listOf("Menu")).plus(network.calls.value, "Home"))
        onNodeWithText("Collections").performClick()
        hold("Sprint 10")
        onNodeWithText("Share").performClick()
        waitFor("Share this call")
        waitFor("inspectra-collection")
        onNodeWithText("Share").performClick()
        waitUntil { shared.isNotEmpty() }
        val sent = CollectionFile.read(shared.single().files.single().text).collection
        assertEquals(listOf("Sprint 10", "For the release", listOf("Menu"), listOf("Home")), listOf(sent.name, sent.note, sent.labels, sent.groups))
        waitForIdle()
        hold("Sprint 10")
        onNodeWithText("Delete collection").performClick()
        waitFor("No collections yet")
        onNodeWithText("Undo").performClick()
        waitFor("1 call")
    }

    @Test
    fun imports_a_file_from_a_teammate() = runComposeUiTest {
        start("/menu")
        val theirs = CallCollection(0, "Rina", calls = listOf(SavedCall(network.calls.value.single().copy(responseBody = NetworkBody("""{"id":2}""", 8, null)))))
        file = PickedFile("rina.inspectra.json", CollectionFile.write(theirs, listOf(Mock(1, url = "/pay", answer = MockAnswer(MockFailure.Timeout)))))
        network.collections.add(CallCollection(0, "Sprint 10").plus(network.calls.value))
        onNodeWithText("Collections").performClick()
        onNodeWithText("Import").performClick()
        waitFor("Import 1 call and 1 mock")
        onNodeWithText("Add to Sprint 10").performClick()
        waitFor("Differs")
        // Nothing of mine is touched unless someone wants it.
        onNodeWithText("Import 1 mock").assertExists()
        onNodeWithText("Take the file's").performClick()
        onNodeWithText("Import 1 call and 1 mock").performClick()
        waitFor("Imported into Sprint 10 and Mocking")
        assertEquals("""{"id":2}""", collections.single().calls.single().call.responseBody?.text)
        assertEquals(listOf("/pay" to false), mocks.map { it.url to it.isOn })
        onNodeWithText("Undo").performClick()
        waitUntil { mocks.isEmpty() }
        assertContains(collections.single().calls.single().call.responseBody?.text.orEmpty(), "1.50")
    }

    @Test
    fun says_why_a_file_cannot_be_imported() = runComposeUiTest {
        start()
        file = PickedFile("photo.png", null)
        onNodeWithText("Collections").performClick()
        onNodeWithText("Import").performClick()
        waitFor("photo.png: This is no text")
        assertEquals(emptyList(), collections)
    }

    @Test
    fun mocks_travel_in_a_file_without_secrets() = runComposeUiTest {
        start(isMocking = true)
        mocking.save(Mock(1, url = "/login", answer = MockAnswer(body = """{"token":"abc","email":"ana@b.c","total":1.50}""")))
        waitFor("/login")
        onNodeWithText("Share").performClick()
        waitFor("Email address")
        onNodeWithText("Share the file").performClick()
        waitUntil { shared.isNotEmpty() }
        val text = shared.single().files.single().text
        assertTrue("abc" !in text && "ana@b.c" !in text, text)
        file = PickedFile("mocks.inspectra.json", text)
        waitForIdle()
        onNodeWithText("Import").performClick()
        waitFor("Differs")
        onNodeWithText("You have it all").assertIsNotEnabled()
        onNodeWithText("Keep both").performClick()
        onNodeWithText("Import 1 mock").performClick()
        waitUntil { mocks.size == 2 }
        assertContains(mocks.first().answer.body, "\"email\": \"hidden\"")
    }

    @Test
    fun collections_open_in_mocking_too() = runComposeUiTest {
        start("/orders", isMocking = true)
        network.collections.add(CallCollection(0, "Sprint 10").plus(network.calls.value))
        waitFor("Sprint 10")
        onNodeWithText("Sprint 10").performClick()
        onNodeWithText("/orders").performClick()
        onNodeWithText("Mock").performClick()
        onNodeWithText("Save and turn on").performClick()
        waitUntil { mocks.isNotEmpty() }
        assertEquals("/orders", mocks.single().url)
        waitFor("Saved in")
    }

    @Test
    fun offers_nothing_to_save_when_nothing_is_kept() = runComposeUiTest {
        record("/menu")
        waitUntil(timeoutMillis = 10_000) { network.calls.value.any { it.outcome == Outcome.Done } }
        setContent { ToolFrame(host) { network.Content() } }
        onNodeWithText("Collections").assertDoesNotExist()
        onNodeWithText("/menu").performClick()
        onNodeWithText("Share").assertIsDisplayed()
        onNodeWithText("Save").assertDoesNotExist()
        assertNull(network.collections.all.value)
        assertNotNull(network.calls.value.single().responseBody)
    }

    private fun saveHidden() {
        val calls = network.calls.value
        network.collections.add(
            CallCollection(0, "Sprint 10").plus(
                calls.mapIndexed { index, call ->
                    if (index ==
                        0
                    ) {
                        call.copy(responseBody = NetworkBody("""{"token":"•••"}""", 15, null))
                    } else {
                        call
                    }
                },
            ),
        )
    }

    @Test
    fun a_collection_is_played_back_from_mocking() = runComposeUiTest {
        start("/menu", "/orders", isMocking = true)
        saveHidden()
        waitFor("Play back a collection")
        onNode(isToggleable() and hasContentDescription("Play back Sprint 10")).performClick()
        waitFor("The button shows PLAY")
        waitFor("1 call is answered from the file")
        waitUntil { mocking.buttonNote.value == "PLAY" }
        onNodeWithText("Stop").performClick()
        waitUntil { mocking.buttonNote.value == null }
        onNodeWithText("Undo").performClick()
        waitUntil { mocking.buttonNote.value == "PLAY" }
        onNodeWithText("All off").performClick()
        waitUntil { mocking.buttonNote.value == null }
    }

    @Test
    fun a_collection_says_what_the_server_answers() = runComposeUiTest {
        start("/menu", "/orders")
        saveHidden()
        onNodeWithText("Collections").performClick()
        onNodeWithText("Sprint 10").performClick()
        onNode(isToggleable() and hasContentDescription("Play back")).performClick()
        waitUntil { network.playBack.current.value != null }
        onNodeWithText("1 call goes to the server meanwhile", substring = true).assertExists()
        scrollTo(hasText("the server answers", substring = true))
        onNodeWithText("/orders").performClick()
        waitFor("The server answers: the answer has hidden values")
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Play back anyway").performClick()
        waitFor("Played anyway")
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Let the server answer").assertExists()
    }

    @Test
    fun deleting_a_collection_stops_it() = runComposeUiTest {
        start("/menu")
        saveHidden()
        network.playBack.play(collections.single().id)
        onNodeWithText("Collections").performClick()
        waitFor("Playing back Sprint 10")
        onNodeWithText("Hold a collection", substring = true).assertExists()
        onAllNodes(hasText("Sprint 10") and hasClickAction()).onFirst().performTouchInput { longClick() }
        onNodeWithText("Delete collection").performClick()
        waitFor("The server answers again")
        waitUntil { network.playBack.current.value == null }
        network.collections.add(CallCollection(0, "Another one"))
        waitForIdle()
        assertNull(network.playBack.current.value)
        onNodeWithText("Undo").performClick()
        waitUntil { network.playBack.current.value?.name == "Sprint 10" }
    }
}
