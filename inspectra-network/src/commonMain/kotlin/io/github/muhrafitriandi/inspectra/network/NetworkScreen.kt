package io.github.muhrafitriandi.inspectra.network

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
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
    val listState = rememberLazyListState()
    // Null for the moment that reading takes, and in an app that keeps nothing.
    val collections by workspace.collections.all.collectAsState()
    val mocking = workspace.mocking
    // After everything that has to be remembered meanwhile.
    if (form != null && mocking != null) {
        MockEditor(mocking, form, onForm)
        return
    }
    val isCollections = tab == 1 && collections != null
    // Gone when the call is cleared, or makes room for newer ones.
    val open = calls.firstOrNull { it.id == openId }.takeIf { !isCollections }
    val hasWorkspace = workspace.compareForm != null || (isCollections && workspace.isOpen)
    if (open != null) ToolBackHandler { openId = null }

    fun leaveComparison() {
        workspace.compareForm = null
    }
    val tabs = @Composable {
        if (collections != null) {
            ToolTabs(listOf("Calls", "Collections"), if (isCollections) 1 else 0, {
                leaveComparison()
                tab = it
            })
        }
    }
    val list = @Composable {
        if (isCollections) {
            Column(Modifier.fillMaxSize()) {
                ScreenBar("Network", isFirst = true)
                tabs()
                PlayBackNote(workspace)
                CollectionList(workspace, collections.orEmpty())
            }
        } else {
            CallList(calls, filter, { filter = it }, recording, workspace, listState, openId, tabs, onOpen = {
                leaveComparison()
                openId = it.id
            })
        }
    }
    if (LocalToolHost.current.isWide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(320.dp).fillMaxHeight()) { list() }
            VerticalDivider(color = InspectraTheme.colors.line)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when {
                    hasWorkspace -> WorkspaceScreen(workspace)
                    open != null -> RecordedCall(open, calls, workspace)
                    isCollections -> EmptyNote("Pick a collection to see it here.")
                    else -> EmptyNote("Pick a call to see it here.")
                }
            }
        }
    } else if (hasWorkspace) {
        WorkspaceScreen(workspace)
    } else if (open != null) {
        RecordedCall(open, calls, workspace)
    } else {
        list()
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
    val report = MenuAction(ToolIcons.Warning, "Report a problem") { workspace.report = ReportForm(call, calls.dropWhile { it.id != call.id }.drop(1)) }
    CallDetails(call, workspace, facts, call.compareActions(workspace) + report) {
        BarAction(ToolIcons.Share, "Share", { workspace.share(ShareForm(listOf(call), call.label)) })
        if (call.outcome != Outcome.InProgress) {
            if (collections != null) BarAction(ToolIcons.Save, "Save", { workspace.save(listOf(call)) })
            if (workspace.mocking != null) BarAction(ToolIcons.Mock, "Mock", { workspace.mock(call) })
        }
    }
}

@Composable
private fun CallList(
    calls: List<NetworkCall>,
    filter: CallFilter,
    onFilter: (CallFilter) -> Unit,
    recording: RecordingActions,
    workspace: Workspace,
    listState: LazyListState,
    openId: Long?,
    tabs: @Composable () -> Unit,
    onOpen: (NetworkCall) -> Unit,
) {
    // Null while nobody selects.
    var selected by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    val found = findCalls(calls, filter)
    Column(Modifier.fillMaxSize()) {
        val chosen = selected
        if (chosen == null) {
            ListBar(calls, found, recording, workspace, onSelect = { selected = emptyList() })
            tabs()
            PlayBackNote(workspace)
        } else {
            ToolBackHandler { selected = null }
            SelectionBar(chosen.size, onDone = { selected = null })
        }
        if (calls.isEmpty()) {
            EmptyNote("No calls yet. They show up here as the app makes them.")
            return
        }
        Filters(calls, filter, onFilter, found.size)
        if (chosen != null) AllShown(found, chosen) { selected = it }
        HorizontalDivider(color = InspectraTheme.colors.line)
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
                    onHold = { if (chosen == null) selected = listOf(id) },
                    onClick = { if (chosen == null) onOpen(row.call) else selected = if (id in chosen) chosen - id else chosen + id },
                )
            }
        }
        if (chosen != null) SelectionActions(calls.filter { it.id in chosen }, workspace, onDone = { selected = null })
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
    if (recording.isPaused) Text("Paused", color = InspectraTheme.colors.of(Tone.Warning), style = InspectraTheme.label)
    val select = MenuAction(ToolIcons.Select, "Select calls", onSelect)
    if (calls.isNotEmpty()) {
        val title = if (found.size == calls.size) "Share ${if (calls.size == 1) "the call" else "all ${calls.size} calls"}" else "Share the ${found.size} of ${calls.size} shown"
        val share = MenuAction(ToolIcons.Share, title) { workspace.share(ShareForm(found.map { it.call }, "Recorded calls")) }
        MoreMenu(if (found.isEmpty()) listOf(select) else listOf(share, select), ToolIcons.Share, "Share calls")
    }
    MoreMenu(
        listOfNotNull(
            select.takeIf { calls.isNotEmpty() },
            MenuAction(ToolIcons.Save, "Save all calls shown") { workspace.save(found.map { it.call }) }.takeIf { found.isNotEmpty() && workspace.collections.all.value != null },
            if (recording.isPaused) MenuAction(ToolIcons.Play, "Record again", recording.onPause) else MenuAction(ToolIcons.Pause, "Pause recording", recording.onPause),
            MenuAction(ToolIcons.Trash, "Clear the calls", recording.onClear),
        ),
    )
}

