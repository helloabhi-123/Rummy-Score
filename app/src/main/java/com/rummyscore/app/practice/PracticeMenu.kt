package com.rummyscore.app.practice

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rummyscore.app.R
import com.rummyscore.app.online.PremiumRoom
import com.rummyscore.app.online.RealPlayingCard
import com.rummyscore.app.online.TableColors

@Composable
internal fun PracticeMenu(
    state: PracticeState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
    onRefill: () -> Unit,
    onReview: () -> Unit,
    onRetry: () -> Unit,
) {
    val game = state.game
    val completed = game?.takeIf { it.winner != null }
    val inProgress = game != null && completed == null
    val refill = !inProgress && state.balance == 0
    val primaryAction = when {
        inProgress -> "Resume saved hand" to onResume
        refill -> "Free refill · 1,000 demo coins" to onRefill
        else -> "Start practice hand" to onStart
    }
    MaterialTheme(colorScheme = darkColorScheme(
        primary = TableColors.Gold,
        onPrimary = TableColors.Navy,
        onSurface = TableColors.White,
        outline = TableColors.Gold.copy(alpha = .65f),
    )) {
        BoxWithConstraints(Modifier.fillMaxSize().background(TableColors.Navy)) {
            val wide = maxWidth >= 680.dp
            PremiumRoom(Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(Color(0xC90F192B), Color(0xF30B1B25))
            )))
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 1100.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 28.dp else 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to home", tint = TableColors.BrightGold)
                    }
                    Column {
                        Text("Play against computer", color = TableColors.White,
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Offline · Easy · 13-card Points", style = MaterialTheme.typography.labelLarge, color = TableColors.Muted)
                    }
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { error ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                            TextButton(onRetry) { Text("Retry") }
                        }
                    }
                }
                val overview: @Composable () -> Unit = {
                    PracticePanel {
                        Text("Demo coins", style = MaterialTheme.typography.labelLarge, color = TableColors.Muted)
                        Text(state.balance.toString(), style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold, color = TableColors.BrightGold)
                        if (completed == null) {
                            Text(
                                if (inProgress) "Your hand is saved and ready to resume."
                                else "Draw, arrange groups, and discard. Each penalty point is worth one demo coin.",
                                color = TableColors.Muted,
                            )
                        }
                        Button(primaryAction.second, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                            Text(primaryAction.first)
                        }
                        if (completed != null) {
                            OutlinedButton(onReview, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                                Text("View completed table")
                            }
                        }
                    }
                }
                if (completed != null && wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.weight(1f)) { overview() }
                        Box(Modifier.weight(1.75f)) { PracticeRoundResult(completed, state.change) }
                    }
                } else {
                    overview()
                    completed?.let { PracticeRoundResult(it, state.change) }
                }
            }
        }
    }
}

@Composable
private fun PracticePanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = TableColors.Panel,
        contentColor = TableColors.White,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PracticeRoundResult(game: PracticeGame, change: Int) {
    val won = game.winner == "you"
    val title = when (game.winner) {
        "you" -> "You win"
        "computer" -> "Computer wins"
        else -> "Hand complete"
    }
    PracticePanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (won) {
                Image(painterResource(R.drawable.winner_trophy_header), null, Modifier.size(72.dp, 54.dp),
                    contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${game.reason} · ${game.penalty} penalty points",
                    style = MaterialTheme.typography.bodyMedium, color = TableColors.Muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (change > 0) "+$change" else change.toString(),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = if (change < 0) Color(0xFFFFB4AC) else TableColors.BrightGold)
                Text("Demo coins", style = MaterialTheme.typography.labelMedium, color = TableColors.Muted)
            }
        }
        if (game.computer.isNotEmpty()) {
            HorizontalDivider(color = TableColors.Muted.copy(alpha = .22f))
            Text("Computer's final hand", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                game.computer.forEach { card -> RealPlayingCard(card, Modifier.size(35.dp, 49.dp)) }
            }
        }
    }
}
