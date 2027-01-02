package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.SharedFile
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.Arrow
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.CodeBox
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.GoalRow
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Labelled
import io.github.muhrafitriandi.inspectra.core.ui.MainAction
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.SafeNote
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.Segments
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** Two calls next to each other, and how someone looks at them. */
internal class CompareForm(
    before: NetworkCall,
    after: NetworkCall,
) {
    var before by mutableStateOf(before)
    var after by mutableStateOf(after)
    var isLineByLine by mutableStateOf(false)

    /** Null for all. */
    var kind by mutableStateOf<DifferenceKind?>(null)

    /** The parts that aren't as they start: open, except a response that is another one anyway. */
    var toggled by mutableStateOf(emptySet<CallPart>())
    var showsEveryTime by mutableStateOf(false)

    fun isOpen(part: CallPart): Boolean = (isLineByLine || part != CallPart.ResponseBody || before.code == after.code) != (part in toggled)

    fun toggle(part: CallPart) {
        toggled = if (part in toggled) toggled - part else toggled + part
    }

    fun swap() {
        val old = before
        before = after
        after = old
    }
}

/** For the menu of a call. */
internal fun NetworkCall.compareActions(workspace: Workspace): List<MenuAction> = if (outcome == Outcome.InProgress) {
    emptyList()
} else {
    listOf(
        MenuAction(ToolIcons.Compare, "Compare") { workspace.compare(this) },
        MenuAction(ToolIcons.Compare, "Compare with another call") { workspace.compareWith = this },
    )
}

internal val DifferenceKind.tone: Tone
    get() = when (this) {
        DifferenceKind.Added -> Tone.Good
        DifferenceKind.Removed -> Tone.Bad
        DifferenceKind.Changed -> Tone.Info
    }

private val DifferenceKind.icon: ImageVector
    get() = when (this) {
        DifferenceKind.Added -> ToolIcons.Added
        DifferenceKind.Removed -> ToolIcons.Removed
        DifferenceKind.Changed -> ToolIcons.Changed
    }

@Composable
internal fun CompareScreen(workspace: Workspace, form: CompareForm) {
    val copy = rememberCopy()
    val leftOut by workspace.leftOut.names.collectAsState()
    // Large bodies take a moment.
    val comparison by produceState<Comparison?>(null, form.before, form.after, leftOut) {
        value = withContext(Dispatchers.Default) { Comparison(form.before, form.after, leftOut) }
    }
    val lines by produceState(emptyMap<CallPart, List<DiffLine>?>(), comparison, form.isLineByLine) {
        val current = comparison
        if (form.isLineByLine && current != null) value = withContext(Dispatchers.Default) { CallPart.entries.minus(current.quietParts.toSet()).associateWith(current::linesOf) }
    }
    var picksBefore by remember { mutableStateOf<Boolean?>(null) }
    var opened by remember { mutableStateOf<Difference?>(null) }
    var isSharing by remember { mutableStateOf(false) }
    ToolBackHandler { workspace.compareForm = null }

    fun text() = comparisonText(form.before, form.after, leftOut, workspace.masking)
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Compare") { IconAction(ToolIcons.Swap, "Swap before and after", form::swap) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item { Sides(workspace, form) { picksBefore = it } }
            comparison?.let { content(form, it, lines, onOpen = { difference -> opened = difference }) }
        }
        ActionBar {
            BarAction(ToolIcons.Share, "Share", { isSharing = true }, isMain = true)
            BarAction(ToolIcons.Copy, "Copy", { copy("Comparison", text()) })
        }
    }
    picksBefore?.let { isBefore ->
        PartnerSheet(workspace, if (isBefore) form.after else form.before, if (isBefore) "Before" else "After", onDismiss = { picksBefore = null }) {
            if (isBefore) form.before = it else form.after = it
            picksBefore = null
        }
    }
    opened?.let { difference -> comparison?.let { DifferenceSheet(workspace, it, difference, onDismiss = { opened = null }) } }
    if (isSharing) ComparisonShareSheet(::text, "compare ${form.after.label} ${form.before.code}", onDismiss = { isSharing = false })
}

