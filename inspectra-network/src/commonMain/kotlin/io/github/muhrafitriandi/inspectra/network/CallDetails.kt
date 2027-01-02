package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InspectraColors
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.MoreMenu
import io.github.muhrafitriandi.inspectra.core.ui.SearchField
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * One call. Another one starts at its top.
 *
 * @param facts about the call that it doesn't know itself, such as where it is saved.
 * @param menu more to do with it, besides copying.
 * @param isSaved in a collection: it can hold what someone typed, so copying masks it again.
 * @param actions at the bottom.
 */
@Composable
internal fun CallDetails(
    call: NetworkCall,
    workspace: Workspace,
    facts: List<Pair<String, String>>,
    menu: List<MenuAction>,
    isSaved: Boolean = false,
    actions: @Composable RowScope.() -> Unit,
) = key(call.id, isSaved) {
    // What leaves the screen.
    val outside = remember(call) { if (isSaved) workspace.masking.again(call) else call }
    val copy = rememberCopy()
    var view by remember { mutableStateOf(DetailView()) }
    // Null while nobody searches.
    var query by remember { mutableStateOf<String?>(null) }
    val search = query?.trim().orEmpty()
    val isSearching = search.isNotEmpty()
    // A large body takes a moment to spread out.
    val rows by produceState(emptyList<DetailRow>(), call, view, isSearching, facts) {
        value = withContext(Dispatchers.Default) { call.detailRows(view, isSearching, facts) }
    }
    val found = remember(rows, search) { if (isSearching) rows.indices.filter { rows[it].text.contains(search, ignoreCase = true) } else emptyList() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun scrollTo(row: Int) = scope.launch { listState.scrollToItem(row) }

    /** Opened first, when it is closed. */
    var goal by remember { mutableStateOf<CallPart?>(null) }
    LaunchedEffect(goal, rows) {
        val row = rows.indexOfFirst { it is DetailRow.Head && it.part == goal && it.isOpen }
        if (row >= 0) {
            listState.scrollToItem(row)
            goal = null
        }
    }
    if (query != null) ToolBackHandler { query = null }
    Column(Modifier.fillMaxSize()) {
        CallHeader(
            call,
            hasBack = isSaved || !LocalToolHost.current.isWide,
            onSearch = { query = if (query == null) "" else null },
            listOfNotNull(
                MenuAction(ToolIcons.Copy, "Copy as cURL") { copy("cURL", outside.toCurl()) },
                MenuAction(ToolIcons.Copy, "Copy the URL") { copy("URL", outside.url) },
                outside.responseBody?.text?.let { MenuAction(ToolIcons.Copy, "Copy the response body") { copy("Response body", prettyJson(it) ?: it) } },
            ) + menu,
        )
        query?.let { text ->
            SearchField(text, { query = it }, "Find in this call", Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                if (isSearching) {
                    val at = found.indexOfFirst { it >= listState.firstVisibleItemIndex }.coerceAtLeast(0)
                    Text(if (found.isEmpty()) "None" else "${found.size}", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
                    IconAction(ToolIcons.Up, "The one before", { found.getOrNull(at - 1)?.let(::scrollTo) })
                    IconAction(ToolIcons.Down, "The next one", { found.firstOrNull { it > listState.firstVisibleItemIndex }?.let(::scrollTo) })
                }
            }
            LaunchedEffect(found) { found.firstOrNull()?.let { listState.scrollToItem(it) } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fun jump(part: CallPart): () -> Unit = {
                goal = part
                val head = rows.firstOrNull { it is DetailRow.Head && it.part == part } as? DetailRow.Head
                if (head?.isOpen == false) view = view.copy(toggled = view.toggled.toggled(part))
            }
            JumpTo("Sent", jump(if (call.requestBody.size == 0L) CallPart.RequestHeaders else CallPart.RequestBody))
            if (call.responseHeaders.isNotEmpty()) JumpTo("Headers", jump(CallPart.ResponseHeaders))
            if (call.responseBody != null) JumpTo("Received", jump(CallPart.ResponseBody))
            JsonSwitch(view.asJson) { view = view.copy(asJson = it) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), listState) {
            itemsIndexed(rows, contentType = { _, row -> row::class }) { _, row ->
                when (row) {
                    is DetailRow.Head -> PartHead(
                        row,
                        onToggle = { view = view.copy(toggled = view.toggled.toggled(row.part)) },
                        onCopy = { outside.textOf(row.part, view.asJson)?.let { copy(row.part.title, it) } },
                        onShare = { workspace.share(ShareForm(listOf(call), call.label, ShareFormat.Text, setOf(row.part))) },
                    )

                    is DetailRow.Pair -> PairRow(row, search) { copy(row.name, row.value) }

                    is DetailRow.Tree -> TreeRowView(row.row, search) {
                        if (row.row.kind == JsonKind.Group) {
                            view = view.copy(closed = view.closed.toggled("${row.part} ${row.row.path}"))
                        } else {
                            copy(row.row.name, row.row.value.unquoted())
                        }
                    }

                    is DetailRow.Line -> LineRow(row, search)

                    is DetailRow.Note -> Text(row.text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), InspectraTheme.colors.muted)
                }
            }
        }
        ActionBar(actions)
    }
}

private fun <T> Set<T>.toggled(item: T) = if (item in this) this - item else this + item

/** A text as the app gets it, not as JSON writes it. */
private fun String.unquoted(): String = if (startsWith('"')) Json.decodeFromString<String>(this) else this

/** Puts a text on the clipboard and says so. */
@Composable
internal fun rememberCopy(): (name: String, text: String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val host = LocalToolHost.current
    return { name, text ->
        scope.launch {
            clipboard.setClipEntry(textClip(text))
            host.message("$name copied")
        }
    }
}

@Composable
private fun CallHeader(
    call: NetworkCall,
    hasBack: Boolean,
    onSearch: () -> Unit,
    actions: List<MenuAction>,
) {
    val host = LocalToolHost.current
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxWidth().background(InspectraTheme.colors.fillOf(call.tone)).padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasBack) IconAction(ToolIcons.Back, "Back", host::back)
                Spacer(Modifier.weight(1f))
                IconAction(ToolIcons.Search, "Find in this call", onSearch)
                MoreMenu(actions)
                if (!host.isWide) IconAction(ToolIcons.Close, "Close Inspectra", host.close)
            }
            Column(Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) { heading() }) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold)) { append(call.code) }
                        call.codeName?.let { append(" $it") }
                    },
                    style = InspectraTheme.title.copy(fontSize = 18.sp, lineHeight = 38.sp),
                )
                Text("${call.method} ${call.address.path}", maxLines = 4)
                Text(call.address.host, color = Color.White.copy(alpha = .8f), style = InspectraTheme.small)
            }
            call.reason()?.let { Text(it, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp), maxLines = 4, style = InspectraTheme.strong) }
        }
    }
}

