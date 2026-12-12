package com.rummyscore.domain

import org.junit.Assert.*
import org.junit.Test

class WinnerDetectionTest {
    private val players=listOf(Player("a","A",0),Player("b","B",1),Player("c","C",2))
    private val game=Game("test","Pool",GameFormat.POOL_101,players,maxScore=200)

    @Test fun soleEligiblePlayerWinsEvenWhenEliminatedTotalsTie() {
        val completed=game.copy(rounds=listOf(
            Round(1,mapOf("a" to 0,"b" to 80,"c" to 105),"a"),
            Round(2,mapOf("a" to 95,"b" to 0),"b"),
            Round(3,mapOf("a" to 0,"b" to 25),"a")
        ))
        assertTrue(ScoringEngine.automaticallyComplete(completed))
        assertEquals(listOf("a"),ScoringEngine.leaders(completed).map { it.player.id })
        assertEquals(95,ScoringEngine.leaders(completed).single().total)
    }

    @Test fun activeGamesAndTiesDoNotCompletePrematurely() {
        val tied=game.copy(format=GameFormat.POINTS,rounds=listOf(Round(1,mapOf("a" to 0,"b" to 0,"c" to 20),"a")))
        assertFalse(ScoringEngine.automaticallyComplete(tied))
        assertEquals(listOf("a","b"),ScoringEngine.leaders(tied).map { it.player.id })
        assertFalse(ScoringEngine.automaticallyComplete(game))
    }

    @Test fun eliminatingAndCorrectingScoresRecalculatesEligibility() {
        val last=Round(1,mapOf("a" to 0,"b" to 101,"c" to 101),"a")
        assertTrue(ScoringEngine.automaticallyComplete(game.copy(rounds=listOf(last))))
        assertFalse(ScoringEngine.automaticallyComplete(game.copy(rounds=listOf(last.copy(scores=last.scores+("b" to 20))))))
        val invalid=game.copy(rounds=listOf(Round(1,mapOf("a" to 101,"b" to 101,"c" to 101),"a")))
        assertTrue(ScoringEngine.leaders(invalid).isEmpty())
        assertFalse(ScoringEngine.automaticallyComplete(invalid))
    }
}