private fun LazyListScope.content(
    form: CompareForm,
    comparison: Comparison,
    lines: Map<CallPart, List<DiffLine>?>,
    onOpen: (Difference) -> Unit,
) {
    item { Verdict(comparison) }
    if (comparison.differences.isNotEmpty()) {
        item {
            Segments(listOf("Changes", "JSON, line by line"), if (form.isLineByLine) 1 else 0, {
                form.isLineByLine = it == 1
                form.kind = null
            }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
            if (!form.isLineByLine) KindFilter(form, comparison)
        }
    }
    comparison.differences.filter { form.kind == null || it.kind == form.kind }.groupBy { it.part }.forEach { (part, differences) ->
        stickyHeader(key = part) { ComparedHead(part.compareTitle, differences, form.isOpen(part), { form.toggle(part) }) }
        if (!form.isOpen(part)) return@forEach
        if (form.isLineByLine) {
            val found = lines[part]
            if (part in lines && found == null) item { Hint("Too long to compare line by line. \"Changes\" has them all.") }
            items(found.orEmpty().folded()) { LineRow(it) }
        } else {
            if (part == CallPart.ResponseBody && form.before.code != form.after.code) item { Hint("With another status, another body is normal.") }
            items(differences) { DifferenceRow(it, it in comparison.namedInError, { onOpen(it) }) }
        }
    }
    if (comparison.everyTime.isNotEmpty()) {
        stickyHeader(key = "every time") {
            ComparedHead("Left out: changes every time", comparison.everyTime, form.showsEveryTime, { form.showsEveryTime = !form.showsEveryTime }, isQuiet = true)
        }
        if (form.showsEveryTime) items(comparison.everyTime) { DifferenceRow(it, isNamed = false, { onOpen(it) }) }
    }
    item { Foot(comparison) }
}

@Composable
private fun Hint(text: String) = ListNote(text)

@Composable
private fun Sides(
    workspace: Workspace,
    form: CompareForm,
    onPick: (isBefore: Boolean) -> Unit,
) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Before" to form.before, "After" to form.after).forEach { (title, call) ->
            Side(title, call, workspace.placeOf(call), Modifier.weight(1f).fillMaxHeight()) { onPick(title == "Before") }
        }
    }
    val (before, after) = listOf(form.before, form.after).map { "${it.method} ${it.address.path}" }
    Text(
        if (before == after) before else "$before and $after",
        Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
        InspectraTheme.colors.muted,
        style = InspectraTheme.code.copy(lineHeight = InspectraTheme.small.lineHeight),
    )
}

/** The collection that [call] is in, when it wasn't just recorded. */
private fun Workspace.placeOf(call: NetworkCall): String? = if (call in recorded.value) {
    null
} else {
    collections.all.value.orEmpty().firstNotNullOfOrNull { collection ->
        when {
            collection.calls.any { it.call == call } -> collection.name
            collection.calls.any { it.original == call } -> "${collection.name}, before your changes"
            else -> null
        }
    }
}

@Composable
private fun Side(
    title: String,
    call: NetworkCall,
    place: String?,
    modifier: Modifier,
    onPick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface)
            .clickable(role = Role.Button, onClickLabel = "Change", onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        Arrangement.spacedBy(1.dp),
    ) {
        Text(title, color = colors.muted, style = InspectraTheme.small)
        Text(call.code, color = colors.of(call.tone), style = InspectraTheme.title.copy(fontSize = 24.sp, lineHeight = 33.6.sp))
        val time = if (call.hasTime) localTime(call.startedAt, if (place == null) "HH:mm:ss" else "d MMM, HH:mm:ss") else "Written by hand"
        Text(time, color = colors.muted, style = InspectraTheme.small)
        place?.let { Text(it, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.small) }
        Text("Change", Modifier.padding(top = 4.dp), colors.of(Tone.Info), style = InspectraTheme.smallLabel)
    }
}

