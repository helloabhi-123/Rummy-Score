package com.rummyscore.app

import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rummyscore.app.online.roomInvitationLink
import com.rummyscore.app.online.OnlineViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assume.assumeTrue

@RunWith(AndroidJUnit4::class)
class OnlineSetupTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    @Test fun invitationOpensRealServiceSetupAndRejectsAnUntrustedTransport() {
        assumeTrue(BuildConfig.ONLINE_SERVER_URL.isBlank())
        val link=roomInvitationLink("https://games.example.com","ABC234")
        compose.activityRule.scenario.onActivity { activity ->
            ViewModelProvider(activity)[OnlineViewModel::class.java].receiveInvitation(link)
        }
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Room invitation · ABC234")
                .fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty()
        }
        compose.onNodeWithText("Online play is not available in this build").assertDoesNotExist()
        compose.onNodeWithText("Player name").performScrollTo().performTextInput("Connection test")
        compose.onNodeWithText("Trusted game server HTTPS address").performScrollTo()
            .performTextReplacement("http://games.example.com")
        compose.onNodeWithText("Trusted game server HTTPS address").performImeAction()
        compose.onNodeWithText("Continue",substring=false).performScrollTo().performClick()
        compose.onNodeWithText("Connect",substring=false).performClick()
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Use the trusted HTTPS game-server address",substring=true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Create 13-card Points room").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.activityRule.scenario.onActivity { activity ->
            ViewModelProvider(activity)[OnlineViewModel::class.java].receiveInvitation(link)
        }
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Room invitation · ABC234").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
