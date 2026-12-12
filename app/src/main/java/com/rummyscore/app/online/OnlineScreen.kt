package com.rummyscore.app.online

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rummyscore.app.BuildConfig
import com.rummyscore.app.ui.components.Muted
import com.rummyscore.app.ui.components.Panel
import com.rummyscore.app.ui.components.GameResultsDialog
import com.rummyscore.app.ui.components.ResultPlayer
import com.rummyscore.app.ui.components.ImmersiveGameWindow
import com.rummyscore.app.ui.feature.ScreenColumn
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

fun cardLabel(id: String): String {
    val parts = id.split(':')
    if (parts.size != 3) return "?"
    if (parts[1] == "J") return "★ Joker"
    val rank = when (parts[2]) { "1" -> "A"; "11" -> "J"; "12" -> "Q"; "13" -> "K"; else -> parts[2] }
    val suit = when (parts[1]) { "S" -> "♠"; "H" -> "♥"; "D" -> "♦"; "C" -> "♣"; else -> "?" }
    return "$rank$suit"
}
private fun move(type: String) = JSONObject().put("type", type)

@Composable fun OnlineScreen(model: OnlineViewModel, onBack: () -> Unit = {}) {
    val state by model.state.collectAsStateWithLifecycle()
    var editProfile by rememberSaveable { mutableStateOf(false) }
    if (editProfile) PlayerProfileDialog(state, { editProfile = false }, model::updateProfile)
    val inMatch = state.room?.game != null
    ImmersiveGameWindow(inMatch)
    val activity = LocalView.current.context as? Activity
    DisposableEffect(activity, inMatch) {
        if (activity == null || !inMatch) {
            onDispose { }
        } else {
            val previous = activity.requestedOrientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            onDispose {
                if (!activity.isChangingConfigurations) activity.requestedOrientation = previous
            }
        }
    }
    val controlsBusy = state.busy || state.pendingAction != null || state.authExpired
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) model.setActive(true)
            if (event == Lifecycle.Event.ON_STOP) model.setActive(false)
        }
        owner.lifecycle.addObserver(observer)
        model.setActive(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose { owner.lifecycle.removeObserver(observer); model.setActive(false) }
    }
    if (inMatch) {
        val room=state.room!!
        var resultClosed by rememberSaveable(room.code,room.handNumber) { mutableStateOf(false) }
        var manualResults by rememberSaveable(room.code,room.handNumber) { mutableStateOf(false) }
        val resultContext=LocalContext.current
        val resultPreferences=remember(resultContext) { resultContext.getSharedPreferences("online_result_views_v1",0) }
        val resultKey="${state.server}/${room.code}/${room.handNumber}"
        val resultAcknowledged=resultPreferences.getBoolean(resultKey,false)
        val closeResult:()->Unit = {
            resultClosed=true
            manualResults=false
            resultPreferences.edit().putBoolean(resultKey,true).apply()
        }
        Box(Modifier.fillMaxSize()) {
            if(room.classic) ClassicTable(state, model::action, onBack, model::retryPending, model::dismissError, { editProfile = true }, model::forgetRoom)
            else ImmersiveRummyTable(state, model::action, model::retryPending, model::dismissError,
                onBack, model::forgetRoom, model::resetSession, onProfile = { editProfile = true },onResults={resultClosed=false;manualResults=true})
            if(room.phase=="finished" && room.classic && (resultClosed || resultAcknowledged))
                Button({resultClosed=false;manualResults=true},Modifier.align(Alignment.BottomEnd)) { Text("View Results") }
        }
        if(room.phase=="finished" && !resultClosed && (!resultAcknowledged || manualResults)) {
            val winner=room.players.firstOrNull { it.id==room.game?.winnerId }
            GameResultsDialog(if(winner?.id==room.selfId)"Congratulations! You Win!" else "Congratulations, ${winner?.name ?: "Player"}!",
                if(room.classic)"Classic Rummy · ${if(room.doubleScore)"Double points" else "Hand complete"}" else "13-card Points · Final penalties",
                room.players.sortedWith(compareBy<OnlineSeat> { it.id!=winner?.id }.thenBy { it.penalty ?: 0 }).map {
                    ResultPlayer(it.name,it.penalty ?: 0,if(it.id==winner?.id)"Winner" else if(it.dropped)"Dropped" else "Finished",room.finalHands[it.id].orEmpty(),avatar=it.avatar)
                },closeResult,{closeResult();onBack()},
                if(room.hostId==room.selfId && !controlsBusy && state.connected)({model.action(JSONObject().put("type","nextHand"))}) else null,
                note=if(room.classic)room.players.joinToString(" · ") { "${it.name}: ${room.totals[it.id] ?: 0} total won" } else "")
        }
        return
    }
    ScreenColumn(spacing = 22.dp) {
        if (!inMatch) {
            Text("Play with friends", style = MaterialTheme.typography.headlineLarge)
            Muted("Private rooms · 2–6 players · Internet required")
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.pendingAction?.let { label -> Panel(Modifier.fillMaxWidth()) {
            Text("Waiting for $label confirmation", style = MaterialTheme.typography.titleMedium)
            Muted("Your move is saved privately on this device. Reconnecting will confirm the same request; do not submit another move.")
            if (!state.authExpired) OutlinedButton(model::retryPending, enabled = !state.busy) { Text("Retry confirmation") }
        } }
        if (state.authExpired) {
            var endSession by remember { mutableStateOf(false) }
            Panel(Modifier.fillMaxWidth()) {
                Text("Your private session expired", style = MaterialTheme.typography.titleMedium)
                Muted("An unconfirmed move may already have been applied. Ending this session loses access to its seats; the match continues on the server.")
                TextButton({ endSession = true }, enabled = !state.busy) { Text("End expired session") }
            }
            if (endSession) AlertDialog(onDismissRequest = { endSession = false }, title = { Text("End this expired session?") },
                text = { Text("Your old seats and any unconfirmed move will no longer be recoverable from this device. Offline scorekeeper games remain unchanged.") },
                confirmButton = { TextButton({ endSession = false; model.resetSession() }) { Text("End session") } },
                dismissButton = { TextButton({ endSession = false }) { Text("Cancel") } })
        }
        state.error?.let { message ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp)) { Text(message, color = MaterialTheme.colorScheme.onErrorContainer); TextButton(model::dismissError) { Text("Dismiss") } }
        } }
        state.invitation?.let { invitation ->
            Panel(Modifier.fillMaxWidth()) {
                Text("Room invitation · ${invitation.code}",style=MaterialTheme.typography.titleMedium)
                Text("Game service: ${invitation.server}")
                if(state.playerId!=null && state.server.trimEnd('/')!=invitation.server)
                    Text("This invitation uses a different service. Finish your current game and choose a different player session to connect there.")
                TextButton(model::dismissInvitation) { Text("Dismiss invitation") }
            }
        }
        when {
            state.playerId == null -> SessionForm(state.copy(server=state.invitation?.server ?: state.server), model::createSession)
            state.room == null -> {
                Text("Playing as ${state.name}", style = MaterialTheme.typography.titleMedium)
                OutlinedButton({ editProfile = true }, enabled = !controlsBusy) {
                    PlayerPicture(state.name, state.avatar, Modifier.size(32.dp))
                    Spacer(Modifier.width(8.dp)); Text("Edit player profile")
                }
                Button({ model.createRoom(true) }, enabled = !controlsBusy, modifier = Modifier.fillMaxWidth()) { Text("Create Classic Rummy room") }
                Button({ model.createRoom() }, enabled = !controlsBusy, modifier = Modifier.fillMaxWidth()) { Text("Create 13-card Points room") }
                var code by rememberSaveable(state.invitationId) { mutableStateOf(
                    state.invitation?.takeIf { it.server==state.server.trimEnd('/') }?.code ?: state.savedRoom) }
                OutlinedTextField(code, { code = it.uppercase(java.util.Locale.ROOT).filter(Char::isLetterOrDigit).take(6) },
                    label = { Text("Room code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button({ model.joinRoom(code) }, enabled = !controlsBusy && code.length == 6, modifier = Modifier.fillMaxWidth()) { Text("Join room") }
                if (state.savedRoom.isNotEmpty()) OutlinedButton({ model.joinRoom(state.savedRoom) }, enabled = !controlsBusy) { Text("Resume ${state.savedRoom}") }
                var reset by remember { mutableStateOf(false) }
                TextButton({ reset = true }, enabled = !controlsBusy) { Text("Use a different player session") }
                if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Forget this private session?") },
                    text = { Text("You will lose the credential needed to return to your existing seats, including rooms you created. Your offline scorekeeper games stay on this device.") },
                    confirmButton = { TextButton({ reset = false; model.resetSession() }) { Text("Forget session") } },
                    dismissButton = { TextButton({ reset = false }) { Text("Cancel") } })
                Muted("Your private session restores your seat on this device. Room codes are invitations; the room creator approves new guests.")
            }
            else -> {
                val room = state.room!!
                if (inMatch) {
                    Muted("Room ${room.code} · ${if (state.connected) "${room.players.size}/6 seats" else "Reconnecting…"}")
                } else RoomHeader(room, state.connected,state.server)
                OutlinedButton({ editProfile = true }, enabled = !controlsBusy) { Text("Edit player profile") }
                if (room.phase == "lobby") Lobby(room, controlsBusy || !state.connected, model::action, model::closeRoom)
                else Table(room, controlsBusy || !state.connected, model::action)
                var leave by remember { mutableStateOf(false) }
                TextButton({ leave = true }, enabled = !controlsBusy) { Text("Return to rooms") }
                if (leave) AlertDialog(onDismissRequest = { leave = false }, title = { Text("Keep your seat?") },
                    text = { Text("This returns to the room menu and keeps your seat for reconnection. It does not drop you from an active match.") },
                    confirmButton = { TextButton({ leave = false; model.forgetRoom() }) { Text("Return to rooms") } },
                    dismissButton = { TextButton({ leave = false }) { Text("Stay") } })
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable private fun SessionForm(state: OnlineState, connect: (String, String) -> Unit) {
    var name by rememberSaveable(state.name) { mutableStateOf(state.name) }
    var server by rememberSaveable(state.server,state.invitationId) { mutableStateOf(state.server) }
    val focusManager=androidx.compose.ui.platform.LocalFocusManager.current
    Panel(Modifier.fillMaxWidth()) {
        Text("Choose your table name", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it.take(24) }, label = { Text("Player name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (BuildConfig.DEBUG || BuildConfig.ONLINE_SERVER_URL.isBlank()) OutlinedTextField(server, { server = it },
            label = { Text("Trusted game server HTTPS address") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions=KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Uri,
                imeAction=androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions=KeyboardActions(onDone={focusManager.clearFocus()}))
        Muted("Your name and game moves are sent to the game service. Local scorekeeper games are not uploaded.")
        if(server.isBlank()) Muted("Enter the HTTPS address provided by your room host. The game service must be deployed before friends can connect.")
        var confirm by remember { mutableStateOf(false) }
        Button({ confirm=true }, enabled = !state.busy && name.isNotBlank() && server.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Continue") }
        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Connect to game service?")},
            text={Text("Connect to $server and share your player name and moves with this service. Use an address you trust.")},
            confirmButton={TextButton({confirm=false;connect(name,server)}){Text("Connect")}},
            dismissButton={TextButton({confirm=false}){Text("Cancel")}})
    }
}

@Composable private fun RoomHeader(room: OnlineRoom, connected: Boolean, server: String) {
    val context = LocalContext.current
    Panel(Modifier.fillMaxWidth()) {
        Text("Room ${room.code}", style = MaterialTheme.typography.headlineMedium)
        Muted(if (connected) "Connected · ${room.players.size}/${room.playerLimit} seats" else "Connection interrupted · Reconnecting…")
        if (room.phase == "lobby") TextButton({
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "Join my RummyScore room: ${room.code}. Game service: $server.\n${roomInvitationLink(server,room.code)}\nOpen Play with friends, connect to this service, and enter the code. Internet required.")
            }, "Share room code"))
        }) { Text("Share room code") }
        val clipboard=androidx.compose.ui.platform.LocalClipboardManager.current
        TextButton({clipboard.setText(androidx.compose.ui.text.AnnotatedString(room.code))}) { Text("Copy room code") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Lobby(room: OnlineRoom, busy: Boolean, action: (JSONObject) -> Unit, closeRoom: () -> Unit) {
    val self = room.players.first { it.id == room.selfId }
    val host = room.hostId == room.selfId
    var remove by remember { mutableStateOf<OnlineSeat?>(null) }
    var close by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    Text("Lobby", style = MaterialTheme.typography.titleLarge)
    Text(if(room.classic)"Classic Rummy" else "13-card Points Rummy")
    if(host) {
        Text("Player limit · ${room.playerLimit}")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            (2..6).forEach { limit ->
                FilterChip(selected=room.playerLimit==limit,enabled=!busy && limit>=room.players.size,
                    onClick={action(move("configure").put("playerLimit",limit))},label={Text(limit.toString())})
            }
        }
    }
    room.players.forEachIndexed { index, player ->
        Panel(Modifier.fillMaxWidth()) {
            PlayerPicture(player.name, player.avatar, Modifier.size(40.dp))
            Text("${index + 1}. ${player.name}${if (player.id == room.selfId) " · You" else ""}${if (player.id == room.hostId) " · Room creator" else ""}", style = MaterialTheme.typography.titleMedium)
            Muted(when { !player.approved -> "Waiting for approval"; player.ready -> "Ready to play"; else -> "Not ready yet" })
            Muted(if(player.online)"Connected" else "Reconnecting")
            if (host && player.id != room.selfId) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!player.approved) Button({ action(move("approve").put("playerId", player.id)) }, enabled = !busy) { Text("Approve ${player.name}") }
                OutlinedButton({ remove = player }, enabled = !busy) { Text("Remove ${player.name}") }
            }
        }
    }
    if (self.approved) Button({ action(move("ready").put("ready", !self.ready)) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (self.ready) "Cancel readiness" else "I'm ready") }
    else Muted("Wait for the room creator to approve your seat.")
    if (host) {
        Muted(when {
            room.players.size < 2 -> "Invite at least one friend using the room code. Online Rummy needs 2–6 players."
            room.players.any { !it.approved } -> "Approve the guests waiting for a seat before starting."
            room.players.any { !it.ready } -> "Waiting for every player to tap I'm ready."
            else -> "Everyone is ready. You can start the game."
        })
        Button({ action(move("start")) }, enabled = !busy && room.players.size >= 2 && room.players.all { it.approved && it.ready }, modifier = Modifier.fillMaxWidth()) { Text("Start Rummy") }
    }
    if (host) TextButton({ close = true }, enabled = !busy) { Text("Close this room") }
    else OutlinedButton({leave=true},enabled=!busy) { Text("Leave room") }
    if(leave) AlertDialog(onDismissRequest={leave=false},title={Text("Leave this lobby?")},
        text={Text("Your lobby seat will be removed. You can request to join again using the room code.")},
        confirmButton={TextButton({leave=false;action(move("leave"))}){Text("Leave room")}},
        dismissButton={TextButton({leave=false}){Text("Cancel")}})
    if (close) AlertDialog(onDismissRequest = { close = false }, title = { Text("Close this lobby?") },
        text = { Text("All guests will be disconnected and this room code will stop working.") },
        confirmButton = { TextButton({ close = false; closeRoom() }) { Text("Close room") } },
        dismissButton = { TextButton({ close = false }) { Text("Cancel") } })
    if (room.classic) Muted("Classic Rummy ? Sets, runs and laying off ? Ace low") else Muted("13-card Points · Two decks · At least two sequences, including one pure sequence. All players must be approved and ready.")
    if (!room.classic) Muted("Each whole turn lasts ${room.turnMs / 1000} seconds. A timeout drops that player for 40 points. Server restart recovery grants at least ${room.restartGraceMs / 1000} seconds.")
    remove?.let { target -> AlertDialog(onDismissRequest = { remove = null }, title = { Text("Remove ${target.name}?") },
        text = { Text("Their lobby seat will be removed.") }, confirmButton = { TextButton({ remove = null; action(move("remove").put("playerId", target.id)) }) { Text("Remove") } },
        dismissButton = { TextButton({ remove = null }) { Text("Cancel") } }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Table(room: OnlineRoom, busy: Boolean, action: (JSONObject) -> Unit) {
    val game = room.game ?: return
    val turnName = room.players.firstOrNull { it.id == game.turnId }?.name ?: "Player"
    val mine = game.turnId == room.selfId && room.phase == "playing"
    var selected by rememberSaveable(room.code) { mutableStateOf<String?>(null) }
    var byRank by rememberSaveable(room.code) { mutableStateOf(false) }
    var assignments by rememberSaveable(room.code) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(game.hand) {
        assignments = assignments.filterKeys { it in game.hand }
        if (selected !in game.hand) selected = null
    }
    val groups = (1..4).map { number -> game.hand.filter { it != selected && assignments[it] == number } }.filter { it.isNotEmpty() }
    val canDeclare = mine && game.stage == "discard" && selected != null && game.hand.size == 14 &&
        game.hand.filter { it != selected }.all { (assignments[it] ?: 0) > 0 } && groups.size >= 2
    var confirm by remember { mutableStateOf<String?>(null) }
    val table: @Composable (Boolean) -> Unit = { wide ->
        if (room.phase == "finished") {
            Text("${room.players.firstOrNull { it.id == game.winnerId }?.name ?: "Player"} wins", style = MaterialTheme.typography.headlineMedium)
        } else Text(if (mine) "Your turn · ${if (game.stage == "draw") "Draw a card" else "Discard or declare"}" else "$turnName's turn", style = MaterialTheme.typography.titleLarge)
        room.eventKind?.let { kind ->
            if (kind == "server_resumed") Muted("The server recovered this match. Use the current deadline below.")
            if (kind == "turn_timed_out") Muted("${room.players.firstOrNull { it.id == room.eventPlayerId }?.name ?: "A player"} timed out and dropped for 40 points.")
        }
        if (room.phase == "playing" && room.deadlineAt != null) TurnClock(room)
    }
    val hand: @Composable (Boolean) -> Unit = { wide ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            val playerName = room.players.first { it.id == room.selfId }.name
            Text("$playerName · Your hand · ${game.hand.size} cards", Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            TextButton({ byRank = !byRank }) { Text(if (byRank) "Sort by suit" else "Sort by rank") }
        }
        if (room.phase == "playing" && mine && game.stage == "discard") {
            Button({ action(move("discard").put("cardId", selected)) }, enabled = selected != null && !busy, modifier = Modifier.fillMaxWidth()) {
                Text("Discard selected card")
            }
        }
        val sorted = game.hand.sortedWith(compareBy<String> { assignments[it] ?: 0 }.thenBy { if (byRank) it.split(':')[2].toInt() else it.split(':')[1].first().code }.thenBy { it.split(':')[2].toInt() }.thenBy { it })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(if (wide) 4.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sorted.forEach { id ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RealPlayingCard(id, if (wide) Modifier.size(48.dp, 68.dp) else Modifier.size(66.dp, 92.dp), selected = selected == id,
                        description = "${cardLabel(id)}, ${assignments[id]?.let { "Group $it" } ?: "Ungrouped"}, copy ${id.substringBefore(':').toInt() + 1}${if (selected == id) ", selected" else ""}",
                        onClick = { selected = if (selected == id) null else id })
                    Text(listOfNotNull(assignments[id]?.let { "G$it" }, if (id.split(':')[2].toInt() in listOf(0, game.wildRank)) "Wild" else null)
                        .joinToString(" · ").ifBlank { "—" }, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        selected?.let { id ->
            Text("Selected: ${cardLabel(id)}", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..4).forEach { group -> OutlinedButton({ assignments = assignments + (id to group) }) { Text("Group $group") } }
                TextButton({ assignments = assignments - id }) { Text("Ungroup") }
            }
        }
        if (room.phase == "playing") {
            OutlinedButton({ confirm = "declare" }, enabled = canDeclare && !busy, modifier = Modifier.fillMaxWidth()) { Text("Declare with selected discard") }
            Muted("Assign your remaining 13 cards to groups before declaring. You need two sequences, including one pure sequence. An invalid declaration costs 80 points.")
            TextButton({ confirm = "drop" }, enabled = mine && game.stage == "draw" && !busy) { Text("Drop this round · 40 points") }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 540.dp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            table(wide)
            RummyTableBoard(
                room,
                canDraw = mine && game.stage == "draw" && !busy,
                handContent = { hand(wide) }
            ) { source -> action(move("draw").put("source", source)) }
            Muted("Joker indicator: ${cardLabel(game.indicator)} · Wild rank: ${rankLabel(game.wildRank)}")
        }
    }
    if (confirm != null) {
        val declaring = confirm == "declare"
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(if (declaring) "Declare this hand?" else "Drop this round?") },
            text = { Text(if (declaring) "Your grouped 13 cards will be checked by the server. An invalid declaration costs 80 points and ends your participation in this round." else "You will receive 40 points and stop playing this round.") },
            confirmButton = { TextButton({
                confirm = null
                if (declaring) action(move("declare").put("cardId", selected).put("groups", JSONArray(groups.map { JSONArray(it) })))
                else action(move("drop"))
            }) { Text(if (declaring) "Declare" else "Drop") } }, dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
    }
}
internal fun rankLabel(rank: Int) = when(rank) {1 -> "A";11 -> "J";12 -> "Q";13 -> "K";else -> rank.toString()}

@Composable private fun TurnClock(room: OnlineRoom) {
    val deadline = room.deadlineAt ?: return
    val owner = LocalLifecycleOwner.current
    val received = remember(deadline, room.serverNow) { SystemClock.elapsedRealtime() }
    var remaining by remember(deadline, room.serverNow) { mutableLongStateOf(RecoveryRules.remainingMillis(deadline, room.serverNow, 0)) }
    LaunchedEffect(deadline, room.serverNow, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                remaining = RecoveryRules.remainingMillis(deadline, room.serverNow, SystemClock.elapsedRealtime() - received)
                delay(1000)
            }
        }
    }
    Text(if (remaining > 0) "Time left: ${(remaining + 999) / 1000}s · Timeout: drop, 40 points" else "Waiting for the server to confirm the timeout…",
        style = MaterialTheme.typography.titleMedium)
}
