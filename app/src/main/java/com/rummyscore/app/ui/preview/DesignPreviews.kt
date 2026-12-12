package com.rummyscore.app.ui.preview

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.rummyscore.app.AppUiState
import com.rummyscore.app.ui.feature.*
import com.rummyscore.app.ui.theme.RummyScoreTheme
import com.rummyscore.domain.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rummyscore.app.online.*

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

@Preview(name = "Online oval table · portrait", widthDp = 390, heightDp = 650, showBackground = true)
@Preview(name = "Online oval table · landscape", widthDp = 760, heightDp = 550, showBackground = true)
@Composable private fun OnlineOvalTablePreview() {
    val seats = listOf("You", "Asha", "Dev", "Mira", "Rohan", "Neha").mapIndexed { i, name ->
        OnlineSeat("$i", name, true, true, true, 13, false, null)
    }
    val cards = listOf("0:S:1", "0:H:13", "0:D:12", "0:C:11", "0:H:10")
    val room = OnlineRoom("DEMO23", 1, "playing", "0", "0", seats,
        OnlineGame(cards, "0:D:7", 7, "1:H:4", 21, "0", "draw", null))
    RummyScoreTheme(true) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RummyTableBoard(room, true) {}
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cards.forEach { RealPlayingCard(it, Modifier.size(62.dp, 90.dp)) }
                }
            }
        }
    }
}
