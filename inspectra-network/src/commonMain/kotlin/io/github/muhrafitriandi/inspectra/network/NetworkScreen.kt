package io.github.muhrafitriandi.inspectra.network

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.FilterMenu
import io.github.muhrafitriandi.inspectra.core.ui.FilterOption
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InspectraMotion
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.MoreMenu
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.SearchField
import io.github.muhrafitriandi.inspectra.core.ui.Tag
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.Tick
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolTabs
import io.github.muhrafitriandi.inspectra.core.ui.entering
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/** What the list can do besides showing calls. */
internal class RecordingActions(
    val isPaused: Boolean,
    val onPause: () -> Unit,
    val onClear: () -> Unit,
)

/** The list of calls or collections, and the one that is open: side by side when there is room. Or the [form] for a mock of a call. */
@Composable
internal fun NetworkScreen(
    calls: List<NetworkCall>,
    recording: RecordingActions,
    workspace: Workspace,
    form: MockForm?,
    onForm: (MockForm?) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var filter by rememberSaveable(stateSaver = CallFilter.Saver) { mutableStateOf(CallFilter()) }
    // Null while nobody selects.
    var selected by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    val found = findCalls(calls, filter)
    val listState = rememberLazyListState()
    // Null for the moment that reading takes, and in an app that keeps nothing.
    val collections by workspace.collections.all.collectAsState()
    val mocking = workspace.mocking
    val host = LocalToolHost.current
    val isCollections = tab == 1 && collections != null
    // Gone when the call is cleared, or makes room for newer ones.
    val open = calls.firstOrNull { it.id == openId }.takeIf { !isCollections }
    val hasWorkspace = workspace.compareForm != null || (isCollections && workspace.isOpen)
    if (open != null) ToolBackHandler { openId = null }

    fun leaveDetail() {
        workspace.compareForm = null
        form?.leave(host, onForm)
    }
    val tabs = @Composable {
        if (collections != null) {
            ToolTabs(listOf("Calls", "Collections"), if (isCollections) 1 else 0, {
                leaveDetail()
                tab = it
            })
        }
    }
    val list = @Composable {
        if (isCollections) {
            Column(Modifier.fillMaxSize()) {
                ListBar(calls, found, recording, workspace, onSelect = {
                    leaveDetail()
                    tab = 0
                    selected = emptyList()
                })
                tabs()
                PlayBackNote(workspace)
                CollectionList(workspace, collections.orEmpty())
            }
        } else {
            CallList(calls, found, filter, { filter = it }, selected, { selected = it }, recording, workspace, listState, openId, tabs, onOpen = {
                leaveDetail()
                openId = it.id
            })
        }
    }
    val screen = form ?: if (hasWorkspace) workspace.screen else open?.id
    if (host.isWide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(290.dp).fillMaxHeight()) { list() }
            VerticalDivider(color = InspectraTheme.colors.line)
            Box(Modifier.weight(1f).fillMaxHeight().entering(screen)) {
                when {
                    form != null && mocking != null -> MockEditor(mocking, form, onForm)
                    hasWorkspace -> WorkspaceScreen(workspace)
                    open != null -> RecordedCall(open, calls, workspace)
                    collections == null -> EmptyNote("Pick a call to see it here.")
                    else -> EmptyNote("Pick a call or a collection to see it here.")
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize().entering(screen)) {
            when {
                form != null && mocking != null -> MockEditor(mocking, form, onForm)
                hasWorkspace -> WorkspaceScreen(workspace)
                open != null -> RecordedCall(open, calls, workspace)
                else -> list()
            }
        }
    }
}

