package com.rummyscore.domain

import org.junit.Assert.*
import org.junit.Test

class RoundHistoryTest {
    private val players = listOf(Player("a", "A", 0), Player("b", "B", 1), Player("c", "C", 2))
    private val game = Game("game", "Test", GameFormat.POOL_101, players, maxScore = 200)
    private val first = Round(1, mapOf("a" to 0, "b" to 101, "c" to 15), "a")
    private val second = Round(2, mapOf("a" to 20, "c" to 0), "c")

    @Test fun earlierCorrectionCanKeepLaterRoundsValid() {
        val edited = first.copy(scores = first.scores + ("b" to 110))
        ScoringEngine.validateHistory(game, listOf(edited, second))
        val standings = ScoringEngine.standings(game.copy(rounds = listOf(edited, second)))
        assertEquals(listOf("c", "a", "b"), standings.map { it.player.id })
        assertEquals(1, standings.last().eliminatedRound)
        assertEquals(110, standings.last().total)
    }

    @Test fun editThatRestoresAnEliminatedPlayerNamesTheConflictingRound() {
        val edited = first.copy(scores = first.scores + ("b" to 100))
        val failure = assertThrows(IllegalArgumentException::class.java) {
            ScoringEngine.validateHistory(game, listOf(edited, second))
        }
        assertTrue(failure.message!!.contains("round 2"))
    }

    @Test fun deletingEarlierRoundChecksLaterScoresBeforeRenumbering() {
        val failure = assertThrows(IllegalArgumentException::class.java) {
            ScoringEngine.validateHistory(game, listOf(second))
        }
        assertTrue(failure.message!!.contains("round 2"))
    }

    @Test fun customPoolThresholdUsesSavedRules() {
        val custom = game.copy(format = GameFormat.CUSTOM, customPoolLimit = 100)
        val boundary = first.copy(scores = first.scores + ("b" to 100))
        ScoringEngine.validateHistory(custom, listOf(boundary, second))
        assertEquals(1, ScoringEngine.standings(custom.copy(rounds = listOf(boundary))).last().eliminatedRound)
    }
}
