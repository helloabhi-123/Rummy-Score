package com.rummyscore.app.practice

import com.rummyscore.app.online.*
import java.security.SecureRandom
import java.util.Collections

internal data class PracticeGame(
    val id: String,
    val human: List<String>, val computer: List<String>, val stock: List<String>, val discard: List<String>,
    val indicator: String, val turn: String = "you", val stage: String = "draw",
    val picked: String? = null, val winner: String? = null, val penalty: Int = 0, val reason: String = ""
) {
    val wildRank get() = indicator.split(':')[2].toInt().takeIf { it != 0 } ?: 1
}

internal object PracticeRules {
    private fun shuffled(cards: List<String>) = cards.toMutableList().also { Collections.shuffle(it, SecureRandom()) }.toList()
    fun newGame(): PracticeGame {
        val pack = shuffled((0..1).flatMap { copy ->
            listOf("S","H","C","D").flatMap { suit -> (1..13).map { "$copy:$suit:$it" } } + "$copy:J:0"
        })
        return PracticeGame(java.util.UUID.randomUUID().toString(),pack.take(13),pack.drop(13).take(13),
            pack.drop(28),listOf(pack[27]),pack[26])
    }
    fun isWild(card: String, rank: Int) = card.split(':')[2].toInt().let { it == 0 || it == rank }
    fun draw(game: PracticeGame, player: String, open: Boolean): PracticeGame {
        require(game.winner == null && game.turn == player && game.stage == "draw") { "Wait for your draw turn" }
        var stock = game.stock
        var discard = game.discard
        if (open) require(discard.isNotEmpty() && !isWild(discard.last(),game.wildRank)) { "Choose the closed pile" }
        if (!open && stock.isEmpty()) {
            require(discard.size > 1) { "No cards available to draw" }
            stock = shuffled(discard.dropLast(1)); discard = discard.takeLast(1)
        }
        val card = if (open) discard.last() else stock.last()
        val next = game.copy(stock=if(open) stock else stock.dropLast(1), discard=if(open) discard.dropLast(1) else discard,
            stage="discard",picked=if(open)card else null)
        return if(player=="you") next.copy(human=game.human+card) else next.copy(computer=game.computer+card)
    }
    fun discard(game: PracticeGame, player: String, card: String, groups: List<List<String>>? = null): PracticeGame {
        val hand = if(player=="you") game.human else game.computer
        require(game.winner == null && game.turn == player && game.stage == "discard" && card in hand && card != game.picked) { "Choose a legal discard" }
        val remaining = hand - card
        val next = game.copy(discard=game.discard+card,turn=if(player=="you")"computer" else "you",stage="draw",picked=null)
            .let { if(player=="you")it.copy(human=remaining) else it.copy(computer=remaining) }
        if (groups == null) return next
        val kinds = groups.map { groupKind(it,game.wildRank) }
        val valid = groups.size<=4 && groups.flatten().size==13 && groups.flatten().toSet()==remaining.toSet() &&
            kinds.all { it!=GroupKind.INCOMPLETE } && kinds.any { it==GroupKind.PURE } && kinds.count { it.sequence }>=2
        val winner = if(valid)player else if(player=="you")"computer" else "you"
        val loserHand = if(winner=="you")next.computer else next.human
        return next.copy(winner=winner,penalty=if(valid)suggestGroups(loserHand,game.wildRank).penalty else 80,
            reason=if(valid)"Valid declaration" else "Invalid declaration")
    }
    fun drop(game: PracticeGame): PracticeGame {
        require(game.winner==null && game.turn=="you" && game.stage=="draw") { "Drop before drawing" }
        return game.copy(winner="computer",penalty=40,reason="You dropped")
    }
    fun settle(balance: Int, game: PracticeGame): Int {
        require(game.winner!=null)
        return if(game.winner=="you") (balance.toLong()+game.penalty).coerceAtMost(999999999).toInt()
            else (balance-game.penalty).coerceAtLeast(0)
    }
    data class Plan(val discard: String, val groups: List<List<String>>, val complete: Boolean, val penalty: Int,
        val ungrouped: Int, val potential: Int)
    // Reward useful neighbours even when the capped penalty stays unchanged.
    // Only the computer's own hand is inspected, never the stock or opponent.
    private fun potential(hand: List<String>, wildRank: Int): Int = hand.sumOf { card ->
        val parts=card.split(':'); val rank=parts[2].toInt()
        if(isWild(card,wildRank)) 12 else hand.count { other ->
            if(other==card || isWild(other,wildRank)) false else {
                val p=other.split(':'); val r=p[2].toInt()
                (r==rank && p[1]!=parts[1]) ||
                    (p[1]==parts[1] && (kotlin.math.abs(r-rank) in 1..2 ||
                        (rank==1 && r in 12..13) || (r==1 && rank in 12..13)))
            }
        }
    }
    private val planOrder=compareBy<Plan> { !it.complete }.thenBy { it.penalty }
        .thenBy { it.ungrouped }.thenByDescending { it.potential }
    // The planner receives only its own cards and the visible pickup restriction.
    fun plan(hand: List<String>, wildRank: Int, forbidden: String? = null): Plan {
        require(hand.size==14)
        return hand.filter { it!=forbidden }.map { card ->
            val remaining=hand-card
            val suggestion=suggestGroups(remaining,wildRank)
            Plan(card,suggestion.groups,suggestion.complete,suggestion.penalty,
                suggestion.ungrouped.size,potential(remaining,wildRank))
        }.minWith(planOrder)
    }
    fun computerTurn(game: PracticeGame): PracticeGame {
        require(game.turn=="computer" && game.winner==null)
        val picked = if(game.stage=="draw") {
            val top=game.discard.lastOrNull()
            val current=suggestGroups(game.computer,game.wildRank)
            val pickup=top?.takeUnless { isWild(it,game.wildRank) }?.let { plan(game.computer+it,game.wildRank,it) }
            val baseline=Plan("",current.groups,current.complete,current.penalty,current.ungrouped.size,
                potential(game.computer,game.wildRank))
            val open=pickup!=null && (pickup.complete || planOrder.compare(pickup,baseline)<0)
            draw(game,"computer",open)
        } else game
        val choice=plan(picked.computer,picked.wildRank,picked.picked)
        return discard(picked,"computer",choice.discard,if(choice.complete)choice.groups else null)
    }
}
