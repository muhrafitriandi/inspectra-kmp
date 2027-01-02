package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.SharedFile
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ui.CHIP_IN_SHEET
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.CodeBox
import io.github.muhrafitriandi.inspectra.core.ui.FoldTitle
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Labelled
import io.github.muhrafitriandi.inspectra.core.ui.MainAction
import io.github.muhrafitriandi.inspectra.core.ui.SafeNote
import io.github.muhrafitriandi.inspectra.core.ui.Segments
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.TickChip
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What is about to be shared, and how.
 *
 * @property name of the file, and of the collection.
 * @property collection when they are saved in one: the file then has its note, labels and groups.
 * @property format to start with. Null for the one that was used last.
 */
internal class ShareForm(
    val calls: List<NetworkCall>,
    val name: String,
    val format: ShareFormat? = null,
    parts: Set<CallPart> = CallPart.entries.toSet(),
    private val collection: CallCollection? = null,
) {
    constructor(collection: CallCollection) : this(collection.calls.map { it.call }, collection.name, ShareFormat.Collection, collection = collection)

    /** One part of a call, such as its response body. */
    val isPart: Boolean = parts.size == 1
    var parts by mutableStateOf(parts)
    var chosen by mutableStateOf(format ?: ShareFormat.Markdown)
        private set
    var hidden by mutableStateOf(PersonalKind.entries.toSet())
    var asMessage by mutableStateOf(false)

    fun choose(format: ShareFormat) {
        chosen = format
    }

    /** Runs beside the screen: the bodies of all calls can be many megabytes. */
    fun output(masking: Masking): ShareOutput {
        val data = PersonalData()
        // A command for a terminal has no answer in it.
        val shared = if (chosen == ShareFormat.Curl) calls.map { it.copy(responseHeaders = emptyList(), responseBody = null) } else calls
        // Again, because someone can have typed a secret into a saved call.
        val clean = shared.map { data.hide(masking.again(it), hidden) }
        val text = if (chosen == ShareFormat.Collection && collection != null) {
            CollectionFile.write(collection.copy(calls = collection.calls.zip(clean) { saved, call -> saved.copy(call = call) }))
        } else {
            chosen.textOf(clean, name, parts)
        }
        return ShareOutput(SharedFile("${name.slug()}.${chosen.extension}", text), data.found)
    }
}

internal class ShareOutput(
    val file: SharedFile,
    val personal: Map<PersonalKind, Set<String>>,
) {
    /** Android passes a message and the clipboard through a channel of 1 MB for the whole app, and crashes beyond it. */
    val fitsInAMessage: Boolean get() = file.text.length <= 100_000
}

@Composable
internal fun ShareSheet(
    form: ShareForm,
    masking: Masking,
    onDismiss: () -> Unit,
) {
    val host = LocalToolHost.current
    val copy = rememberCopy()
    // Null while it is being made.
    val output by produceState<ShareOutput?>(null, form.chosen, form.parts, form.hidden) { value = withContext(Dispatchers.Default) { form.output(masking) } }
    val canBeMessage = form.chosen.isMessage && output?.fitsInAMessage == true
    Sheet(
        if (form.calls.size == 1) "Share this call" else "Share ${form.calls.size} calls",
        onDismiss,
        hasClose = true,
        gap = 10.dp,
        footer = {
            if (canBeMessage) Segments(listOf("File", "Message"), if (form.asMessage) 1 else 0, { form.asMessage = it == 1 }, isCompact = true)
            if (output?.fitsInAMessage == true) IconAction(ToolIcons.Copy, "Copy", { output?.let { copy(form.chosen.title, it.file.text) } })
            MainAction("Share", {
                output?.let { host.share(if (canBeMessage && form.asMessage) SharedContent(text = it.file.text) else SharedContent(listOf(it.file))) }
                onDismiss()
            }, ToolIcons.Share, isOn = output != null)
        },
    ) {
        ShareFormat.entries.groupBy { it.purpose }.forEach { (purpose, formats) ->
            Labelled(purpose, gap = 6.dp) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    formats.forEach { ChoiceChip(it.title, it == form.chosen, { form.choose(it) }, minHeight = CHIP_IN_SHEET) }
                }
            }
        }
        Text(
            buildAnnotatedString {
                append("${form.chosen.note}. ")
                withStyle(SpanStyle(InspectraTheme.colors.muted)) { append(".${form.chosen.extension}") }
            },
            style = InspectraTheme.note,
        )
        if (form.chosen.hasParts) Parts(form)
        output?.let {
            if (it.personal.isNotEmpty()) Personal(form.hidden, { kinds -> form.hidden = kinds }, it.personal)
            CodeBox(inPreview(it.file.text), maxHeight = 130.dp)
        }
    }
}

