package com.rummyscore.domain

import org.junit.Assert.*
import org.junit.Test

class ScoringEngineTest {
    private val players = listOf(Player("a", "Asha", 0), Player("b", "Dev", 1), Player("c", "Mira", 2))
    private fun game(format: GameFormat = GameFormat.POINTS, rounds: List<Round> = emptyList()) =
        Game("game", "Test", format, players, rounds)
    @Test fun `totals accumulate and lowest score leads`() {
        val result = ScoringEngine.standings(game(rounds = listOf(Round(1, mapOf("a" to 0, "b" to 25, "c" to 40), "a"), Round(2, mapOf("a" to 15, "b" to 0, "c" to 20), "b"))))
        assertEquals(listOf("a", "b", "c"), result.map { it.player.id })
        assertEquals(listOf(15, 25, 60), result.map { it.total })
    }
    @Test fun `pool elimination includes exact threshold`() {
        val game = game(GameFormat.POOL_101, listOf(Round(1, mapOf("a" to 0, "b" to 80, "c" to 10), "a"), Round(2, mapOf("a" to 0, "b" to 21, "c" to 10), "a")))
        val result = ScoringEngine.standings(game)
        assertEquals(2, result.first { it.player.id == "b" }.eliminatedRound)
        ScoringEngine.validateRound(game, mapOf("a" to 0, "c" to 25), "a")
    }
    @Test(expected = IllegalArgumentException::class) fun `negative scores are rejected`() {
        ScoringEngine.validateRound(game(), mapOf("a" to 0, "b" to -1, "c" to 10), "a")
    }
    @Test(expected = IllegalArgumentException::class) fun `scores above game cap are rejected`() {
        ScoringEngine.validateRound(game(), mapOf("a" to 0, "b" to 81, "c" to 10), "a")
    }
    @Test(expected = IllegalArgumentException::class) fun `incomplete round is rejected`() {
        ScoringEngine.validateRound(game(), mapOf("a" to 0, "b" to 20), "a")
    }
    @Test(expected = IllegalArgumentException::class) fun `nonzero winner is rejected`() {
        ScoringEngine.validateRound(game(), mapOf("a" to 10, "b" to 20, "c" to 30), "a")
    }
    @Test(expected = IllegalArgumentException::class) fun `completed game cannot receive rounds`() {
        ScoringEngine.validateRound(game().copy(completed = true), mapOf("a" to 0, "b" to 20, "c" to 30), "a")
    }
    @Test fun `pool 201 eliminates at the boundary and excludes that player`() {
        val game = game(GameFormat.POOL_201, listOf(Round(1, mapOf("a" to 0, "b" to 201, "c" to 10), "a")))
        assertEquals(1, ScoringEngine.standings(game).first { it.player.id == "b" }.eliminatedRound)
        ScoringEngine.validateRound(game, mapOf("a" to 0, "c" to 10), "a")
    }
    @Test fun `tied totals stay tied and do not change input order`() {
        val result = ScoringEngine.standings(game(rounds = listOf(Round(1, mapOf("a" to 0, "b" to 20, "c" to 20), "a"))))
        assertEquals(result[1].total, result[2].total)
        assertEquals(listOf("b", "c"), result.drop(1).map { it.player.id })
    }
    @Test(expected = IllegalArgumentException::class) fun `unknown winner is rejected`() {
        ScoringEngine.validateRound(game(), mapOf("a" to 0, "b" to 20, "c" to 10), "outside")
    }
    @Test(expected = IllegalArgumentException::class) fun `extra score keys are rejected`() {
        ScoringEngine.validateRound(game(), mapOf("a" to 0, "b" to 20, "c" to 10, "outside" to 0), "a")
    }
    @Test(expected = IllegalArgumentException::class) fun `pool with one active player cannot accept a round`() {
        val game = game(GameFormat.POOL_101, listOf(Round(1, mapOf("a" to 0, "b" to 101, "c" to 101), "a")))
        ScoringEngine.validateRound(game, mapOf("a" to 0), "a")
    }
    @Test fun `active pool players rank before eliminated players`() {
        val result = ScoringEngine.standings(game(GameFormat.POOL_101, listOf(Round(1, mapOf("a" to 0, "b" to 101, "c" to 102), "a"))))
        assertEquals("a", result.first().player.id)
        assertNull(result.first().eliminatedRound)
    }
}