@Composable
private fun RecordedCall(
    call: NetworkCall,
    calls: List<NetworkCall>,
    workspace: Workspace,
) {
    val collections by workspace.collections.all.collectAsState()
    val savedIn = remember(collections, call) {
        collections.orEmpty().filter { all ->
            all.calls.any { saved -> (saved.original ?: saved.call).let { it.startedAt == call.startedAt && it.url == call.url } }
        }.map { it.name }
    }
    val facts = if (savedIn.isEmpty()) emptyList() else listOf("Saved in" to savedIn.joinToString())
    val report = { workspace.report = ReportForm(call, calls.dropWhile { it.id != call.id }.drop(1)) }
    val mock = if (call.isMocked && call.playedFrom == null) workspace.mocking?.mockOf(call) else null
    val strip: (@Composable () -> Unit)? = mock?.let { { CallStrip(ToolIcons.Mock, "Answered by a mock", "Open it", isActive = true) { workspace.onMock(MockForm(it)) } } }
    CallDetails(call, workspace, facts, call.compareActions(workspace) + MenuAction(ToolIcons.Warning, "Make a report", onClick = report), strip = strip) {
        BarAction(ToolIcons.Share, "Share", { workspace.share(ShareForm(listOf(call), call.label)) })
        if (call.outcome != Outcome.InProgress) {
            if (collections != null) BarAction(ToolIcons.Save, "Save", { workspace.save(listOf(call)) })
            if (workspace.mocking != null) BarAction(ToolIcons.Mock, "Mock", { workspace.mock(call) })
        }
        // What someone most likely wants next: to tell about a problem, or to see what is different from before.
        if (call.isProblem || call.outcome == Outcome.InProgress) {
            BarAction(ToolIcons.Warning, "Report", report)
        } else {
            BarAction(ToolIcons.Compare, "Compare", { workspace.compare(call) })
        }
    }
}

@Composable
private fun CallList(
    calls: List<NetworkCall>,
    found: List<Found>,
    filter: CallFilter,
    onFilter: (CallFilter) -> Unit,
    /** Null while nobody selects. */
    chosen: List<Long>?,
    onChoose: (List<Long>?) -> Unit,
    recording: RecordingActions,
    workspace: Workspace,
    listState: LazyListState,
    openId: Long?,
    tabs: @Composable () -> Unit,
    onOpen: (NetworkCall) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (chosen == null) {
            ListBar(calls, found, recording, workspace, onSelect = { onChoose(emptyList()) })
            tabs()
            PlayBackNote(workspace)
        } else {
            ToolBackHandler { onChoose(null) }
            SelectionBar(chosen.size, onDone = { onChoose(null) })
        }
        if (calls.isEmpty()) {
            EmptyNote("No calls yet. They show up here as the app makes them.")
            return
        }
        Filters(calls, filter, onFilter, found.size)
        HorizontalDivider(color = InspectraTheme.colors.line)
        if (chosen != null) {
            AllShown(found, chosen, onChoose)
            HorizontalDivider(color = InspectraTheme.colors.line)
        }
        if (found.isEmpty()) EmptyNote("No call matches.") { ToolButton("Clear search and filters", { onFilter(CallFilter()) }) }
        // New calls come in at the top: stay there, but don't move someone who is reading further down.
        LaunchedEffect(found.firstOrNull()?.call?.id) { if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0) }
        // With one server, its name on every row would say nothing.
        val showHost = remember(calls) { calls.distinctBy { it.address.host }.size > 1 }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), listState) {
            items(found, key = { it.call.id }) { row ->
                val id = row.call.id
                CallRow(
                    row,
                    filter.query.trim(),
                    showHost,
                    isOpen = chosen == null && id == openId,
                    isTicked = chosen?.contains(id),
                    onHold = { if (chosen == null) onChoose(listOf(id)) },
                    onClick = { if (chosen == null) onOpen(row.call) else onChoose(if (id in chosen) chosen - id else chosen + id) },
                )
            }
        }
        if (chosen != null) SelectionActions(calls.filter { it.id in chosen }, workspace, onDone = { onChoose(null) })
    }
}