@Composable
private fun Parts(form: ShareForm) {
    var isOpen by remember { mutableStateOf(false) }
    val title = when (form.parts.size) {
        CallPart.entries.size -> "everything"
        1 -> form.parts.single().title.lowercase()
        else -> "${form.parts.size} of ${CallPart.entries.size} parts"
    }
    Column {
        FoldTitle("What goes in: $title", isOpen, { isOpen = !isOpen }, minHeight = 36.dp)
        if (isOpen) PartChips(form)
    }
}

@Composable
private fun PartChips(form: ShareForm) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CallPart.entries.forEach { part ->
            val isOn = part in form.parts
            // The last one stays: nothing at all can't be shared.
            TickChip(part.title, isOn, {
                if (!isOn) {
                    form.parts += part
                } else if (form.parts.size > 1) {
                    form.parts -= part
                }
            })
        }
    }
}

@Composable
internal fun Personal(
    hidden: Set<PersonalKind>,
    onHidden: (Set<PersonalKind>) -> Unit,
    found: Map<PersonalKind, Set<String>>,
) {
    val colors = InspectraTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.tintOf(Tone.Warning, .1f), RoundedCornerShape(12.dp)).padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ToolIcons.Lock, contentDescription = null, Modifier.size(16.dp))
            Text("Looks personal. Hidden unless you show it", style = InspectraTheme.label.copy(fontWeight = FontWeight.Bold))
        }
        found.forEach { (kind, values) ->
            val isHidden = kind in hidden
            Row(Modifier.heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
                val more = if (values.size > 1) " and ${values.size - 1} more" else ""
                Text(
                    buildAnnotatedString {
                        append(kind.title)
                        withStyle(SpanStyle(colors.muted, InspectraTheme.small.fontSize)) { append("  ${values.first().take(40)}$more") }
                    },
                    Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = InspectraTheme.note,
                )
                TextAction(if (isHidden) "Show" else "Hide", { onHidden(if (isHidden) hidden - kind else hidden + kind) }, Modifier.widthIn(min = 48.dp))
            }
        }
    }
}

/** The start is enough to see what it is. A text of megabytes would freeze the screen. */
internal fun inPreview(text: String): String = if (text.length <= PREVIEW) text else "${text.take(PREVIEW)}…"

private const val PREVIEW = 1_500

@Composable
internal fun ReportSheet(
    form: ReportForm,
    masking: Masking,
    onDismiss: () -> Unit,
) {
    val host = LocalToolHost.current
    val copy = rememberCopy()
    val scope = rememberCoroutineScope()
    val earlier = form.earlier.take(form.steps)
    val text = remember(earlier, form.expected) { reportText(form.call, earlier, form.expected, host.about) }
    val name = "report ${form.call.label}"
    Sheet("Report a problem", onDismiss, hasClose = true, footer = {
        IconAction(ToolIcons.Copy, "Copy the text", { copy("Report", text) })
        MainAction("Share", {
            scope.launch {
                val collection = withContext(Dispatchers.Default) {
                    val data = PersonalData()
                    CollectionFile.write(name, (listOf(form.call) + earlier).map { data.hide(masking.again(it), PersonalKind.entries.toSet()) })
                }
                host.share(SharedContent(listOf(SharedFile("${name.slug()}.md", text), SharedFile("${name.slug()}.${CollectionFile.EXTENSION}", collection))))
                onDismiss()
            }
        }, ToolIcons.Share)
    }) {
        Labelled("What did you expect?") {
            InputField(
                form.expected,
                { form.expected = it },
                "What did you expect?",
                Modifier.fillMaxWidth(),
                placeholder = "The order is accepted",
                singleLine = false,
                type = KeyboardType.Text,
            )
        }
        Labelled("Calls before it") {
            val counts = listOf(0, 3, 8)
            Segments(counts.map { if (it == 0) "None" else "$it" }, counts.indexOf(form.steps), { form.steps = counts[it] })
        }
        CodeBox(inPreview(text))
        SafeNote("A collection with ${counted(earlier.size + 1, "call")} goes along, so others can play it back. What looks personal is hidden in both.", ToolIcons.File)
    }
}
