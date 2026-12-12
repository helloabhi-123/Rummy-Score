package com.rummyscore.domain

import kotlinx.coroutines.flow.Flow

enum class GameFormat(val label: String, val poolLimit: Int?) {
    POINTS("Points Rummy", null), POOL_101("Pool 101", 101), POOL_201("Pool 201", 201), CUSTOM("Custom", null)
}
data class Player(val id: String, val name: String, val color: Int)
data class Round(val number: Int, val scores: Map<String, Int>, val winnerId: String)
data class Game(
    val id: String, val name: String, val format: GameFormat,
    val players: List<Player>, val rounds: List<Round> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(), val completed: Boolean = false,
    val maxScore: Int = 80,
    val customPoolLimit: Int? = null,
    val rulesVersion: Int = 1
) {
    val poolLimit: Int? get() = customPoolLimit ?: format.poolLimit
}
data class GameSummary(
    val id: String, val name: String, val format: GameFormat, val createdAt: Long,
    val completed: Boolean, val playerCount: Int, val roundCount: Int
)

data class Standing(val player: Player, val total: Int, val eliminatedRound: Int?)

object ScoringEngine {
    fun leaders(game: Game): List<Standing> {
        val eligible = standings(game).filter { it.eliminatedRound == null }
        val lowest = eligible.minOfOrNull { it.total } ?: return emptyList()
        return eligible.filter { it.total == lowest }
    }

    fun automaticallyComplete(game: Game): Boolean =
        game.poolLimit != null && game.rounds.isNotEmpty() &&
            standings(game).count { it.eliminatedRound == null } == 1

    fun standings(game: Game): List<Standing> {
        val rounds = game.rounds.sortedBy { it.number }
        return game.players.map { player ->
        var total = 0
        var eliminated: Int? = null
        rounds.forEach { round ->
            total += round.scores[player.id] ?: 0
            if (eliminated == null && game.poolLimit?.let { total >= it } == true) eliminated = round.number
        }
        Standing(player, total, eliminated)
    }.sortedWith(compareBy<Standing> { it.eliminatedRound != null }
        .thenByDescending { it.eliminatedRound ?: Int.MAX_VALUE }.thenBy { it.total })

    }

    fun validateHistory(game: Game, rounds: List<Round>) {
        val totals = game.players.associate { it.id to 0 }.toMutableMap()
        val eligible = totals.keys.toMutableSet()
        val limit = game.poolLimit
        rounds.forEach { round ->
            require(eligible.size >= 2 && round.scores.keys == eligible) {
                "Saved round ${round.number} conflicts with Pool eligibility after this change. Remove conflicting later rounds first."
            }
            require(round.winnerId in eligible && round.scores[round.winnerId] == 0 &&
                round.scores.values.all { it in 0..game.maxScore }) {
                "Check the winner and scores for round ${round.number}."
            }
            round.scores.forEach { (id, score) ->
                val total = totals.getValue(id) + score
                totals[id] = total
                if (limit != null && total >= limit) eligible.remove(id)
            }
        }
    }

    fun validateRound(game: Game, scores: Map<String, Int>, winnerId: String) {
        require(!game.completed) { "Reopen this game before entering scores." }
        val eligible = standings(game).filter { it.eliminatedRound == null }.map { it.player.id }.toSet()
        require(eligible.size >= 2) { "This game is ready to finish." }
        require(scores.keys == eligible) { "Enter a score for every active player." }
        require(winnerId in eligible) { "Select the round winner." }
        require(scores.values.all { it in 0..game.maxScore }) { "Scores must be between 0 and ${game.maxScore}." }
        require(scores[winnerId] == 0) { "The round winner must have zero points." }
    }
}

interface GameRepository {
    val games: Flow<List<GameSummary>>
    fun observeGame(gameId: String): Flow<Game?>
    suspend fun create(name: String, format: GameFormat, names: List<String>, maxScore: Int, customPoolLimit: Int? = null): String
    suspend fun restoreGame(game: Game): String
    suspend fun addRound(gameId: String, scores: Map<String, Int>, winnerId: String, expectedRoundNumber: Int)
    suspend fun changeRound(game: Game, number: Int, replacement: Round?)
    suspend fun removePlayer(gameId: String, playerId: String)
    suspend fun setCompleted(gameId: String, completed: Boolean)
    suspend fun delete(gameId: String)
    suspend fun clear()
}

enum class ThemeMode { SYSTEM, DARK, LIGHT }
data class GamePreferences(
    val playerCount: Int = 2,
    val format: GameFormat = GameFormat.POINTS,
    val sound: Boolean = false,
    val haptics: Boolean = false
)

interface SettingsRepository {
    val gamePreferences: Flow<GamePreferences>
    suspend fun setGamePreferences(value: GamePreferences)
    val theme: Flow<ThemeMode>
    suspend fun setTheme(mode: ThemeMode)
}