@Composable
private fun Verdict(comparison: Comparison) {
    val colors = InspectraTheme.colors
    val (title, meaning) = comparison.verdict
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = InspectraTheme.sheetTitle.copy(lineHeight = 25.sp))
        Text(meaning, Modifier.padding(top = 4.dp, bottom = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Took" to comparison.took, "Received" to comparison.received).forEach { (name, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, Modifier.width(110.dp), colors.muted, style = InspectraTheme.note)
                    Text(value, Modifier.weight(1f), style = InspectraTheme.label)
                }
            }
        }
    }
}

@Composable
private fun KindFilter(form: CompareForm, comparison: Comparison) {
    val counts = comparison.differences.groupingBy { it.kind }.eachCount()
    FlowRow(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        @Composable
        fun chip(
            title: String,
            kind: DifferenceKind?,
            count: Int,
        ) = ChoiceChip(title, form.kind == kind, { form.kind = kind }, count, inset = 11.dp, isOn = count > 0)
        chip("All", null, comparison.differences.size)
        DifferenceKind.entries.forEach { chip(it.title, it, counts[it] ?: 0) }
    }
}

@Composable
private fun ComparedHead(
    title: String,
    differences: List<Difference>,
    isOpen: Boolean,
    onToggle: () -> Unit,
    /** What nobody has to look at. */
    isQuiet: Boolean = false,
) {
    val colors = InspectraTheme.colors
    val style = InspectraTheme.code.copy(fontWeight = FontWeight.SemiBold)
    val counts = DifferenceKind.entries.associateWith { kind -> differences.count { it.kind == kind } }.filterValues { it > 0 }
    Row(
        Modifier
            .background(colors.background)
            .padding(bottom = 1.dp)
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = if (isOpen) "Open" else "Closed"
            }.heightIn(min = 44.dp)
            .padding(start = 16.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), if (isQuiet) colors.muted else colors.ink, style = InspectraTheme.label.copy(fontWeight = FontWeight.Bold))
        if (isQuiet) {
            Text("${differences.size}", color = colors.muted, style = style)
        } else {
            counts.forEach { (kind, count) ->
                Text("${kind.sign}$count", Modifier.semantics { contentDescription = "$count ${kind.title.lowercase()}" }, colors.of(kind.tone), style = style)
            }
        }
        Arrow(isOpen)
    }
}

@Composable
private fun DifferenceRow(
    difference: Difference,
    isNamed: Boolean,
    onClick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val tone = colors.of(difference.kind.tone)
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(tone.copy(alpha = .15f)).semantics { contentDescription = difference.kind.title },
                Alignment.Center,
            ) { Icon(difference.kind.icon, contentDescription = null, Modifier.size(14.dp), tone) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(difference.name, style = InspectraTheme.code.copy(fontWeight = FontWeight.SemiBold))
                if (!difference.isOrder) Values(difference)
                difference.note?.let { Text(it, color = colors.muted, style = InspectraTheme.small) }
                if (isNamed) Text("Named in the error", color = colors.of(Tone.Warning), style = InspectraTheme.smallLabel)
            }
        }
        HorizontalDivider(color = colors.line)
    }
}

/** In two long texts that are nearly the same, only the part that differs has a ground of its own. */
@Composable
private fun Values(difference: Difference) {
    val colors = InspectraTheme.colors
    val (old, new) = difference.before to difference.after
    val same = if (old is JsonPrimitive && new is JsonPrimitive) sameEnds(old.content, new.content) else null

    @Composable
    fun value(
        element: JsonElement,
        style: TextStyle,
        color: Color,
    ) {
        val text = element.inShort()
        val marked = buildAnnotatedString {
            append(text)
            val end = text.length - (same?.second ?: 0) - 1
            // A text that is cut off ends somewhere else.
            if (same != null && "$element" == text && same.first + 1 < end) addStyle(SpanStyle(background = colors.found), same.first + 1, end)
        }
        Text(marked, color = color, style = style)
    }
    val style = InspectraTheme.code.copy(lineHeight = InspectraTheme.code.fontSize * 1.45f)
    if (old != null) value(old, style.copy(textDecoration = TextDecoration.LineThrough), colors.muted)
    if (new != null) value(new, if (old == null) style else style.copy(fontWeight = FontWeight.SemiBold), colors.ink)
}

