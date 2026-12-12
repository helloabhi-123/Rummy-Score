package com.rummyscore.app.online

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun SuggestGroupsDialog(hand: List<String>, discard: String?, wildRank: Int,
    onDismiss: () -> Unit, onApply: (Map<String, Int>) -> Unit) {
    var suggestion by remember(hand, discard, wildRank) { mutableStateOf<GroupSuggestion?>(null) }
    val cards = hand.filter { it != discard }
    LaunchedEffect(cards, wildRank) {
        suggestion = withContext(Dispatchers.Default) { suggestGroups(cards, wildRank) }
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Suggested groups") },
        text = {
            Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val result = suggestion
                if (result == null) {
                    CircularProgressIndicator()
                    Text("Finding groups…")
                } else {
                    Text(if (result.complete) "Valid 13-card arrangement" else "Suggested penalty: ${result.penalty} points")
                    result.groups.forEachIndexed { index, group ->
                        Text("Group ${index + 1} · ${groupKind(group, wildRank).label}\n" + group.joinToString(" ") { cardLabel(it) })
                    }
                    if (result.ungrouped.isNotEmpty()) Text("Ungrouped\n" + result.ungrouped.joinToString(" ") { cardLabel(it) })
                    if (discard != null) Text("Selected discard · ${cardLabel(discard)}")
                }
            }
        },
        confirmButton = { TextButton({
            suggestion?.let { result -> onApply(result.groups.flatMapIndexed { i, group -> group.map { it to i + 1 } }.toMap()) }
        }, enabled = suggestion != null) { Text("Use suggestion") } },
        dismissButton = { TextButton(onDismiss) { Text("Keep my groups") } })
}
