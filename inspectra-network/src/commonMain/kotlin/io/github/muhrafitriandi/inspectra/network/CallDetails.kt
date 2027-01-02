package io.github.muhrafitriandi.inspectra.network

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.Arrow
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InspectraColors
import io.github.muhrafitriandi.inspectra.core.ui.InspectraMotion
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.MoreMenu
import io.github.muhrafitriandi.inspectra.core.ui.SearchField
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/**
 * One call. Another one starts at its top.
 *
 * @param facts about the call that it doesn't know itself, such as where it is saved.
 * @param menu what can be done with it, before and after comparing.
 * @param isSaved in a collection: it can hold what someone typed, so copying masks it again.
 * @param strip under the header, such as the collection that it is in.
 * @param actions at the bottom.
 */
@Composable
internal fun CallDetails(
    call: NetworkCall,
    workspace: Workspace,
    facts: List<Pair<String, String>>,
    menu: List<MenuAction>,
    isSaved: Boolean = false,
    strip: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
) = key(call.id, isSaved) {
    // What leaves the screen.
    val outside = remember(call) { if (isSaved) workspace.masking.again(call) else call }
    val copy = rememberCopy()
    var view by remember { mutableStateOf(DetailView()) }
    var isWrapped by remember { mutableStateOf(true) }
    val sideways = remember(call, view.asJson) { Sideways() }
    // Null while nobody searches.
    var query by remember { mutableStateOf<String?>(null) }
    val search = query?.trim().orEmpty()
    val isSearching = search.isNotEmpty()
    // A large body takes a moment to spread out.
    val parts by produceState(emptyList<DetailPart>(), call, view, isSearching, facts) {
        value = withContext(Dispatchers.Default) { call.detailRows(view, isSearching, facts).byPart() }
    }
    val rows = remember(parts) { parts.flatMap { it.all } }
    val found = remember(rows, search) { if (isSearching) rows.indices.filter { rows[it].text.contains(search, ignoreCase = true) } else emptyList() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val headHeight = with(LocalDensity.current) { 52.dp.roundToPx() }

    // Not under the head of its part, which stays at the top.
    suspend fun LazyListState.show(row: Int) = scrollToItem(row, if (rows.getOrNull(row) is DetailRow.Head) 0 else -headHeight)

    /** Opened first, when it is closed. */
    var goal by remember { mutableStateOf<CallPart?>(null) }
    LaunchedEffect(goal, rows) {
        val row = rows.indexOfFirst { it is DetailRow.Head && it.part == goal && it.isOpen }
        if (row >= 0) {
            listState.animateScrollToItem(row)
            goal = null
        }
    }
    if (query != null) ToolBackHandler { query = null }
    Column(Modifier.fillMaxSize()) {
        CallHeader(
            call,
            hasBack = isSaved || !LocalToolHost.current.isWide,
            onCopyUrl = { copy("URL", outside.url) },
            listOfNotNull(
                MenuAction(ToolIcons.Copy, "Copy as cURL") { copy("cURL", outside.toCurl()) },
                outside.responseBody?.text?.let { MenuAction(ToolIcons.Copy, "Copy response body") { copy("Response body", prettyJson(it) ?: it) } },
            ) + menu,
        )
        strip?.invoke()
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            fun jump(part: CallPart): () -> Unit = {
                goal = part
                val head = rows.firstOrNull { it is DetailRow.Head && it.part == part } as? DetailRow.Head
                if (head?.isOpen == false) view = view.copy(toggled = view.toggled.toggled(part))
            }
            if (call.address.query.isNotEmpty()) JumpTo("Query", jump(CallPart.Query))
            if (call.requestHeaders.isNotEmpty()) JumpTo("Sent", jump(CallPart.RequestHeaders))
            if (call.responseHeaders.isNotEmpty()) JumpTo("Received", jump(CallPart.ResponseHeaders))
            if (call.responseBody != null) JumpTo("Body", jump(CallPart.ResponseBody))
            JsonSwitch(view.asJson) { view = view.copy(asJson = it) }
        }
        HorizontalDivider(color = InspectraTheme.colors.line)
        query?.let { text ->
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            SearchField(text, { query = it }, FIND, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus)) {
                if (isSearching) {
                    val at = found.indexOfFirst { it >= listState.firstVisibleItemIndex }.coerceAtLeast(0)
                    Text(if (found.isEmpty()) "None" else "${found.size}", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
                    IconAction(ToolIcons.Up, "The one before", { found.getOrNull(at - 1)?.let { scope.launch { listState.show(it) } } })
                    IconAction(ToolIcons.Down, "The next one", { found.firstOrNull { it > listState.firstVisibleItemIndex }?.let { scope.launch { listState.show(it) } } })
                }
            }
            LaunchedEffect(found) { found.firstOrNull()?.let { listState.show(it) } }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().then(if (isWrapped) Modifier else sideways.scrolls()), listState, PaddingValues(bottom = 24.dp)) {
            parts.forEach { part ->
                val head = part.head
                stickyHeader(contentType = DetailRow.Head::class) {
                    PartHead(
                        head,
                        onToggle = { view = view.copy(toggled = view.toggled.toggled(head.part)) },
                        onCopy = { outside.textOf(head.part, view.asJson)?.let { copy(head.part.title, it) } },
                        onShare = { workspace.share(ShareForm(listOf(call), call.label, ShareFormat.Text, setOf(head.part))) },
                    )
                }
                itemsIndexed(part.rows, contentType = { _, row -> row::class }) { index, row ->
                    val isLast = index == part.rows.lastIndex
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (index == 0) 8.dp else 0.dp, bottom = if (isLast) 14.dp else 0.dp)) {
                        when (row) {
                            is DetailRow.Head -> Unit

                            is DetailRow.Find -> FindRow(
                                onFind = { query = "" }.takeIf { query == null },
                                isWrapped = isWrapped.takeIf { view.asJson },
                                onWrap = { isWrapped = !isWrapped },
                            )

                            is DetailRow.Pair -> if (head.part == CallPart.General) {
                                FactRow(row, search, isLast) { copy(row.name, row.value) }
                            } else {
                                PairRow(row, search, isLast) { copy(row.name, row.value) }
                            }

                            is DetailRow.Tree -> TreeRowView(row.row, search) {
                                if (row.row.kind == JsonKind.Group) {
                                    view = view.copy(groups = view.groups.toggled("${row.part} ${row.row.path}"))
                                } else {
                                    copy(row.row.name, row.row.value.unquoted())
                                }
                            }

                            is DetailRow.Line -> LineRow(row, search, sideways.takeIf { !isWrapped })

                            is DetailRow.Note -> Text(row.text, Modifier.padding(vertical = 10.dp), InspectraTheme.colors.muted)
                        }
                    }
                }
            }
        }
        ActionBar(actions)
    }
}