/** How many letters are the same at the start and at the end. Null when that isn't worth showing. */
internal fun sameEnds(before: String, after: String): Pair<Int, Int>? {
    val shortest = minOf(before.length, after.length)
    // The place in the text is only the place on the screen when nothing had to be escaped.
    if (shortest < 16 || (before + after).any { it == '"' || it == '\\' || it < ' ' }) return null
    val start = before.commonPrefixWith(after).length
    val end = minOf(before.commonSuffixWith(after).length, shortest - start)
    return if (start + end < 8) null else start to end
}

/** @property same how many lines stand here that nobody has to read. */
internal class FoldedLine(
    val line: DiffLine?,
    val same: Int = 0,
)

/** Two lines around each difference are enough to see where it is. */
internal fun List<DiffLine>.folded(): List<FoldedLine> = buildList {
    val lines = this@folded
    val isNear = BooleanArray(lines.size)
    lines.forEachIndexed { index, line -> if (line.kind != null) (index - 2..index + 2).forEach { if (it in isNear.indices) isNear[it] = true } }
    var same = 0

    fun fold() {
        if (same > 0) add(FoldedLine(null, same))
        same = 0
    }
    lines.forEachIndexed { index, line ->
        if (isNear[index]) {
            fold()
            add(FoldedLine(line))
        } else {
            same++
        }
    }
    fold()
}

@Composable
private fun LineRow(row: FoldedLine) {
    val colors = InspectraTheme.colors
    val line = row.line
    if (line == null) {
        Text(
            "${counted(row.same, "line")} the same",
            Modifier.padding(vertical = 3.dp).fillMaxWidth().background(colors.surface).padding(horizontal = 26.dp, vertical = 4.dp),
            colors.muted,
            style = InspectraTheme.small,
        )
        return
    }
    val tone = line.kind?.let { colors.of(it.tone) }
    Row(Modifier.fillMaxWidth().background(line.kind?.let { colors.tintOf(it.tone, .13f) } ?: Color.Transparent).padding(end = 12.dp)) {
        Text(
            line.kind?.sign ?: " ",
            Modifier.width(26.dp).semantics { line.kind?.let { contentDescription = it.title } },
            tone ?: colors.muted,
            textAlign = TextAlign.Center,
            style = InspectraTheme.code.copy(fontWeight = FontWeight.Bold),
        )
        // So that a line that breaks goes on where it began.
        val depth = line.text.takeWhile { it == ' ' }.length / 2
        Text(line.text.trimStart().take(MAX_LINE), Modifier.padding(start = (depth * 14).dp), style = InspectraTheme.code)
    }
}

/** One text of a million letters would freeze the screen. */
private const val MAX_LINE = 2_000

@Composable
private fun Foot(comparison: Comparison) {
    val quiet = comparison.quietParts.map { it.compareTitle.lowercase() }
    val hidden = comparison.hidden
    val text = listOfNotNull(
        if (quiet.isEmpty()) null else "Nothing worth showing in ${quiet.inWords()}.",
        if (hidden.isEmpty()) {
            null
        } else {
            "${hidden.take(
                8,
            ).inWords()} ${if (hidden.size == 1) "is" else "are"} hidden in both, so Inspectra can't tell whether ${if (hidden.size == 1) "it" else "they"} changed."
        },
    ).joinToString(" ")
    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 14.dp), InspectraTheme.colors.muted, style = InspectraTheme.note)
}

