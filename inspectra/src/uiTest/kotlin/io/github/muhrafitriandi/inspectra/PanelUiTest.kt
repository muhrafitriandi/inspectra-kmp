package io.github.muhrafitriandi.inspectra

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PanelUiTest {
    private class TwoScreens(
        override val title: String = "Two screens",
        override val risk: ToolRisk = ToolRisk.Observe,
    ) : InspectraTool {
        override val id get() = title
        override val icon = ToolIcons.Network
        override val status = MutableStateFlow<ToolStatus?>(ToolStatus("7 things", Tone.Bad))
        var cleared = 0

        @Composable
        override fun Content() {
            var second by remember { mutableStateOf(false) }
            if (second) ToolBackHandler { second = false }
            Column {
                ScreenBar(title, isFirst = !second)
                if (second) Text("Second of $title") else TextButton({ second = true }) { Text("First of $title") }
            }
        }

        override fun clear() {
            cleared++
        }
    }

    private val button = ButtonSwitch(false, MainScope()) {}
    private var closed = 0

    /** In a window of this width, whatever the device has: on a phone, a wide one is drawn smaller. */
    private fun ComposeUiTest.show(vararg tools: InspectraTool, width: Int = 360) = setContent {
        BoxWithConstraints {
            val density = Density(constraints.maxWidth / width.toFloat())
            CompositionLocalProvider(LocalDensity provides density) {
                Panel(Session(tools.toList(), "Kopi 4.12.0", "Pixel", button, open = {}), onClose = { closed++ })
            }
        }
    }

    @Test
    fun the_hub_says_what_every_tool_has_and_which_ones_change_the_app() = runComposeUiTest {
        show(TwoScreens("Calls"), TwoScreens("Mocks", ToolRisk.Simulate))
        onNodeWithText("Kopi 4.12.0").assertIsDisplayed()
        onNodeWithText("Look").assertIsDisplayed()
        onNodeWithText("Change what the app gets").assertIsDisplayed()
        assertEquals(2, onAllNodes(hasText("7 things")).fetchSemanticsNodes().size)
        onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun back_goes_through_the_screens_of_a_tool_first() = runComposeUiTest {
        show(TwoScreens())
        onNodeWithText("Two screens").performClick()
        onNodeWithText("First of Two screens").performClick()
        onNodeWithText("Second of Two screens").assertIsDisplayed()
        onNodeWithContentDescription("Back").performClick()
        onNodeWithText("First of Two screens").assertIsDisplayed()
        onNodeWithContentDescription("Back").performClick()
        onNodeWithText("Look").assertIsDisplayed()
        onNodeWithContentDescription("Close Inspectra").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun a_wide_window_shows_the_hub_beside_the_tool() = runComposeUiTest {
        show(TwoScreens("Calls"), TwoScreens("Mocks", ToolRisk.Simulate), width = 900)
        onNodeWithText("First of Calls").assertIsDisplayed()
        onNodeWithContentDescription("Back").assertDoesNotExist()
        onNodeWithText("Mocks").performClick()
        onNodeWithText("First of Mocks").performClick()
        onNodeWithContentDescription("Back").assertIsDisplayed()
        onNodeWithText("Calls").performClick()
        onNodeWithText("First of Calls").assertIsDisplayed()
        onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test
    fun many_tools_can_be_searched() = runComposeUiTest {
        show(*Array(9) { TwoScreens("Tool $it") })
        val search = onNode(hasSetTextAction())
        search.performTextInput("7")
        onNodeWithText("Tool 7").assertIsDisplayed()
        onNodeWithText("Tool 1").assertDoesNotExist()
        search.performTextInput("x")
        onNodeWithText("No inspector has this name.").assertIsDisplayed()
        onNodeWithText("Look").assertDoesNotExist()
    }

    @Test
    fun the_settings_hide_the_button_and_close_the_panel() = runComposeUiTest {
        show(TwoScreens())
        onNodeWithContentDescription("Settings").performClick()
        onNodeWithText("Show it").assertIsSelected()
        onNodeWithText("Hide: until I turn it on").assertDoesNotExist()
        onNodeWithText("Two screens").assertDoesNotExist()
        onNodeWithText("Hide: until the app is opened again").performClick()
        assertEquals(ButtonChoice.HiddenUntilReopened, button.choice.value)
        assertEquals(1, closed)
    }

    @Test
    fun the_button_can_stay_off_where_something_else_opens_the_panel() = runComposeUiTest {
        button.canBeOff = true
        show(TwoScreens())
        onNodeWithContentDescription("Settings").performClick()
        onNodeWithText("Hide: until I turn it on").performScrollTo().performClick()
        assertEquals(ButtonChoice.Off, button.choice.value)
    }

    @Test
    fun clearing_reaches_every_tool() = runComposeUiTest {
        val tool = TwoScreens()
        show(tool)
        onNodeWithContentDescription("Settings").performClick()
        onNodeWithText("Clear what was recorded").performScrollTo().performClick()
        assertEquals(1, tool.cleared)
        onNodeWithText("Cleared").assertIsDisplayed()
        onNodeWithText("Floating button").assertDoesNotExist()
    }
}