private const val FIND = "Find in this call"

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
    onCopyUrl: () -> Unit,
    actions: List<MenuAction>,
) {
    val host = LocalToolHost.current
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxWidth().background(InspectraTheme.colors.fillOf(call.tone)).padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasBack) IconAction(ToolIcons.Back, "Back", host::back)
                Spacer(Modifier.weight(1f))
                MoreMenu(actions)
                if (!host.isWide) IconAction(ToolIcons.Close, "Close Inspectra", host.close)
            }
            Row(Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) { heading() }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val name = InspectraTheme.title.copy(fontWeight = FontWeight.SemiBold, lineHeight = 19.sp, letterSpacing = 0.sp)
                // The font asks for more height than the big number needs.
                val height = with(LocalDensity.current) { 34.sp.toDp() }
                Text(
                    call.code,
                    Modifier.alignByBaseline().height(height).wrapContentHeight(unbounded = true),
                    style = name.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 34.sp, letterSpacing = (-.03).em),
                )
                call.codeName?.let { Text(it, Modifier.alignByBaseline(), style = name) }
            }
            Text(
                "${call.method} ${call.address.path}${call.address.query.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()}",
                Modifier.fillMaxWidth().clickable(onClickLabel = "Copy the URL", onClick = onCopyUrl).padding(start = 16.dp, end = 16.dp, top = 4.dp),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            call.reason()?.let {
                Text(
                    it,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    style = InspectraTheme.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

/** Something about the call that matters before everything else, with room for an action at the end. */
@Composable
internal fun CallStrip(
    icon: ImageVector,
    text: String,
    end: String?,
    isActive: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = InspectraTheme.colors
    val ink = if (isActive) colors.of(Tone.Active) else colors.ink
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isActive) colors.tintOf(Tone.Active, .12f) else colors.surface)
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(if (isActive) 20.dp else 18.dp), if (isActive) ink else colors.muted)
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), ink, style = InspectraTheme.note)
        end?.let { Text(it, color = if (isActive) ink else colors.muted, style = if (isActive) InspectraTheme.label.copy(fontWeight = FontWeight.Bold) else InspectraTheme.label) }
    }
}

