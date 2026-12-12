package com.rummyscore.app.online

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.rummyscore.app.R
import org.json.JSONObject
import org.json.JSONArray

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ClassicTable(state: OnlineState, action: (JSONObject)->Unit, back:()->Unit,
    retry:()->Unit, dismiss:()->Unit, profile:()->Unit, rooms:()->Unit) {
    val room = state.room ?: return
    val game = room.game ?: return
    val enabled = state.connected && !state.busy && state.pendingAction == null && !state.authExpired
    val turn = room.phase == "playing" && room.selfId == game.turnId && enabled
    val draw = turn && game.stage == "draw"
    val play = turn && game.stage == "discard"
    var selected by rememberSaveable(room.code) { mutableStateOf(arrayListOf<String>()) }
    val cards = selected.filter { it in game.hand }
    var handOrder by rememberSaveable(room.code, room.handNumber) { mutableStateOf(ArrayList(game.hand)) }
    val orderedHand = handOrder.filter { it in game.hand } + game.hand.filter { it !in handOrder }
    LaunchedEffect(game.hand) {
        selected = ArrayList(cards)
        handOrder = ArrayList(orderedHand)
    }
    var rules by remember { mutableStateOf(false) }
    var settings by remember {mutableStateOf(false)}
    var scores by remember {mutableStateOf(false)}
    val (preferences,changePreference)=rememberGameplayPreferences()
    val feedback=rememberTableFeedback(preferences)
    var previous by remember(room.code,room.handNumber){mutableStateOf<OnlineGame?>(null)}
    LaunchedEffect(game.hand,game.turnId,game.winnerId,game.discardTop) {
        val old=previous
        if(old==null)feedback("deal") else if(game.winnerId!=null && old.winnerId==null)feedback("win")
        else if(game.hand.size>old.hand.size)feedback("draw") else if(game.discardTop!=old.discardTop)feedback("discard")
        if(old!=null && old.turnId!=game.turnId && game.turnId==room.selfId)feedback("turn")
        previous=game
    }
    val (observedRounds,historyError)=rememberObservedRounds(state,false)
    Box(Modifier.fillMaxSize()) {
        PremiumRoom(Modifier.matchParentSize())
        PremiumFelt(Modifier.matchParentSize().padding(12.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=28.dp, vertical=6.dp)) {
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedButton(back) { Text("Back", color=Color.White) }
                Button({ rules=true }) { Text("Rules") }
                Button(profile, enabled=enabled) { Text("Profile") }
                Button(rooms, enabled=!state.busy && state.pendingAction==null) { Text("Rooms") }
                GameAction("Score table"){scores=true}
                GameAction("Table settings"){settings=true}
            }
            Text("Classic Rummy · ${room.code}", color=Color.White)
            Text(room.players.joinToString("   ") { "${it.name} · ${it.cardCount} cards" }, color=Color.White)
            val active = room.players.firstOrNull { it.id == game.turnId }?.name
            Text(if (game.winnerId!=null) "${room.players.first { it.id==game.winnerId }.name} wins" else
                if(room.selfId!=game.turnId) "$active’s turn" else if(draw) "Your turn · Draw one card" else "Select cards to meld, lay off or discard", color=Color.White)
            state.error?.let { Text(it,color=Color.White); Button(dismiss){Text("Dismiss")} }
            state.pendingAction?.let { Button(retry,enabled=!state.busy){Text("Retry $it")} }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Button({ action(JSONObject().put("type","draw").put("source","closed")) }, enabled=draw && (game.closedCount>0 || game.discardTop!=null)) { Text(if(game.closedCount==0) "Turn pile over & draw" else "Draw stock · ${game.closedCount}") }
                Button({ action(JSONObject().put("type","draw").put("source","open")) }, enabled=draw && game.discardTop!=null) { Text("Pick discard · ${game.discardTop?.let(::cardLabel) ?: "empty"}") }
            }
            Text("${state.name} · ${game.hand.size} cards", color=Color.White)
            key(room.code, room.handNumber) {
                GroupedHandRow(orderedHand, emptyList(), emptyMap(), cards.toSet(),
                    enabled = enabled && room.phase == "playing",
                    onSelect = { id -> selected = ArrayList(if (id in cards) cards - id else cards + id) },
                    onMove = { id, target, after ->
                        handOrder = ArrayList(orderedHand - id).apply {
                            add(indexOf(target) + if (after) 1 else 0, id)
                        }
                    },
                    onRemoveGroup = {}, cardHeight = 82.dp, motion = preferences.animations, showGroups = false)
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Button({ action(JSONObject().put("type","meld").put("cards",JSONArray(cards))) },enabled=play && cards.size>=3){Text("Lay down meld")}
                Button({ action(JSONObject().put("type","discard").put("cardId",cards.single())) },enabled=play && cards.size==1 && cards.first()!=room.picked){Text("Discard")}
            }
            room.melds.forEachIndexed { i, meld ->
                Button({action(JSONObject().put("type","layoff").put("index",i).put("cards",JSONArray(cards)))},enabled=play && cards.isNotEmpty()){
                    Text("Lay off on "+meld.joinToString(" "){cardLabel(it)})
                }
            }
            if(game.winnerId!=null) {
                Text(if(room.doubleScore) "Rummy · double points" else "Hand complete",color=Color.White)
                room.players.forEach { Text("${it.name} · hand penalty ${it.penalty?:0} · total won ${room.totals[it.id]?:0}",color=Color.White) }
                if(room.hostId==room.selfId) Button({action(JSONObject().put("type","nextHand"))},enabled=enabled){Text("Deal next hand")}
            }
        }
    }
    if(rules) AlertDialog(onDismissRequest={rules=false},title={Text("Classic Rummy")},text={Text("Play clockwise. Draw from either pile. You may lay down three or four equal ranks, or at least three consecutive cards of one suit. Aces are low. Extend any table meld with your cards. End your turn by discarding, except when you empty your hand by melding or laying off. A discard you picked up cannot be returned immediately. The winner scores opponents’ remaining cards, doubled for going out in one turn without earlier melds or layoffs.")},confirmButton={TextButton({rules=false}){Text("Close")}})
    if(settings)GameplaySettingsDialog(preferences,changePreference,{settings=false},{rules=true},profile,rooms,false,dealerAvailable=false)
    if(scores)LiveScoreSheet(room,observedRounds,false,historyError){scores=false}
}