@Composable
internal fun SelectionBar(
    count: Int,
    onDone: () -> Unit,
    action: @Composable () -> Unit = {},
) = Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(isAll)
        Text("All ${shown.size} shown", style = InspectraTheme.label)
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
        if (selected.size == 2) {
            BarAction(
                ToolIcons.Compare,
                "Compare",
                act {
                    workspace.compare(selected.first(), selected.last())
                    onDone()
                },
            )
        }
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
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(filter.query, { onFilter(filter.copy(query = it)) }, "URL, status, header or body")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FilterMenu("Method", remember(calls) { methodOptions(calls) }, filter.methods, { onFilter(filter.toggleMethod(it)) }, { onFilter(filter.copy(methods = emptySet())) })
            FilterMenu("Status", remember(calls) { statusOptions(calls) }, filter.statuses, { onFilter(filter.toggleStatus(it)) }, { onFilter(filter.copy(statuses = emptySet())) })
            val count = if (filter.isOn) "$found of ${counted(calls.size, "call")}" else counted(calls.size, "call")
            Text(count, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = InspectraTheme.colors.muted, style = InspectraTheme.small)
            if (filter.isOn) TextAction("Clear all", { onFilter(CallFilter()) })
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
    val failed = calls.count { it.outcome is Outcome.Failed }
    return if (failed == 0) answered else answered + FilterOption(CallFilter.FAILED, "No answer", failed)
}

@Composable
internal fun CallRow(
    found: Found,
    query: String,
    showHost: Boolean,
    isOpen: Boolean,
    inset: Dp = 16.dp,
    isTicked: Boolean? = null,
    time: String = clockTime(found.call.startedAt),
    tag: String? = null,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val call = found.call
    val color = colors.of(call.tone)
    // Room for seven letters, also when the text of the phone is large.
    val column = with(LocalDensity.current) { 58.sp.toDp() }
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (isOpen) colors.surface else Color.Transparent)
            .combinedClickable(
                role = if (isTicked == null) Role.Button else Role.Checkbox,
                onLongClickLabel = "Select",
                onLongClick = onHold,
                onClick = onClick,
            ).semantics { if (isTicked != null) toggleableState = ToggleableState(isTicked) }
            .padding(start = inset, end = inset, top = 10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            isTicked?.let { Tick(it) }
            Text(call.code, Modifier.width(column), color, maxLines = 1, style = InspectraTheme.code.copy(fontWeight = FontWeight.Bold))
            Text(call.method, Modifier.width(column), colors.muted, maxLines = 1, style = InspectraTheme.code)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pathText(call.address), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    call.duration?.let { Text(durationText(it), color = colors.muted, style = InspectraTheme.small) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (call.isMocked) Tag(if (call.playedFrom == null) "mock" else "played", Tone.Active)
                    tag?.let { Tag(it, Tone.Info) }
                    Text(if (showHost) "$time, ${call.address.host}" else time, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.small)
                }
            }
        }
        if (found.place != null) {
            Text(
                marked("In the ${found.place}: ${found.around}", query, colors.found),
                Modifier.padding(top = 2.dp),
                colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = InspectraTheme.code,
            )
        }
        // How long it took against the others, at a glance.
        val share = call.duration?.let { (it / SLOW).toFloat().coerceIn(.015f, 1f) } ?: 1f
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(colors.line)) {
            Box(Modifier.fillMaxWidth(share).height(3.dp).background(color))
        }
    }
}

/** The bar of a call is full from here on. */
private val SLOW = 2_400.milliseconds

/** The last part in bold: it tells one call of an API from the next. */
private fun pathText(address: Address) = buildAnnotatedString {
    val end = address.path.trimEnd('/').substringAfterLast('/')
    val start = address.path.length - address.path.substringAfterLast(end, "").length - end.length
    append(address.path.take(start))
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(address.path.drop(start)) }
    if (address.query.isNotEmpty()) append("?${address.query}")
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
