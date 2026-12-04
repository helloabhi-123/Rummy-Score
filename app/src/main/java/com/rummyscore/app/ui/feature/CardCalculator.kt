package com.rummyscore.app.ui.feature

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun CardCalculator(maxScore: Int, onDismiss: () -> Unit, onApply: (Int) -> Unit) {
    var cards by rememberSaveable { mutableStateOf("") }
    val tokens = cards.trim().split(Regex("[,\\s]+")).filter { it.isNotEmpty() }
    val values = tokens.map { card ->
        when (card.uppercase(java.util.Locale.ROOT)) {
            "A", "K", "Q", "J", "10" -> 10
            "JOKER" -> 0
            else -> card.toIntOrNull()?.takeIf { it in 2..9 }
        }
    }
    val total = values.filterNotNull().sum()
    val valid = tokens.isNotEmpty() && values.none { it == null } && total <= maxScore
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Card points") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Separate cards with spaces or commas. A, K, Q and J score 10, number cards score face value, and Joker scores 0.")
                OutlinedTextField(cards, { cards = it.take(150) }, label = { Text("Cards") },
                    placeholder = { Text("A 7 Joker") }, singleLine = true,
                    isError = values.any { it == null })
                Text(if (values.any { it == null }) "Check the card names."
                    else if (total > maxScore) "$total points exceeds the $maxScore point cap."
                    else "$total points")
            }
        },
        confirmButton = { TextButton({ onApply(total) }, enabled = valid) { Text("Use points") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}
