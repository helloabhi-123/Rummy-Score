package com.rummyscore.domain

import kotlinx.coroutines.flow.Flow

enum class GameFormat(val label: String, val poolLimit: Int?) {
    POINTS("Points Rummy", null), POOL_101("Pool 101", 101), POOL_201("Pool 201", 201), CUSTOM("Custom", null)
}
data class Player(val id: String, val name: String, val color: Int)
data class Round(val number: Int, val scores: Map<String, Int>, val winnerId: String)
data class PoolReentry(val playerId: String, val afterRound: Int, val startingTotal: Int)
data class Game(
    val id: String, val name: String, val format: GameFormat,
    val players: List<Player>, val rounds: List<Round> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(), val completed: Boolean = false,
    val maxScore: Int = 80,
    val customPoolLimit: Int? = null,
    val rulesVersion: Int = 1,
    val reentries: List<PoolReentry> = emptyList()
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

    fun standings(game: Game): List<Standing> =
        replay(game, game.rounds.sortedBy { it.number }, validate = false)
            .sortedWith(compareBy<Standing> { it.eliminatedRound != null }
                .thenByDescending { it.eliminatedRound ?: Int.MAX_VALUE }.thenBy { it.total })

    fun reentryStartingTotal(game: Game): Int? {
        if (game.format != GameFormat.POOL_101) return null
        val standings = standings(game)
        val active = standings.filter { it.eliminatedRound == null }
        if (game.completed && active.size != 1) return null
        return nextPoolTotal(game, active)
    }

    private fun nextPoolTotal(game: Game, active: List<Standing>): Int? {
        val highest = active.maxOfOrNull { it.total } ?: return null
        return (highest + 1).takeIf { it < requireNotNull(game.poolLimit) }
    }

    fun validateHistory(game: Game, rounds: List<Round>) {
        require(game.reentries.isEmpty() || game.format == GameFormat.POOL_101) {
            "Re-entry is only available in Pool 101."
        }
        val roundNumbers = rounds.map { it.number }.toSet()
        require(game.reentries.all { it.afterRound in roundNumbers }) {
            "A saved re-entry depends on this round."
        }
        replay(game, rounds, validate = true)
    }

    private fun replay(game: Game, rounds: List<Round>, validate: Boolean): List<Standing> {
        val standings = game.players.associate { it.id to Standing(it, 0, null) }.toMutableMap()
        val reentriesByRound = game.reentries.groupBy { it.afterRound }
        val limit = game.poolLimit
        rounds.forEach { round ->
            if (validate) {
                val eligible = standings.values.filter { it.eliminatedRound == null }.map { it.player.id }.toSet()
                require(eligible.size >= 2 && round.scores.keys == eligible) {
                    "Saved round ${round.number} conflicts with Pool eligibility after this change. Remove conflicting later rounds first."
                }
                require(round.winnerId in eligible && round.scores[round.winnerId] == 0 &&
                    round.scores.values.all { it in 0..game.maxScore }) {
                    "Check the winner and scores for round ${round.number}."
                }
            }
            round.scores.forEach scoreLoop@{ (id, score) ->
                val standing = standings[id] ?: return@scoreLoop
                val total = standing.total + score
                val eliminated = standing.eliminatedRound ?: round.number.takeIf { limit != null && total >= limit }
                standings[id] = standing.copy(total = total, eliminatedRound = eliminated)
            }
            reentriesByRound[round.number].orEmpty().forEach { entry ->
                val standing = standings[entry.playerId]
                if (validate) {
                    val active = standings.values.filter { it.eliminatedRound == null }
                    require(standing?.eliminatedRound != null && entry.startingTotal == nextPoolTotal(game, active)) {
                        "This change conflicts with a saved re-entry after round ${round.number}."
                    }
                }
                if (standing != null) standings[entry.playerId] = standing.copy(total = entry.startingTotal, eliminatedRound = null)
            }
        }
        return standings.values.toList()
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
    suspend fun reenterPlayer(gameId: String, playerId: String, expectedStartingTotal: Int)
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
