package com.rummyscore.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.rummyscore.app.R
import com.rummyscore.app.online.OnlineScreen
import com.rummyscore.app.online.OnlineViewModel
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import android.app.Activity
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.rummyscore.app.RummyScoreViewModel
import com.rummyscore.app.ui.feature.*
import com.rummyscore.app.ui.theme.RummyScoreTheme
import com.rummyscore.domain.ThemeMode
import com.rummyscore.domain.Round

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun RummyScoreApp(model: RummyScoreViewModel, onlineModel: OnlineViewModel) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val theme by model.theme.collectAsStateWithLifecycle()
    val preferences by model.gamePreferences.collectAsStateWithLifecycle()
    val onlineState by onlineModel.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    val toolbarHeight = 64.dp * LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val dark = theme == ThemeMode.DARK || (theme == ThemeMode.SYSTEM && isSystemInDarkTheme())
    SideEffect {
        val activity = view.context as? Activity
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    RummyScoreTheme(dark) {
        val nav = rememberNavController()
        LaunchedEffect(onlineState.invitationId) {
            if(onlineState.invitation!=null) nav.navigate("online") { launchSingleTop=true }
        }
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route ?: "home"
        val mainPage = route in listOf("home", "history", "settings")
        val playing = route == "practice" || (route == "online" && onlineState.room?.game != null)
        val selectedId = entry?.arguments?.getString("id")
        LaunchedEffect(selectedId) { model.selectGame(selectedId) }
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(state.error) { state.error?.let { snackbar.showSnackbar(it); model.dismissError() } }
        Scaffold(containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                if (!playing) {
                TopAppBar(expandedHeight = toolbarHeight, title = {
                    Text("RummyScore", modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge)
                }, navigationIcon = {
                    if (!mainPage) IconButton({ nav.popBackStack() }) { Icon(Icons.Outlined.ArrowBack, "Back") }
                    else Image(painterResource(R.drawable.rummyscore_launcher), null,
                        Modifier.padding(start = 8.dp, end = 8.dp).size(40.dp))
                },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
                }
            },
            bottomBar = {
                if (mainPage) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    listOf(Triple("home", "Home", Icons.Outlined.Home), Triple("history", "History", Icons.Outlined.History), Triple("settings", "Settings", Icons.Outlined.Tune)).forEach { (path, label, icon) ->
                        NavigationBarItem(selected = route == path, onClick = {
                            nav.navigate(path) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true }
                        }, icon = { Icon(icon, label) }, label = { Text(label) })
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
                Column {
                    state.loadError?.let { message ->
                        Row(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                            TextButton(model::retryLoads) { Text("Retry") }
                        }
                    }
                NavHost(nav, startDestination = "home", modifier = Modifier.weight(1f)) {
                    composable("home") { HomeScreen(state, onCreate = { nav.navigate("create") }, onGame = { nav.navigate("game/$it") }, onHistory = { nav.navigate("history") }, onOnline = { nav.navigate("online") }, onPractice = { nav.navigate("practice") }) }
                    composable("practice") {
                        com.rummyscore.app.practice.PracticeScreen(
                            onBack = { nav.popBackStack() },
                            onOnline = { nav.navigate("online") { popUpTo("home") } },
                            onScorekeeper = { nav.navigate("create") { popUpTo("home") } },
                        )
                    }
                    composable("online") { OnlineScreen(onlineModel, onBack = { nav.popBackStack() }) }
                    composable("create") { CreateGameScreen(state.busy, preferences) { name, format, names, cap, limit -> model.create(name, format, names, cap, limit) { id -> nav.navigate("game/$id") { popUpTo("home") } } } }
                    composable("history") { HistoryScreen(state, { nav.navigate("game/$it") }, model::delete) }
                    composable("settings") { SettingsScreen(theme, state.busy, model::setTheme, model::clear, preferences, model::setGamePreferences) { ImportGameButton(model, state.busy) } }
                    composable("game/{id}") { back ->
                        val id = back.arguments?.getString("id")
                        val game = state.game?.takeIf { it.id == id }
                        when {
                            state.loading || state.gameLoading -> CircularProgressIndicator(Modifier.padding(24.dp))
                            game != null -> GameScreen(game, state.busy, onRound = { nav.navigate("round/${game.id}") }, onComplete = { model.complete(game.id, it) }, onRemovePlayer = { model.removePlayer(game.id, it) },
                                onDashboard = { nav.popBackStack("home", false) },
                                onPlayAgain = { model.create(game.name, game.format, game.players.map { it.name }, game.maxScore, game.customPoolLimit) { id -> nav.navigate("game/$id") { popUpTo("home") } } },
                                onEditRound = { nav.navigate("edit/${game.id}/$it") },
                                onDeleteRound = { snapshot, number -> model.changeRound(snapshot, number, null) },
                                onReenterPlayer = { playerId, startingTotal -> model.reenterPlayer(game.id, playerId, startingTotal) },
                                export = { ExportGameButton(model, game, state.busy) })
                            else -> Text("This game is no longer available.", Modifier.padding(24.dp))
                        }
                    }
                    composable("edit/{id}/{number}") { back ->
                        val game = state.game?.takeIf { it.id == back.arguments?.getString("id") }
                        val number = back.arguments?.getString("number")?.toIntOrNull()
                        if (game == null || state.gameLoading) {
                            if (state.loadError == null) CircularProgressIndicator(Modifier.padding(24.dp))
                        } else {
                            val snapshot = remember(game.id, number) { game }
                            val round = snapshot.rounds.find { it.number == number }
                            when {
                                game != snapshot -> Text("The game changed. Return to the score table to edit again.", Modifier.padding(24.dp))
                                game.completed -> Text("Reopen this game before editing saved rounds.", Modifier.padding(24.dp))
                                round != null -> RoundEntryScreen(snapshot, state.busy, editing = round) { scores, winner ->
                                    model.changeRound(snapshot, round.number, Round(round.number, scores, winner)) { nav.popBackStack() }
                                }
                                else -> Text("Round unavailable.", Modifier.padding(24.dp))
                            }
                        }
                    }
                    composable("round/{id}") { back ->
                        val game = state.game?.takeIf { it.id == back.arguments?.getString("id") }
                        if (game != null) RoundEntryScreen(game, state.busy) { scores, winner -> model.saveRound(game.id, scores, winner, game.rounds.size + 1) {
                            if (preferences.sound) view.playSoundEffect(SoundEffectConstants.CLICK)
                            if (preferences.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            if (nav.currentBackStackEntry == back) nav.popBackStack()
                        } }
                    }
                }
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}
