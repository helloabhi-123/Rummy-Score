package com.rummyscore.data

import androidx.room.withTransaction
import com.rummyscore.domain.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import java.util.UUID

private fun StoredGame.toDomain() = Game(game.id, game.name, GameFormat.valueOf(game.format),
    players.sortedBy { it.position }.map { Player(it.id, it.name, it.color) },
    rounds.sortedBy { it.round.number }.map { Round(it.round.number, it.scores.associate { score -> score.playerId to score.points }, it.round.winnerId) },
    game.createdAt, game.completed, game.maxScore, game.customPoolLimit, game.rulesVersion,
    rounds.sortedBy { it.round.number }.flatMap { stored ->
        stored.reentries.sortedBy { it.position }.map { PoolReentry(it.playerId, stored.round.number, it.startingTotal) }
    })

class RoomGameRepository(private val db: RummyScoreDatabase) : GameRepository {
    private val dao = db.games()
    override val games = dao.observe().map { rows ->
        rows.map { GameSummary(it.id, it.name, GameFormat.valueOf(it.format), it.createdAt, it.completed, it.playerCount, it.roundCount) }
    }.flowOn(Dispatchers.Default)
    override fun observeGame(gameId: String) = dao.observeGame(gameId).map { it?.toDomain() }.flowOn(Dispatchers.Default)
    override suspend fun create(name: String, format: GameFormat, names: List<String>, maxScore: Int, customPoolLimit: Int?): String =
        restoreGame(Game("", name, format, names.mapIndexed { index, player -> Player(index.toString(), player, index) },
            maxScore = maxScore, customPoolLimit = customPoolLimit))

