package com.rummyscore.app.ui.feature

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import com.rummyscore.app.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.rummyscore.app.AppUiState
import com.rummyscore.app.ui.components.*
import com.rummyscore.app.ui.theme.Gold

@Composable fun ScreenColumn(spacing: Dp = 22.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 900.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun HomeScreen(state: AppUiState, onCreate: () -> Unit, onGame: (String) -> Unit, onHistory: () -> Unit, onOnline: () -> Unit = {}, onPractice: () -> Unit = {}) {
    ScreenColumn {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Eyebrow("Your table. Your rules.")
            Text("Every point\ntells a story.", style = MaterialTheme.typography.displaySmall)
            Muted("Play solo offline with 1,000 free starting demo coins, or join friends in a private room.")
        }
        Button(onPractice, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Play against computer") }
        OutlinedButton(onOnline, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text("Play cards online · Private room")
        }
        Surface(shape = RoundedCornerShape(28.dp), color = Color(0xFF173D2C)) {
            Column(Modifier.background(Brush.linearGradient(listOf(Color(0xFF28543C), Color(0xFF112B21)))).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Image(painterResource(R.drawable.rummyscore_king), "RummyScore king emblem",
                    Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit)
                Text("A fresh game awaits.", color = Color.White, fontFamily = FontFamily.Serif, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Gather 2–6 players. Pick your format.\nWe’ll take care of the scoreboard.", color = Color(0xFFC7D9CC), lineHeight = 23.sp)
                Button(onCreate, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF241D0D))) {
                    Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("Create new game", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.weight(1f)) { Eyebrow("Games played"); Text(state.games.count { it.completed }.toString().padStart(2, '0'), style = MaterialTheme.typography.headlineLarge) }
            Panel(Modifier.weight(1f)) { Eyebrow("Rounds logged"); Text(state.games.sumOf { it.roundCount }.toString().padStart(2, '0'), style = MaterialTheme.typography.headlineLarge) }
        }
        state.games.firstOrNull { !it.completed }?.let { game ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Eyebrow("Back to the table"); GameHistoryCard(game, { onGame(game.id) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent games", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onHistory) { Text("View all"); Icon(Icons.Outlined.ChevronRight, null) }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (state.games.isEmpty()) EmptyState("Your first game starts here", "Create a game and your score history will appear here. Everything stays on your device.")
        else state.games.take(3).forEach { game -> GameHistoryCard(game, { onGame(game.id) }) }
        Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp)); Muted("Your scorekeeper works offline.")
        }
        Spacer(Modifier.height(8.dp))
    }
}
