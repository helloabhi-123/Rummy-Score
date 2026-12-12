package com.rummyscore.app

import com.rummyscore.app.online.cardFaceResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayingCardArtTest {
    @Test fun everyRankAndSuitHasItsOwnFaceAcrossBothDecks() {
        val faces = "SHDC".flatMap { suit ->
            (1..13).map { rank ->
                val first = requireNotNull(cardFaceResource("0:$suit:$rank"))
                assertEquals(first, cardFaceResource("1:$suit:$rank"))
                first
            }
        }
        assertEquals(52, faces.toSet().size)
        val blackJoker = requireNotNull(cardFaceResource("0:J:0"))
        val redJoker = requireNotNull(cardFaceResource("1:J:0"))
        assertNotEquals(blackJoker, redJoker)
        assertEquals(54, (faces + blackJoker + redJoker).toSet().size)
        assertNull(cardFaceResource("0:S:14"))
        assertNull(cardFaceResource("0:J:1"))
    }
}
