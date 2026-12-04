package com.rummyscore.app.ui.preview

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.rummyscore.app.AppUiState
import com.rummyscore.app.ui.feature.*
import com.rummyscore.app.ui.theme.RummyScoreTheme
import com.rummyscore.domain.*

// Preview-only fixtures: never inserted into the user's database.
private val players = listOf("Asha", "Dev", "Mira", "Rohan", "Neha", "Arjun").mapIndexed { i, name -> Player("$i", name, i) }
private val game = Game("preview", "Sunday evening", GameFormat.POOL_101, players,
    rounds = listOf(Round(1, players.associate { it.id to if (it.id == "0") 0 else 25 }, "0")))

@Preview(name = "Home · dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun DarkHomePreview() {
    RummyScoreTheme(true) { Surface { HomeScreen(AppUiState(listOf(GameSummary(game.id, game.name, game.format, game.createdAt, game.completed, game.players.size, game.rounds.size)), loading = false), {}, {}, {}) } }
}
@Preview(name = "Create game · light", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun LightCreatePreview() {
    RummyScoreTheme(false) { Surface { CreateGameScreen(false) { _, _, _, _, _ -> } } }
}
@Preview(name = "Six-player score table", widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun ScoreTablePreview() {
    RummyScoreTheme(true) { Surface { GameScreen(game, false, {}, {}) } }
}
