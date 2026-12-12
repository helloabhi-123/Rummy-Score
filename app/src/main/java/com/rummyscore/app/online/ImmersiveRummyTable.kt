package com.rummyscore.app.online

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.paint
import com.rummyscore.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

private val Gold = Color(0xFFFFD274)
private val Burgundy = Color(0xEE10243F)

@Composable internal fun ImmersiveRummyTable(
    state: OnlineState,
    action: (JSONObject) -> Unit,
    retry: () -> Unit,
    dismissError: () -> Unit,
    onBack: () -> Unit,
    onRooms: () -> Unit,
    endSession: () -> Unit,
    onProfile: () -> Unit,
    practice: Boolean = false, practiceCoins: Int = 0,
    onResults: () -> Unit = {},
    onChangeGame: (() -> Unit)? = null,
) {
    val room = state.room ?: return
    val game = room.game ?: return
    val self = room.players.first { it.id == room.selfId }
    val opponents = room.players.filter { it.id != self.id }
    val mine = room.phase == "playing" && game.turnId == self.id
    val busy = state.busy || !state.connected || state.pendingAction != null || state.authExpired
    val handKey = "${room.code}/${room.handNumber}"
    var selection by rememberSaveable(handKey) { mutableStateOf(arrayListOf<String>()) }
    val selectedCards = selection.filter { it in game.hand }
    val selected = selectedCards.singleOrNull()
    val multipleSelected = selectedCards.size > 1
    var assignments by rememberSaveable(handKey) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var manualOrder by rememberSaveable(handKey) { mutableStateOf(game.hand.sortedWith(
        compareBy<String> { it.split(':')[1] }.thenBy { it.split(':')[2].toInt() }.thenBy { it })) }
    var rankSort by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(game.hand) {
        // Retain the player's arrangement; place a newly drawn physical card at
        // the end rather than sorting the existing hand on every update.
        manualOrder = manualOrder.filter { it in game.hand } + game.hand.filter { it !in manualOrder }
        selection = ArrayList(selectedCards)
        assignments = assignments.filterKeys { it in game.hand }
    }
    fun declarationGroups(card: String?) = (1..4).map { group ->
        game.hand.filter { it != card && assignments[it] == group }
    }.filter { it.isNotEmpty() }
    fun canShow(card: String?) = mine && game.stage == "discard" && card in game.hand && game.hand.size == 14 &&
        declarationGroups(card).let { groups -> groups.size >= 2 && groups.sumOf { it.size } == 13 }
    val canDeclare = canShow(selected)
    val sorted = game.hand.sortedWith(compareBy<String> { assignments[it] ?: 0 }
        .thenBy { manualOrder.indexOf(it).takeIf { index -> index >= 0 } ?: Int.MAX_VALUE }
        .thenBy { if (rankSort) it.split(':')[2].toInt() else it.split(':')[1].first().code }
        .thenBy { it.split(':')[2].toInt() }.thenBy { it })
    val openWild = game.discardTop?.split(':')?.getOrNull(2)?.toIntOrNull() in listOf(0, game.wildRank)
    val scoringHand = game.hand.filter { game.hand.size != 14 || it != selected }
    val assessments = remember(game.hand, assignments, game.wildRank) {
        assessGroups(game.hand, assignments, game.wildRank)
    }
    val arrangedPenalty = remember(scoringHand, assignments, game.wildRank) {
        assessGroups(scoringHand, assignments, game.wildRank).sumOf { it.penalty }.coerceAtMost(80)
    }
    var bestPenalty by remember(scoringHand,game.wildRank) { mutableStateOf<Int?>(null) }
    LaunchedEffect(scoringHand,game.wildRank) {
        if (scoringHand.size <= 13) bestPenalty = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            suggestGroups(scoringHand, game.wildRank).penalty
        }
    }
    fun moveCard(id: String, target: String, after: Boolean = false) {
        val reordered = sorted.toMutableList()
        reordered.remove(id)
        reordered.add(reordered.indexOf(target).coerceAtLeast(0) + if(after)1 else 0, id)
        manualOrder = ArrayList(reordered)
        val group = assignments[target]
        assignments = if (group == null) assignments - id else assignments + (id to group)
    }
    fun send(type: String) = action(JSONObject().put("type", type))
    val (preferences,changePreference)=rememberGameplayPreferences()
    val feedback=rememberTableFeedback(preferences)
    val clock=rememberTableClock(room)
    val (observedRounds,historyError)=rememberObservedRounds(state,practice)
    var settings by remember {mutableStateOf(false)}
    var scores by remember {mutableStateOf(false)}
    var groupMenu by remember {mutableStateOf(false)}
    fun groupSelected(number: Int) {
        assignments = assignments + selectedCards.associateWith { number }
        selection = arrayListOf()
        groupMenu = false
    }
    val cardBounds=remember(handKey){mutableMapOf<String,androidx.compose.ui.geometry.Rect>()}
    var tableBounds by remember {mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)}
    var pileBounds by remember {mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)}
    var handBounds by remember { mutableStateOf<Rect?>(null) }
    var showBounds by remember { mutableStateOf<Rect?>(null) }
    var draggingPile by remember { mutableStateOf(false) }
    val mayDraw = mine && game.stage == "draw" && !busy
    fun draw(source: String) = action(JSONObject().put("type", "draw").put("source", source))
    fun discard(card: String) = action(JSONObject().put("type", "discard").put("cardId", card))
    var flight by remember(handKey){mutableStateOf<DiscardFlight?>(null)}
    var previous by remember(handKey){mutableStateOf<OnlineGame?>(null)}
    LaunchedEffect(game.hand,game.turnId,game.discardTop,game.winnerId) {
        val old=previous
        if(old==null)feedback("deal")
        else {
            if(game.winnerId!=null && old.winnerId==null)feedback("win")
            else if(game.hand.size>old.hand.size)feedback("draw")
            else if(game.discardTop!=old.discardTop)feedback("discard")
            if(old.turnId!=game.turnId && mine)feedback("turn")
            val removed=(old.hand-game.hand.toSet()).singleOrNull()
            val from=removed?.let {cardBounds[it]};val to=pileBounds
            if(preferences.animations && removed!=null && from!=null && to!=null)flight=DiscardFlight(removed,from,to)
        }
        previous=game
    }
    val critical=clock.remaining?.let {it in 1..5000}==true
    LaunchedEffect(critical,room.deadlineAt){if(critical && mine)feedback("warning")}
    BoxWithConstraints(Modifier.fillMaxSize().background(TableColors.Navy)
        .paint(painterResource(R.drawable.premium_room),contentScale=ContentScale.Crop)
        .windowInsetsPadding(WindowInsets.displayCutout).onGloballyPositioned {tableBounds=it.boundsInRoot()}) {
        val tableWidth=maxWidth;val tableHeight=maxHeight
        val fontScale=androidx.compose.ui.platform.LocalDensity.current.fontScale
        val footerHeight=42.dp
        val handTop=tableHeight*.58f
        val pileHeight = (tableHeight * .29f - 49.dp).coerceIn(46.dp, 64.dp)
        val pileWidth = pileHeight * (44f / 62f)
        val cardHeight=(tableHeight-handTop-footerHeight-32.dp*fontScale-8.dp).coerceIn(52.dp,112.dp)
        PremiumFelt(Modifier.align(Alignment.BottomCenter).padding(bottom=footerHeight-5.dp)
            .fillMaxWidth(.98f).height(tableHeight*.77f))
        if(preferences.dealer)Image(painterResource(R.drawable.premium_dealer),"Virtual dealer",
            Modifier.align(Alignment.TopCenter).offset(y=2.dp).height(tableHeight*.27f).width(tableHeight*.25f),contentScale=ContentScale.Fit)
        Row(Modifier.align(Alignment.TopStart).widthIn(max=tableWidth*.34f).height(40.dp).padding(start=4.dp),
            verticalAlignment=Alignment.CenterVertically) {
            TableIcon(Icons.Outlined.ArrowBack,"Back",onBack)
            TableIcon(Icons.Outlined.Leaderboard,"Score table",{scores=true})
            Column {
                Text(if(practice)"Practice · Easy" else "Points Rummy",color=TableColors.White,fontSize=11.sp,lineHeight=13.sp,maxLines=1)
                Text(if(practice)"13-card hand" else "${room.code} · Hand ${room.handNumber}",color=TableColors.Muted,fontSize=9.sp,lineHeight=11.sp,maxLines=1)
            }
        }
        Row(Modifier.align(Alignment.TopEnd).widthIn(max=tableWidth*.40f).height(40.dp).padding(end=4.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            if(practice)Text("$practiceCoins demo",color=TableColors.BrightGold,fontSize=11.sp,maxLines=1)
            if(tableWidth<760.dp)TableIcon(Icons.Outlined.AutoAwesome,"Suggest groups",{dialog="suggest"},
                !busy && !multipleSelected && (game.hand.size==13 || selected!=null))
            else GameAction("Suggest groups",!busy && !multipleSelected && (game.hand.size==13 || selected!=null)) {dialog="suggest"}
            TableIcon(Icons.Outlined.HelpOutline,"Rules",{dialog="rules"})
            TableIcon(Icons.Outlined.Settings,"Table settings",{settings=true})
        }
        opponents.forEachIndexed {index,player->
            val positions=when(opponents.size) {
                1->listOf(.20f to .22f)
                2->listOf(.13f to .23f,.87f to .23f)
                3->listOf(.10f to .24f,.68f to .18f,.90f to .24f)
                4->listOf(.04f to .39f,.12f to .22f,.88f to .22f,.96f to .39f)
                else->listOf(.04f to .39f,.12f to .22f,.68f to .18f,.88f to .22f,.96f to .39f)
            }
            val (x,y)=positions[index]
            // The upper middle seat must clear the central declaration control,
            // including on shorter landscape displays.
            val seatTop=if((opponents.size==3 && index==1) || (opponents.size==5 && index==2))44.dp else tableHeight*y
            PremiumPlayerSeat(player,player.id==if(room.phase=="finished")game.winnerId else game.turnId,clock,preferences.animations,
                Modifier.offset((tableWidth-88.dp)*x,seatTop).width(88.dp),offline=practice)
        }
        Column(Modifier.align(Alignment.TopCenter).offset(y=tableHeight*.29f).fillMaxWidth(.62f)
            .zIndex(if (draggingPile) 2f else 0f),horizontalAlignment=Alignment.CenterHorizontally) {
            val compactPiles = tableWidth < 700.dp
            Row(horizontalArrangement=Arrangement.spacedBy(if (compactPiles) 7.dp else 14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    TableCardFace(game.indicator, Modifier.size(pileWidth, pileHeight))
                    Text("Joker",color=TableColors.BrightGold,fontSize=10.sp,lineHeight=12.sp,fontWeight=FontWeight.SemiBold)
                }
                DrawPile("Draw closed", mayDraw, { draw("closed") }, { handBounds?.contains(it) == true },
                    { draggingPile = it }) {
                        Box(Modifier.size(pileWidth + 4.dp, pileHeight)) {
                            repeat(minOf(3,game.closedCount.coerceAtLeast(1))) {i->CardBack(Modifier.offset((i*2).dp,(-i).dp).size(pileWidth,pileHeight))}
                        }
                }
                DrawPile(if(openWild)"Wild · locked" else "Pick discard",
                    mayDraw && game.discardTop != null && !openWild, { draw("open") },
                    { handBounds?.contains(it) == true }, { draggingPile = it }) {
                        Box(Modifier.size(pileWidth,pileHeight).onGloballyPositioned {pileBounds=it.boundsInRoot()}) {
                            game.discardTop?.let {PublishedCard(it,Modifier.fillMaxSize(),preferences.animations)}
                        }
                }
                Column(Modifier.offset(y = if (compactPiles) 18.dp else 0.dp)
                    .onGloballyPositioned { showBounds = it.boundsInRoot() },
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    GameAction("Show hand",canDeclare && !busy,primary=canDeclare) {dialog="declare"}
                }
            }
        }
        Row(Modifier.align(Alignment.TopCenter).offset(y=handTop-32.dp)
            .background(TableColors.Panel,RoundedCornerShape(20.dp)).padding(horizontal=7.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).border(2.dp,if(mine)clock.color else TableColors.Gold,CircleShape),contentAlignment=Alignment.Center) {
                PlayerPicture(self.name,self.avatar,Modifier.size(25.dp))
                if(mine && clock.remaining!=null)androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    drawArc(clock.color,-90f,clock.progress*360f,false,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
            Column(Modifier.widthIn(max=180.dp).padding(start=5.dp)) {
                Text(self.name,color=TableColors.White,fontSize=10.sp,lineHeight=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(if(room.phase=="finished")"${room.players.firstOrNull {it.id==game.winnerId}?.name?:"Player"} wins"
                    else if(mine)"Your turn" else if(practice && state.busy)"Computer thinking…"
                    else "${room.players.first {it.id==game.turnId}.name}'s turn",color=if(mine)TableColors.BrightGold else TableColors.Muted,
                    fontSize=10.sp,lineHeight=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(clock.remaining!=null)Text(" ${(clock.remaining+999)/1000}s",color=clock.color,fontSize=12.sp)
        }
        Text(if(room.phase=="finished")"Round completed" else if(mine && game.stage=="draw")"Draw a card · ${game.hand.size} cards"
            else if(mine)"Select a card to discard · ${game.hand.size} cards" else "Arrange your cards · ${game.hand.size} cards",
            Modifier.align(Alignment.TopStart).offset(x=tableWidth*.07f,y=handTop-14.dp),color=TableColors.Muted,fontSize=9.sp,lineHeight=11.sp)
        val penaltyLabel = if (scoringHand.size == 13) {
            "Penalty $arrangedPenalty / 80" + (bestPenalty?.let { " · Best $it" } ?: "")
        } else "Select a discard to score 13 cards"
        Text(penaltyLabel,Modifier.align(Alignment.TopEnd).offset(x=(-tableWidth*.07f),y=handTop-14.dp),
            color=TableColors.Muted,fontSize=9.sp,lineHeight=11.sp)
        Column(Modifier.align(Alignment.TopCenter).offset(y=handTop).fillMaxWidth(if(opponents.size>=4).80f else .90f)
            .onGloballyPositioned { handBounds = it.boundsInRoot() }) {
            key(handKey) {
            GroupedHandRow(sorted,assessments,assignments,selectedCards.toSet(),
                !busy && room.phase=="playing",{ card ->
                    feedback("tap")
                    selection = ArrayList(if (card in selectedCards) selectedCards - card else selectedCards + card)
                },
                ::moveCard, {g->assignments=assignments.filterValues {it!=g}},cardHeight,preferences.animations,
                {id,bounds->cardBounds[id]=bounds},wildRank=game.wildRank,onTableDrop = { card, point ->
                    if (mine && game.stage == "discard" && !busy && !multipleSelected) {
                        when {
                            showBounds?.contains(point) == true -> {
                                selection = arrayListOf(card)
                                if (canShow(card)) dialog = "declare"
                            }
                            pileBounds?.contains(point) == true -> discard(card)
                        }
                    }
                })
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(footerHeight).background(TableColors.Panel).padding(horizontal=5.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            GameAction(if(rankSort)"Sort by suit" else "Sort by rank") {
                rankSort=!rankSort;manualOrder=game.hand.sortedWith(compareBy<String>{if(rankSort)it.split(':')[2].toInt() else it.split(':')[1].first().code}.thenBy{it.split(':')[2].toInt()}.thenBy{it})
            }
            if (selectedCards.isNotEmpty()) {
                if (multipleSelected) GameAction("Clear selection") { selection = arrayListOf() }
                if (selectedCards.any { it in assignments }) GameAction("Ungroup", !busy) {
                    assignments = assignments - selectedCards.toSet()
                    selection = arrayListOf()
                }
                if(selected!=null) {
                    val index=sorted.indexOf(selected)
                    if(tableWidth<760.dp) {
                        TableIcon(Icons.Outlined.ChevronLeft,"Move left",{moveCard(selected,sorted[index-1])},index>0 && !busy)
                        TableIcon(Icons.Outlined.ChevronRight,"Move right",{moveCard(selected,sorted[index+1],true)},index<sorted.lastIndex && !busy)
                    } else {
                        GameAction("Move left",index>0 && !busy){moveCard(selected,sorted[index-1])}
                        GameAction("Move right",index<sorted.lastIndex && !busy){moveCard(selected,sorted[index+1],true)}
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (selectedCards.isNotEmpty() && room.phase == "playing") Box {
                GameAction("Group (${selectedCards.size})", !busy, primary = multipleSelected) {
                    val remainingGroups = (assignments - selectedCards.toSet()).values
                    val emptyGroup = (1..4).firstOrNull { it !in remainingGroups }
                    if (multipleSelected && emptyGroup != null) groupSelected(emptyGroup)
                    else groupMenu = true
                }
                DropdownMenu(groupMenu, { groupMenu = false }) {
                    (1..4).forEach { number ->
                        DropdownMenuItem(text = { Text("Group $number") }, onClick = { groupSelected(number) })
                    }
                }
            }
            if(mine && game.stage=="discard")GameAction("Discard",selected!=null && !busy,primary=selected!=null && !canDeclare) {
                selected?.let(::discard)
            }
            if(room.phase=="finished")GameAction("View Results"){onResults()}
            if (room.phase == "playing") GameAction("Drop", mine && game.stage == "draw" && !busy) { dialog = "drop" }
            onChangeGame?.let { changeGame -> GameAction("Change game", primary = room.phase == "finished", click = changeGame) }
        }
        CardFlight(if(preferences.animations)flight else null,tableBounds){flight=null}
        if(state.pendingAction!=null || state.error!=null || state.authExpired)Surface(Modifier.align(Alignment.Center),color=TableColors.Panel,shape=RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(12.dp).widthIn(max=320.dp)) {
                Text(if(state.authExpired)"Session expired. Return to rooms to create a session." else state.pendingAction?.let{"Confirming $it…"}?:state.error.orEmpty(),color=TableColors.White)
                if(state.pendingAction!=null && !state.authExpired)GameAction("Retry"){retry()}
                if(state.error!=null && state.pendingAction==null)GameAction("Dismiss"){dismissError()}
                if(state.authExpired)GameAction("End expired session"){dialog="session"}
            }
        }
    }
    if(settings)GameplaySettingsDialog(preferences,changePreference,{settings=false},{dialog="rules"},onProfile,{dialog="rooms"},practice)
    if(scores)LiveScoreSheet(room,observedRounds,practice,historyError){scores=false}

    MaterialTheme(colorScheme=darkColorScheme(primary=TableColors.Gold,surface=TableColors.Navy,onSurface=TableColors.White)) {
    dialog?.let { kind ->
        if (kind == "suggest") {
            SuggestGroupsDialog(game.hand, selected.takeIf { game.hand.size == 14 }, game.wildRank, { dialog = null }) { suggested ->
                assignments = suggested; dialog = null
            }
            return@let
        }
        if (kind == "rooms") {
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text(if (practice) "Return to practice menu?" else "Return to rooms?") },
                text = { Text(if (practice) "Your practice hand is saved so you can resume it." else "Your seat is kept for reconnection. An active turn timer continues while you are away.") },
                confirmButton = { TextButton({ dialog = null; onRooms() }) { Text(if (practice) "Practice menu" else "Return to rooms") } },
                dismissButton = { TextButton({ dialog = null }) { Text("Stay") } })
            return@let
        }
        val rules = kind == "rules"
        val declaring = kind == "declare"
        val expiredSession = kind == "session"
        AlertDialog(onDismissRequest = { dialog = null },
            title = { Text(if (expiredSession) "End this expired session?" else if (rules) "Game rules" else if (declaring) "Declare this hand?" else "Drop this round?") },
            text = { Text(if (expiredSession) "Ending this session loses access to its seats. An unconfirmed move may already have been applied."
                else if (rules && practice) "Draw then discard. Arrange 13 cards into valid groups with two sequences, including a pure sequence. A wrong declaration costs 80 demo coins and dropping costs 40. There is no turn timer. Demo coins are free practice credits."
                else if (rules) "13-card Points Rummy uses two decks. Draw then discard. Group the other 13 cards into valid melds with at least two sequences, including one pure sequence. An invalid declaration costs 80 points. Dropping or a 60-second turn timeout costs 40 points."
                else if (declaring) if(practice) "Your groups are checked on this device. An invalid declaration costs 80 demo coins." else "The server checks your groups. An invalid declaration costs 80 points."
                else "You will receive 40 points and leave this round.") },
            confirmButton = { TextButton({
                dialog = null
                if (expiredSession) endSession()
                else if (declaring && canDeclare && !busy) {
                    action(JSONObject().put("type", "declare").put("cardId", selected)
                        .put("groups", JSONArray(declarationGroups(selected).map { JSONArray(it) })))
                }
                else if (declaring) Unit
                else if (!rules) send("drop")
            }) { Text(if (expiredSession) "End session" else if (rules) "Close" else if (declaring) "Declare" else "Drop") } },
            dismissButton = { if (!rules) TextButton({ dialog = null }) { Text("Cancel") } })
    }
    }
}

@Composable
private fun DrawPile(
    label: String,
    enabled: Boolean,
    draw: () -> Unit,
    isHand: (Offset) -> Boolean,
    onDragging: (Boolean) -> Unit,
    card: @Composable () -> Unit,
) {
    var offset by remember { mutableStateOf<Offset?>(null) }
    Column(
        Modifier.trackCardDrag(enabled, onOffset = {
            offset = it
            onDragging(it != null)
        }, onRelease = { touch, _ -> if (isHand(touch)) draw() })
            .clickable(enabled = enabled, onClick = draw),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.graphicsLayer {
            translationX = offset?.x ?: 0f
            translationY = offset?.y ?: 0f
        }) { card() }
        Text(label, color = TableColors.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable private fun TableIcon(icon:ImageVector,label:String,click:()->Unit,enabled:Boolean=true) {
    IconButton(click,Modifier.size(34.dp),enabled=enabled) {Icon(icon,label,tint=TableColors.Gold.copy(alpha=if(enabled)1f else .3f),modifier=Modifier.size(21.dp))}
}
