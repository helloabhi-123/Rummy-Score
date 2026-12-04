package com.rummyscore.app.ui.feature

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rummyscore.app.AppUiState
import com.rummyscore.app.ui.components.*
import com.rummyscore.domain.GameSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable fun HistoryScreen(state: AppUiState, onGame: (String) -> Unit, onDelete: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var dateFilter by rememberSaveable { mutableStateOf("Any date") }
    val now = java.time.LocalDate.now()
    val since = when (dateFilter) {
        "Last 7 days" -> now.minusDays(6)
        "Last 30 days" -> now.minusDays(29)
        else -> null
    }?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var visibleCount by rememberSaveable(search, filter, dateFilter) { mutableIntStateOf(50) }
    val games = remember(state.games, search, filter, since) {
        state.games.filter {
            it.name.contains(search, ignoreCase = true) &&
                (filter == "All" || it.completed == (filter == "Completed")) &&
                (since == null || it.createdAt >= since)
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            item(key = "title", contentType = "title") {
                PageTitle("Games worth keeping.", "Every table, every round, right where you left it.")
            }
            item(key = "search", contentType = "search") {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search your games") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true)
            }
            item(key = "filters", contentType = "filters") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "In progress", "Completed").forEach { label ->
                        FilterChip(filter == label, { filter = label }, label = { Text(label) })
                    }
                }
            }
            item(key = "date", contentType = "filters") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Any date", "Last 7 days", "Last 30 days").forEach { label ->
                        FilterChip(dateFilter == label, { dateFilter = label }, label = { Text(label) })
                    }
                }
            }
            if (state.loading) item(key = "loading", contentType = "feedback") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (games.isEmpty()) item(key = "empty", contentType = "feedback") {
                EmptyState("No games here yet", "Saved games matching your search will appear here.", Icons.Outlined.History)
            }
            items(games.take(visibleCount), key = { it.id }, contentType = { "game" }) { game ->
                GameHistoryCard(game, { onGame(game.id) }, if (state.busy) null else ({ deletingId = game.id }))
            }
            if (games.size > visibleCount) item(key = "more", contentType = "more") {
                OutlinedButton({ visibleCount += 50 }, Modifier.fillMaxWidth()) { Text("Show more games") }
            }
        }
    }
    state.games.firstOrNull { it.id == deletingId }?.let { game: GameSummary ->
        ConfirmationDialog("Delete ${game.name}?", "This removes the game and all its scores from this device. This cannot be undone.",
            "Delete game", { deletingId = null }) {
            deletingId = null
            onDelete(game.id)
        }
    }
}
