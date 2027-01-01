package io.github.muhrafitriandi.inspectra

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PanelUiTest {
    private object TwoScreens : InspectraTool {
        override val id = "two"
        override val title = "Two screens"
        override val risk = ToolRisk.Observe

        @Composable
        override fun Content() {
            var second by remember { mutableStateOf(false) }
            if (second) {
                ToolBackHandler { second = false }
                Text("Second screen")
            } else {
                TextButton({ second = true }) { Text("First screen") }
            }
        }

        override fun clear() = Unit
    }

    @Test
    fun back_goes_through_the_screens_of_a_tool_first() = runComposeUiTest {
        val environment = InspectraEnvironment("UAT", Color.Red, isProduction = false)
        setContent { Panel(Session(environment, listOf(TwoScreens), emptySet(), showButton = true, open = {}), onClose = {}) }

        onNodeWithText("Two screens").performClick()
        onNodeWithText("First screen").performClick()
        onNodeWithText("Second screen").assertIsDisplayed()
        onNodeWithText("Back").performClick()
        onNodeWithText("First screen").assertIsDisplayed()
        onNodeWithText("Back").performClick()
        onNodeWithText("Only looks").assertIsDisplayed()
    }
}
