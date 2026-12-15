package com.rummyscore.app

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rummyscore.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AppUiState(
    val games: List<GameSummary> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val game: Game? = null,
    val gameLoading: Boolean = false,
    val loadError: String? = null
)

private data class SummaryLoad(val games: List<GameSummary> = emptyList(), val loading: Boolean = true, val error: String? = null)
private data class GameLoad(val game: Game? = null, val loading: Boolean = false, val error: String? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class RummyScoreViewModel(private val repository: GameRepository, private val settings: SettingsRepository) : ViewModel() {
    private val state = MutableStateFlow(AppUiState())
    private val selectedGame = MutableStateFlow<String?>(null)
    private val reload = MutableStateFlow(0)
    private val summaries = reload.flatMapLatest {
        repository.games.map { SummaryLoad(games = it, loading = false) }
            .onStart { emit(SummaryLoad()) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(SummaryLoad(loading = false, error = "Unable to load saved games. Check available storage, then retry."))
            }
    }
    private val details = combine(selectedGame, reload) { id, _ -> id }.flatMapLatest { id ->
        if (id == null) flowOf(GameLoad())
        else repository.observeGame(id).map { GameLoad(game = it) }
            .onStart { emit(GameLoad(loading = true)) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(GameLoad(error = "Unable to load this game. Check available storage, then retry."))
            }
    }
    val uiState = combine(state, summaries, details) { ui, summary, detail ->
        ui.copy(games = summary.games, loading = summary.loading, game = detail.game,
            gameLoading = detail.loading, loadError = detail.error ?: summary.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppUiState())
    val theme = reload.flatMapLatest {
        settings.theme.catch { error ->
            if (error is CancellationException) throw error
            state.update { it.copy(error = "Unable to load appearance preferences. Retry from the saved-games error message or reopen the app.") }
            emit(ThemeMode.SYSTEM)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    val gamePreferences = reload.flatMapLatest {
        settings.gamePreferences.catch { error ->
            if (error is CancellationException) throw error
            emit(GamePreferences())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GamePreferences())

    fun setGamePreferences(value: GamePreferences) = perform { settings.setGamePreferences(value) }

    fun selectGame(id: String?) { selectedGame.value = id }
    fun retryLoads() { reload.update { it + 1 } }
    fun dismissError() { state.update { it.copy(error = null) } }
    private fun perform(action: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try { action() }
            catch (error: CancellationException) { throw error }
            catch (error: IllegalArgumentException) { state.update { it.copy(error = error.message ?: "Check the entered values and try again.") } }
            catch (error: Exception) { state.update { it.copy(error = "Unable to save changes. Check available storage and try again.") } }
            finally { state.update { it.copy(busy = false) } }
        }
    }
    fun create(name: String, format: GameFormat, names: List<String>, cap: Int, customPoolLimit: Int?, onCreated: (String) -> Unit) = perform {
        onCreated(repository.create(name, format, names, cap, customPoolLimit))
    }
    fun saveRound(id: String, scores: Map<String, Int>, winnerId: String, expectedRoundNumber: Int, onSaved: () -> Unit) = perform {
        repository.addRound(id, scores, winnerId, expectedRoundNumber)
        onSaved()
    }
    fun changeRound(game: Game, number: Int, replacement: Round?, onSaved: () -> Unit = {}) = perform {
        repository.changeRound(game, number, replacement)
        onSaved()
    }
    fun importGame(resolver: ContentResolver, uri: Uri) = perform {
        repository.restoreGame(GameBackup.read(resolver, uri))
        state.update { it.copy(error = "Game imported as a separate copy.") }
    }
    fun exportGame(resolver: ContentResolver, uri: Uri, gameId: String) = perform {
        val game = requireNotNull(repository.observeGame(gameId).first()) { "This game is no longer available." }
        GameBackup.write(resolver, uri, game)
        state.update { it.copy(error = "Game backup exported.") }
    }
    fun removePlayer(id: String, playerId: String) = perform { repository.removePlayer(id, playerId) }
    fun reenterPlayer(id: String, playerId: String, startingTotal: Int) =
        perform { repository.reenterPlayer(id, playerId, startingTotal) }
    fun complete(id: String, completed: Boolean) = perform { repository.setCompleted(id, completed) }
    fun delete(id: String) = perform { repository.delete(id) }
    fun clear() = perform { repository.clear() }
    fun setTheme(mode: ThemeMode) = perform { settings.setTheme(mode) }

    class Factory(private val app: RummyScoreApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(RummyScoreViewModel::class.java))
            return RummyScoreViewModel(app.games, app.settings) as T
        }
    }
}