@Composable
private fun RowScope.JumpTo(text: String, onClick: () -> Unit) = Box(
    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(InspectraTheme.colors.surface).clickable(role = Role.Button, onClick = onClick).heightIn(min = 36.dp),
    Alignment.Center,
) { Text(text, maxLines = 1, style = InspectraTheme.note) }

@Composable
private fun JsonSwitch(isOn: Boolean, onSwitch: (Boolean) -> Unit) {
    val colors = InspectraTheme.colors
    val ink = if (isOn) colors.onInk else colors.ink
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .padding(start = 4.dp)
            .clip(shape)
            .background(if (isOn) colors.ink else Color.Transparent)
            .border(1.dp, if (isOn) colors.ink else colors.line, shape)
            .toggleable(isOn, role = Role.Switch, onValueChange = onSwitch)
            .heightIn(min = 36.dp)
            .padding(horizontal = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ToolIcons.Braces, contentDescription = null, Modifier.size(16.dp), ink)
        Text("JSON", color = ink, maxLines = 1, style = InspectraTheme.label)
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
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                heading()
                stateDescription = if (head.isOpen) "Open" else "Closed"
            }.heightIn(min = 44.dp)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(head.part.title, style = InspectraTheme.note.copy(fontWeight = FontWeight.Bold))
        Text(head.note, Modifier.weight(1f).padding(start = 8.dp), colors.muted, style = InspectraTheme.small)
        if (head.canCopy) {
            IconAction(ToolIcons.Copy, "Copy ${head.part.title.lowercase()}", onCopy)
            IconAction(ToolIcons.Share, "Share ${head.part.title.lowercase()}", onShare)
        }
        Arrow(head.isOpen, Modifier.padding(start = 4.dp))
    }
}

/** The search itself stands above the list, so that it stays while the finds go by. */
@Composable
private fun FindRow(
    onFind: (() -> Unit)?,
    isWrapped: Boolean?,
    onWrap: () -> Unit,
) {
    if (onFind == null && isWrapped == null) return
    val colors = InspectraTheme.colors
    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onFind == null) {
            Spacer(Modifier.weight(1f))
        } else {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface)
                    .clickable(role = Role.Button, onClick = onFind)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(ToolIcons.Search, contentDescription = null, Modifier.size(18.dp), colors.muted)
                Text(FIND, color = colors.muted, style = InspectraTheme.field)
            }
        }
        isWrapped?.let {
            Box(
                Modifier
                    .size(40.dp, 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (it) colors.surface else Color.Transparent)
                    .toggleable(it, role = Role.Switch) { onWrap() }
                    .semantics { contentDescription = "Wrap long lines" },
                Alignment.Center,
            ) { Icon(ToolIcons.Wrap, contentDescription = null, Modifier.size(20.dp)) }
        }
    }
}

/** About the call as a whole. */
@Composable
private fun FactRow(
    row: DetailRow.Pair,
    search: String,
    isLast: Boolean,
    onCopy: () -> Unit,
) = Row(
    Modifier.fillMaxWidth().clickable(onClickLabel = "Copy", onClick = onCopy).padding(bottom = if (isLast) 0.dp else 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val colors = InspectraTheme.colors
    Text(marked(row.name, search, colors.found), Modifier.width(110.dp), colors.muted, style = InspectraTheme.note)
    Text(marked(row.value.shortened(), search, colors.found), Modifier.weight(1f), style = InspectraTheme.label)
}

@Composable
private fun PairRow(
    row: DetailRow.Pair,
    search: String,
    isLast: Boolean,
    onCopy: () -> Unit,
) {
    val colors = InspectraTheme.colors
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Copy", onClick = onCopy).padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(marked(row.name, search, colors.found), Modifier.weight(2f), style = InspectraTheme.small)
        val style = InspectraTheme.code.copy(lineHeight = InspectraTheme.small.lineHeight)
        if (row.value == Redaction.MASK) {
            Row(Modifier.weight(3f), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ToolIcons.Lock, contentDescription = null, Modifier.size(14.dp), colors.muted)
                Text("Hidden", color = colors.muted, style = style)
            }
        } else {
            Text(marked(row.value.shortened(), search, colors.found), Modifier.weight(3f), style = style)
        }
    }
    if (!isLast) HorizontalDivider(color = colors.line)
}

