package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.FilterMenu
import io.github.muhrafitriandi.inspectra.core.ui.FilterOption
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.MoreMenu
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.SearchField
import io.github.muhrafitriandi.inspectra.core.ui.Tag
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/** What the list can do besides showing calls. */
internal class RecordingActions(
    val isPaused: Boolean,
    val onPause: () -> Unit,
    val onClear: () -> Unit,
)

/** The list of calls and the one that is open: side by side when there is room. Or the [form] for a mock of a call. */
@Composable
internal fun NetworkScreen(
    calls: List<NetworkCall>,
    recording: RecordingActions,
    mocking: MockingTool?,
    form: MockForm?,
    onForm: (MockForm?) -> Unit,
) {
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var filter by rememberSaveable(stateSaver = CallFilter.Saver) { mutableStateOf(CallFilter()) }
    val listState = rememberLazyListState()
    // Gone when the call is cleared, or makes room for newer ones.
    val open = calls.firstOrNull { it.id == openId }
    if (form != null && mocking != null) {
        ToolBackHandler { onForm(null) }
        MockEditor(
            form,
            onSave = {
                mocking.save(it)
                onForm(null)
            },
            onDelete = { onForm(null) },
        )
        return
    }
    if (open != null) ToolBackHandler { openId = null }
    val onMock = mocking?.let { { call: NetworkCall -> onForm(call.toMockForm(it.newId())) } }
    val list = @Composable { CallList(calls, filter, { filter = it }, recording, listState, openId, onOpen = { openId = it.id }) }
    if (LocalToolHost.current.isWide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(320.dp).fillMaxHeight()) { list() }
            VerticalDivider(color = InspectraTheme.colors.line)
            Box(Modifier.weight(1f).fillMaxHeight()) { if (open != null) CallDetails(open, onMock) else EmptyNote("Pick a call to see it here.") }
        }
    } else if (open != null) {
        CallDetails(open, onMock)
    } else {
        list()
    }
}

@Composable
private fun CallList(
    calls: List<NetworkCall>,
    filter: CallFilter,
    onFilter: (CallFilter) -> Unit,
    recording: RecordingActions,
    listState: LazyListState,
    openId: Long?,
    onOpen: (NetworkCall) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Network", isFirst = true) {
            if (recording.isPaused) Text("Paused", color = InspectraTheme.colors.of(Tone.Warning), style = InspectraTheme.label)
            MoreMenu(
                listOf(
                    if (recording.isPaused) MenuAction(ToolIcons.Play, "Record again", recording.onPause) else MenuAction(ToolIcons.Pause, "Pause recording", recording.onPause),
                    MenuAction(ToolIcons.Trash, "Clear the calls", recording.onClear),
                ),
            )
        }
        if (calls.isEmpty()) {
            EmptyNote("No calls yet. They show up here as the app makes them.")
            return
        }
        val found = findCalls(calls, filter)
        Filters(calls, filter, onFilter, found.size)
        HorizontalDivider(color = InspectraTheme.colors.line)
        if (found.isEmpty()) EmptyNote("No call matches.") { ToolButton("Clear search and filters", { onFilter(CallFilter()) }) }
        // New calls come in at the top: stay there, but don't move someone who is reading further down.
        LaunchedEffect(found.firstOrNull()?.call?.id) { if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0) }
        // With one server, its name on every row would say nothing.
        val showHost = remember(calls) { calls.distinctBy { it.address.host }.size > 1 }
        LazyColumn(Modifier.fillMaxSize(), listState) {
            items(found, key = { it.call.id }) { CallRow(it, filter.query.trim(), showHost, isOpen = it.call.id == openId, onClick = { onOpen(it.call) }) }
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
private fun CallRow(
    found: Found,
    query: String,
    showHost: Boolean,
    isOpen: Boolean,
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
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(call.code, Modifier.width(column), color, maxLines = 1, style = InspectraTheme.code.copy(fontWeight = FontWeight.Bold))
            Text(call.method, Modifier.width(column), colors.muted, maxLines = 1, style = InspectraTheme.code)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pathText(call.address), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    call.duration?.let { Text(durationText(it), color = colors.muted, style = InspectraTheme.small) }
                }
                val time = clockTime(call.startedAt)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (call.isMocked) Tag("mock", Tone.Active)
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
