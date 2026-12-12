package com.rummyscore.app

import com.rummyscore.app.online.*
import org.junit.Assert.*
import org.junit.Test

class GroupAssessmentTest {
    @Test fun validSetsStillCountAsPenaltyUntilTwoSequencesExist() {
        val pure=listOf("0:H:2","0:H:3","0:H:4")
        val set=listOf("0:H:10","0:S:10","0:C:10")
        val hand=pure+set
        val assignments=pure.associateWith { 1 }+set.associateWith { 2 }
        val groups=assessGroups(hand,assignments,9)
        assertEquals(9,groups.first { it.number==1 }.value)
        assertEquals(0,groups.first { it.number==1 }.penalty)
        assertEquals(30,groups.first { it.number==2 }.penalty)
        val sequence=listOf("0:C:5","0:C:6","0:J:0")
        val full=assessGroups(hand+sequence,assignments+sequence.associateWith { 3 },9)
        assertTrue(full.all { it.penalty==0 })
    }

    @Test fun manualAssignmentsDoNotValidateInvalidGroupsAndJokersAreZero() {
        val hand=listOf("0:H:2","0:C:6","0:S:12","0:J:0","1:D:9")
        val groups=assessGroups(hand,hand.associateWith { 1 },9)
        assertEquals(GroupKind.INCOMPLETE,groups.single().kind)
        assertEquals(18,groups.single().value)
        assertEquals(18,groups.single().penalty)
        assertEquals(0,cardPoints("1:S:9",9))
        assertEquals(10,cardPoints("1:S:1",9))
    }

    @Test fun roomInvitationsRoundTripAndRejectUnsafeOrigins() {
        val invitation=parseRoomInvitation(roomInvitationLink("https://games.example.com","ABC234"))
        assertEquals("ABC234",invitation.code)
        assertEquals("https://games.example.com",invitation.server)
        assertThrows(IllegalArgumentException::class.java) {
            parseRoomInvitation(roomInvitationLink("http://games.example.com","ABC234"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            parseRoomInvitation(roomInvitationLink("https://user:secret@games.example.com","ABC234"))
        }
    }
}
