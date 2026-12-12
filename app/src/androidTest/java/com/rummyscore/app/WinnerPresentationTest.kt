package com.rummyscore.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.domain.GameFormat
import com.rummyscore.app.practice.PracticeRules
import com.rummyscore.app.online.cardLabel
import com.rummyscore.app.online.suggestGroups
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WinnerPresentationTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RummyScoreApplication
    private fun capture(name:String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(600)
        val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
        val introduction=automation.rootInActiveWindow?.findAccessibilityNodeInfosByText("Got it")?.firstOrNull()
        if(introduction?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)==true)
            android.os.SystemClock.sleep(300)
        automation.takeScreenshot()?.let { image ->
            java.io.FileOutputStream(java.io.File(app.getExternalFilesDir(null),name)).use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            image.recycle()
        }
    }

    @Test fun actualPoolResultShowsOverTableAndSurvivesDismissalAndRecreation(): Unit = runBlocking {
        check(app.packageName.endsWith(".benchmark"))
        app.games.clear()
        try {
            val id=app.games.create("Sample automatic winner",GameFormat.POOL_101,listOf("Sachin","Rahul","Aayush"),150)
            val players=app.games.observeGame(id).first()!!.players
            val rounds=listOf(listOf(0,30,40),listOf(25,0,30),listOf(20,0,0),listOf(0,20,35),
                listOf(20,0),listOf(0,30),listOf(30,0),listOf(0,25))
            rounds.forEachIndexed { index,values ->
                val scores=values.mapIndexed { player,score -> players[player].id to score }.toMap()
                app.games.addRound(id,scores,scores.entries.first { it.value==0 }.key,index+1)
            }
            assertTrue(app.games.observeGame(id).first()!!.completed)
            compose.waitUntil(15000) {
                compose.onAllNodesWithText("Sample automatic winner").fetchSemanticsNodes(atLeastOneRootRequired=false).isNotEmpty()
            }
            compose.onAllNodesWithText("Sample automatic winner").onFirst().performScrollTo().performClick()
            compose.onNodeWithText("Congratulations! Sachin Wins!").assertExists()
            capture("winner-popup.png")
            compose.onNodeWithText("Winning points").performScrollTo().assertExists()
            compose.onNodeWithText("3 players · 8 rounds").assertExists()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Sachin, total 95 points").assertExists()
            compose.activityRule.scenario.recreate()
            compose.onNodeWithText("Close Popup").assertDoesNotExist()
            compose.onNodeWithText("View Results").performClick()
            compose.onNodeWithText("Congratulations! Sachin Wins!").assertExists()
            compose.onNodeWithText("View Game Details").performScrollTo().performClick()
            compose.onNodeWithText("R8: Sachin 0 · Rahul 25 · Aayush —",substring=true).performScrollTo().assertExists()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
            val saved=app.games.observeGame(id).first()!!
            assertTrue(saved.completed)
            assertEquals(8,saved.rounds.size)
            val legacyId=app.games.restoreGame(saved.copy(name="Sample imported pool",completed=false))
            assertFalse(app.games.observeGame(legacyId).first()!!.completed)
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitUntil(15000) {
                compose.onAllNodesWithText("Sample imported pool").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithText("Sample imported pool").onFirst().performScrollTo().performClick()
            compose.waitUntil(15000) { runBlocking { app.games.observeGame(legacyId).first()!!.completed } }
            compose.onNodeWithText("Congratulations! Sachin Wins!").assertExists()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
        } finally { app.games.clear() }
    }

    @Test fun suggestedGroupsDeclareARealWinningHandAndCreditCoinsOnce() {
        check(app.packageName.endsWith(".benchmark"))
        val prefs=app.getSharedPreferences("computer_practice_v1",0)
        val human=listOf("0:H:3","0:H:4","0:H:5","0:C:6","0:C:7","0:C:8",
            "0:H:2","0:S:2","0:D:2","0:H:12","0:S:12","0:D:12","0:C:12","1:D:10")
        val indicator="1:S:9"
        val top="1:C:4"
        val original=PracticeRules.newGame()
        val remaining=(original.human+original.computer+original.stock+original.discard+original.indicator)
            .filter { it !in human && it!=indicator && it!=top }
        val computer=remaining.take(13)
        val expected=suggestGroups(computer,9).penalty
        val game=JSONObject().put("id",original.id).put("human",JSONArray(human)).put("computer",JSONArray(computer))
            .put("stock",JSONArray(remaining.drop(13))).put("discard",JSONArray(listOf(top))).put("indicator",indicator)
            .put("turn","you").put("stage","discard").put("picked",JSONObject.NULL).put("winner",JSONObject.NULL)
            .put("penalty",0).put("reason","")
        prefs.edit().putString("snapshot",JSONObject().put("balance",1000).put("game",game).put("change",0).toString()).commit()
        try {
            compose.onNodeWithText("Play against computer").performScrollTo().performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Resume saved hand").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Resume saved hand").performScrollTo().performClick()
            compose.onNodeWithContentDescription("${cardLabel("1:D:10")}, Ungrouped, copy 2").performClick()
            compose.onNodeWithText("Suggest groups").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Valid 13-card arrangement").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Use suggestion").performClick()
            val cards=compose.onAllNodes(hasContentDescription("copy ",substring=true)).fetchSemanticsNodes()
            val minimumCardHeight=68*compose.activity.resources.displayMetrics.density
            val visibleCards=cards.filter { it.boundsInRoot.width>1 && it.boundsInRoot.height>1 }
            assertTrue("No hand cards are visible",visibleCards.isNotEmpty())
            assertTrue("Visible hand cards are too small to read: ${visibleCards.map { it.boundsInRoot.height }}; minimum $minimumCardHeight",
                visibleCards.all { it.boundsInRoot.height>=minimumCardHeight })
            val footer=compose.onNode(hasText("Sort by rank") and hasClickAction()).fetchSemanticsNode().boundsInRoot.top
            assertTrue("Cards overlap the bottom controls",cards.all { it.boundsInRoot.bottom<=footer })
            capture("grouped-table.png")
            compose.onNodeWithText("Show hand").performClick()
            compose.onNodeWithText("Declare",substring=false).performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Congratulations! You Win!").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("View Game Details").performScrollTo().performClick()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
            assertEquals(1000+expected,JSONObject(prefs.getString("snapshot",null)!!).getInt("balance"))
            compose.onNodeWithText("View Results").performClick()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
            assertEquals(1000+expected,JSONObject(prefs.getString("snapshot",null)!!).getInt("balance"))
        } finally {prefs.edit().clear().commit()}
    }

    @Test fun computerDeclaresAndShowsItsVictoryWithoutHumanDeclaration() {
        check(app.packageName.endsWith(".benchmark"))
        val prefs=app.getSharedPreferences("computer_practice_v1",0)
        val computer=listOf("1:D:3","0:H:3","0:H:4","0:H:5","0:C:6","0:C:7","0:C:8",
            "0:H:2","0:S:2","0:D:2","0:H:12","0:S:12","0:D:12","0:C:12")
        val indicator="1:S:9"
        val original=PracticeRules.newGame()
        val remaining=(original.human+original.computer+original.stock+original.discard+original.indicator)
            .filter { it !in computer && it!=indicator }
        val human=remaining.take(13)
        val expected=suggestGroups(human,9).penalty
        val game=JSONObject().put("id",original.id).put("human",JSONArray(human)).put("computer",JSONArray(computer))
            .put("stock",JSONArray(remaining.drop(14))).put("discard",JSONArray(listOf(remaining[13]))).put("indicator",indicator)
            .put("turn","computer").put("stage","discard").put("picked",JSONObject.NULL).put("winner",JSONObject.NULL)
            .put("penalty",0).put("reason","")
        prefs.edit().putString("snapshot",JSONObject().put("balance",1000).put("game",game).put("change",0).toString()).commit()
        try {
            compose.onNodeWithText("Play against computer").performScrollTo().performClick()
            compose.waitUntil(30000) { compose.onAllNodesWithText("Computer wins",substring=false).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("View completed table").performScrollTo().performClick()
            compose.onNodeWithText("View Results").performClick()
            compose.onNodeWithText("Computer Wins!",substring=false).assertExists()
            capture("computer-winner.png")
            compose.onNodeWithText("View Game Details").performScrollTo().performClick()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
            assertEquals(1000-expected,JSONObject(prefs.getString("snapshot",null)!!).getInt("balance"))
        } finally {prefs.edit().clear().commit()}
    }

    @Test fun practiceResultStaysOverTableAndPlayAgainKeepsSettlement() {
        check(app.packageName.endsWith(".benchmark"))
        val prefs=app.getSharedPreferences("computer_practice_v1",0)
        prefs.edit().clear().commit()
        try {
            compose.onNodeWithText("Play against computer").performScrollTo().performClick()
            compose.onNodeWithText("Start practice hand").performScrollTo().performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Draw closed").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Drop",substring=false).performClick()
            compose.onAllNodesWithText("Drop",substring=false).onLast().performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Computer Wins!").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Demo coin change: -40 · Balance: 960").performScrollTo().assertExists()
            compose.onNodeWithText("Close Popup").performScrollTo().performClick()
            compose.onNodeWithText("View Results").performClick()
            compose.onNodeWithText("Play Again").performScrollTo().performClick()
            compose.waitUntil(15000) {
                compose.onAllNodesWithText("Your turn",substring=false).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Computer Wins!").assertDoesNotExist()
            assertEquals(960,org.json.JSONObject(prefs.getString("snapshot",null)!!).getInt("balance"))
        } finally { prefs.edit().clear().commit() }
    }
}
