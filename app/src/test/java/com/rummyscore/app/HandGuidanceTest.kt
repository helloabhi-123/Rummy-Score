package com.rummyscore.app
import com.rummyscore.app.online.*
import org.junit.Assert.*
import org.junit.Test
class HandGuidanceTest {
    @Test fun sequencesSetsAndJokersMatchServerRules() {
        assertEquals(GroupKind.PURE, groupKind(listOf("0:H:4","0:H:5","0:H:6"),5))
        assertEquals(GroupKind.SEQUENCE, groupKind(listOf("0:H:4","0:J:0","0:H:6"),9))
        assertEquals(GroupKind.SET, groupKind(listOf("0:H:7","0:S:7","0:C:7"),9))
        assertEquals(GroupKind.INCOMPLETE, groupKind(listOf("0:H:7","1:H:7","0:C:7"),9))
        assertEquals(GroupKind.INCOMPLETE, groupKind(listOf("0:H:13","0:H:1","0:H:2"),9))
        assertEquals(GroupKind.PURE, groupKind(listOf("0:H:12","0:H:13","0:H:1"),9))
    }

    @Test fun explainsMissingSecondSequenceAndValidHand() {
        val run = listOf("0:H:4","0:H:5","0:H:6")
        val set = listOf("0:H:7","0:S:7","0:C:7")
        val tail = listOf("0:D:8","0:D:9","0:D:10","0:D:11")
        val other = listOf("0:H:2","0:S:2","0:C:2")
        val hand = run + set + tail + other
        val assignments = (run.associateWith { 1 } + set.associateWith { 2 } +
            tail.associateWith { 3 } + other.associateWith { 4 })
        assertTrue(handGuidance(hand, assignments, null, 12).startsWith("Valid arrangement"))
        val allSets = listOf("0:H:8","0:S:8","0:C:8","0:D:8")
        val changed = run + set + allSets + other
        assertEquals("You need a second sequence", handGuidance(changed,
            run.associateWith { 1 } + set.associateWith { 2 } + allSets.associateWith { 3 } +
            other.associateWith { 4 }, null, 12))
    }
}