@Composable
private fun RowScope.JumpTo(text: String, onClick: () -> Unit) = Box(
    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(InspectraTheme.colors.surface).clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp),
    Alignment.Center,
) { Text(text, maxLines = 1, style = InspectraTheme.label) }

@Composable
private fun JsonSwitch(isOn: Boolean, onSwitch: (Boolean) -> Unit) {
    val colors = InspectraTheme.colors
    val ink = if (isOn) colors.onInk else colors.ink
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .clip(shape)
            .background(if (isOn) colors.ink else Color.Transparent)
            .border(1.dp, if (isOn) colors.ink else colors.line, shape)
            .toggleable(isOn, role = Role.Switch, onValueChange = onSwitch)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ToolIcons.Braces, contentDescription = null, Modifier.size(18.dp), ink)
        Text("JSON", color = ink, style = InspectraTheme.label)
    }
}

@Composable
private fun PartHead(
    head: DetailRow.Head,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = InspectraTheme.colors
    Row(Modifier.padding(top = 2.dp).fillMaxWidth().background(colors.surface).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics {
                    heading()
                    stateDescription = if (head.isOpen) "Open" else "Closed"
                }.heightIn(min = 44.dp)
                .padding(start = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(head.part.title, style = InspectraTheme.label)
            Text(head.note, Modifier.weight(1f), colors.muted, style = InspectraTheme.small)
            Icon(if (head.isOpen) ToolIcons.Up else ToolIcons.Down, contentDescription = null, Modifier.size(18.dp), colors.muted)
        }
        if (!head.canCopy) return@Row
        IconAction(ToolIcons.Copy, "Copy ${head.part.title.lowercase()}", onCopy)
        IconAction(ToolIcons.Share, "Share ${head.part.title.lowercase()}", onShare)
    }
}

