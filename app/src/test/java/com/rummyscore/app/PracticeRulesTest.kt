package com.rummyscore.app

import com.rummyscore.app.practice.*
import org.junit.Assert.*
import org.junit.Test

class PracticeRulesTest {
    private val winningGroups=listOf(listOf("0:H:3","0:H:4","0:H:5"),listOf("0:C:6","0:C:7","0:C:8"),
        listOf("0:H:2","0:S:2","0:D:2"),listOf("0:H:12","0:S:12","0:D:12","0:C:12"))
    @Test fun computerFindsWinningLowDiscardAnywhereInHand() {
        val hand=listOf("1:D:3")+winningGroups.flatten()
        val plan=PracticeRules.plan(hand,9)
        assertTrue(plan.complete)
        assertEquals("1:D:3",plan.discard)
        val game=PracticeRules.newGame().copy(computer=hand,indicator="1:S:9",turn="computer",stage="discard")
        val won=PracticeRules.computerTurn(game)
        assertEquals("computer",won.winner)
        assertEquals(winningGroups.flatten().toSet(),won.computer.toSet())
        assertEquals("Valid declaration",won.reason)
    }
    @Test fun computerTakesVisibleWinningCardWithoutChangingOpponentHand() {
        val missing="0:H:5"
        val base=PracticeRules.newGame()
        val hand=winningGroups.flatten()-missing+"1:D:3"
        val game=base.copy(computer=hand,discard=listOf(missing),indicator="1:S:9",turn="computer")
        val won=PracticeRules.computerTurn(game)
        assertEquals("computer",won.winner)
        assertEquals(base.stock,won.stock)
        assertEquals(base.human,won.human)
        assertTrue(missing in won.computer)
        assertEquals("1:D:3",won.discard.last())
        assertEquals(1000-won.penalty,PracticeRules.settle(1000,won))
    }
    @Test fun plannerCannotImmediatelyReturnAnOpenPickup() {
        val hand=listOf("1:D:3")+winningGroups.flatten()
        val plan=PracticeRules.plan(hand,9,"1:D:3")
        assertNotEquals("1:D:3",plan.discard)
        assertFalse(plan.complete)
    }
    private fun conserved(game:PracticeGame) {
        val all=game.human+game.computer+game.stock+game.discard+game.indicator
        assertEquals(106,all.size);assertEquals(106,all.distinct().size)
    }
    @Test fun dealDrawDiscardComputerAndPrivacyBoundary() {
        var game=PracticeRules.newGame();conserved(game)
        assertEquals(13,game.human.size);assertEquals(13,game.computer.size)
        game=PracticeRules.draw(game,"you",false);assertEquals(14,game.human.size)
        game=PracticeRules.discard(game,"you",game.human.last())
        assertEquals("computer",game.turn)
        val before=game.human.toList()
        game=PracticeRules.computerTurn(game)
        assertEquals(before,game.human)
        assertEquals("you",game.turn);assertEquals(13,game.computer.size);conserved(game)
    }
    @Test fun completeDeclarationAndInvalidDeclarationSettleDemoCoins() {
        val groups=listOf(listOf("0:H:3","0:H:4","0:H:5"),listOf("0:C:6","0:C:7","0:C:8"),
            listOf("0:H:2","0:S:2","0:D:2"),listOf("0:H:12","0:S:12","0:D:12","0:C:12"))
        val base=PracticeRules.newGame().copy(human=groups.flatten()+"1:D:10",indicator="1:S:9",stage="discard")
        val won=PracticeRules.discard(base,"you","1:D:10",groups)
        assertEquals("you",won.winner)
        assertEquals(1000+won.penalty,PracticeRules.settle(1000,won))
        val lost=PracticeRules.discard(base,"you","1:D:10",emptyList())
        assertEquals("computer",lost.winner);assertEquals(80,lost.penalty)
        assertEquals(920,PracticeRules.settle(1000,lost));assertEquals(0,PracticeRules.settle(25,lost))
    }
    @Test fun computerDeclaresItsOwnValidHand() {
        val groups=listOf(listOf("0:H:3","0:H:4","0:H:5"),listOf("0:C:6","0:C:7","0:C:8"),
            listOf("0:H:2","0:S:2","0:D:2"),listOf("0:H:12","0:S:12","0:D:12","0:C:12"))
        val game=PracticeRules.newGame().copy(computer=groups.flatten()+"1:D:10",indicator="1:S:9",turn="computer",stage="discard")
        val won=PracticeRules.computerTurn(game)
        assertEquals("computer",won.winner);assertEquals("Valid declaration",won.reason)
    }
    @Test fun dropAndIllegalMoves() {
        val game=PracticeRules.newGame()
        val lost=PracticeRules.drop(game);assertEquals(40,lost.penalty)
        assertEquals(960,PracticeRules.settle(1000,lost))
        try {PracticeRules.draw(game,"computer",false);fail("Out-of-turn draw accepted")}catch(expected:IllegalArgumentException){}
        val drawn=PracticeRules.draw(game,"you",false)
        try {PracticeRules.drop(drawn);fail("Drop after draw accepted")}catch(expected:IllegalArgumentException){}
        val open=PracticeRules.draw(game.copy(discard=listOf("0:S:3"),indicator="1:H:9"),"you",true)
        try {PracticeRules.discard(open,"you","0:S:3");fail("Immediate return accepted")}catch(expected:IllegalArgumentException){}
    }
    @Test fun stockRecyclesWithoutLosingCards() {
        val base=PracticeRules.newGame()
        val game=base.copy(stock=emptyList(),discard=base.stock+base.discard)
        val drawn=PracticeRules.draw(game,"you",false)
        conserved(drawn);assertEquals(game.discard.last(),drawn.discard.single())
    }
}
