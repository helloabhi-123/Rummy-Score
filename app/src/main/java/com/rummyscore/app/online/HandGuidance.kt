package com.rummyscore.app.online

internal enum class GroupKind(val label: String, val sequence: Boolean = false) {
    PURE("Pure sequence", true), SEQUENCE("Impure sequence", true), SET("Valid set"), INCOMPLETE("Invalid group")
}
internal fun groupKind(ids: List<String>, wildRank: Int): GroupKind {
    if (ids.size !in 3..13 || ids.distinct().size != ids.size) return GroupKind.INCOMPLETE
    val cards = ids.map { it.split(':').let { p -> p[1] to p[2].toInt() } }
    fun run(items: List<Pair<String, Int>>): Boolean {
        if (items.size < 2 || items.map { it.first }.distinct().size != 1) return false
        return listOf(false, true).any { high ->
            val ranks = items.map { if (high && it.second == 1) 14 else it.second }
            ranks.distinct().size == ranks.size && ranks.max() - ranks.min() + 1 <= ids.size
        }
    }
    if (cards.none { it.second == 0 } && run(cards)) return GroupKind.PURE
    val natural = cards.filter { it.second != 0 && it.second != wildRank }
    if (natural.size < 2) return GroupKind.INCOMPLETE
    if (run(natural)) return GroupKind.SEQUENCE
    if (ids.size <= 4 && natural.map { it.second }.distinct().size == 1 &&
        natural.map { it.first }.distinct().size == natural.size) return GroupKind.SET
    return GroupKind.INCOMPLETE
}
internal fun handGuidance(hand: List<String>, assignments: Map<String, Int>, discard: String?, wildRank: Int): String {
    val remaining = hand.filter { it != discard }
    val kinds = (1..4).mapNotNull { g ->
        remaining.filter { assignments[it] == g }.takeIf { it.isNotEmpty() }?.let { groupKind(it, wildRank) }
    }
    return when {
        remaining.any { assignments[it] == null } -> "Select cards, then choose a group"
        kinds.any { it == GroupKind.INCOMPLETE } -> "Rearrange incomplete groups"
        kinds.none { it == GroupKind.PURE } -> "You need a pure sequence"
        kinds.count { it.sequence } < 2 -> "You need a second sequence"
        remaining.size != 13 -> "Choose one discard to check your 13-card hand"
        else -> "Valid arrangement - choose Show hand on your turn"
    }
}