@Composable
private fun TreeRowView(
    row: TreeRow,
    search: String,
    onClick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val depth = minOf(row.depth, DEEP)
    val name = buildAnnotatedString {
        withStyle(SpanStyle(if (row.isInList) colors.muted else colors.name, fontWeight = FontWeight.SemiBold)) { append(row.name) }
        if (row.kind != JsonKind.Group) {
            append(" ")
            withStyle(SpanStyle(colors.of(row.kind))) { append(row.value.shortened()) }
        }
        addMarks(toAnnotatedString().text, search, colors.found)
    }
    if (row.kind != JsonKind.Group) {
        Text(
            name,
            Modifier
                .fillMaxWidth()
                .then(if (row.value == EMPTY_LIST || row.value == EMPTY_OBJECT) Modifier else Modifier.clickable(onClickLabel = "Copy", onClick = onClick))
                .guides(depth, colors.line)
                .padding(start = 20.dp + INDENT * depth, end = 2.dp, top = 4.dp, bottom = 4.dp),
            style = InspectraTheme.code,
        )
        return
    }
    val turn by animateFloatAsState(if (row.isOpen) 1f else 0f, InspectraMotion.quick())
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (row.isOpen) "Close" else "Open", onClick = onClick)
            .guides(depth, colors.line)
            .drawBehind { drawTriangle(colors.muted, Offset((7 + 14 * depth).dp.toPx(), 15.5.dp.toPx()), turn) }
            .padding(start = 20.dp + INDENT * depth, end = 2.dp, top = 5.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, maxLines = 1, style = InspectraTheme.code)
        Text(row.value, color = colors.muted, maxLines = 1, style = InspectraTheme.small.copy(lineHeight = InspectraTheme.code.lineHeight))
        Text(row.peek, Modifier.weight(1f), colors.muted.copy(alpha = .85f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.code)
    }
}

/** @param turn from 0, to the end, to 1, down. */
private fun DrawScope.drawTriangle(
    color: Color,
    center: Offset,
    turn: Float,
) = rotate(90 * turn, center) {
    val half = 4.5.dp.toPx()
    val left = center.x - half / 2
    drawPath(
        Path().apply {
            moveTo(left, center.y - half)
            lineTo(left + half, center.y)
            lineTo(left, center.y + half)
            close()
        },
        color,
    )
}

/** @param sideways null when long lines wrap. */
@Composable
private fun LineRow(
    row: DetailRow.Line,
    search: String,
    sideways: Sideways?,
) {
    val colors = InspectraTheme.colors
    val depth = minOf(row.line.depth, DEEP)
    Row(Modifier.fillMaxWidth().then(sideways?.moves() ?: Modifier)) {
        Text(
            row.number?.toString().orEmpty(),
            Modifier.width(34.dp).padding(end = 10.dp),
            colors.muted.copy(alpha = .8f),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            style = InspectraTheme.code,
        )
        Text(
            buildAnnotatedString {
                row.line.name?.let { name ->
                    withStyle(SpanStyle(colors.name, fontWeight = FontWeight.SemiBold)) { append(name) }
                    append(": ")
                }
                val value = row.line.value.removeSuffix(",")
                withStyle(SpanStyle(if (row.line.kind == JsonKind.Group) colors.ink else colors.of(row.line.kind))) { append(value) }
                append(row.line.value.drop(value.length))
                addMarks(toAnnotatedString().text, search, colors.found)
            },
            Modifier
                .drawBehind {
                    repeat(depth) { level ->
                        val x = (13.5f + 14 * level).dp.toPx()
                        drawLine(colors.line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    }
                }.padding(start = INDENT * depth),
            softWrap = sideways == null,
            style = InspectraTheme.code,
        )
    }
}

/** Moves all lines together. Each of them alone would know only its own width. */
private class Sideways {
    private var at by mutableFloatStateOf(0f)
    private var room = 0
    private val state = ScrollableState { delta ->
        val before = at
        at = (at - delta).coerceIn(0f, room.toFloat())
        before - at
    }

    fun scrolls(): Modifier = Modifier.scrollable(state, Orientation.Horizontal)

    fun moves(): Modifier = Modifier.clipToBounds().layout { measurable, constraints ->
        val line = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        room = maxOf(room, line.width - constraints.maxWidth)
        layout(constraints.maxWidth, line.height) { line.place(-at.roundToInt(), 0) }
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
        val x = (9.5f + 14 * level).dp.toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
    }
}

/** The whole text is in the JSON view, and in what Copy takes. */
private fun String.shortened() = if (length <= LONG) this else "${take(LONG)}… (${length - LONG} more)"

private val INDENT = 14.dp

/** From here on, more indentation would leave no room for the text. */
private const val DEEP = 9
