package io.github.muhrafitriandi.inspectra

import androidx.compose.runtime.Composable
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionTest {
    private class FakeTool(
        override val id: String,
        override val buttonNote: MutableStateFlow<String?>? = null,
        override val status: MutableStateFlow<ToolStatus?>? = null,
    ) : InspectraTool {
        override val title = id
        override val icon = ToolIcons.Mock
        override val risk = ToolRisk.Observe

        @Composable
        override fun Content() = Unit
    }

    private object NoStorage : ToolStorage {
        override fun names() = emptyList<String>()

        override fun read(name: String) = null

        override fun write(name: String, text: String) = Unit

        override fun delete(name: String) = Unit
    }

    private fun session(vararg tools: InspectraTool) = Session(tools.toList(), "App 1.0", "Phone", ButtonSwitch(false, TestScope()) {}, open = {})

    @Test
    fun every_tool_starts_with_a_storage_of_its_own() {
        val ids = mutableListOf<String>()
        session(FakeTool("look"), FakeTool("mock")).startTools { id ->
            ids += id
            NoStorage
        }
        assertEquals(listOf("look", "mock"), ids)
    }

    @Test
    fun the_button_shows_the_note_of_a_tool_and_all_problems() = runTest {
        val note = MutableStateFlow<String?>("MOCK")
        val status = MutableStateFlow<ToolStatus?>(ToolStatus("3 calls", problems = 2))
        val session = session(FakeTool("look", status = status), FakeTool("mock", note, MutableStateFlow(ToolStatus("", problems = 1))))
        assertEquals(ButtonState("MOCK", 3), session.buttonState.first())
        note.value = null
        status.value = null
        assertEquals(ButtonState(null, 1), session.buttonState.first())
        assertEquals(ButtonState(), session(FakeTool("look")).buttonState.first())
    }

    @Test
    fun a_screen_reader_says_the_name_the_note_and_the_problems() {
        assertEquals("Open Inspectra", ButtonState().description)
        assertEquals("Open Inspectra, MOCK", ButtonState("MOCK").description)
        assertEquals("Open Inspectra, MOCK, 1 problem", ButtonState("MOCK", 1).description)
        assertEquals("Open Inspectra, 120 problems", ButtonState(problems = 120).description)
    }

    @Test
    fun the_badge_has_room_for_two_digits() {
        assertEquals(listOf(null, "1", "99", "99+"), listOf(0, 1, 99, 100).map { ButtonState(problems = it).badge })
    }
}
