package com.rummyscore.app.online

internal fun groupValidationLabel(cards: List<String>, kind: GroupKind, wildRank: Int): String {
    if (kind != GroupKind.INCOMPLETE) return kind.label
    if (cards.size < 3) return "Invalid group"
    val natural = cards.map { it.split(':') }.filter {
        val rank = it[2].toInt()
        rank != 0 && rank != wildRank
    }
    if (natural.size < 2) return "Need 2 non-jokers"
    if (natural.map { it[2] }.distinct().size == 1) return "Invalid set"
    if (natural.map { it[1] }.distinct().size == 1) return "Invalid sequence"
    return "Invalid group"
}
