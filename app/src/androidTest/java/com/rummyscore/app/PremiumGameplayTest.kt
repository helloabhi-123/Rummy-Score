package com.rummyscore.app

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rummyscore.app.online.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PremiumGameplayTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private var orientation=-1
    @Before fun landscape() {
        compose.runOnUiThread {orientation=compose.activity.requestedOrientation;compose.activity.requestedOrientation=0}
        compose.waitUntil(10000){compose.activity.resources.configuration.orientation==2}
    }
    @After fun restore(){compose.runOnUiThread {compose.activity.requestedOrientation=orientation}}
    private fun room(count:Int=6,drawn:Boolean=true):OnlineRoom {
        val seats=(1..count).map {OnlineSeat("p$it",if(it==1)"You" else "Long player name $it",true,true,true,13,false,null,"queen")}
        return OnlineRoom("PRE234",1,"playing","p1","p1",seats,
            OnlineGame((1..13).map {"0:S:$it"}+if(drawn)listOf("1:H:1")else emptyList(),"1:D:5",5,"1:C:7",76,"p1",if(drawn)"discard" else "draw",null))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun printedJokersShowJesterArtworkInTheHandAndOnTheDiscardPile() {
        val room = room(count = 2, drawn = false)
        val game = checkNotNull(room.game)
        val fixture = room.copy(game = game.copy(hand = game.hand.dropLast(1) + "1:J:0", discardTop = "0:J:0"))
        compose.runOnUiThread {
            compose.activity.setContent {
                MaterialTheme {
                    ImmersiveRummyTable(OnlineState(room = fixture, connected = true), {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        val hand = compose.onNode(hasContentDescription("Joker", substring = true) and
            hasContentDescription("copy 2", substring = true)).assertIsDisplayed().captureToImage().toPixelMap()
        val pile = compose.onNodeWithContentDescription(cardLabel("0:J:0")).assertIsDisplayed().captureToImage().toPixelMap()
        val handColors = (hand.width / 4 until hand.width * 3 / 4).flatMap { x ->
            (hand.height / 6 until hand.height * 5 / 6).map { y -> hand[x, y] }
        }
        val pileColors = (pile.width / 4 until pile.width * 3 / 4).flatMap { x ->
            (pile.height / 6 until pile.height * 5 / 6).map { y -> pile[x, y] }
        }
        assertTrue("The red Joker's costume should be visible in the hand",
            handColors.count { it.red > 0.45f && it.red > it.green * 1.7f } > handColors.size / 10)
        assertTrue("The black Joker should show the full jester on the discard pile",
            pileColors.count { it.red < 0.30f && it.green < 0.30f && it.blue < 0.30f } > pileColors.size / 5)
    }

    @Test fun allCardsStayFullyOnScreenForTwoThroughSixPlayers() {
        for(count in 2..6)for(drawn in listOf(false,true)) {
            val room=room(count,drawn)
            compose.runOnUiThread {compose.activity.setContent {MaterialTheme {
                ImmersiveRummyTable(OnlineState(room=room,connected=true),{},{},{},{},{},{},{})
            }}}
            compose.waitForIdle()
            val screen=compose.onRoot().fetchSemanticsNode().boundsInRoot
            val cards=compose.onAllNodes(hasContentDescription("copy ",substring=true)).fetchSemanticsNodes()
            assertEquals(if(drawn)14 else 13,cards.size)
            cards.forEach {val b=it.boundsInRoot
                assertTrue("Card clipped: $b outside $screen",b.width>20 && b.height>30 && b.left>=screen.left && b.right<=screen.right+.5f && b.bottom<=screen.bottom)
            }
            compose.onNodeWithContentDescription("Table settings").assertIsDisplayed()
            compose.onNodeWithContentDescription("Score table").assertIsDisplayed()
            val declaration=compose.onNodeWithText("Show hand",substring=false).fetchSemanticsNode().boundsInRoot
            room.players.drop(1).forEach {player->
                val label=compose.onNodeWithText(player.name,substring=false).fetchSemanticsNode().boundsInRoot
                assertFalse("${room.players.size} seats: ${player.name} at $label overlaps Show hand at $declaration",
                    label.overlaps(declaration))
            }
            if(drawn) {
                compose.onAllNodes(hasContentDescription("copy ",substring=true)).onFirst().performClick()
                compose.onNodeWithText("Discard",substring=false).assertIsDisplayed()
                compose.onNodeWithText("Drop",substring=false).assertIsDisplayed()
            }
        }
    }

    @Test fun wildEightsExplainInvalidGroupAndAllowDeclarationAfterRegrouping() {
        val kings = listOf("0:C:13", "0:D:13", "0:S:13", "0:H:13")
        val hearts = listOf("0:H:5", "0:H:6", "0:H:7")
        val clubs = listOf("0:C:6", "0:C:7", "0:J:0")
        val wildGroup = listOf("0:S:8", "1:S:8", "0:C:9")
        val discard = "0:S:1"
        val room = room(count = 2)
        val game = checkNotNull(room.game).copy(
            hand = kings + hearts + clubs + wildGroup + discard,
            indicator = "0:C:8",
            wildRank = 8
        )
        compose.runOnUiThread {
            compose.activity.setContent {
                MaterialTheme {
                    ImmersiveRummyTable(OnlineState(room = room.copy(game = game), connected = true),
                        {}, {}, {}, {}, {}, {}, {}, practice = true)
                }
            }
        }

        fun select(cards: List<String>, group: String) {
            cards.forEach { card ->
                val deckCopy = card.substringBefore(':').toInt() + 1
                compose.onNodeWithContentDescription("${cardLabel(card)}, $group, copy $deckCopy").performClick()
            }
        }
        for (cards in listOf(kings, hearts, clubs, wildGroup)) {
            select(cards, "Ungrouped")
            compose.onNodeWithText("Group (${cards.size})").performClick()
        }
        compose.onNodeWithText("G4 · Need 2 non-jokers").assertIsDisplayed()
        select(listOf(discard), "Ungrouped")
        compose.onNodeWithText("Penalty 9 / 80", substring = true).assertIsDisplayed()

        select(listOf(discard), "Ungrouped")
        select(clubs, "Group 3")
        select(wildGroup, "Group 4")
        compose.onNodeWithText("Group (6)").performClick()
        compose.onNodeWithText("G3 · Impure sequence").assertIsDisplayed()
        compose.onNodeWithText("G4 · Need 2 non-jokers").assertDoesNotExist()
        select(listOf(discard), "Ungrouped")
        compose.onNodeWithText("Penalty 0 / 80", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Show hand").assertIsEnabled().performClick()
        compose.onNodeWithText("Declare", substring = false).assertIsDisplayed()
    }

    @Test fun settingsPersistAndScoreSheetShowsActualCompletedPoints() {
        val room=room(2).let {r->r.copy(code="SET234",phase="finished",players=r.players.mapIndexed {i,p->p.copy(penalty=if(i==0)0 else 47)},game=r.game!!.copy(winnerId="p1"))}
        compose.runOnUiThread {compose.activity.setContent {MaterialTheme {
            ImmersiveRummyTable(OnlineState(room=room,connected=true),{},{},{},{},{},{},{})
        }}}
        compose.onNodeWithContentDescription("Score table").performClick()
        compose.onNodeWithText("Live score table").assertExists()
        compose.onAllNodesWithText("47",substring=false).onFirst().assertExists()
        compose.waitForIdle()
        android.os.SystemClock.sleep(600)
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let {image->
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            java.io.FileOutputStream(java.io.File(context.getExternalFilesDir(null),"premium-live-score.png")).use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            image.recycle()
        }
        compose.onNodeWithText("Back to table").performClick()
        compose.onNodeWithContentDescription("Table settings").performClick()
        val prefs=InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("gameplay_experience_v1",0)
        val old=prefs.getBoolean("animations",true)
        compose.onNodeWithContentDescription("Gameplay animations").performScrollTo().performClick()
        compose.waitForIdle();assertEquals(!old,prefs.getBoolean("animations",true))
        compose.onNodeWithContentDescription("Gameplay animations").performClick()
        for((label,key,default) in listOf(Triple("Background music","music",false),Triple("Sound effects","sound",false),
            Triple("Vibration","haptics",false),Triple("Show dealer","dealer",true))) {
            val before=prefs.getBoolean(key,default)
            compose.onNodeWithContentDescription(label).performScrollTo().performClick()
            compose.waitForIdle();assertEquals(!before,prefs.getBoolean(key,default))
            compose.onNodeWithContentDescription(label).performClick()
            compose.waitForIdle();assertEquals(before,prefs.getBoolean(key,default))
        }
        compose.onNodeWithText("Done").performClick()
        assertEquals(old,prefs.getBoolean("animations",true))
    }
    @Test fun completedRoundHistoryIsDurableAndIdempotent() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val identity="test/${java.util.UUID.randomUUID()}"
        val store=ObservedScoreStore(context,identity)
        val first=room(2).let {r->r.copy(phase="finished",players=r.players.mapIndexed {i,p->p.copy(penalty=if(i==0)0 else 30)},game=r.game!!.copy(winnerId="p1"))}
        assertTrue(store.record(first.copy(phase="playing")).isEmpty())
        store.record(first);store.record(first)
        val second=first.copy(handNumber=2,players=first.players.mapIndexed {i,p->p.copy(penalty=if(i==0)20 else 0)})
        store.record(second)
        val restored=ObservedScoreStore(context,identity).read()
        assertEquals(2,restored.size)
        assertEquals(20,restored.sumOf {it.points.getValue("p1")})
        assertEquals(30,restored.sumOf {it.points.getValue("p2")})
    }
    @Test fun countdownUsesServerDeadlineAndUntimedPracticeDoesNotInventOne() {
        val now=System.currentTimeMillis()
        val timed=room(2,false).copy(serverNow=now,deadlineAt=now+5000)
        compose.runOnUiThread {compose.activity.setContent {MaterialTheme {
            ImmersiveRummyTable(OnlineState(room=timed,connected=true),{},{},{},{},{},{},{})
        }}}
        compose.waitUntil(10000){compose.onAllNodesWithText("1s",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.waitUntil(10000){compose.onAllNodesWithText("0s",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.runOnUiThread {compose.activity.setContent {MaterialTheme {
            ImmersiveRummyTable(OnlineState(room=timed.copy(deadlineAt=null),connected=true),{},{},{},{},{},{},{},practice=true)
        }}}
        compose.onAllNodesWithText("0s",substring=true).assertCountEquals(0)
    }
}
