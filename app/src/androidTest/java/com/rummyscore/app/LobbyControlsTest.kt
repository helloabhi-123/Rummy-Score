package com.rummyscore.app

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rummyscore.app.online.*
import com.rummyscore.app.ui.feature.ScreenColumn
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LobbyControlsTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private fun room(self:String)=OnlineRoom("ABC234",1,"lobby","host",self,listOf(
        OnlineSeat("host","Host",true,false,true,0,false,null),
        OnlineSeat("guest","Guest",true,false,true,0,false,null)
    ),null)

    @Test fun hostConfiguresLimitAndClosesOnlyAfterConfirmation() {
        val moves=mutableListOf<JSONObject>()
        var closed=0
        compose.runOnUiThread { compose.activity.setContent {
            MaterialTheme { ScreenColumn { Lobby(room("host"),false,{moves.add(it)},{closed++}) } }
        } }
        compose.onNodeWithText("4",substring=false).performScrollTo().performClick()
        assertEquals("configure",moves.single().getString("type"))
        assertEquals(4,moves.single().getInt("playerLimit"))
        compose.onNodeWithText("I'm ready").performScrollTo().performClick()
        assertEquals("ready",moves.last().getString("type"))
        compose.onNodeWithText("Close this room").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0,closed)
        compose.onNodeWithText("Close this room").performScrollTo().performClick()
        compose.onNodeWithText("Close room",substring=false).performClick()
        assertEquals(1,closed)
    }

    @Test fun guestLeavesOnlyAfterConfirmation() {
        val moves=mutableListOf<JSONObject>()
        compose.runOnUiThread { compose.activity.setContent {
            MaterialTheme { ScreenColumn { Lobby(room("guest"),false,{moves.add(it)},{}) } }
        } }
        compose.onNodeWithText("Close this room").assertDoesNotExist()
        compose.onNodeWithText("Leave room").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(moves.isEmpty())
        compose.onNodeWithText("Leave room").performScrollTo().performClick()
        compose.onAllNodesWithText("Leave room",substring=false).onLast().performClick()
        assertEquals("leave",moves.single().getString("type"))
    }
}
