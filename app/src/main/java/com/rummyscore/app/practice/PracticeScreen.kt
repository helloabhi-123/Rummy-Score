package com.rummyscore.app.practice

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rummyscore.app.online.*
import com.rummyscore.app.ui.components.GameResultsDialog
import com.rummyscore.app.ui.components.ResultPlayer
import com.rummyscore.app.ui.components.ImmersiveGameWindow

@Composable internal fun PracticeScreen(onBack: () -> Unit, onOnline: () -> Unit, onScorekeeper: () -> Unit) {
    val activity=LocalView.current.context as ComponentActivity
    val model=remember(activity){ViewModelProvider(activity)[PracticeModel::class.java]}
    val state by model.state.collectAsStateWithLifecycle()
    var atTable by rememberSaveable { mutableStateOf(false) }
    var choosingGame by rememberSaveable { mutableStateOf(false) }
    val game=state.game
    val playing=atTable && game!=null
    ImmersiveGameWindow(playing)
    var resultClosed by rememberSaveable(game?.id) { mutableStateOf(false) }
    var manualResults by rememberSaveable(game?.id) { mutableStateOf(false) }
    val resultPreferences=remember(activity) { activity.getSharedPreferences("practice_result_views_v1",0) }
    DisposableEffect(activity,playing) {
        val previous=activity.requestedOrientation
        if(playing)activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { if(playing && !activity.isChangingConfigurations)activity.requestedOrientation=previous }
    }
    if(playing && game!=null) {
        val room=OnlineRoom(game.id,1,if(game.winner==null)"playing" else "finished","you","you",listOf(
            OnlineSeat("you","You",true,true,true,game.human.size,false,game.winner?.let { if(it=="you")0 else game.penalty },"logo"),
            OnlineSeat("computer","Computer · Easy",true,true,true,game.computer.size,false,game.winner?.let { if(it=="computer")0 else game.penalty },"king")
        ),OnlineGame(game.human,game.indicator,game.wildRank,game.discard.lastOrNull(),game.stock.size,game.turn,game.stage,game.winner))
        ImmersiveRummyTable(OnlineState(room=room,playerId="you",name="You",busy=state.busy,connected=true,error=state.error,
            pendingAction=if(state.error!=null && game.turn=="computer")"computer turn" else null),
            model::action,model::retry,model::dismiss,{atTable=false},{atTable=false},{},{},practice=true,practiceCoins=state.balance,
            onResults={resultClosed=false;manualResults=true},
            onChangeGame = { choosingGame = true })
        if(game.winner!=null && !resultClosed && (!resultPreferences.getBoolean(game.id,false) || manualResults)) {
            val humanWon=game.winner=="you"
            val closeResult:()->Unit = {
                resultClosed=true
                manualResults=false
                resultPreferences.edit().putBoolean(game.id,true).apply()
            }
            GameResultsDialog(if(humanWon)"Congratulations! You Win!" else "Computer Wins!",
                "${game.reason} · ${game.penalty} penalty points",
                listOf(
                    ResultPlayer("You",if(humanWon)0 else game.penalty,if(humanWon)"Winner" else "Finished",game.human,avatar="logo"),
                    ResultPlayer("Computer",if(humanWon)game.penalty else 0,if(humanWon)"Finished" else "Winner",game.computer,avatar="king")
                ).sortedWith(compareBy<ResultPlayer> { it.status!="Winner" }.thenBy { it.points }),
                closeResult,{ choosingGame = true },
                if(state.busy)null else ({model.playAgain()}),
                "Demo coin change: ${if(state.change>=0)"+" else ""}${state.change} · Balance: ${state.balance}",
                dashboardLabel = "Change game")
        }
        if (choosingGame) {
            fun leaveTable(next: () -> Unit) {
                choosingGame = false
                atTable = false
                next()
            }
            PracticeGamePicker(
                unfinished = game.winner == null,
                onPractice = { leaveTable {} },
                onOnline = { leaveTable(onOnline) },
                onScorekeeper = { leaveTable(onScorekeeper) },
                onDismiss = { choosingGame = false },
            )
        }
        return
    }
    PracticeMenu(
        state = state,
        onBack = onBack,
        onStart = { model.start(); atTable = true },
        onResume = { atTable = true },
        onRefill = model::refill,
        onReview = { atTable = true; resultClosed = true },
        onRetry = model::retry,
    )
}

@Composable
internal fun PracticeGamePicker(
    unfinished: Boolean,
    onPractice: () -> Unit,
    onOnline: () -> Unit,
    onScorekeeper: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.widthIn(max = 550.dp).fillMaxWidth(.92f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        title = { Text("Change game") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (unfinished) Text("Your practice hand is saved. You can resume it from the practice menu.")
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val destinations = listOf(
                        "Practice menu" to onPractice,
                        "Play with friends" to onOnline,
                        "Open scorekeeper" to onScorekeeper,
                    )
                    if (maxWidth >= 400.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            destinations.forEach { (label, navigate) ->
                                OutlinedButton(navigate, Modifier.weight(1f)) { Text(label) }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            destinations.forEach { (label, navigate) ->
                                OutlinedButton(navigate, Modifier.fillMaxWidth()) { Text(label) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Stay at table") } },
    )
}
