package com.rummyscore.app.ui.feature

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rummyscore.domain.Game
import com.rummyscore.domain.PoolReentry
import com.rummyscore.domain.Standing
import com.rummyscore.domain.ScoringEngine

private val Gold = Color(0xFFF4D384)
private val Cream = Color(0xFFFFF4E0)
private val Felt = Color(0xFF056477)
private val CellHeight = 64.dp

@Composable internal fun RummyScoreTable(
    game: Game,
    standings: List<Standing>,
    canRemove: Boolean,
    busy: Boolean,
    onReentryHistory: (String) -> Unit,
    remove: (String) -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val leaders=ScoringEngine.leaders(game).map { it.player.id }.toSet()
    val latestReentries = remember(game.reentries) { game.reentries.associateBy { it.playerId } }
    val reentryRowHeight = with(LocalDensity.current) { 58.sp.toDp() + 12.dp }.coerceAtLeast(CellHeight)
    val rowHeights = standings.map { if (it.player.id in latestReentries) reentryRowHeight else CellHeight }
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF10172F), Color(0xFF17243C), Felt)))
            .border(1.dp, Gold, shape).padding(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Rummy score table", style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = Gold)
            Text("♠  ♦", color = Gold, style = MaterialTheme.typography.titleMedium)
        }
        val grid = RoundedCornerShape(12.dp)
        Row(Modifier.fillMaxWidth().clip(grid).background(Color(0xFF17243C)).border(1.dp, Gold, grid)) {
            Column(Modifier.width(152.dp)) {
                ScoreCell(Felt) { Text("#   Player", color = Gold, fontWeight = FontWeight.Bold) }
                standings.forEachIndexed { index, standing ->
                    ScoreCell(rowColor(index), height = rowHeights[index]) {
                        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val rank=standings.indexOfFirst { it.total==standing.total && it.eliminatedRound==standing.eliminatedRound }+1
                            Text("$rank", color = Gold, modifier = Modifier.width(18.dp))
                            Box(Modifier.size(24.dp).background(Felt, androidx.compose.foundation.shape.CircleShape),
                                contentAlignment=Alignment.Center) {
                                Text(standing.player.name.take(2).uppercase(),color=Gold,style=MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.width(4.dp))
                            Column(Modifier.weight(1f)) {
                                Text(standing.player.name, color = Cream, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                standing.eliminatedRound?.let {
                                    Text("Out · R$it", color = Gold, style = MaterialTheme.typography.labelSmall)
                                } ?: Text(if(standing.player.id in leaders) if(game.completed)"🏆 Winner" else "Leading" else if(game.completed)"Finished" else "Active",
                                    color=Gold,style=MaterialTheme.typography.labelSmall)
                                latestReentries[standing.player.id]?.let { entry ->
                                    ReentryBadge(standing.player.name, entry) { onReentryHistory(standing.player.id) }
                                }
                            }
                            if (canRemove) IconButton({ remove(standing.player.id) }, Modifier.size(38.dp), enabled = !busy) {
                                Icon(Icons.Outlined.PersonRemove, "Remove ${standing.player.name}", tint = Gold)
                            }
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                val columnCount = game.rounds.size.coerceAtLeast(1)
                val roundWidth = (maxWidth / columnCount).coerceAtLeast(54.dp)
                LazyRow {
                    if(game.rounds.isEmpty()) item {
                        Column(Modifier.width(roundWidth)) {
                            ScoreCell(Felt) { Text("Rounds",color=Gold) }
                            standings.forEachIndexed { index,_ -> ScoreCell(rowColor(index)) { Text("—",color=Cream) } }
                        }
                    }
                    items(game.rounds,key={it.number}) { round ->
                        Column(Modifier.width(roundWidth)) {
                            ScoreCell(Felt, Modifier.width(roundWidth)) {
                                Text("R${round.number}", color = Gold, fontWeight = FontWeight.Bold)
                            }
                            standings.forEachIndexed { index,standing ->
                                val winner = round.winnerId == standing.player.id
                                val score = round.scores[standing.player.id]
                                ScoreCell(rowColor(index), Modifier.width(roundWidth).semantics {
                                    contentDescription = "${standing.player.name}, round ${round.number}, ${score?.let { "$it points" } ?: "no score"}"
                                }, height = rowHeights[index]) {
                                    Text(score?.toString() ?: "—", color = if (winner) Gold else Cream,
                                        fontWeight = if (winner) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
            Column(Modifier.width(68.dp)) {
                ScoreCell(Felt) { Text("Total", color = Gold, fontWeight = FontWeight.Bold) }
                standings.forEachIndexed { index, standing ->
                    ScoreCell(rowColor(index), Modifier.semantics {
                        contentDescription = "${standing.player.name}, total ${standing.total} points"
                    }, height = rowHeights[index]) {
                        Text(standing.total.toString(), Modifier.background(Gold, RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 4.dp), color = Color(0xFF38200A),
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun rowColor(index: Int) = if (index % 2 == 0) Color(0xFF172A40) else Color(0xFF102137)

@Composable internal fun ReentryBadge(playerName: String, entry: PoolReentry, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        Modifier.clip(shape)
            .background(Gold)
            .clickable(role = Role.Button, onClickLabel = "View re-entry history", onClick = onClick)
            .semantics { contentDescription = "$playerName re-entered after round ${entry.afterRound} at ${entry.startingTotal} points" }
            .padding(horizontal = 4.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val ink = Color(0xFF38200A)
        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = ink, modifier = Modifier.size(11.dp))
        Text("Re-entry", color = ink, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable private fun ScoreCell(
    color: Color,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = CellHeight,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier.height(height).fillMaxWidth().background(color)
            .border(.5.dp, Gold.copy(alpha = .33f)),
        contentAlignment = Alignment.Center,
        content = content
    )
}