    override suspend fun restoreGame(game: Game): String {
        val name = game.name
        val format = game.format
        val players = game.players
        val names = players.map { it.name }
        val maxScore = game.maxScore
        val poolLimit = game.customPoolLimit
        require(game.rulesVersion == 1 && (poolLimit == null ||
            (format == GameFormat.CUSTOM && poolLimit in 1..10_000))) { "Unsupported scoring rules." }
        require(game.createdAt >= 0 && game.rounds.withIndex().all { it.value.number == it.index + 1 } &&
            players.map { it.id }.distinct().size == players.size) { "Invalid game or round order." }
        require(!game.completed || game.rounds.isNotEmpty()) { "A completed game needs at least one round." }
        val clean = names.map { it.trim() }
        require(name.isNotBlank() && name.trim().length <= 80) { "Use a game name between 1 and 80 characters." }
        require(clean.size in 2..6 && clean.all { it.isNotBlank() && it.length <= 30 }) { "Add 2–6 players with names between 1 and 30 characters." }
        require(clean.map { it.lowercase(java.util.Locale.ROOT) }.distinct().size == clean.size) { "Each player needs a unique name." }
        require(maxScore in 1..1000) { "Maximum score must be between 1 and 1000." }
        ScoringEngine.validateHistory(game, game.rounds)
        val id = UUID.randomUUID().toString()
        val playerIds = players.associate { it.id to UUID.randomUUID().toString() }
        val reentriesByRound = game.reentries.groupBy { it.afterRound }
        db.withTransaction {
            dao.insertGame(GameEntity(id, name.trim(), format.name, game.createdAt, game.completed, maxScore, game.customPoolLimit, game.rulesVersion))
            dao.insertPlayers(players.mapIndexed { index, player ->
                PlayerEntity(playerIds.getValue(player.id), id, clean[index], player.color, index)
            })
            game.rounds.forEach { round ->
                val roundId = UUID.randomUUID().toString()
                dao.insertRound(RoundEntity(roundId, id, round.number, playerIds.getValue(round.winnerId)))
                dao.insertScores(round.scores.map { (playerId, points) -> ScoreEntity(roundId, playerIds.getValue(playerId), points) })
                reentriesByRound[round.number]?.let { entries ->
                    dao.insertReentries(entries.mapIndexed { index, entry ->
                        PoolReentryEntity(roundId, index, playerIds.getValue(entry.playerId), entry.startingTotal)
                    })
                }
            }
        }
        return id
    }
    override suspend fun reenterPlayer(gameId: String, playerId: String, expectedStartingTotal: Int) {
        db.withTransaction {
            val stored = requireNotNull(dao.find(gameId)) { "Game not found." }
            val game = stored.toDomain()
            require(ScoringEngine.standings(game).any { it.player.id == playerId && it.eliminatedRound != null }) {
                "Only an eliminated player can re-enter."
            }
            val startingTotal = requireNotNull(ScoringEngine.reentryStartingTotal(game)) {
                "Re-entry is unavailable for these standings."
            }
            require(startingTotal == expectedStartingTotal) { "The re-entry score changed. Review it before trying again." }
            val round = stored.rounds.maxBy { it.round.number }
            dao.insertReentries(listOf(PoolReentryEntity(round.round.id, round.reentries.size, playerId, startingTotal)))
            if (game.completed) dao.setCompleted(gameId, false)
        }
    }
    override suspend fun addRound(gameId: String, scores: Map<String, Int>, winnerId: String, expectedRoundNumber: Int) {
        db.withTransaction {
            val game = requireNotNull(dao.find(gameId)) { "Game not found." }.toDomain()
            require(expectedRoundNumber == game.rounds.size + 1) { "The rounds have changed. Reopen score entry before saving again." }
            ScoringEngine.validateRound(game, scores, winnerId)
            val roundId = UUID.randomUUID().toString()
            dao.insertRound(RoundEntity(roundId, gameId, game.rounds.size + 1, winnerId))
            dao.insertScores(scores.map { ScoreEntity(roundId, it.key, it.value) })
            val updated = game.copy(rounds = game.rounds + Round(expectedRoundNumber, scores, winnerId))
            if (ScoringEngine.automaticallyComplete(updated)) dao.setCompleted(gameId, true)
        }
    }
    override suspend fun changeRound(game: Game, number: Int, replacement: Round?) {
        db.withTransaction {
            val stored = requireNotNull(dao.find(game.id)) { "Game not found." }
            val current = stored.toDomain()
            require(!current.completed) { "Reopen the game before changing saved rounds." }
            require(current == game) { "The game changed. Return to the score table and try again." }
            val target = requireNotNull(stored.rounds.find { it.round.number == number }?.round) { "Round not found." }
            if (replacement != null) require(replacement.number == number) { "Round number changed." }
            val proposed = current.rounds.mapNotNull { if (it.number == number) replacement else it }
            ScoringEngine.validateHistory(current, proposed)
            if (replacement == null) {
                dao.deleteRound(target)
                stored.rounds.map { it.round }.filter { it.number > number }.sortedBy { it.number }.forEach {
                    dao.updateRound(it.copy(number = it.number - 1))
                }
            } else {
                dao.updateRound(target.copy(winnerId = replacement.winnerId))
                dao.deleteScores(target.id)
                dao.insertScores(replacement.scores.map { (playerId, points) -> ScoreEntity(target.id, playerId, points) })
            }
            val updated = current.copy(rounds = proposed)
            if (ScoringEngine.automaticallyComplete(updated)) dao.setCompleted(game.id, true)
        }
    }
    override suspend fun removePlayer(gameId: String, playerId: String) {
        db.withTransaction {
            val game = requireNotNull(dao.find(gameId)) { "Game not found." }.toDomain()
            require(!game.completed && game.rounds.isEmpty()) { "Players can only be removed before the first round." }
            require(game.players.size > 2) { "Keep at least two players in the game." }
            require(game.players.any { it.id == playerId }) { "Player not found." }
            dao.removePlayer(gameId, playerId)
        }
    }
    override suspend fun setCompleted(gameId: String, completed: Boolean) {
        db.withTransaction {
            val game = requireNotNull(dao.find(gameId)) { "Game not found." }.toDomain()
            if (completed) {
                require(game.rounds.isNotEmpty()) { "Save a round before finishing." }
                require(ScoringEngine.leaders(game).isNotEmpty()) { "No eligible player can win this game." }
            }
            dao.setCompleted(gameId, completed)
        }
    }
    override suspend fun delete(gameId: String) { dao.delete(gameId) }
    override suspend fun clear() { dao.clear() }
}
