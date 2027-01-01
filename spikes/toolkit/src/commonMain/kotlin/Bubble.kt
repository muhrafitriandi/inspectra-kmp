package dev.inspectra.spike

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Where the button is, independent of the screen's size: which side, and how far down (0..1). */
data class BubblePosition(val onRight: Boolean = true, val fraction: Float = 0.7f) {
    fun x(left: Float, right: Float, size: Float) = if (onRight) right - size else left
    fun y(top: Float, bottom: Float, size: Float) = top + (bottom - top - size) * fraction

    companion object {
        fun from(x: Float, y: Float, size: Float, left: Float, top: Float, right: Float, bottom: Float) = BubblePosition(
            onRight = x + size / 2 > (left + right) / 2,
            fraction = ((y - top) / (bottom - top - size)).coerceIn(0f, 1f),
        )
    }
}

@Composable
internal fun Panel(onClose: () -> Unit) = MaterialTheme {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            var search by remember { mutableStateOf("") }
            Text("Inspectra panel")
            OutlinedTextField(search, { search = it }, label = { Text("Search tools") })
            Button(onClose) { Text("Close panel") }
        }
    }
}
