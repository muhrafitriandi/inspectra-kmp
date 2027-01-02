package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.SharedFile
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.Tick
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Mocks that are about to be shared, in one collection file. */
internal class ShareMocksForm(
    val mocks: List<Mock>,
    picked: List<Mock> = mocks,
) {
    var name by mutableStateOf("Mocks")
    var picked by mutableStateOf(picked.map { it.id }.toSet())
    var hidden by mutableStateOf(PersonalKind.entries.toSet())

    fun output(masking: Masking): ShareOutput {
        // A stand-in of the same type, so that the mock still works for whoever gets it.
        val data = PersonalData(hasStandIns = true)
        val clean = mocks.filter { it.id in picked }.map { data.hide(masking.again(it), hidden) }
        val title = name.trim().ifEmpty { "Mocks" }
        return ShareOutput(SharedFile("${title.slug()}.${CollectionFile.EXTENSION}", CollectionFile.write(CallCollection(0, title), clean)), data.found)
    }
}

@Composable
internal fun ShareMocksSheet(
    form: ShareMocksForm,
    masking: Masking,
    onDismiss: () -> Unit,
) {
    val host = LocalToolHost.current
    val output by produceState<ShareOutput?>(null, form.name, form.picked, form.hidden) { value = withContext(Dispatchers.Default) { form.output(masking) } }
    Sheet("Share ${counted(form.picked.size, "mock")}", onDismiss, footer = {
        ToolButton("Share", {
            output?.let { host.share(SharedContent(listOf(it.file))) }
            onDismiss()
        }, Modifier.fillMaxWidth(), ToolIcons.Share, isMain = true, isOn = output != null && form.picked.isNotEmpty())
    }) {
        Text("One file, as a backup or for a teammate. Import reads it again.", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
        GroupTitle("Name")
        InputField(form.name, { form.name = it }, "Name", Modifier.fillMaxWidth(), type = KeyboardType.Text)
        GroupTitle("Mocks")
        form.mocks.forEach { mock ->
            val isPicked = mock.id in form.picked
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(isPicked, role = Role.Checkbox) { form.picked = if (it) form.picked + mock.id else form.picked - mock.id }
                    .heightIn(min = 52.dp)
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tick(isPicked)
                Column {
                    Text("${mock.method ?: "Any method"} ${mock.url}")
                    Text(mock.answer.summary(), color = InspectraTheme.colors.muted, style = InspectraTheme.small)
                }
            }
        }
        output?.let {
            if (it.personal.isNotEmpty()) Personal(form.hidden, { kinds -> form.hidden = kinds }, it.personal)
            Preview(it.file.text)
        }
    }
}
