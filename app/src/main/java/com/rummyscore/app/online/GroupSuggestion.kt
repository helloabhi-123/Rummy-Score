package com.rummyscore.app.online

internal data class GroupSuggestion(val groups: List<List<String>>, val ungrouped: List<String>, val penalty: Int, val complete: Boolean)

internal fun suggestGroups(hand: List<String>, wildRank: Int): GroupSuggestion {
    require(hand.size <= 13 && hand.distinct().size == hand.size)
    val limit = 1 shl hand.size
    val weights = IntArray(limit)
    val values = hand.map { id -> id.split(':')[2].toInt().let { if (it == 0 || it == wildRank) 0 else if (it == 1) 10 else minOf(10, it) } }
    data class Option(val mask: Int, val kind: GroupKind)
    val options = mutableListOf<Option>()
    var bestPure = 0
    var bestPureMask = 0
    for (mask in 1 until limit) {
        val bit = Integer.numberOfTrailingZeros(mask)
        weights[mask] = weights[mask xor (1 shl bit)] + values[bit]
        if (Integer.bitCount(mask) < 3) continue
        val ids = hand.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
        val kind = groupKind(ids, wildRank)
        if (kind == GroupKind.INCOMPLETE) continue
        options.add(Option(mask, kind))
        if (kind == GroupKind.PURE && weights[mask] > bestPure) {
            bestPure = weights[mask]; bestPureMask = mask
        }
    }
    // Each state records disjoint groups, sequence count (capped at two) and a pure sequence.
    val pureMasks = options.filter { it.kind == GroupKind.PURE }.map { it.mask }.toSet()
    fun pureWeight(path: List<Int>) = path.filter { it in pureMasks }.maxOfOrNull { weights[it] } ?: 0
    val paths = arrayOfNulls<List<Int>>(limit * 6)
    paths[0] = emptyList()
    var chosen = if (bestPureMask == 0) emptyList() else listOf(bestPureMask)
    var covered = bestPureMask
    var bestPenalty = minOf(80, weights[limit - 1] - bestPure)
    var complete = false
    for (mask in 0 until limit) {
        for (flag in 0..5) {
            val path = paths[mask * 6 + flag] ?: continue
            val valid = flag == 5
            val penalty = minOf(80, weights[limit - 1] - if (valid) weights[mask] else pureWeight(path))
            val full = valid && mask == limit - 1 && hand.size == 13
            if ((full && !complete) || (full == complete && (penalty < bestPenalty ||
                        (penalty == bestPenalty && Integer.bitCount(mask) > Integer.bitCount(covered))))) {
                chosen = path; covered = mask; bestPenalty = penalty; complete = full
            }
            if (path.size == 4) continue
            for (option in options) {
                if (mask and option.mask != 0) continue
                val sequences = minOf(2, flag / 2 + if (option.kind.sequence) 1 else 0)
                val pure = flag % 2 == 1 || option.kind == GroupKind.PURE
                val next = (mask or option.mask) * 6 + sequences * 2 + if (pure) 1 else 0
                val candidate = path + option.mask
                val previous = paths[next]
                if (previous == null || pureWeight(candidate) > pureWeight(previous)) paths[next] = candidate
            }
        }
    }
    return GroupSuggestion(chosen.map { mask -> hand.filterIndexed { i, _ -> mask and (1 shl i) != 0 } },
        hand.filterIndexed { i, _ -> covered and (1 shl i) == 0 }, bestPenalty, complete)
}
