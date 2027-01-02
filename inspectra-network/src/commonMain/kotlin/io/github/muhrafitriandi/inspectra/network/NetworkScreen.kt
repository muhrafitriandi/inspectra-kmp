package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler

/** The list of calls, the one that is open, or the [form] for a mock of it. */
@Composable
internal fun NetworkScreen(
    calls: List<NetworkCall>,
    mocking: MockingTool?,
    form: MockForm?,
    onForm: (MockForm?) -> Unit,
) {
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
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
    } else if (open != null) {
        ToolBackHandler { openId = null }
        CallDetails(open, onMock = mocking?.let { { onForm(open.toMockForm(it.newId())) } })
    } else {
        CallList(calls, query, { query = it }, listState, onOpen = { openId = it.id })
    }
}

@Composable
private fun CallList(
    calls: List<NetworkCall>,
    query: String,
    onQuery: (String) -> Unit,
    listState: LazyListState,
    onOpen: (NetworkCall) -> Unit,
) {
    if (calls.isEmpty()) {
        Text("No calls yet. They show up here as the app makes them.", Modifier.padding(16.dp))
        return
    }
    val found = remember(calls, query) { calls.filter { it.matches(query) } }
    // New calls come in at the top: stay there, but don't move someone who is reading further down.
    LaunchedEffect(found.firstOrNull()?.id) { if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            query,
            onQuery,
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            label = { Text("Search by URL, method or status") },
            singleLine = true,
        )
        if (found.isEmpty()) Text("No call matches \"$query\".", Modifier.padding(16.dp))
        LazyColumn(Modifier.fillMaxSize(), listState) {
            items(found, key = { it.id }) { call ->
                CallRow(call, onClick = { onOpen(call) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun CallRow(call: NetworkCall, onClick: () -> Unit) {
    val address = call.url.substringAfter("://")
    val path = address.indexOfFirst { it in "/?#" }.let { if (it < 0) "/" else address.substring(it) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(call.summary(), color = call.color(), style = MaterialTheme.typography.labelLarge)
        Text(path, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        Text(
            "${clockTime(call.startedAt)} · ${address.takeWhile { it !in "/?#" }}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Such as "GET · 200 · Mocked · 120 ms · 1.2 KB". */
internal fun NetworkCall.summary(): String {
    val ending = when (outcome) {
        Outcome.InProgress -> "In progress"
        Outcome.Done -> null
        Outcome.Stopped -> "Stopped by the app"
        is Outcome.Failed -> "Failed"
    }
    val size = responseBody?.size?.takeIf { it > 0 }?.let(::sizeText)
    return listOfNotNull(method, status, "Mocked".takeIf { isMocked }, ending, duration?.let(::durationText), size).joinToString(" · ")
}

@Composable
internal fun NetworkCall.color(): Color = when {
    outcome is Outcome.Failed || (status ?: 0) >= 400 -> MaterialTheme.colorScheme.error
    outcome == Outcome.Done -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