@Composable
private fun PairRow(
    row: DetailRow.Pair,
    search: String,
    onCopy: () -> Unit,
) {
    val colors = InspectraTheme.colors
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Copy", onClick = onCopy).padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(marked(row.name, search, colors.found), color = colors.muted, style = InspectraTheme.small)
        Text(marked(row.value.shortened(), search, colors.found), style = InspectraTheme.code)
    }
}

@Composable
private fun TreeRowView(
    row: TreeRow,
    search: String,
    onClick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val isGroup = row.kind == JsonKind.Group
    val label = when {
        !isGroup -> "Copy"
        row.isOpen -> "Close"
        else -> "Open"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = label, onClick = onClick)
            .guides(row.depth, colors.line)
            .heightIn(min = 32.dp)
            .padding(start = 16.dp + INDENT * minOf(row.depth, DEEP), end = 16.dp, top = 5.dp, bottom = 5.dp),
    ) {
        Box(Modifier.width(20.dp).heightIn(min = 20.dp), Alignment.CenterStart) {
            if (isGroup) Icon(if (row.isOpen) ToolIcons.Down else ToolIcons.Forward, contentDescription = null, Modifier.size(14.dp), colors.muted)
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(if (row.isInList) colors.muted else colors.name, fontWeight = FontWeight.SemiBold)) { append(row.name) }
                append("  ")
                withStyle(SpanStyle(colors.of(row.kind), fontFamily = if (isGroup) FontFamily.Default else null)) { append(row.value.shortened()) }
                addMarks(toAnnotatedString().text, search, colors.found)
            },
            style = InspectraTheme.code,
        )
    }
}

@Composable
private fun LineRow(row: DetailRow.Line, search: String) {
    val colors = InspectraTheme.colors
    Row(Modifier.fillMaxWidth().padding(end = 16.dp)) {
        Text(row.number?.toString().orEmpty(), Modifier.width(40.dp).padding(end = 10.dp), colors.muted, textAlign = TextAlign.End, maxLines = 1, style = InspectraTheme.code)
        Text(
            buildAnnotatedString {
                row.line.name?.let { name ->
                    withStyle(SpanStyle(colors.name, fontWeight = FontWeight.SemiBold)) { append(name) }
                    append(": ")
                }
                val value = row.line.value.removeSuffix(",")
                withStyle(SpanStyle(colors.of(row.line.kind))) { append(value) }
                append(row.line.value.drop(value.length))
                addMarks(toAnnotatedString().text, search, colors.found)
            },
            Modifier.padding(start = INDENT * minOf(row.line.depth, DEEP)),
            style = InspectraTheme.code,
        )
    }
}

internal fun InspectraColors.of(kind: JsonKind): Color = when (kind) {
    JsonKind.Text -> text
    JsonKind.Number -> number
    JsonKind.Word -> word
    JsonKind.Group -> muted
}

/** One thin line for every level above. */
private fun Modifier.guides(depth: Int, color: Color) = drawBehind {
    repeat(minOf(depth, DEEP)) { level ->
        val x = (23.dp + INDENT * level).toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    }
}

/** The whole text is in the JSON view, and in what Copy takes. */
private fun String.shortened() = if (length <= LONG) this else "${take(LONG)}… (${length - LONG} more)"

private val INDENT = 16.dp

/** From here on, more indentation would leave no room for the text. */
private const val DEEP = 9
