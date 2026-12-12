package com.rummyscore.app

import com.rummyscore.app.online.*
import org.junit.Assert.*
import org.junit.Test

class GroupSuggestionTest {
    @Test fun completeArrangementCoversEveryPhysicalCardOnce() {
        val hand = listOf("0:H:4","0:H:5","0:H:6","0:S:8","0:S:9","0:S:10",
            "0:C:2","0:D:2","0:H:2","0:C:12","0:D:12","0:H:12","0:S:12")
        val original = hand.toList()
        val result = suggestGroups(hand, 7)
        assertTrue(result.complete)
        assertEquals(0, result.penalty)
        assertEquals(hand.toSet(), result.groups.flatten().toSet())
        assertEquals(13, result.groups.flatten().size)
        assertEquals(original, hand)
        assertTrue(result.groups.any { groupKind(it,7)==GroupKind.PURE })
        assertTrue(result.groups.count { groupKind(it,7).sequence }>=2)
    }
    @Test fun partialHandSuggestsUsefulSetsWithoutClaimingADeclaration() {
        val hand = listOf("0:H:4","0:S:4","0:C:4","0:D:11","0:H:1")
        val result = suggestGroups(hand,7)
        assertFalse(result.complete)
        assertEquals(32, result.penalty)
        assertEquals(1, result.groups.size)
        assertEquals(GroupKind.SET, groupKind(result.groups.single(),7))
        assertEquals(2,result.ungrouped.size)
    }
    @Test fun duplicateCopiesAndJokersRemainDistinctAndLegal() {
        val hand = listOf("0:H:4","1:H:4","0:H:5","0:H:6","0:S:9","0:S:10","0:J:0",
            "0:D:2","0:H:2","0:C:2","0:D:12","0:S:12","0:C:12")
        val result = suggestGroups(hand,7)
        val flat = result.groups.flatten()+result.ungrouped
        assertEquals(hand.toSet(),flat.toSet())
        assertEquals(hand.size,flat.size)
        assertTrue(result.groups.all { groupKind(it,7)!=GroupKind.INCOMPLETE })
    }
}