@Composable
private fun ListBar(
    calls: List<NetworkCall>,
    found: List<Found>,
    recording: RecordingActions,
    workspace: Workspace,
    onSelect: () -> Unit,
) = ScreenBar("Network", isFirst = true) {
    val host = LocalToolHost.current
    if (recording.isPaused) Text("Paused", color = InspectraTheme.colors.of(Tone.Warning), style = InspectraTheme.smallLabel)
    val select = MenuAction(ToolIcons.Select, "Select calls", onClick = onSelect)
    if (calls.isNotEmpty()) {
        val title = if (found.size == calls.size) "Share ${if (calls.size == 1) "the call" else "all ${calls.size} calls"}" else "Share the ${counted(found.size, "call")} shown"
        val share = MenuAction(ToolIcons.Share, title) { workspace.share(ShareForm(found.map { it.call }, "Recorded calls")) }
        MoreMenu(if (found.isEmpty()) listOf(select) else listOf(share, select), ToolIcons.Share, "Share calls", after = 1)
    }
    MoreMenu(
        listOfNotNull(
            select.takeIf { calls.isNotEmpty() },
            MenuAction(ToolIcons.Save, "Save all calls shown") { workspace.save(found.map { it.call }) }.takeIf { found.isNotEmpty() && workspace.collections.all.value != null },
            MenuAction(ToolIcons.File, "Import a file") { workspace.import(host) }.takeIf { workspace.collections.all.value != null },
            if (recording.isPaused) {
                MenuAction(
                    ToolIcons.Play,
                    "Record again",
                    onClick = recording.onPause,
                )
            } else {
                MenuAction(ToolIcons.Pause, "Pause recording", onClick = recording.onPause)
            },
            MenuAction(ToolIcons.Trash, "Clear the calls", onClick = recording.onClear),
        ),
    )
}

@Composable
internal fun SelectionBar(
    count: Int,
    onDone: () -> Unit,
    action: @Composable () -> Unit = {},
) = CompositionLocalProvider(LocalContentColor provides InspectraTheme.colors.onInk) {
    Row(Modifier.fillMaxWidth().background(InspectraTheme.colors.ink).heightIn(min = 52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(ToolIcons.Close, "Stop selecting", onDone)
        Text(
            if (count == 0) "Select calls" else "$count selected",
            Modifier.weight(1f).padding(start = 4.dp).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
            style = InspectraTheme.title,
        )
        action()
    }
}

/** Ticks everything that the search and the filters let through. What was ticked before stays. */
@Composable
private fun AllShown(
    found: List<Found>,
    selected: List<Long>,
    onSelect: (List<Long>) -> Unit,
) {
    val shown = found.map { it.call.id }
    val isAll = shown.isNotEmpty() && selected.containsAll(shown)
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(isAll, role = Role.Checkbox) { onSelect(if (it) (selected + shown).distinct() else selected - shown.toSet()) }
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(isAll)
        Text("All ${shown.size} shown", Modifier.weight(1f), style = InspectraTheme.label)
        val others = selected.count { it !in shown }
        if (others > 0) Text("$others more selected outside this search", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
    }
}

@Composable
private fun SelectionActions(
    selected: List<NetworkCall>,
    workspace: Workspace,
    onDone: () -> Unit,
) {
    val host = LocalToolHost.current

    fun act(action: () -> Unit): () -> Unit = { if (selected.isEmpty()) host.message("Pick at least one call") else action() }
    ActionBar {
        BarAction(ToolIcons.Share, "Share", act { workspace.share(ShareForm(selected, "Selected calls")) })
        if (workspace.collections.all.value != null) {
            BarAction(
                ToolIcons.Save,
                "Save",
                act {
                    workspace.save(selected)
                    onDone()
                },
            )
        }
        BarAction(
            ToolIcons.Compare,
            "Compare",
            {
                if (selected.size == 2) {
                    workspace.compare(selected.first(), selected.last())
                    onDone()
                } else {
                    host.message("Pick two calls to compare")
                }
            },
            isOn = selected.size == 2,
        )
        workspace.mocking?.let { mocking ->
            BarAction(
                ToolIcons.Mock,
                "Mock",
                act {
                    val made = mocking.mock(selected)
                    onDone()
                    host.message(if (made.isEmpty()) "These calls are still running" else "${counted(made.size, "mock")} on") { made.forEach { mocking.delete(it.id) } }
                },
            )
        }
    }
}

/** The bodies of all calls can be many megabytes, so a search runs beside the screen, which shows the last result meanwhile. */
@Composable
private fun findCalls(calls: List<NetworkCall>, filter: CallFilter): List<Found> {
    val searched by produceState(emptyList<Found>(), calls, filter) {
        if (filter.query.isNotBlank()) value = withContext(Dispatchers.Default) { filter.find(calls) }
    }
    val direct = remember(calls, filter) { if (filter.query.isBlank()) filter.find(calls) else null }
    return direct ?: searched
}

@Composable
private fun Filters(
    calls: List<NetworkCall>,
    filter: CallFilter,
    onFilter: (CallFilter) -> Unit,
    found: Int,
) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = if (filter.isOn) 0.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(filter.query, { onFilter(filter.copy(query = it)) }, "URL, status, header or body")
        @Composable
        fun Count(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, InspectraTheme.colors.muted, style = InspectraTheme.small)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterMenu(
                    "Method",
                    remember(calls) { methodOptions(calls) },
                    calls.size,
                    filter.methods,
                    { onFilter(filter.toggleMethod(it)) },
                    { onFilter(filter.copy(methods = emptySet())) },
                )
                FilterMenu(
                    "Status",
                    remember(calls) { statusOptions(calls) },
                    calls.size,
                    filter.statuses,
                    { onFilter(filter.toggleStatus(it)) },
                    { onFilter(filter.copy(statuses = emptySet())) },
                )
            }
            if (!filter.isOn) Count(counted(calls.size, "call"))
        }
        if (filter.isOn) {
            Row(Modifier.fillMaxWidth().offset(y = (-4).dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Count("$found of ${counted(calls.size, "call")}")
                TextAction("Clear all", { onFilter(CallFilter()) })
            }
        }
    }
}

