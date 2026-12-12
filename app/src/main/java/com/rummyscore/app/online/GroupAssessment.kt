package com.rummyscore.app.online

internal fun cardPoints(id: String, wildRank: Int): Int {
    val rank = id.substringAfterLast(':').toInt()
    return when (rank) {
        0, wildRank -> 0
        1 -> 10
        else -> minOf(rank, 10)
    }
}

internal data class GroupAssessment(
    val number: Int,
    val cards: List<String>,
    val kind: GroupKind,
    val value: Int,
    val penalty: Int
)

internal fun assessGroups(hand: List<String>, assignments: Map<String, Int>, wildRank: Int): List<GroupAssessment> {
    val groups = (0..4).mapNotNull { number ->
        hand.filter { (assignments[it] ?: 0) == number }.takeIf { it.isNotEmpty() }?.let { cards ->
            GroupAssessment(number, cards, if (number == 0) GroupKind.INCOMPLETE else groupKind(cards, wildRank),
                cards.sumOf { cardPoints(it, wildRank) }, 0)
        }
    }
    val twoSequences = groups.any { it.kind == GroupKind.PURE } && groups.count { it.kind.sequence } >= 2
    val bestPure = groups.filter { it.kind == GroupKind.PURE }.maxByOrNull { it.value }?.number
    return groups.map { group ->
        val exempt = if (twoSequences) group.kind != GroupKind.INCOMPLETE else group.number == bestPure
        group.copy(penalty = if (exempt) 0 else group.value)
    }
}
