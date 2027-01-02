package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MockingToolTest {
    private class FakeStorage(
        var text: String? = null,
        private val broken: Boolean = false,
    ) : ToolStorage {
        override fun names() = listOf("mocks")

        override fun read(name: String) = if (broken) error("The disk is broken") else text

        override fun write(name: String, text: String) {
            this.text = text
        }

        override fun delete(name: String) = Unit
    }

    private fun tool(storage: ToolStorage? = FakeStorage()) = MockingTool(Dispatchers.Unconfined).also { tool -> storage?.let(tool::start) }

    private fun mock(
        id: Long,
        status: Int = 200,
        isOn: Boolean = true,
        url: String = "*/users",
    ) = Mock(id, isOn, url = url, answer = MockAnswer(status = status))

    private suspend fun MockingTool.answer(url: String = "https://a.b/users") = answerTo("GET", url, null)

    @Test
    fun the_first_mock_that_is_on_answers() = runTest {
        val tool = tool()
        assertNull(tool.answer())
        tool.save(mock(1, status = 500))
        tool.save(mock(2, status = 404))
        tool.save(mock(3, status = 418, isOn = false))
        tool.save(mock(4, status = 400, url = "*/orders"))
        assertEquals(404, tool.answer()?.status, "the newest that is on and fits")
        tool.delete(2)
        assertEquals(500, tool.answer()?.status)
        assertNull(tool.answer("https://a.b/other"))
    }

    @Test
    fun saving_again_keeps_the_place_in_the_list() {
        val tool = tool()
        listOf(1L, 2, 3).forEach { tool.save(mock(it)) }
        tool.save(mock(2, status = 500))
        assertEquals(listOf(3L to 200, 2L to 500, 1L to 200), tool.mocks.value?.map { it.id to it.answer.status })
        assertEquals(4, tool.newId())
    }

    @Test
    fun a_copy_stands_below_and_waits() {
        val tool = tool()
        tool.save(mock(1))
        tool.save(mock(2, status = 500))
        tool.duplicate(mock(2, status = 500))
        assertEquals(listOf(2L to true, 3L to false, 1L to true), tool.mocks.value?.map { it.id to it.isOn })
    }

    @Test
    fun a_deleted_mock_comes_back_where_it_was() {
        val tool = tool()
        listOf(1L, 2, 3).forEach { tool.save(mock(it)) }
        tool.delete(2)
        tool.restore(mock(2), 1)
        assertEquals(listOf(3L, 2, 1), tool.mocks.value?.map { it.id })
        tool.delete(1)
        tool.delete(2)
        tool.restore(mock(1), 2)
        assertEquals(listOf(3L, 1), tool.mocks.value?.map { it.id }, "the list got shorter meanwhile")
    }

    @Test
    fun counts_how_often_a_mock_answered() = runTest {
        val tool = tool()
        tool.save(mock(1))
        repeat(2) { tool.answer() }
        tool.answer("https://a.b/other")
        assertEquals(mapOf(1L to 2), tool.hits.value)
    }

    @Test
    fun mocks_survive_a_restart() = runTest {
        val storage = FakeStorage()
        val answer = MockAnswer(MockFailure.Timeout, 503, listOf("X" to "\"1\""), "{\n}", 900)
        tool(storage).save(Mock(1, method = "PUT", url = "*", bodyContains = "x", answer = answer))
        assertEquals(answer, tool(storage).answerTo("PUT", "https://a.b/", "x".encodeToByteArray()))
    }

    @Test
    fun does_nothing_until_it_is_started() = runTest {
        val storage = FakeStorage()
        tool(storage).save(mock(1))
        val notAllowed = tool(storage = null)
        assertNull(notAllowed.answer())
        assertNull(notAllowed.buttonNote.value)
    }

    @Test
    fun a_typed_header_cannot_contradict_the_body() = runTest {
        val tool = tool()
        tool.save(Mock(1, url = "*", answer = MockAnswer(headers = listOf("content-length" to "99", "Content-Type" to "text/plain; charset=iso-8859-1"), body = "é")))
        assertEquals(listOf("Content-Type" to "text/plain"), tool.answer()?.headers)
    }

    @Test
    fun a_change_before_the_mocks_are_read_waits_for_them() = runTest {
        val storage = FakeStorage()
        tool(storage).save(mock(1))
        val slow = MockingTool(StandardTestDispatcher(testScheduler)).also { it.start(storage) }
        slow.allOff()
        slow.save(mock(2))
        testScheduler.advanceUntilIdle()
        val expected = listOf(2L to true, 1L to false)
        assertEquals(expected, slow.mocks.value?.map { it.id to it.isOn })
        assertEquals(expected, tool(storage).mocks.value?.map { it.id to it.isOn }, "on the device too")
    }

    @Test
    fun storage_that_cannot_be_read_leaves_the_app_working() = runTest {
        val unreadable = FakeStorage("{not a list")
        assertNull(tool(unreadable).answer())
        assertEquals("{not a list", unreadable.text, "not overwritten by only looking")
        val tool = tool(FakeStorage(broken = true))
        assertNull(tool.answer())
        tool.save(mock(1))
        assertNotNull(tool.answer())
    }

    @Test
    fun the_button_says_when_a_mock_is_on() {
        val storage = FakeStorage()
        val tool = tool(storage)
        assertNull(tool.buttonNote.value)
        tool.save(mock(1))
        assertEquals("MOCK", tool.buttonNote.value)
        assertEquals("MOCK", tool(storage).buttonNote.value, "after a restart too")
        tool.clear()
        assertEquals("MOCK", tool.buttonNote.value, "clearing is for what was recorded")
        tool.allOff()
        assertNull(tool.buttonNote.value)
        assertEquals(listOf(false), tool.mocks.value?.map { it.isOn })
    }

    @Test
    fun the_hub_says_how_many_mocks_are_on() {
        val tool = tool()
        fun status() = tool.status.value?.run { text to tone }
        assertEquals("No mocks yet" to Tone.Neutral, status())
        tool.save(mock(1))
        tool.save(mock(2))
        assertEquals("2 mocks on" to Tone.Active, status())
        tool.save(mock(1).copy(isOn = false))
        assertEquals("1 mock on" to Tone.Active, status())
        tool.allOff()
        assertEquals("2 mocks, all off" to Tone.Neutral, status())
    }

    @Test
    fun what_is_saved_while_the_mocks_are_read_keeps_its_order() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = FakeStorage("""[{"id":1,"url":"/old"}]""")
        val tool = MockingTool(dispatcher).apply { start(storage) }
        tool.save(mock(2))
        // The very moment in which they are read, as from another thread.
        backgroundScope.launch(Dispatchers.Unconfined) {
            tool.mocks.first { it != null }
            tool.save(mock(3))
        }
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(3L, 2, 1), tool.mocks.value?.map { it.id })
        assertEquals(listOf(3L, 2, 1), tool(storage).mocks.value?.map { it.id }, "saved like that too")
    }
}