/** One difference in full, and what to do with it. */
@Composable
private fun DifferenceSheet(
    workspace: Workspace,
    comparison: Comparison,
    difference: Difference,
    onDismiss: () -> Unit,
) {
    val host = LocalToolHost.current
    val copy = rememberCopy()
    val isMine = comparison.isLeftOut(difference)

    fun leaveOut() {
        val key = comparison.keyOf(difference)
        workspace.leftOut.toggle(key)
        onDismiss()
        host.message(if (isMine) "${difference.name} is shown again" else "${difference.name} is left out from now on") { workspace.leftOut.toggle(key) }
    }
    Sheet(difference.name, onDismiss) {
        Text("${difference.part.compareTitle}, ${difference.kind.title.lowercase()}", color = InspectraTheme.colors.muted, style = InspectraTheme.note)
        listOf("Before" to difference.before, "After" to difference.after).forEach { (title, value) ->
            if (value == null) return@forEach
            Labelled(title) { CodeBox(inPreview(if (value is JsonPrimitive) value.content else jsonLines(value).joinToString("\n") { it.text })) }
        }
        Column {
            // What always changes by its nature can't be brought back.
            if (isMine || difference !in comparison.everyTime) {
                GoalRow(
                    if (isMine) "Show it again" else "Leave out from now on",
                    if (isMine) "In all comparisons of this endpoint" else "For a value that always differs at this endpoint",
                    leadsOn = false,
                    onClick = ::leaveOut,
                )
            }
            val path = difference.paths.second.ifEmpty { difference.name }
            GoalRow("Copy the name", path, leadsOn = false) { copy("Name", path) }
        }
    }
}

@Composable
private fun ComparisonShareSheet(
    text: () -> String,
    name: String,
    onDismiss: () -> Unit,
) {
    val host = LocalToolHost.current
    val copy = rememberCopy()
    val content by produceState<String?>(null) { value = withContext(Dispatchers.Default) { text() } }
    Sheet("Share the comparison", onDismiss, hasClose = true, footer = {
        IconAction(ToolIcons.Copy, "Copy", { content?.let { copy("Comparison", it) } })
        MainAction("Share", {
            content?.let { host.share(SharedContent(listOf(SharedFile("${name.slug()}.md", it)))) }
            onDismiss()
        }, ToolIcons.Share, isOn = content != null)
    }) {
        content?.let { CodeBox(inPreview(it)) }
        SafeNote("Secrets and values that look personal are hidden.")
    }
}

/** The calls to compare [call] with, the likely ones first. */
@Composable
internal fun PartnerSheet(
    workspace: Workspace,
    call: NetworkCall,
    title: String,
    onDismiss: () -> Unit,
    onPick: (NetworkCall) -> Unit,
) {
    val recorded by workspace.recorded.collectAsState()
    val collections by workspace.collections.all.collectAsState()
    val partners = remember(call, recorded, collections) { Partners(call, recorded, collections.orEmpty()) }
    Sheet(title, onDismiss) {
        @Composable
        fun group(title: String, calls: List<Pair<NetworkCall, String?>>) {
            if (calls.isEmpty()) return
            Labelled(title) {
                Column {
                    calls.forEach { (other, place) ->
                        val time = if (other.hasTime) localTime(other.startedAt, if (place == null) "HH:mm:ss" else "d MMM, HH:mm:ss") else null
                        CallRow(
                            Found(other),
                            "",
                            showHost = false,
                            isOpen = false,
                            inset = 0.dp,
                            time = listOfNotNull(place, time).joinToString(),
                            hasBar = false,
                            onClick = { onPick(other) },
                        )
                    }
                }
            }
        }
        group("The one that worked", listOfNotNull(partners.worked).map { it to null })
        group("Same endpoint", partners.same.take(MAX_ROWS).map { it to null })
        group("Saved in a collection", partners.saved.take(MAX_ROWS))
        group("Another call", partners.rest.take(MAX_ROWS).map { it to null })
        if (partners.best == null && partners.rest.isEmpty()) EmptyNote("There is no other call yet. Make the same call again, and come back.")
    }
}

/** A sheet draws all of its rows at once. */
private const val MAX_ROWS = 30
