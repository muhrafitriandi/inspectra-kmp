package io.github.muhrafitriandi.inspectra

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SessionTest {
    private class FakeTool(
        override val id: String,
        override val risk: ToolRisk,
    ) : InspectraTool {
        override val title = id
        override val buttonNote = MutableStateFlow<String?>(null)

        @Composable
        override fun Content() = Unit

        override fun clear() = Unit
    }

    private object NoStorage : ToolStorage {
        override fun read() = null

        override fun write(text: String) = Unit
    }

    private val look = FakeTool("look", ToolRisk.Observe)
    private val mock = FakeTool("mock", ToolRisk.Simulate)
    private val edit = FakeTool("edit", ToolRisk.Modify)
    private val all = listOf(look, mock, edit)

    private fun session(
        production: Boolean,
        allow: Set<InspectraTool> = emptySet(),
        tools: List<InspectraTool> = all,
    ) = Session(InspectraEnvironment("ENV", Color.Red, production), tools, allow, showButton = true, open = {})

    private fun Session.available() = tools.filter(::isAvailable)

    @Test
    fun every_tool_runs_outside_production() = assertEquals(all, session(production = false).available())

    @Test
    fun only_looking_is_allowed_in_production() = assertEquals(listOf<InspectraTool>(look), session(production = true).available())

    @Test
    fun an_app_allows_one_tool_in_production_and_no_other() = assertEquals(listOf<InspectraTool>(look, mock), session(production = true, allow = setOf(mock)).available())

    @Test
    fun only_tools_that_may_run_are_started() {
        fun started(session: Session) = mutableListOf<String>().also { ids ->
            session.startTools { id ->
                ids += id
                NoStorage
            }
        }
        assertEquals(listOf("look", "mock", "edit"), started(session(production = false)))
        assertEquals(listOf("look", "mock"), started(session(production = true, allow = setOf(mock))))
    }

    @Test
    fun the_button_shows_the_note_of_a_tool_that_may_run() = runTest {
        mock.buttonNote.value = "MOCK"
        assertEquals("MOCK", session(production = false).buttonNote.first())
        assertEquals(null, session(production = true).buttonNote.first())
        mock.buttonNote.value = null
        assertEquals(null, session(production = false).buttonNote.first())
        assertEquals(null, session(production = false, tools = emptyList()).buttonNote.first())
    }

    @Test
    fun mistakes_in_the_setup_are_loud() {
        assertFailsWith<IllegalArgumentException> { session(false, tools = listOf(look, FakeTool("look", ToolRisk.Modify))) }
        assertFailsWith<IllegalArgumentException> { session(true, allow = setOf(edit), tools = listOf(look)) }
        assertFailsWith<IllegalArgumentException> { InspectraEnvironment(" ", Color.Red, isProduction = false) }
    }

    @Test
    fun the_label_is_readable_on_its_colour() {
        fun text(color: Color) = InspectraEnvironment("ENV", color, isProduction = false).textColor
        assertEquals(Color.Black, text(Color.Yellow))
        assertEquals(Color.Black, text(Color(0xFFFF9800)))
        assertEquals(Color.White, text(Color(0xFFB00020)))
        assertEquals(Color.White, text(Color.Blue))
    }
}
