package com.rummyscore.app.ui.feature

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rummyscore.app.ui.components.*
import com.rummyscore.domain.*

@Composable fun RoundEntryScreen(game: Game, busy: Boolean, editing: Round? = null, onSave: (Map<String, Int>, String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val number = editing?.number ?: game.rounds.size + 1
    val active = remember(game, number) {
        val earlier = game.rounds.filter { it.number < number }
        ScoringEngine.standings(game.copy(rounds = earlier)).filter { it.eliminatedRound == null }.map { it.player }
    }
    var winner by rememberSaveable(game.id, number) { mutableStateOf(editing?.winnerId.orEmpty()) }
    var values by rememberSaveable(game.id, number, active.map { it.id }.joinToString()) {
        mutableStateOf(active.map { editing?.scores?.get(it.id)?.toString().orEmpty() })
    }
    var calculatorIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmation by remember { mutableStateOf(false) }
    val parsed = active.mapIndexed { i, player -> player.id to if (player.id == winner) 0 else values.getOrNull(i)?.toIntOrNull() }.toMap()
    val valid = !game.completed && winner in parsed && parsed.values.all { it != null && it in 0..game.maxScore } && active.size >= 2
    ScreenColumn {
        Eyebrow(game.name)
        PageTitle(if (editing == null) "Round $number" else "Edit round $number", "Choose the winner, then enter each player’s points.")
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("Round winner")
            Muted("Select one player. The winner receives 0 points.")
            active.forEach { player ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerAvatar(player)
                    Text(player.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    RadioButton(winner == player.id, { winner = player.id }, enabled = !busy, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
                }
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("Player scores")
            active.forEachIndexed { i, player ->
                OutlinedTextField(if (player.id == winner) "0" else values.getOrElse(i) { "" }, { text -> values = values.toMutableList().also { it[i] = text.take(5) } },
                    Modifier.fillMaxWidth(), enabled = player.id != winner && !busy,
                    label = { Text(player.name) }, suffix = { Text("pts") },
                    supportingText = { Text(if (player.id == winner) "Round winner" else "0–${game.maxScore} points") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }), singleLine = true,
                    isError = player.id != winner && values.getOrElse(i) { "" }.isNotEmpty() && parsed[player.id]?.let { it !in 0..game.maxScore } != false)
                if (player.id != winner) TextButton({ calculatorIndex = i }, enabled = !busy) {
                    Text("Calculate ${player.name}’s points")
                }
            }
        }
        PrimaryButton("Review & save round", Icons.Outlined.Check, valid && !busy) { confirmation = true }
        Muted("A round is saved for all active players together. It stays available after you close the app.")
    }
    calculatorIndex?.let { index ->
        CardCalculator(game.maxScore, { calculatorIndex = null }) { points ->
            if (index in values.indices) values = values.toMutableList().also { it[index] = points.toString() }
            calculatorIndex = null
        }
    }
    if (confirmation) ConfirmationDialog(if (editing == null) "Save round $number?" else "Save changes to round $number?", active.joinToString("\n") { "${it.name}: ${parsed[it.id]} points${if (it.id == winner) " · Winner" else ""}" }, "Save round", { confirmation = false }) {
        confirmation = false
        if (valid && !busy) onSave(parsed.mapValues { requireNotNull(it.value) }, winner)
    }
}
