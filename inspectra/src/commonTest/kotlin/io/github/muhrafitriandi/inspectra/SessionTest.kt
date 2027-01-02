package io.github.muhrafitriandi.inspectra

import androidx.compose.runtime.Composable
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionTest {
    private class FakeTool(
        override val id: String,
        override val buttonNote: MutableStateFlow<String?>? = null,
    ) : InspectraTool {
        override val title = id
        override val risk = ToolRisk.Observe

        @Composable
        override fun Content() = Unit

        override fun clear() = Unit
    }

    private object NoStorage : ToolStorage {
        override fun read() = null

        override fun write(text: String) = Unit
    }

    @Test
    fun every_tool_starts_with_a_storage_of_its_own() {
        val ids = mutableListOf<String>()
        Session(listOf(FakeTool("look"), FakeTool("mock")), open = {}).startTools { id ->
            ids += id
            NoStorage
        }
        assertEquals(listOf("look", "mock"), ids)
    }

    @Test
    fun the_button_shows_the_note_of_a_tool() = runTest {
        val note = MutableStateFlow<String?>("MOCK")
        val session = Session(listOf(FakeTool("look"), FakeTool("mock", note)), open = {})
        assertEquals("MOCK", session.buttonNote.first())
        note.value = null
        assertEquals(null, session.buttonNote.first())
        assertEquals(null, Session(listOf(FakeTool("look")), open = {}).buttonNote.first())
    }

    @Test
    fun a_screen_reader_says_the_name_and_the_note() {
        assertEquals("Open Inspectra", buttonDescription(null))
        assertEquals("Open Inspectra, MOCK", buttonDescription("MOCK"))
    }
}
