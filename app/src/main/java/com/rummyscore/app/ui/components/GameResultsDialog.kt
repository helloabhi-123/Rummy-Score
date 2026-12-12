package com.rummyscore.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rummyscore.app.online.RealPlayingCard
import com.rummyscore.app.R
import com.rummyscore.app.online.rememberGameplayPreferences
import com.rummyscore.app.online.TableColors
import com.rummyscore.app.online.PlayerPicture

internal data class ResultPlayer(
    val name: String, val points: Int, val status: String, val cards: List<String> = emptyList(),
    val rank: Int? = null, val avatar:String?=null
)

@Composable internal fun GameResultsDialog(
    title: String,
    summary: String,
    players: List<ResultPlayer>,
    onClose: () -> Unit,
    onDashboard: () -> Unit,
    onPlayAgain: (() -> Unit)? = null,
    note: String = "",
    winningPoints: Int? = null,
    rounds: Int? = null,
    onPointTable: (() -> Unit)? = null,
    detailText: String = "",
    dashboardLabel: String = "Back to Dashboard",
) {
    var details by remember { mutableStateOf(false) }
    var pointTableOnly by remember { mutableStateOf(false) }
    val (preferences,_)=rememberGameplayPreferences()
    val celebration = remember { Animatable(if(preferences.animations)0f else 1f) }
    val entrance=remember {Animatable(if(preferences.animations)0f else 1f)}
    LaunchedEffect(preferences.animations) {
        if(preferences.animations) {entrance.animateTo(1f,tween(180));celebration.animateTo(1f,tween(800))}
        else {entrance.snapTo(1f);celebration.snapTo(1f)}
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        MaterialTheme(colorScheme=MaterialTheme.colorScheme.copy(
            primary=TableColors.Gold,onPrimary=TableColors.Navy,onSurface=TableColors.White)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 580.dp).fillMaxWidth().fillMaxHeight(.9f)
            .graphicsLayer {alpha=entrance.value;scaleX=.95f+.05f*entrance.value;scaleY=scaleX},
            shape = RoundedCornerShape(24.dp), color = TableColors.Navy, contentColor = TableColors.White) {
            BoxWithConstraints {
                val compact=maxHeight<420.dp
                Column(Modifier.verticalScroll(rememberScrollState()).padding(if(compact)12.dp else 20.dp),
                    verticalArrangement = Arrangement.spacedBy(if(compact)6.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if(!pointTableOnly) {
                    Image(painterResource(R.drawable.winner_trophy_header), "Golden winner trophy",
                        Modifier.fillMaxWidth().height(if(compact)56.dp else 125.dp), contentScale = ContentScale.Crop)
                    val winners=players.filter { it.status=="Winner" || it.status=="Joint winner" }
                    winners.forEach { winner ->
                        Surface(shape=androidx.compose.foundation.shape.CircleShape,color=Color(0xFFF4D384)) {
                            Box(Modifier.size(if(compact)28.dp else 52.dp),contentAlignment=Alignment.Center) {
                                val words=winner.name.trim().split(Regex("\\s+"))
                                val initials=if(words.size>1)words.take(2).joinToString("") { it.take(1) } else winner.name.take(2)
                                if(winner.avatar!=null)PlayerPicture(winner.name,winner.avatar,Modifier.fillMaxSize())
                                else Text(initials.uppercase(),color=Color(0xFF654713),fontWeight=FontWeight.Bold)
                            }
                        }
                    }
                    Text(title, style = if(compact)MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Game completed", style = MaterialTheme.typography.labelLarge)
                    winningPoints?.let {
                        Text(it.toString(),style=if(compact)MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayLarge,color=Color(0xFFF4D384))
                        Text("Winning points")
                    }
                    rounds?.let { Text("${players.size} players · $it rounds") }
                    Text(summary)
                    if (note.isNotBlank()) Text(note)
                    } else Text("Final Point Table",style=MaterialTheme.typography.headlineSmall)
                    players.forEachIndexed { index, player ->
                        Surface(color = TableColors.Panel, shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("${player.rank ?: (index + 1)}. ${player.name} · ${player.points} points", fontWeight = FontWeight.Bold)
                                Text(player.status)
                                if (details && player.cards.isNotEmpty()) {
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        player.cards.forEach { RealPlayingCard(it, Modifier.size(42.dp, 60.dp)) }
                                    }
                                }
                            }
                        }
                    }
                    if(details && detailText.isNotBlank()) Text(detailText)
                    onPlayAgain?.let { Button(it) { Text("Play Again") } }
                    TextButton({
                        if(pointTableOnly)pointTableOnly=false
                        else if(onPointTable!=null)onPointTable()
                        else {pointTableOnly=true;details=false}
                    }) { Text(if(pointTableOnly)"Back to Results" else "View Point Table") }
                    TextButton({ pointTableOnly=false;details = !details }) { Text(if (details) "Hide Game Details" else "View Game Details") }
                    TextButton(onDashboard) { Text(dashboardLabel) }
                    TextButton(onClose) { Text("Close Popup") }
                }
                if (celebration.value < 1f) Canvas(Modifier.fillMaxSize()) {
                    repeat(24) { index ->
                        drawCircle(Color(0xFFFFD274).copy(alpha = 1f - celebration.value),
                            radius = 3.dp.toPx(),
                            center = Offset(size.width * ((index * 37 % 101) / 100f),
                                size.height * celebration.value * ((index % 4 + 1) / 4f)))
                    }
                }
                IconButton(onClose,Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Outlined.Close,"Close results",tint=Color(0xFFF4D384))
                }
            }
        }
        }
    }
}
