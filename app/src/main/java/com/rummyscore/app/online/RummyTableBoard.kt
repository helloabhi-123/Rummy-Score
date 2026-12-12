package com.rummyscore.app.online

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import com.rummyscore.app.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TableGold = Color(0xFFE7C477)
private val TableInk = Color(0xFF280C16)

/** Public table only: the DTO intentionally contains no opponent hands. */
@Composable internal fun RummyTableBoard(
    room: OnlineRoom,
    canDraw: Boolean,
    compact: Boolean = false,
    handContent: (@Composable () -> Unit)? = null,
    draw: (String) -> Unit
) {
    val game = room.game ?: return
    val selfIndex = room.players.indexOfFirst { it.id == room.selfId }.coerceAtLeast(0)
    val openIsWild = game.discardTop?.split(':')?.getOrNull(2)?.toIntOrNull() in listOf(0, game.wildRank)
    val seats = room.players.drop(selfIndex) + room.players.take(selfIndex)
    if (handContent != null) {
        val shape = RoundedCornerShape(28.dp)
        BoxWithConstraints(Modifier.fillMaxWidth().clip(shape)) {
        Image(painterResource(R.drawable.rummy_wood_table), null,
            Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = maxWidth * .08f, vertical = 64.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                room.players.filter { it.id != room.selfId }.forEach { player ->
                    val active = player.id == if (room.phase == "finished") game.winnerId else game.turnId
                    Column(Modifier.widthIn(min = 96.dp).background(TableInk, RoundedCornerShape(12.dp))
                        .border(1.dp, if (active) TableGold else Color.Transparent, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(player.name, color = Color.White, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
                        Text(player.penalty?.let { "$it points" } ?: "${player.cardCount} cards",
                            color = TableGold, fontSize = 11.sp, lineHeight = 14.sp)
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DeckOption("Draw closed", "${game.closedCount} cards", canDraw, { draw("closed") }) {
                    CardBack(Modifier.size(44.dp, 64.dp))
                }
                DeckOption("Pick discard", if (openIsWild) "Wild · locked" else "Open pile",
                    canDraw && game.discardTop != null && !openIsWild, { draw("open") }) {
                    game.discardTop?.let { RealPlayingCard(it, Modifier.size(44.dp, 64.dp)) }
                }
            }
            }
            androidx.compose.material3.MaterialTheme(
                colorScheme = androidx.compose.material3.MaterialTheme.colorScheme.copy(
                    onSurface = Color(0xFFFFF5DD),
                    onBackground = Color(0xFFFFF5DD),
                    primary = TableGold,
                    onPrimary = TableInk,
                    outline = TableGold.copy(alpha = .7f)
                )
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides Color(0xFFFFF5DD)
                ) { handContent() }
            }
        }
        }
        return
    }
    val positions = when (seats.size) {
        2 -> listOf(.5f to 1f, .5f to 0f)
        3 -> listOf(.5f to 1f, .05f to .15f, .95f to .15f)
        4 -> listOf(.5f to 1f, 0f to .5f, .5f to 0f, 1f to .5f)
        5 -> listOf(.5f to 1f, 0f to .62f, .18f to 0f, .82f to 0f, 1f to .62f)
        else -> listOf(.5f to 1f, 0f to .67f, 0f to .06f, .5f to 0f, 1f to .06f, 1f to .67f)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val boardHeight = if (compact) 208.dp else (maxWidth / 1.28f).coerceIn(240.dp, 340.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().height(boardHeight)
        .clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(TableInk, Color(0xFF722032), TableInk)))) {
        Canvas(Modifier.fillMaxSize()) {
            val rim = Offset(24.dp.toPx(), 26.dp.toPx())
            val outer = Size(size.width - rim.x * 2, size.height - rim.y * 2)
            val corner = CornerRadius(54.dp.toPx())
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFF4A261B), TableGold, Color(0xFF935820), TableGold)),
                rim, outer, corner)
            drawRoundRect(TableGold, rim, outer, corner, style = Stroke(1.5.dp.toPx()))
            val inset = 12.dp.toPx()
            val feltOffset = rim + Offset(inset, inset)
            val feltSize = Size(outer.width - inset * 2, outer.height - inset * 2)
            val feltCorner = CornerRadius(42.dp.toPx())
            drawRoundRect(Brush.radialGradient(listOf(Color(0xFF16794E), Color(0xFF06472E))),
                feltOffset, feltSize, feltCorner)
            drawRoundRect(Color(0xFFCFAD62), feltOffset, feltSize, feltCorner, style = Stroke(1.dp.toPx()))
            val line = 8.dp.toPx()
            drawRoundRect(Color.White.copy(alpha = .1f), feltOffset + Offset(line, line),
                Size(feltSize.width - line * 2, feltSize.height - line * 2),
                CornerRadius(34.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
        Column(Modifier.align(Alignment.Center).offset(y = (-2).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!compact) {
                Text("RummyScore", color = TableGold, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                DeckOption("Draw closed", "${game.closedCount} cards", canDraw, { draw("closed") }) {
                    CardBack(Modifier.size(44.dp, 64.dp))
                }
                DeckOption("Pick discard", if (openIsWild) "Wild · locked" else "Open pile", canDraw && game.discardTop != null && !openIsWild, { draw("open") }) {
                    game.discardTop?.let { RealPlayingCard(it, Modifier.size(44.dp, 64.dp)) }
                        ?: Box(Modifier.size(44.dp, 64.dp).border(1.dp, Color.White.copy(alpha = .35f), RoundedCornerShape(5.dp)))
                }
            }
        }
        seats.forEachIndexed { index, player ->
            val position = positions[index]
            val active = player.id == if (room.phase == "finished") game.winnerId else game.turnId
            val you = player.id == room.selfId
            Column(Modifier.offset(x = (maxWidth - 76.dp) * position.first, y = (maxHeight - 70.dp) * position.second)
                .width(76.dp).semantics(mergeDescendants = true) {
                    contentDescription = "${player.name}${if (you) ", you" else ""}, ${player.penalty?.let { "$it points" } ?: "${player.cardCount} cards"}${if (active) ", ${if (room.phase == "finished") "winner" else "current turn"}" else ""}"
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(34.dp).background(if (active) TableGold else Color(0xFF57202B), CircleShape)
                    .border(if (active) 2.dp else 1.dp, if (active) Color.White else TableGold.copy(alpha = .6f), CircleShape), contentAlignment = Alignment.Center) {
                    Text(player.name.trim().take(1).uppercase(), color = if (active) TableInk else Color.White,
                        fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 19.sp)
                }
                Text(if (you) "You" else player.name, Modifier.fillMaxWidth(), color = Color.White,
                    fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(player.penalty?.let { "$it points" } ?: "${player.cardCount} cards", color = TableGold,
                    fontSize = 9.sp, lineHeight = 12.sp)
                if (!player.online && room.phase == "playing") Text("Away", color = Color.White.copy(alpha = .65f), fontSize = 8.sp, lineHeight = 10.sp)
            }
        }
    }
    }
}

@Composable private fun DeckOption(label: String, detail: String, enabled: Boolean, click: () -> Unit, card: @Composable () -> Unit) {
    Column(Modifier.width(72.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = click)
        .padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        card()
        Text(label, color = if (enabled) TableGold else Color.White.copy(alpha = .8f),
            fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 13.sp)
        Text(detail, color = Color.White.copy(alpha = .6f), fontSize = 8.sp, lineHeight = 11.sp)
    }
}
