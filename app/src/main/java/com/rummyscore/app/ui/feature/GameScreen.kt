package com.rummyscore.app.ui.feature

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rummyscore.app.ui.components.*
import com.rummyscore.domain.*

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable fun GameScreen(game: Game, busy: Boolean, onRound: () -> Unit, onComplete: (Boolean) -> Unit, onRemovePlayer: (String) -> Unit = {}, onEditRound: (Int) -> Unit = {}, onDeleteRound: (Game, Int) -> Unit = { _, _ -> }, onDashboard: () -> Unit = {}, onPlayAgain: (() -> Unit)? = null, onReenterPlayer: (String, Int) -> Unit = { _, _ -> }, export: @Composable () -> Unit = {}) {
    val standings = remember(game) { ScoringEngine.standings(game) }
    val context = LocalContext.current
    var cards by rememberSaveable(game.id) { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var removingId by rememberSaveable(game.id) { mutableStateOf<String?>(null) }
    var deleting by remember(game) { mutableStateOf<Int?>(null) }
    var reentering by remember(game) { mutableStateOf<Player?>(null) }
    var reentryHistoryId by rememberSaveable(game.id) { mutableStateOf<String?>(null) }
    val reentryTotal = remember(game) { ScoringEngine.reentryStartingTotal(game) }
    val canRemove = !game.completed && game.rounds.isEmpty() && game.players.size > 2
    val leaders = remember(game) { ScoringEngine.leaders(game) }
    val resultPreferences=remember(context) { context.getSharedPreferences("completed_results_v1",android.content.Context.MODE_PRIVATE) }
    val completionStamp=remember(game) { game.copy(completed=true).hashCode().toString() }
    var resultSeen by rememberSaveable(game.id) { mutableStateOf(false) }
    var showResult by rememberSaveable(game.id) { mutableStateOf(false) }
    val pointTableRequest=remember(game.id) { BringIntoViewRequester() }
    LaunchedEffect(showResult) {
        if(showResult) {
            cards=false
            withFrameNanos { }
            pointTableRequest.bringIntoView()
        }
    }
    var checkedLegacyCompletion by rememberSaveable(game.id) { mutableStateOf(false) }
    LaunchedEffect(game.completed) {
        if(game.completed && !resultSeen) {
            resultSeen=true
            if(resultPreferences.getString(game.id,null)!=completionStamp) {
                showResult=true
                resultPreferences.edit().putString(game.id,completionStamp).apply()
            }
        }
        if(!game.completed) { resultSeen=false;showResult=false }
    }
    LaunchedEffect(game.id, busy) {
        if(!busy && !checkedLegacyCompletion) {
            checkedLegacyCompletion=true
            if(!game.completed && ScoringEngine.automaticallyComplete(game)) onComplete(true)
        }
    }
    val eligible = standings.count { it.eliminatedRound == null }
    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { Eyebrow(game.format.label); Text(game.name, style = MaterialTheme.typography.headlineLarge) }
            export()
            IconButton({
                val text = buildString {
                    appendLine("RummyScore · ${game.name}")
                    appendLine("${game.format.label} · ${game.rounds.size} rounds")
                    standings.forEach { appendLine("${it.player.name}: ${it.total} points${if (it.eliminatedRound != null) " (eliminated)" else ""}") }
                    append("${if (game.completed) "Completed game" else "Game in progress"} · Play Smart. Track Every Point.")
                }
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "Share RummyScore summary"))
            }) { Icon(Icons.Outlined.Share, "Share game summary") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill(if (game.completed) "Completed" else "In progress")
            StatusPill("${game.players.size} players")
            StatusPill("$eligible active")
            StatusPill("${game.rounds.size} rounds")
        }
        if (game.rounds.isNotEmpty()) {
            val lowest = leaders.firstOrNull()
            val tied = leaders.size > 1
            if(lowest!=null) {
            Panel(Modifier.fillMaxWidth()) {
                Eyebrow(if (game.completed) "🏆 Game completed" else "Current leader")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlayerAvatar(lowest.player, 52)
                    Column(Modifier.weight(1f)) { Text(if (tied) leaders.joinToString { it.player.name } else lowest.player.name, style = MaterialTheme.typography.titleLarge); Muted(if (game.completed) "Lowest score · Game completed" else "Leading · Rank 1 · ${game.rounds.size} rounds") }
                    Text(lowest.total.toString(), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            }
        }
        if (game.completed) Panel(Modifier.fillMaxWidth()) {
            Eyebrow(if (leaders.size == 1) "Winner" else "Joint winners")
            Text(leaders.joinToString { it.player.name }, style = MaterialTheme.typography.titleLarge)
            TextButton({showResult=true}) { Text("View Results") }
            standings.forEach { standing ->
                val rank = standings.indexOfFirst { it.total == standing.total && it.eliminatedRound == standing.eliminatedRound } + 1
                Text("$rank. ${standing.player.name} · ${standing.total} points")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Point table", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconToggleButton(cards, { cards = it }) { Icon(if (cards) Icons.Outlined.TableChart else Icons.Outlined.ViewAgenda, if (cards) "Switch to table" else "Switch to player cards") }
        }
        if (game.rounds.isEmpty()) EmptyState("The table is ready", "Add the first round after everyone has played. Select its winner and enter the remaining scores.")
        if (!game.completed && game.rounds.isEmpty()) Muted("Someone isn’t playing? Remove their name before the first round. Keep at least two players.")
        if (cards) standings.forEach { standing ->
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerAvatar(standing.player)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(standing.player.name, style = MaterialTheme.typography.titleMedium)
                        Muted(standing.eliminatedRound?.let { "Eliminated in round $it" } ?: "Active player")
                        game.reentries.lastOrNull { it.playerId == standing.player.id }?.let { entry ->
                            ReentryBadge(standing.player.name, entry) { reentryHistoryId = standing.player.id }
                        }
                    }
                    Text(standing.total.toString(), style = MaterialTheme.typography.headlineMedium)
                    if (canRemove) IconButton({ removingId = standing.player.id }, enabled = !busy) {
                        Icon(Icons.Outlined.PersonRemove, "Remove ${standing.player.name}", tint = MaterialTheme.colorScheme.error)
                    }
                }
                if (game.rounds.isNotEmpty()) Text(game.rounds.joinToString("   ·   ") { "R${it.number}: ${it.scores[standing.player.id]?.toString() ?: "—"}" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else Box(Modifier.bringIntoViewRequester(pointTableRequest)) {
            RummyScoreTable(game, standings, canRemove, busy, onReentryHistory = { reentryHistoryId = it }) { removingId = it }
        }
        val eliminated = standings.filter { it.eliminatedRound != null }
        val poolLimit = game.poolLimit
        if (poolLimit != null && eliminated.isNotEmpty() && (!game.completed || eligible == 1)) {
            Panel(Modifier.fillMaxWidth()) {
                Text("Re-entry", style = MaterialTheme.typography.titleMedium)
                if (reentryTotal == null) {
                    Muted("Re-entry is unavailable because the starting score would reach the $poolLimit-point limit.")
                } else {
                    eliminated.forEach { standing ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(standing.player.name)
                                Muted("Returns at $reentryTotal points")
                            }
                            OutlinedButton({ reentering = standing.player }, enabled = !busy) { Text("Re-entry") }
                        }
                    }
                }
            }
        }
        if (!game.completed && game.rounds.isNotEmpty()) {
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedButton({ expanded = true }, enabled = !busy) { Text("Manage saved rounds") }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    game.rounds.asReversed().forEach { round ->
                        DropdownMenuItem(
                            text = { Text("Edit round ${round.number}") },
                            onClick = { expanded = false; onEditRound(round.number) }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete round ${round.number}") },
                            onClick = { expanded = false; deleting = round.number }
                        )
                    }
                }
            }
        }
        if (!game.completed && eligible >= 2) PrimaryButton("Add round ${game.rounds.size + 1}", enabled = !busy, onClick = onRound)
        if (!game.completed && eligible < 2) Muted("Only one player remains eligible. Review the scores and confirm completion.")
        OutlinedButton({ confirm = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !busy && (game.completed || game.rounds.isNotEmpty())) {
            Icon(if (game.completed) Icons.Outlined.Refresh else Icons.Outlined.CheckCircle, null); Spacer(Modifier.width(8.dp)); Text(if (game.completed) "Reopen game" else "Finish game")
        }
        Muted("Round winner = 0 · Maximum ${game.maxScore} points per round${game.poolLimit?.let { " · Pool limit $it" } ?: ""}")
    }
    game.players.firstOrNull { it.id == reentryHistoryId }?.let { player ->
        val history = remember(game.reentries, player.id) {
            game.reentries.filter { it.playerId == player.id }.asReversed()
        }
        AlertDialog(
            onDismissRequest = { reentryHistoryId = null },
            title = { Text("${player.name} · Re-entry history") },
            text = {
                LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(history) { entry ->
                        Column {
                            Text("Returned after round ${entry.afterRound}", style = MaterialTheme.typography.titleSmall)
                            Muted("Starting score: ${entry.startingTotal} points")
                        }
                    }
                }
            },
            confirmButton = { TextButton({ reentryHistoryId = null }) { Text("Done") } }
        )
    }
    if(game.completed && showResult) GameResultsDialog(
        if(leaders.size==1)"Congratulations! ${leaders.single().player.name} Wins!" else "Tied result",
        if(leaders.size>1)"Tied lowest eligible score" else "Lowest eligible score",
        standings.map { standing -> ResultPlayer(standing.player.name,standing.total,
            standing.eliminatedRound?.let { "Eliminated · Round $it" }
                ?: if(standing in leaders) if(leaders.size==1)"Winner" else "Joint winner" else "Finished",
            rank=standings.indexOfFirst { it.total==standing.total && it.eliminatedRound==standing.eliminatedRound }+1) },
        {showResult=false},onDashboard,onPlayAgain,winningPoints=leaders.firstOrNull()?.total,rounds=game.rounds.size,onPointTable={showResult=false},
        detailText=remember(game) {
            buildString {
                appendLine("${game.format.label} · Maximum ${game.maxScore} points per round")
                game.rounds.forEach { round ->
                    appendLine("R${round.number}: "+game.players.joinToString(" · ") { player ->
                        "${player.name} ${round.scores[player.id]?.toString() ?: "—"}"
                    })
                }
            }
        })
    game.players.firstOrNull { it.id == removingId }?.let { player ->
        ConfirmationDialog("Remove ${player.name}?", "Remove this player from ${game.name}?", "Remove player", { removingId = null }) {
            removingId = null
            if (canRemove && !busy) onRemovePlayer(player.id)
        }
    }
    deleting?.let { number ->
        ConfirmationDialog("Delete round $number?", "Later rounds will be renumbered. If this changes who could play a later round, the deletion will be blocked.", "Delete round", { deleting = null }) {
            deleting = null
            if (!busy) onDeleteRound(game, number)
        }
    }
    val returning = reentering
    if (returning != null && reentryTotal != null) {
        val nextRound = game.rounds.size + 1
        ConfirmationDialog(
            "Re-enter ${returning.name}?",
            "${returning.name} will start round $nextRound with $reentryTotal points, one above the highest active score.",
            "Confirm re-entry",
            { reentering = null }
        ) {
            reentering = null
            if (!busy) onReenterPlayer(returning.id, reentryTotal)
        }
    }
    if (confirm) ConfirmationDialog(if (game.completed) "Reopen this game?" else "Finish this game?", if (game.completed) if (eligible >= 2) "You can correct saved rounds or enter additional rounds." else "You can correct saved rounds. New rounds require at least two eligible players." else if (leaders.size == 1) "Confirm ${leaders.single().player.name} as the winner and save the final standings." else "Confirm the tie between ${leaders.joinToString { it.player.name }} and save the final standings.", if (game.completed) "Reopen" else "Finish game", { confirm = false }) {
        confirm = false
        if(game.completed) resultPreferences.edit().remove(game.id).apply()
        onComplete(!game.completed)
    }
}