internal fun methodOptions(calls: List<NetworkCall>): List<FilterOption> = calls.groupingBy {
    it.method
}.eachCount().entries.sortedBy { it.key }.map { (method, count) -> FilterOption(method, "", count) }

/** Only what is there: each family, and under it its statuses. */
internal fun statusOptions(calls: List<NetworkCall>): List<FilterOption> {
    val counts = calls.mapNotNull { it.status.takeIf { _ -> it.outcome !is Outcome.Failed } }.groupingBy { it }.eachCount()
    val answered = counts.keys.groupBy { it / 100 }.entries.sortedBy { it.key }.flatMap { (family, statuses) ->
        listOf(FilterOption("${family}xx", familyName(family), statuses.sumOf(counts::getValue))) +
            statuses.sorted().map { FilterOption("$it", StatusNames[it].orEmpty(), counts.getValue(it), isPart = true) }
    }
    return answered + listOf(CallFilter.FAILED, CallFilter.RUNNING, CallFilter.MOCKED).mapNotNull { key ->
        calls.count { key in it.statusKeys() }.takeIf { it > 0 }?.let { FilterOption(key, "", it) }
    }
}

@Composable
internal fun CallRow(
    found: Found,
    query: String,
    showHost: Boolean,
    isOpen: Boolean,
    /** On both sides. */
    inset: Dp = 12.dp,
    isTicked: Boolean? = null,
    time: String = clockTime(found.call.startedAt),
    tag: String? = null,
    /** Only calls that were made one after another can be compared by how long they took. */
    hasBar: Boolean = true,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val call = found.call
    val color = colors.of(call.tone)
    val ground by animateColorAsState(
        when {
            isTicked == true -> colors.tintOf(Tone.Info, .14f)
            isOpen -> colors.surface
            else -> colors.background
        },
        InspectraMotion.quick(),
    )
    // They grow with the text of the phone.
    val (codeWidth, methodWidth) = with(LocalDensity.current) { 54.sp.toDp() to 50.sp.toDp() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(ground)
            .combinedClickable(
                role = if (isTicked == null) Role.Button else Role.Checkbox,
                onLongClickLabel = "Select",
                onLongClick = onHold,
                onClick = onClick,
            ).semantics { if (isTicked != null) toggleableState = ToggleableState(isTicked) }
            .padding(start = inset, end = inset, top = 10.dp, bottom = 7.dp),
    ) {
        Row {
            isTicked?.let { Box(Modifier.padding(end = 8.dp).align(Alignment.CenterVertically)) { Tick(it) } }
            val isWord = call.outcome != Outcome.Done
            // The code stands a little higher, as its letters look bigger than they are.
            val belowCode = with(LocalDensity.current) { 2.dp.roundToPx() }.let { shift -> { text: Measured -> text[FirstBaseline] - shift } }
            Text(
                call.code,
                Modifier.width(codeWidth).alignByBaseline(),
                color,
                maxLines = 1,
                softWrap = false,
                style = InspectraTheme.code.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isWord) 13.sp else 14.sp,
                    lineHeight = if (isWord) 18.sp else 19.sp,
                    letterSpacing = if (isWord) (-.04).em else 0.em,
                ),
            )
            Text(
                call.method,
                Modifier.padding(start = 8.dp).width(methodWidth).alignByBaseline(),
                colors.muted,
                maxLines = 1,
                softWrap = false,
                style = InspectraTheme.code.copy(lineHeight = 18.sp),
            )
            Text(pathText(call.address), Modifier.padding(start = 8.dp).weight(1f).alignBy(belowCode), maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.note)
            if (call.isMocked) Box(Modifier.padding(start = 8.dp).align(Alignment.CenterVertically)) { Tag(if (call.playedFrom == null) "mock" else "played", Tone.Active) }
            tag?.let { Box(Modifier.padding(start = 8.dp).align(Alignment.CenterVertically)) { Tag(it, Tone.Info) } }
            call.duration?.let {
                Text(durationText(it), Modifier.padding(start = if (call.isMocked || tag != null) 6.dp else 8.dp).alignBy(belowCode), colors.muted, style = InspectraTheme.small)
            }
        }
        Text(
            if (showHost) "$time, ${call.address.host}" else time,
            Modifier.padding(start = codeWidth + methodWidth + if (isTicked == null) 16.dp else 46.dp).offset(y = (-1).dp),
            colors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = InspectraTheme.small.copy(lineHeight = InspectraTheme.small.fontSize * 1.3f),
        )
        if (found.place != null) {
            Text(
                marked("In the ${found.place}: ${found.around}", query, colors.found),
                Modifier.padding(top = 2.dp),
                colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = InspectraTheme.code.copy(lineHeight = InspectraTheme.small.lineHeight),
            )
        }
        if (!hasBar) return@Column
        // How long it took against the others, at a glance.
        val share = call.duration?.let { (it / SLOW).toFloat().coerceIn(.015f, 1f) } ?: 1f
        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(colors.line)) {
            Box(Modifier.fillMaxWidth(share).height(3.dp).background(if (call.outcome == Outcome.InProgress) color.copy(alpha = .4f) else color, RoundedCornerShape(2.dp)))
        }
    }
}

/** The bar of a call is full from here on. */
private val SLOW = 2_400.milliseconds

/** The last part stands out: it tells one call of an API from the next. The query is in the call itself. */
@Composable
internal fun pathText(address: Address) = buildAnnotatedString {
    val end = address.path.trimEnd('/').substringAfterLast('/')
    val start = address.path.length - address.path.substringAfterLast(end, "").length - end.length
    withStyle(SpanStyle(InspectraTheme.colors.muted)) { append(address.path.take(start)) }
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(address.path.drop(start)) }
}

/** [text] with every [query] in it on a ground of its own. */
internal fun marked(
    text: String,
    query: String,
    color: Color,
) = buildAnnotatedString {
    append(text)
    addMarks(text, query, color)
}

internal fun AnnotatedString.Builder.addMarks(
    text: String,
    query: String,
    color: Color,
) {
    if (query.isEmpty()) return
    var at = text.indexOf(query, ignoreCase = true)
    while (at >= 0) {
        addStyle(SpanStyle(background = color), at, at + query.length)
        at = text.indexOf(query, at + query.length, ignoreCase = true)
    }
}
