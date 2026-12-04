package com.rummyscore.app.ui.feature

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rummyscore.app.ui.components.*
import com.rummyscore.domain.*

@Composable fun CreateGameScreen(busy: Boolean, defaults: GamePreferences = GamePreferences(), onCreate: (String, GameFormat, List<String>, Int, Int?) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    var name by rememberSaveable { mutableStateOf("") }
    var formatName by rememberSaveable { mutableStateOf(defaults.format.name) }
    val format = GameFormat.valueOf(formatName)
    var names by rememberSaveable { mutableStateOf(List(defaults.playerCount) { "" }) }
    var cap by rememberSaveable { mutableStateOf("80") }
    var poolLimit by rememberSaveable { mutableStateOf("") }
    val customLimit = poolLimit.toIntOrNull()?.takeIf { it in 1..10_000 }
    val clean = names.map { it.trim() }
    val duplicate = clean.filter { it.isNotBlank() }.groupBy { it.lowercase(java.util.Locale.ROOT) }.any { it.value.size > 1 }
    val valid = name.isNotBlank() && clean.all { it.isNotBlank() } && !duplicate && (cap.toIntOrNull() ?: 0) in 1..1000 &&
        (format != GameFormat.CUSTOM || poolLimit.isBlank() || customLimit != null)
    ScreenColumn {
        PageTitle("Set the table.", "A few details, then you’re ready to play.")
        Panel(Modifier.fillMaxWidth()) {
            Eyebrow("01 / Game details")
            OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Game name") }, placeholder = { Text("Sunday evening rummy") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }))
            Text("Choose your format", style = MaterialTheme.typography.titleMedium)
            GameFormat.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { pair.forEach { item ->
                    FilterChip(selected = format == item, onClick = { formatName = item.name }, label = { Text(item.label) }, modifier = Modifier.weight(1f))
                } }
            }
            Muted(if (format.poolLimit != null) "Elimination at ${format.poolLimit} points or above. Round winner: 0 points." else "Lowest cumulative points ranks first. Round winner: 0 points.")
            OutlinedTextField(cap, { cap = it.take(4) }, Modifier.fillMaxWidth(), label = { Text("Maximum points per player / round") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = (cap.toIntOrNull() ?: 0) !in 1..1000)
            if (format == GameFormat.CUSTOM) {
                OutlinedTextField(poolLimit, { poolLimit = it.take(5) }, Modifier.fillMaxWidth(),
                    label = { Text("Pool limit (optional)") }, supportingText = { Text("Leave blank for no elimination.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                    isError = poolLimit.isNotBlank() && customLimit == null)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) { Eyebrow("02 / Your players"); Spacer(Modifier.weight(1f)); StatusPill("${names.size} / 6") }
            names.forEachIndexed { index, value ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerAvatar(Player("$index", value.ifBlank { "P${index + 1}" }, index))
                    OutlinedTextField(value, { updated -> names = names.toMutableList().also { it[index] = updated.take(30) } }, Modifier.weight(1f), label = { Text("Player ${index + 1}") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }))
                    if (names.size > 2) IconButton({ names = names.filterIndexed { i, _ -> i != index } }) { Icon(Icons.Outlined.Close, "Remove player ${index + 1}") }
                }
            }
            if (duplicate) Text("Use a different name for each player.", color = MaterialTheme.colorScheme.error)
            if (names.size < 6) OutlinedButton({ names = names + "" }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Icons.Outlined.PersonAdd, null); Spacer(Modifier.width(8.dp)); Text("Add player") }
        }
        PrimaryButton(if (busy) "Creating game…" else "Start game", Icons.Outlined.ArrowForward, valid && !busy) { onCreate(name, format, clean, cap.toInt(), customLimit.takeIf { format == GameFormat.CUSTOM }) }
        Muted("Rules are saved with this game. Your scores stay available when the app closes.")
    }
}
