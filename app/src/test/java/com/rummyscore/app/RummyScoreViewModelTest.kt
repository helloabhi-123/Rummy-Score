package com.rummyscore.app

import androidx.lifecycle.viewModelScope
import com.rummyscore.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RummyScoreViewModelTest {
    @Before fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private class Repository : GameRepository {
        var failLoad = false
        var saves = 0
        var observedId: String? = null
        val sample = GameSummary("g", "Sample", GameFormat.POINTS, 1, false, 2, 0)
        override val games: Flow<List<GameSummary>> = flow {
            check(!failLoad) { "Internal storage failure details must stay private" }
            emit(listOf(sample))
        }
        override fun observeGame(gameId: String): Flow<Game?> {
            observedId = gameId
            return flowOf(Game(gameId, "Sample", GameFormat.POINTS, listOf(Player("a", "A", 0), Player("b", "B", 1))))
        }
        override suspend fun create(name: String, format: GameFormat, names: List<String>, maxScore: Int, customPoolLimit: Int?) = "g"
        override suspend fun addRound(gameId: String, scores: Map<String, Int>, winnerId: String, expectedRoundNumber: Int) {
            saves++
            delay(100)
        }
        override suspend fun restoreGame(game: Game) = "copy"
        override suspend fun changeRound(game: Game, number: Int, replacement: Round?) {}
        override suspend fun removePlayer(gameId: String, playerId: String) {}
        override suspend fun reenterPlayer(gameId: String, playerId: String, expectedStartingTotal: Int) {}
        override suspend fun setCompleted(gameId: String, completed: Boolean) {}
        override suspend fun delete(gameId: String) {}
        override suspend fun clear() {}
    }
    private class Settings : SettingsRepository {
        override val gamePreferences = MutableStateFlow(GamePreferences())
        override suspend fun setGamePreferences(value: GamePreferences) { gamePreferences.value = value }
        override val theme = MutableStateFlow(ThemeMode.SYSTEM)
        override suspend fun setTheme(mode: ThemeMode) { theme.value = mode }
    }

    @Test fun repeatedSaveWhileBusySubmitsOnlyOnce() = runTest {
        val repository = Repository()
        val model = RummyScoreViewModel(repository, Settings())
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        try {
            runCurrent()
            var callbacks = 0
            repeat(2) { model.saveRound("g", mapOf("a" to 0, "b" to 10), "a", 1) { callbacks++ } }
            runCurrent()
            assertEquals(1, repository.saves)
            assertTrue(model.uiState.value.busy)
            advanceTimeBy(100)
            runCurrent()
            assertEquals(1, callbacks)
            assertFalse(model.uiState.value.busy)
        } finally { collection.cancel(); model.viewModelScope.cancel() }
    }

    @Test fun failedObservationCanBeRetriedWithoutExposingInternalErrors() = runTest {
        val repository = Repository().apply { failLoad = true }
        val model = RummyScoreViewModel(repository, Settings())
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        try {
            runCurrent()
            assertFalse(model.uiState.value.loading)
            assertNotNull(model.uiState.value.loadError)
            assertFalse(model.uiState.value.loadError!!.contains("Internal"))
            repository.failLoad = false
            model.retryLoads()
            runCurrent()
            assertNull(model.uiState.value.loadError)
            assertEquals("g", model.uiState.value.games.single().id)
        } finally { collection.cancel(); model.viewModelScope.cancel() }
    }

    @Test fun detailIsObservedOnlyAfterSelectionAndClearedOnExit() = runTest {
        val repository = Repository()
        val model = RummyScoreViewModel(repository, Settings())
        val collection = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.uiState.collect() }
        try {
            runCurrent()
            assertNull(repository.observedId)
            model.selectGame("g")
            runCurrent()
            assertEquals("g", model.uiState.value.game!!.id)
            model.selectGame(null)
            runCurrent()
            assertNull(model.uiState.value.game)
        } finally { collection.cancel(); model.viewModelScope.cancel() }
    }
}
